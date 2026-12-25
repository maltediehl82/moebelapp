package app.moebelapp

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Übliche Maße in Zentimetern: typische Höhe mit Spanne, Spanne der Breite, typische Tiefe. */
enum class MoebelArt(val titel: String, val hoehe: Int, val hoehen: IntRange, val breiten: IntRange, val tiefe: Int, private val muster: String) {
    SCHRANK("Schrank", 200, 150..240, 45..300, 60, "schrank|vitrine|garderobe"),
    REGAL("Regal", 190, 75..240, 35..250, 32, "regal"),
    KOMMODE("Kommode", 82, 40..130, 40..200, 45, "kommode|sideboard|lowboard|highboard|anrichte|nachttisch|truhe"),
    SOFA("Sofa", 84, 65..110, 130..340, 92, "sofa|couch(?!tisch)|zweisitzer|dreisitzer"),
    SESSEL("Sessel", 88, 65..115, 55..120, 85, "sessel"),
    TISCH("Tisch", 75, 35..80, 40..260, 85, "tisch"),
    STUHL("Stuhl", 85, 75..115, 38..70, 52, "stuhl|hocker"),
    BETT("Bett", 95, 40..140, 90..210, 208, "bett"),
    LAMPE("Lampe", 150, 25..200, 15..90, 40, "lampe|leuchte"),
    PFLANZE("Pflanze", 120, 20..230, 20..150, 60, "pflanze|palme|baum"),
    ;

    fun passt(name: String) = Regex(muster, RegexOption.IGNORE_CASE).containsMatchIn(name)
}

data class Masse(val breite: Int, val hoehe: Int, val tiefe: Int)

data class Punkt(val x: Double, val y: Double)

/** Erste Vermutung: der Name, sonst das Verhältnis von Breite zu Höhe. Der Nutzer kann sie antippen und ändern. */
fun artRaten(name: String, verhaeltnis: Double): MoebelArt {
    val nachName = listOf(MoebelArt.KOMMODE) + MoebelArt.entries // „Nachttisch“ ist eher Kommode als Tisch
    return nachName.firstOrNull { it.passt(name) } ?: when {
        verhaeltnis < 0.3 -> MoebelArt.LAMPE
        verhaeltnis < 0.85 -> MoebelArt.SCHRANK
        verhaeltnis < 1.25 -> MoebelArt.SESSEL
        verhaeltnis < 1.9 -> MoebelArt.KOMMODE
        else -> MoebelArt.SOFA
    }
}

/** Schätzt die Maße. Ein eingetragenes Maß gilt, das andere folgt aus dem Seitenverhältnis des Bildes. */
fun masseSchaetzen(art: MoebelArt, verhaeltnis: Double, breite: Int? = null, hoehe: Int? = null): Masse {
    val v = verhaeltnis.coerceIn(0.05, 20.0)
    fun cm(x: Double) = x.roundToInt().coerceIn(1, 600)
    val (b, h) = when {
        breite != null && hoehe != null -> breite to hoehe
        breite != null -> breite to cm(breite / v)
        hoehe != null -> cm(hoehe * v) to hoehe
        else -> {
            // Von der typischen Höhe ausgehen und nur abweichen, wenn die Breite sonst unüblich wäre.
            val b0 = (art.hoehe * v).coerceIn(art.breiten.first.toDouble(), art.breiten.last.toDouble())
            val h0 = (b0 / v).coerceIn(art.hoehen.first.toDouble(), art.hoehen.last.toDouble())
            cm(h0 * v) to cm(h0)
        }
    }
    return Masse(b, h, art.tiefe)
}

/**
 * Wahres Verhältnis Breite zu Höhe einer schräg fotografierten rechteckigen Front.
 * Verfahren nach Zhang und He (Whiteboard-Entzerrung); Ecken im Uhrzeigersinn ab links oben.
 */
fun seitenverhaeltnis(ecken: List<Punkt>, bildBreite: Int, bildHoehe: Int): Double {
    fun strecke(a: Punkt, b: Punkt) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
    val einfach = (strecke(ecken[0], ecken[1]) + strecke(ecken[3], ecken[2])) / max(1.0, strecke(ecken[0], ecken[3]) + strecke(ecken[1], ecken[2]))
    fun m(p: Punkt) = doubleArrayOf(p.x - bildBreite / 2.0, p.y - bildHoehe / 2.0, 1.0)
    fun kreuz(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    fun mal(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    val m1 = m(ecken[0]); val m2 = m(ecken[1]); val m4 = m(ecken[2]); val m3 = m(ecken[3])
    val d2 = mal(kreuz(m2, m4), m3); val d3 = mal(kreuz(m3, m4), m2)
    if (abs(d2) < 1e-6 || abs(d3) < 1e-6) return einfach
    val k2 = mal(kreuz(m1, m4), m3) / d2; val k3 = mal(kreuz(m1, m4), m2) / d3
    val n2 = DoubleArray(3) { k2 * m2[it] - m1[it] }; val n3 = DoubleArray(3) { k3 * m3[it] - m1[it] }
    // Brennweite aus den Fluchtpunkten, wenn sie sich bestimmen lässt. Sonst ein üblicher Wert für Handykameras.
    val lang = max(bildBreite, bildHoehe).toDouble()
    val f2 = if (abs(n2[2]) > 0.02 && abs(n3[2]) > 0.02) -(n2[0] * n3[0] + n2[1] * n3[1]) / (n2[2] * n3[2]) else -1.0
    val f = if (f2 > 0 && sqrt(f2) in lang * 0.5..lang * 3) f2 else (0.8 * lang) * (0.8 * lang)
    fun laenge(n: DoubleArray) = (n[0] * n[0] + n[1] * n[1]) / f + n[2] * n[2]
    val v = sqrt(laenge(n2) / laenge(n3))
    return if (v.isFinite() && v > einfach / 3 && v < einfach * 3) v else einfach
}

/** Rand des Motivs als Anteile (links, oben, rechts, unten), falls der Bildrand weitgehend einfarbig ist. */
fun umriss(pixel: IntArray, breite: Int, hoehe: Int): FloatArray? {
    if (breite < 8 || hoehe < 8) return null
    fun kanal(p: Int, k: Int) = p shr k and 255
    val rand = (0 until breite).flatMap { listOf(pixel[it], pixel[(hoehe - 1) * breite + it]) } + (0 until hoehe).flatMap { listOf(pixel[it * breite], pixel[it * breite + breite - 1]) }
    val mitte = intArrayOf(16, 8, 0).map { k -> rand.map { kanal(it, k) }.sorted()[rand.size / 2] }
    fun abstand(p: Int) = max(abs(kanal(p, 16) - mitte[0]), max(abs(kanal(p, 8) - mitte[1]), abs(kanal(p, 0) - mitte[2])))
    if (rand.count { abstand(it) <= 14 } < rand.size * 0.9) return null

    // Zeilen und Spalten zählen nur mit genug Motiv, damit einzelne Störpunkte nichts verschieben.
    val spalten = IntArray(breite); val zeilen = IntArray(hoehe)
    for (y in 0 until hoehe) for (x in 0 until breite) if (abstand(pixel[y * breite + x]) > 22) { spalten[x]++; zeilen[y]++ }
    val l = spalten.indexOfFirst { it > hoehe / 50 }; val r = spalten.indexOfLast { it > hoehe / 50 }
    val o = zeilen.indexOfFirst { it > breite / 50 }; val u = zeilen.indexOfLast { it > breite / 50 }
    if (l < 0 || o < 0 || min(r - l, u - o) < min(breite, hoehe) / 12) return null
    return floatArrayOf(l / breite.toFloat(), o / hoehe.toFloat(), (r + 1) / breite.toFloat(), (u + 1) / hoehe.toFloat())
}
