package app.moebelapp.umwandlung

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Was die Umwandlung kennt: [gruppe] fasst leicht verwechselbare Funde zusammen, [bauart] ist das Möbel
 * in der Raumansicht. Die Zahlen sind übliche Grenzen in Metern und füllen auf, was kein Bild zeigt.
 */
internal enum class Sorte(val titel: String, val gruppe: Int, val bauart: String, val b: ClosedFloatingPointRange<Double>, val h: ClosedFloatingPointRange<Double>, val t: ClosedFloatingPointRange<Double>, val klassen: IntArray) {
    SOFA("Sofa", 1, "sofa", 0.75..3.2, 0.7..1.15, 0.75..1.15, intArrayOf(51)),
    STUHL("Stuhl", 2, "stuhl", 0.4..0.7, 0.75..1.15, 0.42..0.7, intArrayOf(3)),
    HOCKER("Hocker", 2, "hocker", 0.3..0.9, 0.35..0.6, 0.3..0.6, intArrayOf(48, 25)),
    BETT("Bett", 3, "bett", 0.9..2.2, 0.4..1.2, 1.9..2.25, intArrayOf(76)),
    SCHRANK("Schrank", 4, "kiste", 0.35..3.6, 0.4..2.5, 0.35..0.65, intArrayOf(13, 134, 221)),
    NACHTTISCH("Nachttisch", 4, "kiste", 0.3..0.65, 0.35..0.65, 0.3..0.5, intArrayOf(122)),
    KLAVIER("Klavier", 4, "kiste", 1.2..1.6, 0.8..1.35, 0.45..0.7, intArrayOf(143)),
    TISCH("Tisch", 5, "tisch", 0.45..2.4, 0.38..0.8, 0.45..1.3, intArrayOf(10, 99, 168, 169)),
    FERNSEHER("Fernseher", 6, "fernseher", 0.5..1.7, 0.35..1.1, 0.12..0.3, intArrayOf(38)),
    LAMPE("Lampe", 7, "stehlampe", 0.18..0.7, 0.25..1.9, 0.18..0.7, intArrayOf(7)),
    PFLANZE("Pflanze", 8, "pflanze", 0.2..1.3, 0.25..2.2, 0.2..1.3, intArrayOf(26)),
    BILD("Wandbild", 9, "foto", 0.15..1.8, 0.15..1.5, 0.02..0.03, intArrayOf(17, 80)),
    TEPPICH("Teppich", 10, "teppich", 0.6..4.0, 0.012..0.012, 0.6..4.0, intArrayOf(61)),
    HEIZUNG("Heizkörper", 11, "heizung", 0.4..2.2, 0.35..1.0, 0.08..0.14, intArrayOf(176)),
    KARTON("Kiste", 12, "kiste", 0.2..0.7, 0.15..0.6, 0.2..0.6, intArrayOf(21, 53));

    companion object {
        private val nach = entries.flatMap { s -> s.klassen.map { it to s } }.toMap()
        fun von(klasse: Int) = nach[klasse]
    }
}

/** Gefundener Gegenstand mit achsenparallelem Rahmen in Raummaßen. */
internal class Stueck(var sorte: Sorte) {
    val punkte = ArrayList<V>(); val stimmen = HashMap<Sorte, Double>(); val bilder = HashSet<Int>(); var sicher = 0.0; var lo = v(0.0, 0.0, 0.0); var hi = v(0.0, 0.0, 0.0)
    var front = doubleArrayOf(0.0, 1.0); var halt = "boden"; var klein = false; var farbe = "#a08a70"; var besteAnsicht = -1; var textur: String? = null; var titel = ""
    val mitte get() = (lo + hi) * 0.5
    fun rahmen() { for (c in 0..2) { val a = DoubleArray(punkte.size) { punkte[it][c] }; lo[c] = a.quantil(0.05); hi[c] = a.quantil(0.95) } }
    fun ueberdeckung(o: Stueck): Double { fun k(c: Int) = max(0.0, min(hi[c], o.hi[c]) - max(lo[c], o.lo[c]))
        val s = max(k(0), 0.02) * max(k(2), 0.02); val a = max(0.02, hi[0] - lo[0]) * max(0.02, hi[2] - lo[2]); val b = max(0.02, o.hi[0] - o.lo[0]) * max(0.02, o.hi[2] - o.lo[2]); return if (k(0) <= 0 || k(2) <= 0 || k(1) <= 0) 0.0 else s / min(a, b) }
    /** Gemeinsame Fläche im Verhältnis zur Gesamtfläche, von der längeren Seite her gesehen. */
    fun gleichheit(o: Stueck): Double { val c = if (max(hi[0], o.hi[0]) - min(lo[0], o.lo[0]) > max(hi[2], o.hi[2]) - min(lo[2], o.lo[2])) 0 else 2; val q = 2 - c; if (min(hi[q], o.hi[q]) + 0.35 < max(lo[q], o.lo[q])) return 0.0; return max(0.0, min(hi[c], o.hi[c]) - max(lo[c], o.lo[c])) / max(0.05, max(hi[c], o.hi[c]) - min(lo[c], o.lo[c])) }
    fun naehe(o: Stueck) = laenge(mitte - o.mitte)
    /** Liegt das Stück (mit etwas Rand) auf der Strecke von der Kamera zum Punkt? */
    fun verdeckt(von: V, bis: V): Boolean { var t0 = 0.0; var t1 = 0.985; for (c in 0..2) { val d = bis[c] - von[c]; val a = lo[c] - 0.07; val b = hi[c] + 0.07; if (abs(d) < 1e-9) { if (von[c] < a || von[c] > b) return false; continue }; var x = (a - von[c]) / d; var y = (b - von[c]) / d; if (x > y) { val z = x; x = y; y = z }; if (x > t0) t0 = x; if (y < t1) t1 = y; if (t0 > t1) return false }; return t0 > 0.02 }
    /** Breite und Tiefe aus Sicht der Vorderseite. */
    val breite get() = if (abs(front[0]) > 0.5) hi[2] - lo[2] else hi[0] - lo[0]
    val tiefe get() = if (abs(front[0]) > 0.5) hi[0] - lo[0] else hi[2] - lo[2]
    val winkel get() = atan2(front[0], front[1]) * 180 / Math.PI
}

/** Sammelt die Funde aller Bilder im Raum ein: gleiche Sorte am gleichen Ort ist derselbe Gegenstand. */
internal fun stueckeSammeln(bilder: List<Aufnahme>, plan: Grundriss, hoehe: Double, sicht: (Aufnahme, V) -> DoubleArray?, ort: (Aufnahme, Double, Double) -> V): List<Stueck> {
    val alle = ArrayList<Stueck>(); val wenige = bilder.size <= 14
    val funde = bilder.filter { it.dabei }.flatMap { a -> a.funde.mapNotNull { f -> Sorte.von(f.klasse)?.let { Triple(a, f, it) } } }.filter { it.second.sicher > (if (wenige) 0.45f else 0.4f) }.sortedByDescending { (_, f, _) -> f.sicher * (0.4 + (f.x1 - f.x0) * (f.y1 - f.y0)) }
    for ((a, f, sorte) in funde) {
        val rand = f.x0 < 0.01 || f.x1 > 0.99 || f.y0 < 0.01 || f.y1 > 0.99; val n = 13; val roh = ArrayList<V>(); val kern = ArrayList<Double>(); val kam = a.ort
        for (j in 0 until n) for (i in 0 until n) { val p = ort(a, f.x0 + (f.x1 - f.x0) * (i + 0.5) / n, f.y0 + (f.y1 - f.y0) * (j + 0.5) / n); roh += p; if (i in 4..8 && j in 3..9) kern += laenge(p - kam) }
        val d = if (sorte == Sorte.LAMPE || sorte == Sorte.PFLANZE) kern.toDoubleArray().quantil(0.3) else kern.median(); val spiel = max(0.3, d * (f.x1 - f.x0) * 0.75).coerceAtMost(1.3)
        val wandnah = sorte == Sorte.BILD || sorte == Sorte.HEIZUNG
        val gut = roh.filter { p -> abs(laenge(p - kam) - d) < spiel && (sorte == Sorte.TEPPICH || p[1] > 0.06) && p[1] < hoehe - 0.03 && (wandnah || plan.waende.none { w -> w.abstand(p[0], p[2]) < 0.05 && w.stelle(p[0], p[2]) in -0.05..w.laenge + 0.05 && w.abstand(p[0], p[2]) > -0.6 }) }
        if (gut.size < 14) continue
        val s = Stueck(sorte); s.punkte += gut; s.rahmen(); if (s.hi[0] - s.lo[0] > sorte.b.endInclusive * 1.7 + 0.4 || s.hi[2] - s.lo[2] > sorte.b.endInclusive * 1.7 + 0.4) continue
        val m = s.mitte; if (!plan.innen(m[0], m[2]) && !wandnah && plan.waende.minOf { abs(it.abstand(m[0], m[2])) } > 0.3) continue
        val gleich = alle.filter { it.sorte.gruppe == sorte.gruppe }.maxByOrNull { max(it.ueberdeckung(s), 0.6 - it.naehe(s) / max(0.35, 0.6 * max(it.hi[0] - it.lo[0], it.hi[2] - it.lo[2]))) }?.takeIf { q ->
            val g = max(0.3, 0.45 * max(q.hi[0] - q.lo[0], q.hi[2] - q.lo[2])); if (sorte == Sorte.BILD) q.naehe(s) < 0.28 else if (sorte == Sorte.STUHL || sorte == Sorte.HOCKER) q.naehe(s) < 0.42 else if (sorte.gruppe == 4) q.gleichheit(s) > 0.45 else q.ueberdeckung(s) > 0.35 || q.naehe(s) < g }
        val z = gleich ?: s.also { it.punkte.clear(); alle += it }
        if (!rand || z.punkte.size < 100) z.punkte += gut.filterIndexed { i, _ -> i % 2 == 0 || gut.size < 40 }
        z.bilder += a.nr; z.sicher += f.sicher * (if (rand) 0.5 else 1.0); z.stimmen.merge(sorte, f.sicher.toDouble(), Double::plus); if (z.punkte.isNotEmpty()) z.rahmen()
    }
    val fest = alle.filter { it.punkte.size >= 14 && if (wenige) it.sicher > 0.5 else it.bilder.size >= 3 && it.sicher > 1.3 }.sortedByDescending { it.sicher }
    // Gegenprobe: Andere Bilder, die an dieser Stelle hindurchsehen oder dort nichts Entsprechendes zeigen, sprechen dagegen
    val bleibt = fest.filter { s ->
        var dagegen = 0.0; val m = s.mitte
        for (a in bilder) if (a.dabei && a.nr !in s.bilder) { val p = sicht(a, m) ?: continue; val d = p[3]; val r = 0.5 * max(s.hi[0] - s.lo[0], s.hi[2] - s.lo[2])
            if (d > p[2] * 1.2 + r) dagegen += 1.0 else if (d > p[2] * 0.8 - r && a.funde.none { f -> Sorte.von(f.klasse)?.gruppe == s.sorte.gruppe && p[0] in f.x0 - 0.03..f.x1 + 0.03 && p[1] in f.y0 - 0.03..f.y1 + 0.03 }) dagegen += 0.35 }
        dagegen < s.bilder.size * (if (s.sorte == Sorte.LAMPE || s.sorte == Sorte.KARTON) 0.7 else 1.2)
    }
    for (s in fest) s.sorte = s.stimmen.maxByOrNull { it.value }!!.key
    return bleibt
}

/** Bringt Funde in eine glaubwürdige Form: an Wand oder Boden, mit üblichen Maßen, ohne Überschneidungen. */
internal fun stueckeOrdnen(roh: List<Stueck>, plan: Grundriss, hoehe: Double, wenige: Boolean): List<Stueck> {
    val fertig = ArrayList<Stueck>(); val mx = plan.ecken.map { it[0] }.average(); val mz = plan.ecken.map { it[1] }.average()
    fun naechsteWand(s: Stueck) = plan.waende.filter { w -> val u = w.stelle(s.mitte[0], s.mitte[2]); u > -0.1 && u < w.laenge + 0.1 }.minByOrNull { w -> abs(w.abstand(s.mitte[0], s.mitte[2])) }
    fun setze(s: Stueck, b: Double, t: Double, w: Wand?, anWand: Boolean) {
        val m = s.mitte; val quer = abs(s.front[0]) > 0.5; val hb = b / 2; val ht = t / 2; var cx = m[0]; var cz = m[2]
        if (w != null && anWand) { val d = w.abstand(cx, cz); cx += w.innen[0] * (ht + 0.005 - d); cz += w.innen[1] * (ht + 0.005 - d); if (b < w.laenge) { val u = w.stelle(cx, cz); val v = u.coerceIn(hb, w.laenge - hb); cx += w.laengs[0] * (v - u); cz += w.laengs[1] * (v - u) } }
        s.lo[0] = cx - if (quer) ht else hb; s.hi[0] = cx + if (quer) ht else hb; s.lo[2] = cz - if (quer) hb else ht; s.hi[2] = cz + if (quer) hb else ht
    }
    val reihe = roh.sortedBy { when (it.sorte) { Sorte.BETT -> 0; Sorte.SCHRANK, Sorte.KLAVIER -> 1; Sorte.SOFA -> 2; Sorte.TISCH -> 3; Sorte.BILD, Sorte.HEIZUNG -> 4; Sorte.TEPPICH -> 9; Sorte.LAMPE, Sorte.PFLANZE -> 7; else -> 6 } }
    for (s in reihe) {
        val g = s.sorte; val w = naechsteWand(s); val abst = w?.let { abs(it.abstand(s.mitte[0], s.mitte[2])) } ?: 9.0; val dx = s.hi[0] - s.lo[0]; val dz = s.hi[2] - s.lo[2]; s.titel = g.titel
        when (g) {
            Sorte.BILD, Sorte.HEIZUNG -> {
                if (w == null || abst > 0.5) continue; s.halt = "wand"; s.front = w.innen; val b = (if (abs(w.innen[0]) > 0.5) dz else dx).coerceIn(g.b); if (b > w.laenge) continue
                val my = s.mitte[1]; val h = (s.hi[1] - s.lo[1]).coerceIn(g.h); s.lo[1] = max(if (g == Sorte.HEIZUNG) 0.08 else 0.3, my - h / 2); s.hi[1] = min(hoehe - 0.02, s.lo[1] + h); setze(s, b, g.t.start, w, true); if (g == Sorte.BILD && s.hi[1] - s.lo[1] > 1.3 && b > 1.2) continue
                if (g == Sorte.BILD && s.mitte[1] < 0.75) continue
                // Dasselbe Bild kann aus zwei Richtungen leicht versetzt gefunden worden sein
                val quer = if (abs(w.innen[0]) > 0.5) 2 else 0; if (fertig.any { o -> o.halt == "wand" && o.front.contentEquals(s.front) && abs(w.abstand(o.mitte[0], o.mitte[2])) < 0.1 && min(o.hi[quer], s.hi[quer]) - max(o.lo[quer], s.lo[quer]) > 0.3 * min(o.breite, s.breite) && min(o.hi[1], s.hi[1]) - max(o.lo[1], s.lo[1]) > 0.3 * min(o.hi[1] - o.lo[1], s.hi[1] - s.lo[1]) }) continue
            }
            Sorte.TEPPICH -> { s.front = doubleArrayOf(0.0, 1.0); val b = dx.coerceIn(g.b); val t = dz.coerceIn(g.t); val m = s.mitte; s.lo = v(m[0] - b / 2, 0.0, m[2] - t / 2); s.hi = v(m[0] + b / 2, 0.012, m[2] + t / 2) }
            Sorte.LAMPE -> {
                if (wenige && s.bilder.size < 2 && s.sicher < 0.88) continue // Kugeln und Schalen sehen auf einem einzelnen Foto leicht wie Lampen aus
                val b = max(dx, dz).coerceIn(g.b); val tisch = fertig.firstOrNull { it.sorte in setOf(Sorte.TISCH, Sorte.SCHRANK, Sorte.NACHTTISCH, Sorte.KLAVIER) && s.mitte[0] in it.lo[0] - 0.05..it.hi[0] + 0.05 && s.mitte[2] in it.lo[2] - 0.05..it.hi[2] + 0.05 }; val m = s.mitte
                s.lo[0] = m[0] - b / 2; s.hi[0] = m[0] + b / 2; s.lo[2] = m[2] - b / 2; s.hi[2] = m[2] + b / 2
                if (s.lo[1] > 1.15 && (abst > 0.45 || s.hi[1] > hoehe - 0.35)) { s.halt = "decke"; s.hi[1] = hoehe - 0.002; s.titel = "Hängelampe" }
                else if (tisch != null && s.lo[1] > tisch.hi[1] - 0.25) { s.klein = true; val h = max(0.25, s.hi[1] - tisch.hi[1]).coerceAtMost(0.8); s.lo[1] = tisch.hi[1]; s.hi[1] = s.lo[1] + h; s.titel = "Tischlampe" }
                else { s.lo[1] = 0.0; s.hi[1] = s.hi[1].coerceIn(0.9, 1.9); s.titel = "Stehlampe" }
                // Schirm und Leuchtmittel werden gern getrennt erkannt: je Stelle nur eine Lampe
                if (fertig.any { o -> o.sorte == Sorte.LAMPE && o.halt == s.halt && o.klein == s.klein && hypot(o.mitte[0] - s.mitte[0], o.mitte[2] - s.mitte[2]) < (if (s.klein) 0.3 else 0.6) }) continue
            }
            Sorte.PFLANZE -> { val m = s.mitte; val b = max(dx, dz).coerceIn(g.b); s.lo[0] = m[0] - b / 2; s.hi[0] = m[0] + b / 2; s.lo[2] = m[2] - b / 2; s.hi[2] = m[2] + b / 2; if (s.lo[1] > 0.42) { s.klein = true; s.hi[1] = max(s.hi[1], s.lo[1] + 0.2) } else { s.lo[1] = 0.0; s.hi[1] = s.hi[1].coerceIn(0.3, 2.2) } }
            else -> {
                // Vorderseite: weg von der nächsten Wand, sonst quer zur langen Seite Richtung Raummitte
                val kasten = g.gruppe == 4; if (w != null && abst < (if (kasten) 0.9 else 0.8) && g != Sorte.STUHL && g != Sorte.TISCH) s.front = w.innen
                else if (g == Sorte.STUHL || g == Sorte.HOCKER) { val t = fertig.filter { it.sorte == Sorte.TISCH }.minByOrNull { it.naehe(s) }; val zx = (t?.mitte?.get(0) ?: mx) - s.mitte[0]; val zz = (t?.mitte?.get(2) ?: mz) - s.mitte[2]; s.front = if (abs(zx) > abs(zz)) doubleArrayOf(if (zx > 0) 1.0 else -1.0, 0.0) else doubleArrayOf(0.0, if (zz > 0) 1.0 else -1.0) }
                else s.front = if (dx > dz) doubleArrayOf(0.0, if (mz > s.mitte[2]) 1.0 else -1.0) else doubleArrayOf(if (mx > s.mitte[0]) 1.0 else -1.0, 0.0)
                if (g == Sorte.BETT) { // Kopfende an die Wand, an die die kurze Seite zeigt
                    val k = plan.waende.filter { q -> val u = q.stelle(s.mitte[0], s.mitte[2]); u > 0 && u < q.laenge }.sortedBy { q -> val lang = if (abs(q.innen[0]) > 0.5) dx else dz; val kurz = if (abs(q.innen[0]) > 0.5) dz else dx; abs(q.abstand(s.mitte[0], s.mitte[2]) - lang / 2) + (if (lang < kurz) 0.25 else 0.0) }.firstOrNull(); if (k != null) s.front = k.innen }
                val b = s.breite.coerceIn(g.b); val h = s.hi[1].coerceIn(g.h); val t = (if (kasten) s.tiefe.coerceIn(g.t) else s.tiefe).coerceIn(g.t)
                s.titel = when { g == Sorte.SOFA && b < 1.2 -> "Sessel"; g == Sorte.TISCH && h < 0.56 -> "Couchtisch"; g == Sorte.TISCH && b > 1.15 -> "Esstisch"; g == Sorte.SCHRANK && h < 1.05 -> "Kommode"; else -> g.titel }
                val an = plan.waende.filter { it.innen.contentEquals(s.front) && it.stelle(s.mitte[0], s.mitte[2]) in 0.0..it.laenge }.minByOrNull { abs(it.abstand(s.mitte[0], s.mitte[2]) - t / 2) }
                val nah = an != null && an.abstand(s.mitte[0], s.mitte[2]) - t / 2 < (if (kasten || g == Sorte.BETT) 0.6 else 0.28); s.lo[1] = 0.0; s.hi[1] = if (g == Sorte.TISCH) h else h
                if (g == Sorte.FERNSEHER) { val auf = fertig.firstOrNull { it.sorte in setOf(Sorte.TISCH, Sorte.SCHRANK) && s.mitte[0] in it.lo[0]..it.hi[0] && s.mitte[2] in it.lo[2] - 0.1..it.hi[2] + 0.1 }; val hh = (b * 0.6).coerceIn(g.h); s.lo[1] = auf?.hi?.get(1) ?: max(0.0, s.mitte[1]).coerceAtMost(0.5); s.hi[1] = s.lo[1] + hh; s.klein = true }
                setze(s, b, t, an, nah)
            }
        }
        // In den Raum schieben und Überschneidungen mit schon gesetzten, sichereren Stücken auflösen
        if (s.halt != "wand") for (q in plan.waende) { val m = s.mitte; val u = q.stelle(m[0], m[2]); if (u < 0 || u > q.laenge) continue; val r = if (abs(q.innen[0]) > 0.5) (s.hi[0] - s.lo[0]) / 2 else (s.hi[2] - s.lo[2]) / 2; val d = q.abstand(m[0], m[2]); if (d < r + 0.004 && d > -0.7) { val k = r + 0.004 - d; for (c in 0..1) { s.lo[c * 2] += q.innen[c] * k; s.hi[c * 2] += q.innen[c] * k } } }
        if (s.halt == "boden" && !s.klein && g != Sorte.TEPPICH) {
            var weg = false
            for (o in fertig) if (o.halt == "boden" && !o.klein && o.sorte != Sorte.TEPPICH) {
                val ux = min(s.hi[0], o.hi[0]) - max(s.lo[0], o.lo[0]); val uz = min(s.hi[2], o.hi[2]) - max(s.lo[2], o.lo[2]); if (ux <= 0 || uz <= 0) continue
                val anteil = ux * uz / min((s.hi[0] - s.lo[0]) * (s.hi[2] - s.lo[2]), (o.hi[0] - o.lo[0]) * (o.hi[2] - o.lo[2])); if (anteil > (if (g == Sorte.STUHL) 0.75 else 0.5)) { weg = true; break }
                if (ux < uz) { val k = if (s.mitte[0] > o.mitte[0]) ux + 0.01 else -ux - 0.01; s.lo[0] += k; s.hi[0] += k } else { val k = if (s.mitte[2] > o.mitte[2]) uz + 0.01 else -uz - 0.01; s.lo[2] += k; s.hi[2] += k }
            }
            if (weg || !plan.innen(s.mitte[0], s.mitte[2])) continue
        }
        fertig += s
    }
    return fertig
}
