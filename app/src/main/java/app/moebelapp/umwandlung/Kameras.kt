package app.moebelapp.umwandlung

import org.opencv.calib3d.Calib3d
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDMatch
import org.opencv.core.MatOfDouble
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfKeyPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.MatOfPoint3f
import org.opencv.core.Point
import org.opencv.core.Point3
import org.opencv.core.Size
import org.opencv.features2d.BFMatcher
import org.opencv.features2d.SIFT
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Ein ausgewähltes Bild mit allem, was daraus gelesen wurde. */
internal class Aufnahme(val nr: Int, val b: Int, val h: Int, val tiefe: Tiefenkarte, val funde: List<Fund>, val kanten: Kanten) {
    var punkte = Array(0) { DoubleArray(2) }; var merkmale = Mat()
    var lage: Lage? = null
    /** Raum aus Kamera: X = dreh·x + ort */
    var dreh: M3 = VIERTEL[0]; var ort: V = v(0.0, 0.0, 0.0); var massstab = 1.0; var dabei = false
    /** Verkleinertes Farbbild (Lab) für die Gegenprobe zwischen zwei Ansichten. */
    var farben = FloatArray(0); var fb = 0; var fh = 0
    /** Brennweite dieses Bildes im Verhältnis zu den übrigen: Fotos und Videos desselben Handys sehen verschieden weit. */
    var bezug = 1.0
    val lang get() = max(b, h) * bezug
}

internal class Paar(val a: Int, val b: Int, val treffer: List<IntArray>, val drehAB: M3, val ortAB: V, val stimmig: Double = 0.0, val gleiche: Int = 0) { val gewicht get() = treffer.size + 5.0 * gleiche + 12 * stimmig.coerceIn(-2.0, 2.0) }

internal class Kameras(val bilder: List<Aufnahme>, var f: Double, private val einzelne: Set<Int> = emptySet(), private val melde: (Double) -> Unit) {
    private val bf = BFMatcher(Core.NORM_L2, false)
    var verzug = 0.0
    fun strahl(a: Aufnahme, p: DoubleArray) = v((p[0] - a.b / 2.0) / (f * a.lang), (p[1] - a.h / 2.0) / (f * a.lang), 1.0)

    /** Das Tiefennetz ist auf übliche Brennweiten trainiert; bei Weitwinkel meldet es zu große Entfernungen. */
    fun entfernung(a: Aufnahme, p: DoubleArray) = a.tiefe.bei(p[0] / a.b, p[1] / a.h) * (f * a.bezug / NETZ_BRENNWEITE)

    private fun paare(): List<Pair<Int, Int>> {
        val n = bilder.size; if (n <= 14) return (0 until n).flatMap { i -> (i + 1 until n).map { i to it } }
        val p = LinkedHashSet<Pair<Int, Int>>(); for (i in 0 until n) for (d in intArrayOf(1, 2, 3, 5, 8)) if (i + d < n) p += i to i + d
        val anker = (0 until n step max(1, n / 16)).toList(); for (i in anker) for (j in anker) if (j > i + 8) p += i to j
        // Einzelfotos neben einem Video gehören zu keiner Folge und werden breit verglichen
        for (i in einzelne) for (j in (0 until n step max(1, n / 24)) + einzelne) if (i != j) p += min(i, j) to max(i, j)
        return p.toList()
    }

    private fun treffer(a: Aufnahme, b: Aufnahme, grenze: Float): List<IntArray> {
        if (a.punkte.size < 8 || b.punkte.size < 8) return emptyList()
        fun hin(x: Mat, y: Mat): Map<Int, Int> { val l = ArrayList<MatOfDMatch>(); bf.knnMatch(x, y, l, 2); val r = HashMap<Int, Int>(); for (m in l) { val q = m.toArray(); if (q.size == 2 && q[0].distance < grenze * q[1].distance) r[q[0].queryIdx] = q[0].trainIdx; m.release() }; return r }
        val v = hin(a.merkmale, b.merkmale); val z = hin(b.merkmale, a.merkmale); return v.filter { (i, j) -> z[j] == null || z[j] == i }.map { intArrayOf(it.key, it.value) }
    }

    /** Abstand eines Treffers von der erwarteten Linie im zweiten Bild, in Tausendstel der Bildbreite. */
    private fun linienabstand(x1: V, x2: V, r21: M3, t2: V): Double { // x2 ~ r21·x1 + t2
        val n = kreuz(t2, mal(r21, x1)); return abs(punkt(n, x2)) / max(1e-9, hypot(n[0], n[1])) * f * 1000
    }

    private fun paarLoesen(a: Aufnahme, b: Aufnahme, m: List<IntArray>): Paar? {
        if (m.size < 8 && bilder.size > 14) return null
        val xa = m.map { strahl(a, a.punkte[it[0]]) }; val xb = m.map { strahl(b, b.punkte[it[1]]) }
        val pa = m.indices.map { xa[it] * entfernung(a, a.punkte[m[it][0]]) }; val pb = m.indices.map { xb[it] * entfernung(b, b.punkte[m[it][1]]) }
        val la = a.lage; val lb = b.lage; var best: Paar? = null; var zweit = 0.0
        if (la != null && lb != null) for (viertel in VIERTEL) {
            // X_a = r·x_b + t im Rahmen von a; beide Lagen kennen das Lot, offen ist nur Vierteldrehung und Versatz
            val r = malM(kipp(la.dreh), malM(viertel, lb.dreh)); val versatz = m.indices.map { pa[it] - mal(r, pb[it]) }; val moeglich = ArrayList<V>()
            var stimmen = 4; var mitte: V? = null
            for (i in versatz.indices) { val rad = 0.12 + 0.1 * pa[i][2]; val n = versatz.count { laenge(it - versatz[i]) < rad }; if (n > stimmen) { stimmen = n; mitte = versatz[i] } }
            mitte?.let { moeglich += it }
            // Bei wenigen Fotos zählen auch gleiche Gegenstände, etwa dasselbe Bild an der Wand
            if (bilder.size <= 14) for ((x, y) in gegenstaende(a, b)) moeglich += x - mal(r, y)
            var l: Paar? = null
            for (t in moeglich) {
                val roh = if (m.size >= 8) pruefen(m, xa, xb, pa, pb, r, t) else null; val t2 = roh?.ortAB ?: t
                val g = if (bilder.size <= 14) gleiche(a, b, r, t2) else 0; if (roh == null && g < 2) continue
                val k = Paar(0, 0, roh?.treffer ?: emptyList(), r, t2, if ((roh?.treffer?.size ?: 0) > 60) 0.5 else stimmigkeit(a, b, r, t2), g); if (k.gewicht > (l?.gewicht ?: 0.0)) l = k
            }
            if (l == null) continue
            if (bilder.size <= 14) PROTOKOLL("  ${a.nr}-${b.nr} Viertel ${VIERTEL.indexOfFirst { it === viertel }}: ${l.treffer.size} Treffer, ${l.gleiche} gleiche, stimmig ${"%.2f".format(l.stimmig)}, ${l.ortAB.map { "%.2f".format(it) }}")
            if (l.gewicht > (best?.gewicht ?: 0.0)) { zweit = best?.gewicht ?: 0.0; best = l } else zweit = max(zweit, l.gewicht)
        }
        if (best != null && best.gewicht >= 14 && best.gewicht > zweit * 1.25) return best
        // Ohne erkennbare Raumkanten: Lage aus Entfernungen des einen und Bildpunkten des anderen Bildes
        if (m.size < 25) return null
        val o = MatOfPoint3f(*pb.map { Point3(it[0], it[1], it[2]) }.toTypedArray()); val u = MatOfPoint2f(*xa.map { Point(it[0], it[1]) }.toTypedArray())
        val rv = Mat(); val tv = Mat(); val innen = MatOfInt(); val eins = Mat.eye(3, 3, CvType.CV_64F)
        val ok = Calib3d.solvePnPRansac(o, u, eins, MatOfDouble(), rv, tv, false, 400, (0.012 / f * 0.5).toFloat(), 0.999, innen, Calib3d.SOLVEPNP_EPNP)
        if (!ok || innen.total() < 20) return best
        val w = DoubleArray(3); rv.get(0, 0, w); val t = DoubleArray(3); tv.get(0, 0, t); val p = pruefen(m, xa, xb, pa, pb, drehung(w), t)
        return if (p != null && p.treffer.size > (best?.treffer?.size ?: 0) * 1.3) p else best
    }

    /**
     * Gegenprobe ohne Einzeltreffer: Flächen aus Bild a werden nach b übertragen. Sie sollen dort in ähnlicher
     * Entfernung und Farbe erscheinen; liegt eine Wand aus a mitten im freien Blick von b, spricht das dagegen.
     */
    private fun stimmigkeit(a: Aufnahme, b: Aufnahme, r: M3, t: V): Double {
        var ja = 0.0; var nein = 0.0; var n = 0
        fun hin(p: Aufnahme, q: Aufnahme, um: (V) -> V) {
            for (j in 0 until 18) for (i in 0 until 32) {
                val u = doubleArrayOf((i + 0.5) / 32 * p.b, (j + 0.5) / 18 * p.h); val y = um(strahl(p, u) * entfernung(p, u)); if (y[2] < 0.2) continue
                val w = doubleArrayOf(y[0] / y[2] * f * q.lang + q.b / 2.0, y[1] / y[2] * f * q.lang + q.h / 2.0); if (w[0] < 0 || w[1] < 0 || w[0] >= q.b || w[1] >= q.h) continue
                n++; val d = entfernung(q, w); val v = y[2] / d
                if (v < 0.72) nein += 1.0 else if (v < 1.3) { val c = farbe(p, u); val e = farbe(q, w); val df = hypot((c[1] - e[1]).toDouble(), (c[2] - e[2]).toDouble()) + 0.35 * abs(c[0] - e[0]); ja += exp(-(df / 16) * (df / 16)) }
            }
        }
        hin(a, b) { malT(r, it - t) }; hin(b, a) { mal(r, it) + t }
        return if (n < 60) 0.0 else 2.5 * (ja - 1.2 * nein) / n
    }
    private fun mitteVon(a: Aufnahme, g: Fund): V { val p = doubleArrayOf((g.x0 + g.x1) / 2 * a.b, (g.y0 + g.y1) / 2 * a.h); return strahl(a, p) * entfernung(a, p) }
    private fun brauchbar(g: Fund) = g.sicher > 0.45 && (g.x1 - g.x0) * (g.y1 - g.y0) < 0.2 && g.x0 > 0.004 && g.x1 < 0.996 && g.y0 > 0.004 && g.y1 < 0.996
    private fun aehnlich(a: Aufnahme, x: Fund, b: Aufnahme, y: Fund): Boolean {
        if (x.klasse != y.klasse) return false
        fun farbeIn(q: Aufnahme, g: Fund): DoubleArray { val s = DoubleArray(3); for (j in 1..5) for (i in 1..5) { val c = farbe(q, doubleArrayOf((g.x0 + (g.x1 - g.x0) * i / 6) * q.b, (g.y0 + (g.y1 - g.y0) * j / 6) * q.h)); for (k in 0..2) s[k] += c[k] / 25.0 }; return s }
        val c = farbeIn(a, x); val d = farbeIn(b, y); if (hypot(c[1] - d[1], c[2] - d[2]) + 0.25 * abs(c[0] - d[0]) > 22) return false
        val ha = (x.y1 - x.y0) * a.h * mitteVon(a, x)[2]; val hb = (y.y1 - y.y0) * b.h * mitteVon(b, y)[2]; return ha / hb in 0.6..1.67
    }
    private fun gegenstaende(a: Aufnahme, b: Aufnahme) = a.funde.filter(::brauchbar).flatMap { x -> b.funde.filter { brauchbar(it) && aehnlich(a, x, b, it) }.map { mitteVon(a, x) to mitteVon(b, it) } }.take(60)
    /** Wie viele gleiche Gegenstände liegen bei dieser Annahme am selben Ort? */
    private fun gleiche(a: Aufnahme, b: Aufnahme, r: M3, t: V): Int { val frei = b.funde.filter(::brauchbar).toMutableList(); var n = 0
        for (x in a.funde.filter(::brauchbar)) { val p = mitteVon(a, x); val y = frei.filter { aehnlich(a, x, b, it) }.minByOrNull { laenge(mal(r, mitteVon(b, it)) + t - p) } ?: continue; if (laenge(mal(r, mitteVon(b, y)) + t - p) < 0.2 + 0.1 * p[2]) { n++; frei -= y } }; return n }
    private fun farbe(a: Aufnahme, p: DoubleArray): FloatArray { val i = (p[0] / a.b * a.fb).toInt().coerceIn(0, a.fb - 1); val j = (p[1] / a.h * a.fh).toInt().coerceIn(0, a.fh - 1); val k = (j * a.fb + i) * 3; return floatArrayOf(a.farben[k], a.farben[k + 1], a.farben[k + 2]) }

    /** Verfeinert den Versatz über die Linienbedingung und zählt, welche Treffer zu Bild und Entfernung passen. */
    private fun pruefen(m: List<IntArray>, xa: List<V>, xb: List<V>, pa: List<V>, pb: List<V>, r: M3, t0: V): Paar? {
        var t = t0; var ok = IntArray(0)
        repeat(4) {
            val basis = laenge(t); val nah = 0.25 + 0.0 * basis
            ok = m.indices.filter { i -> val y = mal(r, pb[i]) + t; y[2] > 0.1 && laenge(y - pa[i]) < nah + 0.16 * pa[i][2] && (basis < 0.08 || linienabstand(xb[i], xa[i], r, t) < 6.0) && hypot(y[0] / y[2] - xa[i][0], y[1] / y[2] - xa[i][1]) < 0.16 }.toIntArray()
            if (ok.size < 6) return null
            val med = V(3) { c -> ok.map { pa[it][c] - mal(r, pb[it])[c] }.median() }
            if (laenge(med) > 0.15) {
                val s = DoubleArray(9); for (i in ok) { val n = einheit(kreuz(xa[i], mal(r, xb[i]))); for (p in 0..2) for (q in 0..2) s[p * 3 + q] += n[p] * n[q] }
                for (p in 0..2) for (q in 0..2) s[p * 3 + q] += ok.size * 2e-4 * ((if (p == q) 1.0 else 0.0) - einheit(med)[p] * einheit(med)[q])
                var d = kleinsterEigenvektor(s); if (punkt(d, med) < 0) d = d * -1.0; t = if (punkt(d, einheit(med)) > 0.7) d * laenge(med) else med
            } else t = med
        }
        return Paar(0, 0, ok.map { m[it] }, r, t)
    }

    /** Liefert die Zahl der verbundenen Bilder. */
    fun verbinden(graue: List<Mat>): Int {
        val n = bilder.size; val sift = SIFT.create(if (n <= 14) 7000 else 2600, 3, if (n <= 14) 0.012 else 0.02)
        for ((a, g) in bilder.zip(graue)) { val k = MatOfKeyPoint(); sift.detectAndCompute(g, Mat(), k, a.merkmale); a.punkte = k.toArray().map { doubleArrayOf(it.pt.x, it.pt.y) }.toTypedArray(); k.release(); wurzel(a.merkmale); melde(0.25 * (a.nr + 1) / n) }
        for (a in bilder) a.lage = ausrichten(a.kanten, f * a.lang)?.takeIf { it.anteil > 0.30 }
        val kand = paare(); val gut = ArrayList<Paar>()
        for ((i, p) in kand.withIndex()) {
            val m = treffer(bilder[p.first], bilder[p.second], if (n <= 14) 0.86f else 0.8f)
            paarLoesen(bilder[p.first], bilder[p.second], m)?.let { gut += Paar(p.first, p.second, it.treffer, it.drehAB, it.ortAB, it.stimmig, it.gleiche) }; if (i % 5 == 0) melde(0.25 + 0.55 * i / kand.size)
        }
        PROTOKOLL("Paare ${gut.size} von ${kand.size}: " + gut.sortedByDescending { it.gewicht }.take(12).joinToString { "${it.a}-${it.b}:${it.treffer.size}" })
        // Stärkste Verbindungen zuerst zu einem Gerüst zusammenfügen
        val gruppe = IntArray(n) { it }; fun wurzelVon(i: Int): Int { var k = i; while (gruppe[k] != k) k = gruppe[k]; return k }
        val baum = ArrayList<Paar>(); for (p in gut.sortedByDescending { it.gewicht }) { val x = wurzelVon(p.a); val y = wurzelVon(p.b); if (x != y) { gruppe[x] = y; baum += p } }
        val haupt = (0 until n).groupBy { wurzelVon(it) }.values.maxByOrNull { it.size }!!; val start = haupt.maxByOrNull { bilder[it].lage?.guete ?: 0.0 }!!
        bilder[start].apply { dreh = lage?.dreh ?: VIERTEL[0]; ort = v(0.0, 0.0, 0.0); dabei = true }
        var weiter = true
        while (weiter) { weiter = false
            for (p in baum) { val a = bilder[p.a]; val b = bilder[p.b]; if (a.dabei == b.dabei) continue; weiter = true
                if (a.dabei) { b.dreh = malM(a.dreh, p.drehAB); b.ort = mal(a.dreh, p.ortAB) + a.ort; b.dabei = true; einrasten(b) }
                else { a.dreh = malM(b.dreh, kipp(p.drehAB)); a.ort = b.ort - mal(a.dreh, p.ortAB); a.dabei = true; einrasten(a) } } }
        verteilen(gut.filter { bilder[it.a].dabei && bilder[it.b].dabei }); ausgleichen(gut.filter { bilder[it.a].dabei && bilder[it.b].dabei }); melde(1.0)
        return bilder.count { it.dabei }
    }

    /** Ersetzt die fortgepflanzte Drehung durch die am Raum gemessene, wenn beide zusammenpassen. */
    private fun einrasten(a: Aufnahme) { val l = a.lage ?: return; val r = VIERTEL.map { malM(it, l.dreh) }.maxByOrNull { q -> (0..8).sumOf { q[it] * a.dreh[it] } }!!; if ((0..8).sumOf { r[it] * a.dreh[it] } > 1 + 2 * 0.94) a.dreh = r }

    private fun wurzel(m: Mat) { if (m.empty()) return; val z = m.cols(); val w = FloatArray(m.rows() * z); m.get(0, 0, w); for (i in 0 until m.rows()) { var s = 1e-7f; for (k in 0 until z) s += w[i * z + k]; for (k in 0 until z) w[i * z + k] = sqrt(w[i * z + k] / s) }; m.put(0, 0, w) }

    /** Orte und Maßstäbe aller Bilder gemeinsam aus den Entfernungen bestimmen (lineares System, robust gewichtet). */
    private fun verteilen(paare: List<Paar>) {
        val n = bilder.size; val x = DoubleArray(4 * n) { if (it % 4 == 3) 1.0 else bilder[it / 4].ort[it % 4] }
        val daten = paare.flatMap { p -> val a = bilder[p.a]; val b = bilder[p.b]; val s = max(1, p.treffer.size / 30); p.treffer.filterIndexed { i, _ -> i % s == 0 }.map { t -> val q = a.punkte[t[0]]; val r = b.punkte[t[1]]; Triple(intArrayOf(p.a, p.b), mal(a.dreh, strahl(a, q) * entfernung(a, q)), mal(b.dreh, strahl(b, r) * entfernung(b, r))) } }
        val anker = bilder.indexOfFirst { it.dabei }
        repeat(8) {
            val m = Array(4 * n) { DoubleArray(4 * n) }; val y = DoubleArray(4 * n); for (i in 0 until n) { for (c in 0..2) m[i * 4 + c][i * 4 + c] += if (i == anker || !bilder[i].dabei) 1e6 else 1e-4; m[i * 4 + 3][i * 4 + 3] += 25.0; y[i * 4 + 3] += 25.0; for (c in 0..2) y[i * 4 + c] += (if (i == anker || !bilder[i].dabei) 1e6 else 1e-4) * x[i * 4 + c] }
            for ((ij, pa, pb) in daten) { val i = ij[0] * 4; val j = ij[1] * 4; val rest = V(3) { x[i + 3] * pa[it] + x[i + it] - x[j + 3] * pb[it] - x[j + it] }; val sig = 0.08 + 0.05 * laenge(pa); val e = laenge(rest) / sig; val w = 1 / (sig * sig * (1 + e * e))
                for (c in 0..2) { val id = intArrayOf(i + c, i + 3, j + c, j + 3); val k = doubleArrayOf(1.0, pa[c], -1.0, -pb[c]); for (p in 0..3) for (q in 0..3) m[id[p]][id[q]] += w * k[p] * k[q] } }
            loese(m, y)?.copyInto(x)
        }
        for (i in 0 until n) if (bilder[i].dabei) { bilder[i].ort = v(x[i * 4], x[i * 4 + 1], x[i * 4 + 2]); bilder[i].massstab = x[i * 4 + 3].coerceIn(0.5, 2.0) }
    }

    class Raumpunkt(var x: V, val sicht: List<IntArray>)
    var raumpunkte = listOf<Raumpunkt>()

    /** Bündelausgleich: Kameras, Brennweite, Linsenverzug und Raumpunkte so, dass alle Bildpunkte passen. */
    private fun ausgleichen(paare: List<Paar>) {
        val versatz = IntArray(bilder.size + 1); for (i in bilder.indices) versatz[i + 1] = versatz[i] + bilder[i].punkte.size
        val el = IntArray(versatz.last()) { it }; fun w(i: Int): Int { var k = i; while (el[k] != k) { el[k] = el[el[k]]; k = el[k] }; return k }
        for (p in paare) for (t in p.treffer) el[w(versatz[p.a] + t[0])] = w(versatz[p.b] + t[1])
        val spuren = HashMap<Int, ArrayList<IntArray>>(); for (p in paare) for (t in p.treffer) for ((i, k) in listOf(p.a to t[0], p.b to t[1])) { val l = spuren.getOrPut(w(versatz[i] + k)) { ArrayList() }; if (l.none { it[0] == i && it[1] == k }) l += intArrayOf(i, k) }
        var pt = spuren.values.filter { s -> s.size >= 2 && s.map { it[0] }.toSet().size == s.size }.sortedByDescending { it.size }.take(if (bilder.size > 14) 7000 else 4000).map { s ->
            Raumpunkt(V(3) { c -> s.map { (i, k) -> val a = bilder[i]; (mal(a.dreh, strahl(a, a.punkte[k]) * (entfernung(a, a.punkte[k]) * a.massstab)) + a.ort)[c] }.median() }, s) }
        val an = bilder.indices.filter { bilder[it].dabei }; val stelle = IntArray(bilder.size) { an.indexOf(it) }; val n = an.size * 6 + 2; val soll = bilder.map { it.dreh.copyOf() }
        var lam = 1e-3
        for (runde in 0 until 26) {
            val px = 1000.0 // Fehler in Tausendstel der langen Bildseite
            val schwelle = if (runde < 6) 6.0 else 2.0
            fun kosten(): Double { var s = 0.0; for (q in pt) for ((i, k) in q.sicht) { val a = bilder[i]; val c = malT(a.dreh, q.x - a.ort); if (c[2] < 0.05) { s += 50; continue }; val u = c[0] / c[2]; val vv = c[1] / c[2]; val r2 = u * u + vv * vv; val z = 1 + verzug * r2; val p = a.punkte[k]; val e = hypot(f * u * z - (p[0] - a.b / 2.0) / a.lang, f * vv * z - (p[1] - a.h / 2.0) / a.lang) * px / schwelle; s += ln1(e * e) }; return s }
            val s = Array(n) { DoubleArray(n) }; val g = DoubleArray(n)
            class Block(val h: M3, val gp: V, val teile: List<Pair<Int, DoubleArray>>) // Kamera-Spalte und 8×3-Kopplung
            val bl = ArrayList<Block?>(pt.size)
            for (q in pt) {
                val h = DoubleArray(9); val gp = DoubleArray(3); val teile = ArrayList<Pair<Int, DoubleArray>>()
                for ((i, k) in q.sicht) {
                    val a = bilder[i]; val r = kipp(a.dreh); val c = mal(r, q.x - a.ort); val o = stelle[i] * 6; val kop = DoubleArray(24); teile += o to kop; if (c[2] < 0.05) continue
                    val iz = 1 / c[2]; val u = c[0] * iz; val vv = c[1] * iz; val r2 = u * u + vv * vv; val z = 1 + verzug * r2; val p = a.punkte[k]
                    val e = doubleArrayOf((f * u * z - (p[0] - a.b / 2.0) / a.lang) * px, (f * vv * z - (p[1] - a.h / 2.0) / a.lang) * px); val e2 = (e[0] * e[0] + e[1] * e[1]) / (schwelle * schwelle); val gew = 1 / (1 + e2)
                    val fz = f * px; val du = doubleArrayOf(fz * (z + 2 * verzug * u * u), fz * 2 * verzug * u * vv, fz * 2 * verzug * u * vv, fz * (z + 2 * verzug * vv * vv))
                    val jc = DoubleArray(6); for (z0 in 0..1) { jc[z0 * 3] = du[z0 * 2] * iz; jc[z0 * 3 + 1] = du[z0 * 2 + 1] * iz; jc[z0 * 3 + 2] = -(du[z0 * 2] * u + du[z0 * 2 + 1] * vv) * iz }
                    for (z0 in 0..1) {
                        val jx = V(3) { m -> jc[z0 * 3] * r[m] + jc[z0 * 3 + 1] * r[3 + m] + jc[z0 * 3 + 2] * r[6 + m] }
                        // Kleine Drehung w der Kamera im Raum: c = R^T(X-o), R <- exp(w)R  =>  dc/dw = R^T [X-o]x
                        val d = q.x - a.ort; val jw = v(jx[2] * d[1] - jx[1] * d[2], jx[0] * d[2] - jx[2] * d[0], jx[1] * d[0] - jx[0] * d[1]) * -1.0
                        val j = doubleArrayOf(jw[0], jw[1], jw[2], -jx[0], -jx[1], -jx[2], (if (z0 == 0) u else vv) * z * px, f * (if (z0 == 0) u else vv) * r2 * px)
                        val id = IntArray(8) { if (it < 6) o + it else n - 8 + it }
                        for (x in 0..7) { g[id[x]] += gew * j[x] * e[z0]; for (y in 0..7) s[id[x]][id[y]] += gew * j[x] * j[y]; for (y in 0..2) kop[x * 3 + y] += gew * j[x] * jx[y] }
                        for (x in 0..2) { gp[x] += gew * jx[x] * e[z0]; for (y in 0..2) h[x * 3 + y] += gew * jx[x] * jx[y] }
                    }
                    // Weiche Bindung an die geschätzte Entfernung hält Maßstab und schlecht bestimmte Punkte
                    val ziel = entfernung(a, p) * a.massstab; val sig = 0.12 * ziel; val et = (c[2] - ziel) / sig; val gt = 0.6 / (1 + et * et); val jt = v(r[6], r[7], r[8]) * (1 / sig)
                    for (x in 0..2) { gp[x] += gt * jt[x] * et; for (y in 0..2) h[x * 3 + y] += gt * jt[x] * jt[y]; g[o + 3 + x] -= gt * jt[x] * et; for (y in 0..2) { s[o + 3 + x][o + 3 + y] += gt * jt[x] * jt[y]; kop[(3 + x) * 3 + y] -= gt * jt[x] * jt[y] } }
                }
                for (x in 0..2) h[x * 4] = h[x * 4] * (1 + lam) + 1e-6
                val hi = umkehren(h); if (hi == null) { bl += null; continue }; bl += Block(hi, gp, teile)
                // Punkt herauskürzen (Schur-Komplement)
                val wh = teile.map { (_, k) -> DoubleArray(24).also { t -> for (x in 0..7) for (y in 0..2) t[x * 3 + y] = k[x * 3] * hi[y] + k[x * 3 + 1] * hi[3 + y] + k[x * 3 + 2] * hi[6 + y] } }
                for ((ai, tA) in teile.withIndex()) { val oa = tA.first; for (x in 0..7) { val zx = if (x < 6) oa + x else n - 8 + x; val t = wh[ai]; g[zx] -= t[x * 3] * gp[0] + t[x * 3 + 1] * gp[1] + t[x * 3 + 2] * gp[2]
                    for (tB in teile) { val kb = tB.second; for (y in 0..7) { val zy = if (y < 6) tB.first + y else n - 8 + y; s[zx][zy] -= t[x * 3] * kb[y * 3] + t[x * 3 + 1] * kb[y * 3 + 1] + t[x * 3 + 2] * kb[y * 3 + 2] } } } }
            }
            for ((m, i) in an.withIndex()) { // Drehung nahe der an den Raumkanten gemessenen halten
                val l = bilder[i].lage; if (l != null) { val d = malM(bilder[i].dreh, kipp(soll[i])); val w0 = v((d[7] - d[5]) / 2, (d[2] - d[6]) / 2, (d[3] - d[1]) / 2); val gw = 1 / (0.012 * 0.012); for (x in 0..2) { s[m * 6 + x][m * 6 + x] += gw; g[m * 6 + x] += gw * w0[x] } }
                if (m == 0) for (x in 0..5) s[x][x] += 1e8
            }
            s[n - 2][n - 2] += 1 / (0.03 * 0.03); s[n - 1][n - 1] += 1 / (0.05 * 0.05); g[n - 1] += verzug / (0.05 * 0.05)
            for (x in 0 until n) s[x][x] = s[x][x] * (1 + lam) + 1e-9
            val vor = kosten(); val d = loese(s, DoubleArray(n) { -g[it] }) ?: run { lam *= 10; null } ?: continue
            val altB = an.map { Triple(bilder[it].dreh, bilder[it].ort, 0) }; val altP = pt.map { it.x }; val af = f; val ak = verzug
            for ((m, i) in an.withIndex()) { val a = bilder[i]; a.dreh = malM(drehung(v(d[m * 6], d[m * 6 + 1], d[m * 6 + 2])), a.dreh); a.ort = a.ort + v(d[m * 6 + 3], d[m * 6 + 4], d[m * 6 + 5]) }; f += d[n - 2]; verzug += d[n - 1]
            for ((q, b) in pt.zip(bl)) if (b != null) { val r = V(3) { -b.gp[it] }; for ((o, k) in b.teile) for (y in 0..2) for (x in 0..7) r[y] -= k[x * 3 + y] * d[if (x < 6) o + x else n - 8 + x]; q.x = q.x + mal(b.h, r) }
            val nach = kosten()
            if (nach < vor) lam = max(1e-7, lam / 5) else { for ((m, i) in an.withIndex()) { bilder[i].dreh = altB[m].first; bilder[i].ort = altB[m].second }; pt.forEachIndexed { i, q -> q.x = altP[i] }; f = af; verzug = ak; lam *= 8; if (lam > 1e6) break }
            if (runde == 9 || runde == 17) pt = pt.mapNotNull { q -> val s2 = q.sicht.filter { (i, k) -> fehler(bilder[i], q.x, k) < 6.0 }; if (s2.size >= 2) Raumpunkt(q.x, s2) else null }
        }
        raumpunkte = pt.filter { q -> q.sicht.all { (i, k) -> fehler(bilder[i], q.x, k) < 4.0 } }
        // Maßstab der Entfernungskarten je Bild an die ausgeglichenen Punkte anpassen
        val je = HashMap<Int, ArrayList<Double>>(); for (q in raumpunkte) for ((i, k) in q.sicht) { val a = bilder[i]; je.getOrPut(i) { ArrayList() } += malT(a.dreh, q.x - a.ort)[2] / entfernung(a, a.punkte[k]) }
        for (i in an) je[i]?.let { if (it.size >= 6) bilder[i].massstab = it.median() }
        PROTOKOLL("Ausgleich: ${raumpunkte.size} Punkte, Fehler ${"%.2f".format(raumpunkte.flatMap { q -> q.sicht.map { (i, k) -> fehler(bilder[i], q.x, k) } }.median())} ‰, Brennweite ${"%.3f".format(f)}, Verzug ${"%.3f".format(verzug)}")
    }

    private fun fehler(a: Aufnahme, x: V, k: Int): Double { val c = malT(a.dreh, x - a.ort); if (c[2] < 0.05) return 99.0; val u = c[0] / c[2]; val w = c[1] / c[2]; val z = 1 + verzug * (u * u + w * w); val p = a.punkte[k]; return hypot(f * u * z - (p[0] - a.b / 2.0) / a.lang, f * w * z - (p[1] - a.h / 2.0) / a.lang) * 1000 }
    private fun ln1(x: Double) = kotlin.math.ln(1 + x)
    private fun umkehren(m: M3): M3? { val d = m[0] * (m[4] * m[8] - m[5] * m[7]) - m[1] * (m[3] * m[8] - m[5] * m[6]) + m[2] * (m[3] * m[7] - m[4] * m[6]); if (abs(d) < 1e-18) return null; val i = 1 / d
        return doubleArrayOf((m[4] * m[8] - m[5] * m[7]) * i, (m[2] * m[7] - m[1] * m[8]) * i, (m[1] * m[5] - m[2] * m[4]) * i, (m[5] * m[6] - m[3] * m[8]) * i, (m[0] * m[8] - m[2] * m[6]) * i, (m[2] * m[3] - m[0] * m[5]) * i, (m[3] * m[7] - m[4] * m[6]) * i, (m[1] * m[6] - m[0] * m[7]) * i, (m[0] * m[4] - m[1] * m[3]) * i) }

    companion object { const val NETZ_BRENNWEITE = 0.80 }
}

/** Zwischenstände für den Prüfstand; in der App bleibt das still. */
var PROTOKOLL: (String) -> Unit = {}
