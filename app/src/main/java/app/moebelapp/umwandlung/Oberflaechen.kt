package app.moebelapp.umwandlung

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Holt Oberflächen aus den Aufnahmen: entzerrt, in der Helligkeit angeglichen, ohne davorstehende Möbel. */
internal class Oberflaechen(private val bilder: List<Aufnahme>, private val farbig: (Int) -> Mat, private val f: Double, private val verzug: Double, private val entf: (Aufnahme, DoubleArray) -> Double) {
    /** Verstärkung je Bild und Farbkanal, damit alle Bilder zueinander und Wände hell wirken. */
    val licht = Array(bilder.size) { floatArrayOf(1f, 1f, 1f) }

    /** Bildstelle (Anteile 0..1) und Entfernung längs der Blickachse, oder null, wenn der Punkt nicht im Bild liegt. */
    fun projiziere(a: Aufnahme, x: V, rand: Double = 0.015): DoubleArray? {
        val c = malT(a.dreh, x - a.ort); if (c[2] < 0.15) return null; val u = c[0] / c[2]; val w = c[1] / c[2]; val z = 1 + verzug * (u * u + w * w)
        val px = (f * u * z * a.lang) / a.b + 0.5; val py = (f * w * z * a.lang) / a.h + 0.5; return if (px < rand || py < rand || px > 1 - rand || py > 1 - rand) null else doubleArrayOf(px, py, c[2])
    }
    private val roh = HashMap<Int, Pair<ByteArray, IntArray>>(); private val folge = ArrayDeque<Int>()
    private fun daten(i: Int): Pair<ByteArray, IntArray> = roh.getOrPut(i) { // höchstens sechs Bilder gleichzeitig im Speicher
        while (folge.size >= 6) roh.remove(folge.removeFirst()); folge += i; val m = farbig(i); val b = ByteArray((m.total() * 3).toInt()); m.get(0, 0, b); val g = intArrayOf(m.cols(), m.rows()); m.release(); b to g }
    fun farbe(i: Int, u: Double, v: Double, aus: FloatArray) {
        val (d, g) = daten(i); val x = (u * g[0] - 0.5).coerceIn(0.0, g[0] - 1.01); val y = (v * g[1] - 0.5).coerceIn(0.0, g[1] - 1.01); val xi = x.toInt(); val yi = y.toInt(); val a = (x - xi).toFloat(); val b = (y - yi).toFloat(); val k = (yi * g[0] + xi) * 3; val z = g[0] * 3
        for (c in 0..2) aus[c] = (((d[k + c].toInt() and 255) * (1 - a) + (d[k + 3 + c].toInt() and 255) * a) * (1 - b) + ((d[k + z + c].toInt() and 255) * (1 - a) + (d[k + z + 3 + c].toInt() and 255) * a) * b) * licht[i][c]
    }

    /** Gleicht Belichtung und Farbstich über gemeinsam gesehene Raumpunkte an und hellt so auf, dass Wände Wandfarbe haben. */
    fun lichtAngleichen(punkte: List<Kameras.Raumpunkt>, wandpunkte: List<Flaechenpunkt>) {
        val c = FloatArray(3); val werte = HashMap<Int, ArrayList<Pair<Int, FloatArray>>>(); val teil = punkte.sortedByDescending { it.sicht.size }.take(1500)
        for (i in bilder.indices) for ((k, q) in teil.withIndex()) { val s = q.sicht.firstOrNull { it[0] == i } ?: continue; val p = bilder[i].punkte[s[1]]; farbe(i, p[0] / bilder[i].b, p[1] / bilder[i].h, c); if (c.max() < 245 && c.min() > 6) werte.getOrPut(k) { ArrayList() } += i to FloatArray(3) { kotlin.math.ln(c[it]) } }
        val g = Array(bilder.size) { DoubleArray(3) }
        repeat(12) { val s = Array(bilder.size) { DoubleArray(3) }; val n = DoubleArray(bilder.size) { 3.0 }
            for (l in werte.values) if (l.size >= 2) { val m = DoubleArray(3) { k -> l.sumOf { (i, w) -> w[k] + g[i][k] } / l.size }; for ((i, w) in l) { n[i] += 1.0; for (k in 0..2) s[i][k] += m[k] - w[k] } }
            for (i in g.indices) for (k in 0..2) g[i][k] = s[i][k] / n[i] }
        for (i in g.indices) for (k in 0..2) licht[i][k] = kotlin.math.exp(g[i][k].coerceIn(-1.2, 1.2)).toFloat()
        val w = ArrayList<FloatArray>(); for (i in bilder.indices) for ((j, p) in wandpunkte.filter { it.bild == i }.withIndex()) if (j % 9 == 0) projiziere(bilder[i], p.x)?.let { q -> farbe(i, q[0], q[1], c); w += c.copyOf() }
        if (w.size > 30) { val m = FloatArray(3) { k -> DoubleArray(w.size) { w[it][k].toDouble() }.quantil(0.6).toFloat() }; val hell = max(m[0], max(m[1], m[2])); val ziel = 205f
            // Helligkeit voll, Farbstich nur zu einem Drittel ausgleichen: Tapeten dürfen farbig bleiben
            for (i in licht.indices) for (k in 0..2) licht[i][k] *= (ziel / hell).coerceIn(0.6f, 2.6f) * Math.pow((hell / max(20f, m[k])).toDouble(), 0.33).toFloat() }
    }

    /**
     * Fläche in Raumkoordinaten: [o] linke obere Ecke, [u] nach rechts, [w] nach unten. Verdeckte Stellen erkennt
     * die Entfernungskarte; sie werden aus der Umgebung aufgefüllt. [aus] nimmt Bereiche von vornherein heraus.
     */
    fun flaeche(o: V, u: V, w: V, b: Double, h: Double, ppm: Double, n: V, streng: Boolean, hoechstens: Int = 5, davor: List<Stueck> = emptyList(), mindestens: Int = 1, grundton: Boolean = false, aus: (Double, Double) -> Boolean = { _, _ -> false }): Pair<Mat, Double>? {
        val pb = max(8, (b * ppm).toInt()); val ph = max(8, (h * ppm).toInt()); val summe = Array(pb * ph) { null as ArrayList<FloatArray>? }
        // Beste Ansichten: nah, senkrecht, viel von der Fläche im Bild
        val guete = bilder.filter { it.dabei }.map { a -> var s = 0.0; for (j in 0..5) for (i in 0..9) { val x = o + u * (b * (i + 0.5) / 10) + w * (h * (j + 0.5) / 6); val p = projiziere(a, x) ?: continue; val r = a.ort - x; val d = laenge(r); val k = punkt(r, n) / d; if (k < 0.12) continue; val e = entf(a, p); if (streng && abs(e - p[2]) > 0.12 + 0.14 * p[2]) continue; s += k / (0.4 + d) }; a to s }.filter { it.second > 0.02 }.sortedByDescending { it.second }.take(if (streng) 14 else 1)
        if (guete.isEmpty()) return null; val c = FloatArray(3)
        for ((a, _) in guete) for (j in 0 until ph) for (i in 0 until pb) {
            val k = j * pb + i; if ((summe[k]?.size ?: 0) >= hoechstens) continue; val s = (i + 0.5) / pb; val t = (j + 0.5) / ph; if (aus(s * b, t * h)) continue
            val x = o + u * (b * s) + w * (h * t); val p = projiziere(a, x) ?: continue; if (streng) { val r = a.ort - x; val d = laenge(r); if (punkt(r, n) / d < 0.1) continue; if (abs(entf(a, p) - p[2]) > 0.09 + 0.11 * p[2] || davor.any { it.verdeckt(a.ort, x) }) continue }
            farbe(a.nr, p[0], p[1], c); (summe[k] ?: ArrayList<FloatArray>(3).also { summe[k] = it }) += c.copyOf()
        }
        val roh = ByteArray(pb * ph * 3); val da = ByteArray(pb * ph); var voll = 0
        for (k in summe.indices) { val l = summe[k] ?: continue; if (l.size < mindestens) continue; voll++; da[k] = 1; val m = l[if (l.size < 3) 0 else l.indices.sortedBy { l[it][0] + l[it][1] + l[it][2] }[l.size / 2]]; for (z in 0..2) roh[k * 3 + z] = m[z].coerceIn(0f, 255f).toInt().toByte() }
        if (voll == 0) return null; val bild = Mat(ph, pb, CvType.CV_8UC3); bild.put(0, 0, roh); val fertig = auffuellen(bild, da)
        if (grundton) beruhigen(fertig, da, (0.2 * ppm).toFloat()); return fertig to voll.toDouble() / summe.size
    }

    /** Große ungesehene Stellen bekommen den mittleren Ton der Fläche statt verlaufener Ränder. */
    private fun beruhigen(bild: Mat, da: ByteArray, weit: Float) {
        val n = da.size; val m = Mat(bild.rows(), bild.cols(), CvType.CV_8UC1); m.put(0, 0, ByteArray(n) { if (da[it].toInt() == 0) 1 else 0 }); val e = Mat(); Imgproc.distanceTransform(m, e, Imgproc.DIST_L2, 3); val d = FloatArray(n); e.get(0, 0, d); val b = ByteArray(n * 3); bild.get(0, 0, b)
        val ton = IntArray(3) { z -> val l = ArrayList<Int>(); for (k in 0 until n step 7) if (da[k].toInt() == 1) l += b[k * 3 + z].toInt() and 255; l.sort(); if (l.isEmpty()) return; l[l.size / 2] }
        for (k in 0 until n) if (d[k] > 0f) { val g = (d[k] / weit).coerceAtMost(1f); for (z in 0..2) b[k * 3 + z] = ((b[k * 3 + z].toInt() and 255) * (1 - g) + ton[z] * g).toInt().toByte() }
        bild.put(0, 0, b); m.release(); e.release()
    }

    /** Füllt Lücken von grob nach fein aus der Umgebung. */
    private fun auffuellen(bild: Mat, da: ByteArray): Mat {
        val b = bild.cols(); val h = bild.rows(); if (da.all { it.toInt() == 1 }) return bild
        val m = Mat(h, b, CvType.CV_8UC1); m.put(0, 0, da); val w = Mat(); m.convertTo(w, CvType.CV_32F); val fl = Mat(); bild.convertTo(fl, CvType.CV_32FC3); val w3 = Mat(); Core.merge(listOf(w, w, w), w3); Core.multiply(fl, w3, fl)
        val aus = ByteArray(b * h * 3); bild.get(0, 0, aus); val offen = BooleanArray(b * h) { da[it].toInt() == 0 }
        for (s in doubleArrayOf(3.0, 10.0, 35.0, 120.0, 500.0)) {
            val k = min(1.0, 8.0 / s); val g = Size(max(2.0, b * k), max(2.0, h * k)); val x = Mat(); val y = Mat(); Imgproc.resize(fl, x, g, 0.0, 0.0, Imgproc.INTER_AREA); Imgproc.resize(w, y, g, 0.0, 0.0, Imgproc.INTER_AREA); val sg = s * k
            Imgproc.GaussianBlur(x, x, Size(), sg); Imgproc.GaussianBlur(y, y, Size(), sg); Imgproc.resize(x, x, Size(b.toDouble(), h.toDouble())); Imgproc.resize(y, y, Size(b.toDouble(), h.toDouble()))
            val fx = FloatArray(b * h * 3); val fy = FloatArray(b * h); x.get(0, 0, fx); y.get(0, 0, fy); for (i in offen.indices) if (offen[i] && fy[i] > 0.06f) { offen[i] = false; for (c in 0..2) aus[i * 3 + c] = (fx[i * 3 + c] / fy[i]).coerceIn(0f, 255f).toInt().toByte() }; x.release(); y.release()
        }
        bild.put(0, 0, aus); listOf(m, w, fl, w3).forEach { it.release() }; return bild
    }

    /** Typische Farbe eines Gegenstands aus der Mitte seiner besten Ansichten. */
    fun gegenstandsfarbe(punkte: List<V>, ansichten: Collection<Int>): String {
        val l = ArrayList<FloatArray>(); val c = FloatArray(3); val teil = punkte.filterIndexed { i, _ -> i % max(1, punkte.size / 60) == 0 }
        for (i in ansichten.take(6)) for (x in teil) { val p = projiziere(bilder[i], x) ?: continue; if (abs(entf(bilder[i], p) - p[2]) > 0.2 * p[2]) continue; farbe(i, p[0], p[1], c); l += c.copyOf() }
        if (l.isEmpty()) return "#a08a70"; val m = IntArray(3) { k -> DoubleArray(l.size) { l[it][k].toDouble() }.quantil(0.5).toInt().coerceIn(0, 255) }; return "#%02x%02x%02x".format(m[2], m[1], m[0])
    }
}
