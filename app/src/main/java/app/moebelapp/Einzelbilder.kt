package app.moebelapp

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.util.Log
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Einzelbilder für die Umwandlung. [einzelne] sind Fotos, die zu keiner Bildfolge gehören. */
class Bilderfolge(val dateien: List<File>, val einzelne: Set<Int>)

private const val HOECHSTENS = 56
private const val FOTOS = 40
private const val KANTE = 1920

/** Zieht aus Videos gleichmäßig verteilt die schärfsten Bilder und bringt Fotos auf eine handliche Größe. */
fun einzelbilder(aufnahmen: List<File>, ordner: File, fortschritt: (Double) -> Unit, abbruch: () -> Boolean): Bilderfolge {
    ordner.deleteRecursively(); ordner.mkdirs()
    fun weiter(p: Double) { if (abbruch()) throw InterruptedException(); fortschritt(p) }
    val dauer = aufnahmen.filter { it.istVideo }.associateWith { videodauer(it) }.filterValues { it > 0 }
    val fotos = aufnahmen.filter { !it.istVideo }.let { l -> if (l.size <= FOTOS) l else List(FOTOS) { l[it * (l.size - 1) / (FOTOS - 1)] } }
    val fuerVideos = if (dauer.isEmpty()) 0 else max(24, HOECHSTENS - fotos.size); val gesamt = dauer.values.sum().toDouble()
    val dateien = ArrayList<File>(); val schritte = (fuerVideos + fotos.size).coerceAtLeast(1)
    fun ablegen(b: Bitmap) { val f = File(ordner, "%03d.jpg".format(java.util.Locale.ROOT, dateien.size)); f.outputStream().use { if (!b.compress(Bitmap.CompressFormat.JPEG, 93, it)) throw IOException("Bild nicht gespeichert") }; b.recycle(); dateien += f }
    for ((video, ms) in dauer) {
        // Höchstens drei Bilder je Sekunde: Mehr zeigt kaum etwas Neues
        val n = min(max(6, (fuerVideos * ms / gesamt).roundToInt()), max(2, (ms / 330).toInt())); val leser = MediaMetadataRetriever()
        try {
            leser.setDataSource(video.path); val vorher = dateien.size
            for (i in 0 until n) {
                var bestes: Bitmap? = null; var schaerfe = -1.0
                for (q in doubleArrayOf(0.2, 0.5, 0.8)) {
                    val b = leser.getScaledFrameAtTime(((i + q) / n * ms * 1000).toLong(), MediaMetadataRetriever.OPTION_CLOSEST, KANTE, KANTE) ?: continue
                    val s = schaerfe(b); if (s > schaerfe) { bestes?.recycle(); bestes = b; schaerfe = s } else b.recycle()
                }
                bestes?.let { ablegen(it) }; weiter((vorher + i + 1.0) / schritte)
            }
        } catch (e: IllegalArgumentException) {
            Log.w("Umwandlung", "Video nicht lesbar", e)
        } finally {
            leser.release()
        }
    }
    val ab = dateien.size
    for (f in fotos) {
        try {
            ablegen(ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
                val k = min(1.0, KANTE.toDouble() / max(info.size.width, info.size.height)); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; d.setTargetSize(max(1, (info.size.width * k).roundToInt()), max(1, (info.size.height * k).roundToInt()))
            })
        } catch (e: ImageDecoder.DecodeException) {
            Log.w("Umwandlung", "Foto nicht lesbar", e)
        }
        weiter(dateien.size.toDouble() / schritte)
    }
    return Bilderfolge(dateien, (ab until dateien.size).toSet())
}

private fun videodauer(f: File): Long {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(f.path); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
    } catch (_: RuntimeException) {
        0 // Beschädigte oder unbekannte Datei
    } finally {
        r.release()
    }
}

/** Mittlerer Helligkeitssprung zwischen Nachbarpunkten: Verwackelte Bilder haben weniger davon. */
private fun schaerfe(b: Bitmap): Double {
    val z = IntArray(b.width); var s = 0L; var n = 0
    for (y in b.height / 40 until b.height step max(1, b.height / 40)) { b.getPixels(z, 0, b.width, 0, y, b.width, 1); for (x in 2 until z.size step 2) { s += abs((z[x] shr 8 and 255) - (z[x - 2] shr 8 and 255)); n++ } }
    return s.toDouble() / max(1, n)
}
