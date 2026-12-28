package app.moebelapp.umwandlung

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Entfernung je Bildpunkt, in der Auflösung des Netzes. */
class Tiefenkarte(val breite: Int, val hoehe: Int, val werte: FloatArray) {
    /** Entfernung an einer Stelle, angegeben als Anteil 0..1 der Bildbreite und -höhe. */
    fun bei(u: Double, v: Double): Double {
        val x = (u * breite - 0.5).coerceIn(0.0, breite - 1.001); val y = (v * hoehe - 0.5).coerceIn(0.0, hoehe - 1.001)
        val i = x.toInt(); val j = y.toInt(); val a = x - i; val b = y - j; val k = j * breite + i
        return (werte[k] * (1 - a) + werte[k + 1] * a) * (1 - b) + (werte[k + breite] * (1 - a) + werte[k + breite + 1] * a) * b
    }
}

/** Fund im Bild; Rahmen als Anteile 0..1. */
class Fund(val klasse: Int, val sicher: Float, val x0: Double, val y0: Double, val x1: Double, val y1: Double)

/** Die Netze sind austauschbar: Für andere Modelle genügt eine andere Umsetzung dieser Schnittstelle. */
interface Netze : AutoCloseable {
    fun tiefe(bild: Mat): Tiefenkarte
    fun finde(bild: Mat, schwelle: Float = 0.3f): List<Fund>
}

/** Depth Anything V2 Small (innen, metrisch) und D-FINE S (Objects365), beide über ONNX Runtime auf dem Gerät. */
class OnnxNetze(tiefenmodell: String, moebelmodell: String, private val kerne: Int) : Netze {
    private val umgebung = OrtEnvironment.getEnvironment()
    private fun wahl(stufe: OrtSession.SessionOptions.OptLevel) = OrtSession.SessionOptions().apply { setIntraOpNumThreads(kerne); setOptimizationLevel(stufe) }
    private val tiefe = umgebung.createSession(tiefenmodell, wahl(OrtSession.SessionOptions.OptLevel.ALL_OPT))
    private val moebel = umgebung.createSession(moebelmodell, wahl(OrtSession.SessionOptions.OptLevel.BASIC_OPT)) // halbe Genauigkeit verträgt nur die Grundstufe

    private fun eingabe(bild: Mat, b: Int, h: Int, mittel: FloatArray, streuung: FloatArray): OnnxTensor {
        val k = Mat(); Imgproc.resize(bild, k, Size(b.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        val roh = ByteArray(b * h * 3); k.get(0, 0, roh); k.release()
        val f = FloatArray(b * h * 3); val n = b * h
        for (i in 0 until n) for (c in 0..2) f[c * n + i] = ((roh[i * 3 + 2 - c].toInt() and 255) / 255f - mittel[c]) / streuung[c] // BGR nach RGB
        return OnnxTensor.createTensor(umgebung, FloatBuffer.wrap(f), longArrayOf(1, 3, h.toLong(), b.toLong()))
    }

    override fun tiefe(bild: Mat): Tiefenkarte {
        // Rund 184 000 Bildpunkte im Seitenverhältnis des Fotos, Kanten durch 14 teilbar
        val v = (bild.cols().toDouble() / bild.rows()).coerceIn(0.4, 2.5)
        val b = (sqrt(184_828 * v) / 14).roundToInt() * 14; val h = (sqrt(184_828 / v) / 14).roundToInt() * 14
        eingabe(bild, b, h, floatArrayOf(.485f, .456f, .406f), floatArrayOf(.229f, .224f, .225f)).use { e ->
            tiefe.run(mapOf(tiefe.inputNames.first() to e)).use { r ->
                val t = r[0] as OnnxTensor; val w = FloatArray(b * h); t.floatBuffer.get(w)
                return Tiefenkarte(b, h, w)
            }
        }
    }

    override fun finde(bild: Mat, schwelle: Float): List<Fund> {
        eingabe(bild, 640, 640, floatArrayOf(0f, 0f, 0f), floatArrayOf(1f, 1f, 1f)).use { e ->
            moebel.run(mapOf(moebel.inputNames.first() to e)).use { r ->
                val l = r[0] as OnnxTensor; val k = l.info.shape[2].toInt(); val n = l.info.shape[1].toInt()
                val logit = FloatArray(n * k); l.floatBuffer.get(logit); val rahmen = FloatArray(n * 4); (r[1] as OnnxTensor).floatBuffer.get(rahmen)
                return (0 until n).mapNotNull { i ->
                    var best = 0; for (c in 1 until k) if (logit[i * k + c] > logit[i * k + best]) best = c
                    val p = 1 / (1 + exp(-logit[i * k + best])); if (p < schwelle) return@mapNotNull null
                    val (x, y, b, h) = List(4) { rahmen[i * 4 + it].toDouble() }
                    Fund(best, p, (x - b / 2).coerceIn(0.0, 1.0), (y - h / 2).coerceIn(0.0, 1.0), (x + b / 2).coerceIn(0.0, 1.0), (y + h / 2).coerceIn(0.0, 1.0))
                }
            }
        }
    }

    override fun close() { tiefe.close(); moebel.close() }
}
