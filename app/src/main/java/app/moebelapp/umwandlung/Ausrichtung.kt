package app.moebelapp.umwandlung

import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random

/** Kanten eines Bildes in Bildpunkten des verkleinerten Bildes. */
internal class Kanten(val b: Int, val h: Int, val strecken: Array<DoubleArray>, val laenge: DoubleArray)

internal fun kantenFinden(grau: Mat): Kanten {
    val m = Mat(); Imgproc.createLineSegmentDetector().detect(grau, m)
    val roh = FloatArray((m.total() * m.channels()).toInt()); if (roh.isNotEmpty()) m.get(0, 0, roh); m.release()
    val alle = (0 until roh.size / 4).map { i -> DoubleArray(4) { roh[i * 4 + it].toDouble() } }.map { it to hypot(it[0] - it[2], it[1] - it[3]) }
        .filter { it.second > grau.cols() * 0.035 }.sortedByDescending { it.second }.take(300)
    return Kanten(grau.cols(), grau.rows(), alle.map { it.first }.toTypedArray(), alle.map { it.second }.toDoubleArray())
}

/** Drehung von der Kamera in den Raum (x rechts, y nach unten, z in die Tiefe) und wie gut die Kanten dazu passen. */
internal class Lage(val dreh: M3, val guete: Double, val anteil: Double)

/**
 * Räume haben fast immer drei zueinander senkrechte Hauptrichtungen. Aus ihren Kanten im Bild
 * ergibt sich, wie die Kamera gehalten wurde, bis auf Vierteldrehungen um das Lot.
 */
internal fun ausrichten(k: Kanten, f: Double, versuche: Int = 350): Lage? {
    val n = k.strecken.size; if (n < 8) return null
    val ebenen = Array(n) { i -> val s = k.strecken[i]; einheit(kreuz(v((s[0] - k.b / 2.0) / f, (s[1] - k.h / 2.0) / f, 1.0), v((s[2] - k.b / 2.0) / f, (s[3] - k.h / 2.0) / f, 1.0))) }
    val g = k.laenge; val summe = g.sum()
    fun passt(r: M3, t: Double): Double {
        var q = 0.0
        for (i in 0 until n) { val e = ebenen[i]; var d = 9.0; for (a in 0..2) d = minOf(d, abs(r[a * 3] * e[0] + r[a * 3 + 1] * e[1] + r[a * 3 + 2] * e[2])); q += g[i] * exp(-(d / t) * (d / t)) }
        return q
    }
    val steil = (0 until n).filter { val s = k.strecken[it]; abs(s[0] - s[2]) < 0.55 * abs(s[1] - s[3]) }.take(34); if (steil.size < 2) return null
    val rest = (0 until n).take(70); val zufall = Random(1); var best: M3? = null; var bq = -1.0
    repeat(versuche) {
        val a = steil[zufall.nextInt(steil.size)]; val b = steil[zufall.nextInt(steil.size)]; if (a == b) return@repeat
        var u = kreuz(ebenen[a], ebenen[b]); if (laenge(u) < 1e-3) return@repeat; u = einheit(u); if (u[1] < 0) u = u * -1.0; if (u[1] < 0.72) return@repeat
        val c = kreuz(u, ebenen[rest[zufall.nextInt(rest.size)]]); if (laenge(c) < 0.2) return@repeat
        val x = einheit(c); val r = ausZeilen(x, u, kreuz(x, u)); val q = passt(r, 0.03); if (q > bq) { bq = q; best = r }
    }
    var r = best ?: return null; var q = passt(r, 0.02)
    // Feinschliff: kleine Drehungen um jede Achse, Schrittweite wird halbiert
    var w = 0.02
    while (w > 2e-4) {
        var besser = false
        for (a in 0..2) for (s in doubleArrayOf(-w, w)) { val d = DoubleArray(3); d[a] = s; val r2 = malM(drehung(d), r); val q2 = passt(r2, 0.02); if (q2 > q) { r = r2; q = q2; besser = true } }
        if (!besser) w /= 2
    }
    // Zeilen sind die Raumachsen in Kamerakoordinaten: R·x bringt Kamera- in Raumkoordinaten
    return Lage(r, q, q / max(1.0, summe))
}

/** Brennweite im Verhältnis zur längeren Bildseite: der Wert, bei dem die Raumkanten am besten rechtwinklig sind. */
internal fun brennweiteSchaetzen(kanten: List<Kanten>): Double {
    val auswahl = kanten.sortedByDescending { it.laenge.sum() }.take(14)
    val stufen = (0..17).map { 0.36 + it * 0.035 }
    val q = stufen.map { s -> auswahl.sumOf { k -> ausrichten(k, s * max(k.b, k.h), 160)?.anteil ?: 0.0 } }
    val i = q.indices.maxByOrNull { q[it] }!!; if (i == 0 || i == q.size - 1) return stufen[i]
    val d = q[i - 1] - 2 * q[i] + q[i + 1]; return stufen[i] + if (abs(d) > 1e-9) 0.035 * 0.5 * (q[i - 1] - q[i + 1]) / d else 0.0
}

/** Vierteldrehungen um das Lot. */
internal val VIERTEL: Array<M3> = arrayOf(
    doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0), doubleArrayOf(0.0, 0.0, 1.0, 0.0, 1.0, 0.0, -1.0, 0.0, 0.0),
    doubleArrayOf(-1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, -1.0), doubleArrayOf(0.0, 0.0, -1.0, 0.0, 1.0, 0.0, 1.0, 0.0, 0.0),
)
