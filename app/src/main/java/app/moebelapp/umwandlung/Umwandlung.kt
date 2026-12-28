package app.moebelapp.umwandlung

import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Warum aus den Aufnahmen kein Raum entstehen konnte; die App übersetzt das in einen Hinweis. */
enum class Hindernis { ZU_WENIG_BILDER, NICHT_VERBUNDEN, KEIN_GRUNDRISS }
class UmwandlungFehlgeschlagen(val grund: Hindernis) : IOException(grund.name)

/** Ergebnis in Zahlen; Einzelheiten stehen in `szene.json` unter `hinweise`. */
class Ergebnis(val bilder: Int, val verbunden: Int, val gegenstaende: Int, val fehlendeWand: Double)

/**
 * Macht aus Einzelbildern (Fotos oder aus einem Video gezogen) einen begehbaren Raum.
 * Alles läuft auf dem Gerät. [laden] liefert Bild i in voller Größe als BGR-Matrix.
 */
class Umwandlung(private val netze: Netze, private val fortschritt: (Double) -> Unit = {}, private val abbruch: () -> Boolean = { false }) {
    private fun weiter(p: Double) { if (abbruch()) throw InterruptedException(); fortschritt(p) }

    fun rechne(anzahl: Int, ziel: File, einzelne: Set<Int> = emptySet(), laden: (Int) -> Mat): Ergebnis {
        if (anzahl < 2) throw UmwandlungFehlgeschlagen(Hindernis.ZU_WENIG_BILDER)
        val graue = ArrayList<Mat>(); val clahe = Imgproc.createCLAHE(3.0, Size(8.0, 8.0))
        val b = (0 until anzahl).map { i ->
            val v = laden(i); val k = Mat(); val s = 1280.0 / max(v.cols(), v.rows()); Imgproc.resize(v, k, Size(), s, s, Imgproc.INTER_AREA); v.release(); val g = Mat(); Imgproc.cvtColor(k, g, Imgproc.COLOR_BGR2GRAY); clahe.apply(g, g); graue += g
            val a = Aufnahme(i, k.cols(), k.rows(), netze.tiefe(k), netze.finde(k), kantenFinden(g)); farbbild(a, k); k.release(); weiter(0.35 * (i + 1) / anzahl); a }
        val folge = b.filter { it.nr !in einzelne }.ifEmpty { b }; val f0 = brennweiteSchaetzen(folge.map { it.kanten })
        if (folge.size < anzahl && einzelne.size >= 3) { val r = brennweiteSchaetzen(b.filter { it.nr in einzelne }.map { it.kanten }) / f0; for (i in einzelne) b[i].bezug = r.coerceIn(0.6, 1.6) }
        val k = Kameras(b, f0, einzelne) { weiter(0.36 + 0.44 * it) }; val verbunden = k.verbinden(graue); graue.forEach { it.release() }
        if (verbunden < 2 || verbunden < anzahl * 0.5) throw UmwandlungFehlgeschlagen(Hindernis.NICHT_VERBUNDEN)
        val entf = tiefenAnpassen(b, k)

        // Oberflächenproben mit Richtung; danach Boden, Decke und vorläufigen Maßstab bestimmen
        fun probe(a: Aufnahme, u: Double, v: Double): V { val p = doubleArrayOf(u * a.b, v * a.h); return mal(a.dreh, k.strahl(a, p) * entf(a, doubleArrayOf(u, v))) + a.ort }
        val moebelKlassen = setOf(1, 2, 3, 4, 5, 6, 8, 12); val wenige = anzahl <= 14; val nu = if (wenige) 110 else 58
        val roh = b.filter { it.dabei }.flatMap { a ->
            val rahmen = a.funde.filter { it.sicher > 0.35 && Sorte.von(it.klasse)?.gruppe in moebelKlassen }; val nv = max(10, nu * a.h / a.b); val l = ArrayList<Flaechenpunkt>(); val d = 0.012; val e = d * a.b / a.h
            for (j in 1 until nv - 1) for (i in 1 until nu - 1) { val u = (i + 0.5) / nu; val v = (j + 0.5) / nv; if (u < d || v < e || u > 1 - d || v > 1 - e) continue
                val x = probe(a, u, v); if (laenge(x - a.ort) > 9) continue; val n = einheit(kreuz(probe(a, u + d, v) - probe(a, u - d, v), probe(a, u, v + e) - probe(a, u, v - e))); val m = if (punkt(n, x - a.ort) > 0) n * -1.0 else n
                l += Flaechenpunkt(x, m, a.nr, rahmen.any { u in it.x0..it.x1 && v in it.y0..it.y1 }) }
            l }
        fun ebene(oben: Boolean): Double? { val kam = b.filter { it.dabei }.map { it.ort[1] }.median(); val y = roh.filter { !it.anModell && (if (oben) it.n[1] > 0.85 && it.x[1] < kam - 0.3 else it.n[1] < -0.85 && it.x[1] > kam + 0.35) }.map { it.x[1] }.toDoubleArray(); if (y.size < 60) return null
            val lo = y.quantil(0.01); val h = IntArray(((y.quantil(0.99) - lo) / 0.03).toInt() + 3); for (q in y) { val i = ((q - lo) / 0.03).toInt(); if (i in h.indices) h[i]++ }; val g = h.indices.map { i -> (-2..2).sumOf { h.getOrElse(i + it) { 0 } } * 1.0 }
            // Boden ist die tiefste deutliche Fläche, Decke die höchste; Betten und Tische liegen dazwischen
            val gross = g.max(); val folge = if (oben) g.indices.toList() else g.indices.reversed().toList(); val i = folge.first { g[it] > 0.3 * gross && (it - 2..it + 2).all { k -> g.getOrElse(k) { 0.0 } <= g[it] } }; return lo + (i + 0.5) * 0.03 }
        val kam = b.filter { it.dabei }.map { it.ort[1] }.median(); val boden = ebene(false) ?: (kam + 1.2); val decke = ebene(true)?.takeIf { boden - it > 1.2 }
        // Drei schwache Hinweise auf die wahre Größe: Netz, Kamerahöhe, Raumhöhe
        val hin = arrayListOf(0.0 to 1 / 0.35, ln(1.45 / (boden - kam)) to 1 / 0.12); decke?.let { hin += ln(2.5 / (boden - it)) to 1 / 0.08 }; val s = exp(hin.sumOf { it.first * it.second * it.second } / hin.sumOf { it.second * it.second })
        PROTOKOLL("Boden %.2f, Kamera %.2f, Decke %s, Maßstab %.3f".format(boden, kam, decke?.let { "%.2f".format(it) }, s))
        fun welt(x: V) = v(x[0] * s, (boden - x[1]) * s, -x[2] * s)
        val dreh = doubleArrayOf(1.0, 0.0, 0.0, 0.0, -1.0, 0.0, 0.0, 0.0, -1.0)
        for (a in b) { a.ort = welt(a.ort); a.dreh = malM(dreh, a.dreh) }; for (q in k.raumpunkte) q.x = welt(q.x); val entfernung = { a: Aufnahme, p: DoubleArray -> entf(a, p) * s }
        val punkte = roh.map { Flaechenpunkt(welt(it.x), v(it.n[0], -it.n[1], -it.n[2]), it.bild, it.anModell) }
        var hoehe = decke?.let { (boden - it) * s } ?: 2.5; hoehe = hoehe.coerceIn(2.0, 4.0)
        val plan0 = grundrissFinden(punkte, b.map { it.ort }, wenige) ?: throw UmwandlungFehlgeschlagen(Hindernis.KEIN_GRUNDRISS); weiter(0.84)
        // Nullpunkt in die Ecke des Raums legen
        val nx = plan0.ecken.minOf { it[0] }; val nz = plan0.ecken.minOf { it[1] }; val plan = plan0.verschoben(-nx, -nz)
        for (a in b) a.ort = a.ort - v(nx, 0.0, nz); for (q in k.raumpunkte) q.x = q.x - v(nx, 0.0, nz); for (q in punkte) { q.x[0] -= nx; q.x[2] -= nz }
        val stuecke = stueckeOrdnen(stueckeSammeln(b, plan, hoehe, { a, x -> projiziere(a, x, k)?.let { p -> doubleArrayOf(p[0], p[1], p[2], entfernung(a, p)) } }) { a, u, v -> val p = doubleArrayOf(u * a.b, v * a.h); mal(a.dreh, k.strahl(a, p) * entfernung(a, doubleArrayOf(u, v))) + a.ort }, plan, hoehe, wenige); weiter(0.87)

        val o = Oberflaechen(b, laden, k.f, k.verzug, entfernung); o.lichtAngleichen(k.raumpunkte, punkte.filter { !it.anModell && abs(it.n[1]) < 0.3 && it.x[1] > 1.0 }); weiter(0.89)
        ziel.mkdirs(); ziel.listFiles()?.forEach { if (it.extension == "jpg") it.delete() }
        val lauf = (System.currentTimeMillis() / 1000).toString(36) // neue Namen, damit die Ansicht keine alten Bilder aus dem Zwischenspeicher nimmt
        fun sichere(m: Mat, name: String): String { val d = "$name-$lauf.jpg"; if (!Imgcodecs.imwrite(File(ziel, d).path, m, MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 88))) throw IOException(d); m.release(); return d }
        val oben = v(0.0, 1.0, 0.0); val unten = v(0.0, -1.0, 0.0); val wandbilder = JSONArray(); val steht = stuecke.filter { it.halt != "wand" && it.sorte != Sorte.TEPPICH }
        for ((i, w) in plan.waende.withIndex()) {
            val n = v(w.innen[0], 0.0, w.innen[1]); val rechts = kreuz(n * -1.0, oben); val ab = v(w.a[0], hoehe, w.a[1]); val bb = v(w.b[0], hoehe, w.b[1]); val links = if (punkt(ab, rechts) < punkt(bb, rechts)) ab else bb
            val weg = stuecke.filter { it.halt == "wand" && it.front.contentEquals(w.innen) && abs(w.abstand(it.mitte[0], it.mitte[2])) < 0.1 }.map { q -> val c = (0..3).map { z -> punkt(v(if (z and 1 == 0) q.lo[0] else q.hi[0], 0.0, if (z and 2 == 0) q.lo[2] else q.hi[2]) - links, rechts) }; doubleArrayOf(c.min() - 0.05, c.max() + 0.05, hoehe - q.hi[1] - 0.05, hoehe - q.lo[1] + 0.05) }
            o.flaeche(links + v(w.innen[0] * 0.0, 0.0, 0.0), rechts, unten, w.laenge, hoehe, 110.0, n, true, 5, steht) { x, y -> weg.any { x in it[0]..it[1] && y in it[2]..it[3] } }?.let { (m, voll) -> if (voll > 0.12) wandbilder.put(JSONObject().put("wand", i).put("datei", sichere(m, "wand$i"))) else m.release() }
            weiter(0.89 + 0.06 * (i + 1) / plan.waende.size)
        }
        val x0 = plan.ecken.minOf { it[0] }; val x1 = plan.ecken.maxOf { it[0] }; val z0 = plan.ecken.minOf { it[1] }; val z1 = plan.ecken.maxOf { it[1] }
        val tepp = stuecke.filter { it.sorte == Sorte.TEPPICH }; val bod = o.flaeche(v(x0, 0.0, z0), v(1.0, 0.0, 0.0), v(0.0, 0.0, 1.0), x1 - x0, z1 - z0, 55.0, oben, true, 5, steht, if (wenige) 1 else 2, true) { x, z -> !plan.innen(x0 + x, z0 + z) || tepp.any { x0 + x in it.lo[0]..it.hi[0] && z0 + z in it.lo[2]..it.hi[2] } }

        val g = JSONArray(); val zaehler = HashMap<String, Int>()
        for (q in stuecke.sortedBy { it.klein }) {
            val nr = zaehler.merge(q.sorte.name.lowercase(), 1, Int::plus)!!; val id = "${q.sorte.name.lowercase()}$nr"; val n = v(q.front[0], 0.0, q.front[1]); val rechts = kreuz(n * -1.0, oben); val m = q.mitte; val br = q.breite; val h = q.hi[1] - q.lo[1]; val t = q.tiefe; val farbe = o.gegenstandsfarbe(q.punkte, q.bilder); val wahl = JSONObject()
            val vorn = v(m[0], q.hi[1], m[2]) + n * (t / 2) - rechts * (br / 2); var bauart = q.sorte.bauart
            fun front(ppm: Double) = o.flaeche(vorn, rechts, unten, br, h, ppm, n, false)?.first?.let { sichere(it, id) }
            when (q.sorte) {
                Sorte.BILD -> { val d = front(420.0); if (d == null) continue; wahl.put("bild", d).put("farbe", "#2a2522") }
                Sorte.SCHRANK, Sorte.NACHTTISCH, Sorte.KLAVIER, Sorte.KARTON -> { front(320.0)?.let { wahl.put("vorn", it) }; wahl.put("farbe", farbe) }
                Sorte.BETT -> { o.flaeche(v(m[0], 0.5, m[2]) - n * (t / 2) - rechts * (br / 2), rechts, n, br, t, 260.0, oben, false)?.let { wahl.put("oben", sichere(it.first, id)) }; wahl.put("farbe", farbe) }
                Sorte.TEPPICH -> { o.flaeche(v(q.lo[0], 0.0, q.lo[2]), v(1.0, 0.0, 0.0), v(0.0, 0.0, 1.0), br, t, 200.0, oben, true)?.let { wahl.put("bild", sichere(it.first, id)) }; wahl.put("farbe", farbe) }
                Sorte.LAMPE -> { bauart = if (q.halt == "decke") "haengelampe" else "stehlampe"; wahl.put("farbe", "#efe3cc") }
                Sorte.PFLANZE -> wahl.put("saat", nr); Sorte.HEIZUNG, Sorte.FERNSEHER -> {}
                else -> wahl.put("farbe", farbe)
            }
            val j = JSONObject().put("id", id).put("name", q.titel).put("bauart", bauart).put("masse", zahlen(br, h, t)).put("position", zahlen(m[0], q.lo[1], m[2])).put("drehung", q.winkel.toInt()).put("halt", q.halt).put("optionen", wahl).put("sicherheit", (min(1.0, q.sicher / (if (wenige) 1.2 else 4.0)) * 100).toInt() / 100.0)
            if (q.klein) j.put("klein", true); if (q.sorte in setOf(Sorte.TISCH, Sorte.SCHRANK, Sorte.NACHTTISCH, Sorte.KLAVIER, Sorte.HOCKER)) j.put("ablage", true); if (q.sorte == Sorte.LAMPE) j.put("funktion", "licht"); if (q.sorte == Sorte.FERNSEHER) j.put("funktion", "fernseher"); g.put(j)
        }
        weiter(0.98)
        val raum = JSONObject().put("umriss", JSONArray(plan.ecken.map { zahlen(it[0], it[1]) })).put("hoehe", rund(hoehe)).put("wandfarbe", "#e6dfd4").put("bodenfarbe", "#d8c4a8").put("oeffnungen", JSONArray()).put("wandbilder", wandbilder)
        bod?.let { (m, voll) -> if (voll > 0.03) raum.put("bodenbild", JSONObject().put("datei", sichere(m, "boden")).put("breite", rund(x1 - x0)).put("tiefe", rund(z1 - z0)).put("x", rund(x0)).put("z", rund(z0)).put("ganz", true)) }
        val hinweise = JSONArray(); for (l in plan.luecken) hinweise.put(JSONObject().put("art", "wand").put("wand", l.wand).put("von", rund(l.von)).put("bis", rund(l.bis)))
        if (verbunden < anzahl) hinweise.put(JSONObject().put("art", "bilder").put("anzahl", anzahl - verbunden))
        // Standplatz: freie Stelle auf dem Weg der Kamera, Blick zur Raummitte
        val cx = plan.ecken.map { it[0] }.average(); val cz = plan.ecken.map { it[1] }.average(); val platz = b.filter { it.dabei && plan.innen(it.ort[0], it.ort[2]) }.maxByOrNull { a -> stuecke.filter { it.halt == "boden" && !it.klein }.minOfOrNull { q -> max(max(q.lo[0] - a.ort[0], a.ort[0] - q.hi[0]), max(q.lo[2] - a.ort[2], a.ort[2] - q.hi[2])) }?.coerceAtMost(0.6) ?: 0.6 }?.ort ?: v(cx, 0.0, cz)
        // Blick dorthin, wo am meisten Raum liegt
        val blick = (0 until 24).map { it * Math.PI / 12 }.maxByOrNull { w -> var t = 0.0; for (q in intArrayOf(-2, -1, 0, 1, 2)) { var d = 0.0; val c = kotlin.math.cos(w + q * 0.2); val s0 = kotlin.math.sin(w + q * 0.2); while (d < 8 && plan.innen(platz[0] + c * d, platz[2] + s0 * d)) d += 0.1; t += min(d, 5.0) }; t }!!.let { w -> v(platz[0] + 2 * kotlin.math.cos(w), 1.1, platz[2] + 2 * kotlin.math.sin(w)) }
        val szene = JSONObject().put("version", 1).put("name", "Raum").put("massstab", "offen").put("massstabGrund", JSONArray(if (decke != null) listOf("Raumhöhe", "Kamerahöhe") else listOf("Kamerahöhe"))).put("raum", raum).put("start", JSONObject().put("x", rund(platz[0])).put("z", rund(platz[2])).put("blick", zahlen(blick[0], 1.1, blick[2]))).put("gegenstaende", g).put("hinweise", hinweise)
        File(ziel, "szene.json.neu").apply { writeText(szene.toString(1)) }.renameTo(File(ziel, "szene.json")); weiter(1.0)
        return Ergebnis(anzahl, verbunden, g.length(), plan.luecken.sumOf { it.bis - it.von })
    }

    /** Biegt die Entfernungskarte jedes Bildes so, dass sie zu den genau berechneten Raumpunkten passt. */
    private fun tiefenAnpassen(b: List<Aufnahme>, k: Kameras): (Aufnahme, DoubleArray) -> Double {
        val x = Array(b.size) { doubleArrayOf(ln(b[it].massstab), 0.0, 0.0, 0.0) }; val mitte = DoubleArray(b.size)
        for (a in b) { val l = k.raumpunkte.flatMap { q -> q.sicht.filter { it[0] == a.nr }.map { q.x to a.punkte[it[1]] } }; if (l.size < 12) continue; mitte[a.nr] = l.map { ln(k.entfernung(a, it.second)) }.median()
            repeat(6) { val m = Array(4) { DoubleArray(4) }; val y = DoubleArray(4); val vor = doubleArrayOf(0.2, 8.0, 8.0, 12.0); for (i in 0..3) { m[i][i] = vor[i]; y[i] = if (i == 0) vor[0] * ln(a.massstab) else 0.0 }
                for ((p, q) in l) { val z = malT(a.dreh, p - a.ort)[2]; if (z < 0.1) continue; val d = ln(k.entfernung(a, q)); val f = doubleArrayOf(1.0, q[0] / a.b - 0.5, q[1] / a.h - 0.5, d - mitte[a.nr]); val r = ln(z) - d; val e = (r - (0..3).sumOf { f[it] * x[a.nr][it] }) / 0.05; val g = 1 / (1 + e * e); for (i in 0..3) { y[i] += g * f[i] * r; for (j in 0..3) m[i][j] += g * f[i] * f[j] } }
                loese(m, y)?.copyInto(x[a.nr]) } }
        return { a, p -> val d = a.tiefe.bei(p[0], p[1]) * (k.f * a.bezug / Kameras.NETZ_BRENNWEITE); val c = x[a.nr]; d * exp((c[0] + c[1] * (p[0] - 0.5) + c[2] * (p[1] - 0.5) + c[3] * (ln(d) - mitte[a.nr]).coerceIn(-1.5, 1.5)).coerceIn(-1.0, 1.0)) }
    }
    private fun projiziere(a: Aufnahme, x: V, k: Kameras): DoubleArray? { val c = malT(a.dreh, x - a.ort); if (c[2] < 0.2) return null; val u = c[0] / c[2] * k.f * a.lang / a.b + 0.5; val v = c[1] / c[2] * k.f * a.lang / a.h + 0.5; return if (u in 0.04..0.96 && v in 0.04..0.96) doubleArrayOf(u, v, c[2]) else null }
    private fun rund(x: Double) = Math.round(x * 1000) / 1000.0
    private fun zahlen(vararg x: Double) = JSONArray(x.map { rund(it) })
}
