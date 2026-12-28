package app.moebelapp.umwandlung

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Kleine lineare Algebra für 3×3-Matrizen (zeilenweise abgelegt) und Vektoren. */
internal typealias V = DoubleArray
internal typealias M3 = DoubleArray

internal fun v(x: Double, y: Double, z: Double) = doubleArrayOf(x, y, z)
internal operator fun V.plus(b: V) = DoubleArray(size) { this[it] + b[it] }
internal operator fun V.minus(b: V) = DoubleArray(size) { this[it] - b[it] }
internal operator fun V.times(s: Double) = DoubleArray(size) { this[it] * s }
internal fun punkt(a: V, b: V) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
internal fun kreuz(a: V, b: V) = v(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
internal fun laenge(a: V) = sqrt(punkt(a, a))
internal fun einheit(a: V) = laenge(a).let { l -> if (l > 1e-12) a * (1 / l) else a }

/** Matrix mal Vektor und transponierte Matrix mal Vektor. */
internal fun mal(m: M3, a: V) = v(m[0] * a[0] + m[1] * a[1] + m[2] * a[2], m[3] * a[0] + m[4] * a[1] + m[5] * a[2], m[6] * a[0] + m[7] * a[1] + m[8] * a[2])
internal fun malT(m: M3, a: V) = v(m[0] * a[0] + m[3] * a[1] + m[6] * a[2], m[1] * a[0] + m[4] * a[1] + m[7] * a[2], m[2] * a[0] + m[5] * a[1] + m[8] * a[2])
internal fun malM(a: M3, b: M3) = DoubleArray(9) { i -> val z = i / 3 * 3; val s = i % 3; a[z] * b[s] + a[z + 1] * b[s + 3] + a[z + 2] * b[s + 6] }
internal fun kipp(m: M3) = doubleArrayOf(m[0], m[3], m[6], m[1], m[4], m[7], m[2], m[5], m[8])

internal fun ausZeilen(a: V, b: V, c: V): M3 = doubleArrayOf(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2])

/** Drehung aus Drehvektor. */
internal fun drehung(w: V): M3 {
    val t = laenge(w)
    if (t < 1e-10) return doubleArrayOf(1.0, -w[2], w[1], w[2], 1.0, -w[0], -w[1], w[0], 1.0)
    val (x, y, z) = w * (1 / t)
    val c = cos(t); val s = sin(t); val d = 1 - c
    return doubleArrayOf(c + x * x * d, x * y * d - z * s, x * z * d + y * s, y * x * d + z * s, c + y * y * d, y * z * d - x * s, z * x * d - y * s, z * y * d + x * s, c + z * z * d)
}

/** Löst A·x = b für symmetrisch positive Matrizen (Cholesky). Zerstört A. */
internal fun loese(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
    val n = b.size
    for (j in 0 until n) {
        val aj = a[j]
        for (k in 0 until j) { val l = aj[k]; if (l != 0.0) { aj[j] -= l * l } }
        if (aj[j] <= 1e-14) return null
        val d = sqrt(aj[j]); aj[j] = d
        for (i in j + 1 until n) {
            val ai = a[i]; var s = ai[j]
            for (k in 0 until j) s -= ai[k] * aj[k]
            ai[j] = s / d
        }
    }
    val x = b.copyOf()
    for (i in 0 until n) { var s = x[i]; for (k in 0 until i) s -= a[i][k] * x[k]; x[i] = s / a[i][i] }
    for (i in n - 1 downTo 0) { var s = x[i]; for (k in i + 1 until n) s -= a[k][i] * x[k]; x[i] = s / a[i][i] }
    return x
}

/** Eigenvektor zum kleinsten Eigenwert einer symmetrischen 3×3-Matrix (Jacobi). */
internal fun kleinsterEigenvektor(m: M3): V {
    val a = m.copyOf(); val e = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
    repeat(30) {
        var p = 0; var q = 1
        if (abs(a[2]) > abs(a[p * 3 + q])) { p = 0; q = 2 }
        if (abs(a[5]) > abs(a[p * 3 + q])) { p = 1; q = 2 }
        val apq = a[p * 3 + q]
        if (abs(apq) < 1e-15) return@repeat
        val th = (a[q * 4] - a[p * 4]) / (2 * apq)
        val t = (if (th >= 0) 1.0 else -1.0) / (abs(th) + sqrt(th * th + 1)); val c = 1 / sqrt(t * t + 1); val s = t * c
        for (k in 0..2) { val x = a[k * 3 + p]; val y = a[k * 3 + q]; a[k * 3 + p] = c * x - s * y; a[k * 3 + q] = s * x + c * y }
        for (k in 0..2) { val x = a[p * 3 + k]; val y = a[q * 3 + k]; a[p * 3 + k] = c * x - s * y; a[q * 3 + k] = s * x + c * y }
        for (k in 0..2) { val x = e[k * 3 + p]; val y = e[k * 3 + q]; e[k * 3 + p] = c * x - s * y; e[k * 3 + q] = s * x + c * y }
    }
    val i = (0..2).minByOrNull { a[it * 4] }!!
    return v(e[i], e[3 + i], e[6 + i])
}

internal fun DoubleArray.quantil(q: Double): Double {
    if (isEmpty()) return Double.NaN
    val s = sortedArray(); return s[((s.size - 1) * q).toInt().coerceIn(0, s.size - 1)]
}
internal fun List<Double>.median() = toDoubleArray().quantil(0.5)

/** Kleines Lab-Bild, in der Helligkeit angeglichen, damit Belichtungsunterschiede wenig stören. */
internal fun farbbild(a: Aufnahme, bild: org.opencv.core.Mat) {
    val k = org.opencv.core.Mat(); val b = 96; val h = (96.0 * bild.rows() / bild.cols()).toInt().coerceAtLeast(8)
    org.opencv.imgproc.Imgproc.resize(bild, k, org.opencv.core.Size(b.toDouble(), h.toDouble()), 0.0, 0.0, org.opencv.imgproc.Imgproc.INTER_AREA); org.opencv.imgproc.Imgproc.cvtColor(k, k, org.opencv.imgproc.Imgproc.COLOR_BGR2Lab)
    val roh = ByteArray(b * h * 3); k.get(0, 0, roh); k.release(); val f = FloatArray(roh.size) { (roh[it].toInt() and 255).toFloat() }
    for (c in 0..2) { val m = DoubleArray(b * h) { f[it * 3 + c].toDouble() }.quantil(0.5).toFloat(); for (i in 0 until b * h) f[i * 3 + c] = f[i * 3 + c] - m }
    a.farben = f; a.fb = b; a.fh = h
}
