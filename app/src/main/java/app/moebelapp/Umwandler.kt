package app.moebelapp

import android.content.Context
import android.os.Process
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.moebelapp.umwandlung.Hindernis
import app.moebelapp.umwandlung.OnnxNetze
import app.moebelapp.umwandlung.PROTOKOLL
import app.moebelapp.umwandlung.Umwandlung
import app.moebelapp.umwandlung.UmwandlungFehlgeschlagen
import org.opencv.android.OpenCVLoader
import org.opencv.imgcodecs.Imgcodecs
import java.io.File
import java.io.IOException

/** Was die Oberfläche über eine laufende oder gescheiterte Umwandlung wissen muss. */
data class Umwandlungsstand(val raum: String, val anteil: Float, @param:StringRes val fehler: Int? = null)

/**
 * Lässt die Umwandlung unabhängig von der gezeigten Seite laufen, immer nur eine zur Zeit.
 * Wird die App beendet, beginnt sie beim nächsten Mal von vorn; der bisherige Raum bleibt unversehrt.
 */
object Umwandler {
    var stand by mutableStateOf<Umwandlungsstand?>(null)
        private set
    private class Lauf(val raum: String) { @Volatile var abbruch = false }
    private var lauf: Lauf? = null

    fun laeuft(raum: String) = stand?.let { it.raum == raum && it.fehler == null } == true

    @Synchronized fun starten(kontext: Context, ablage: Ablage, raum: String) {
        lauf?.abbruch = true
        val neu = Lauf(raum); val app = kontext.applicationContext; lauf = neu; stand = Umwandlungsstand(raum, 0f)
        Thread({ Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND + Process.THREAD_PRIORITY_MORE_FAVORABLE); arbeiten(app, ablage, neu) }, "Umwandlung").start()
    }

    @Synchronized fun abbrechen() { lauf?.abbruch = true; lauf = null; stand = null }

    fun meldungWeg() { if (stand?.fehler != null) stand = null }

    @Synchronized private fun melde(l: Lauf, s: Umwandlungsstand?) { if (lauf === l) { stand = s; if (s == null || s.fehler != null) lauf = null } }

    private val reihe = Any()

    private fun arbeiten(app: Context, ablage: Ablage, l: Lauf) = synchronized(reihe) {
        val bilder = File(app.cacheDir, "einzelbilder"); val beginn = System.currentTimeMillis()
        try {
            if (l.abbruch) return@synchronized
            PROTOKOLL = { Log.d("Umwandlung", it) }
            if (!OpenCVLoader.initLocal()) throw IOException("OpenCV fehlt")
            val aufnahmen = ablage.raum(l.raum)?.aufnahmen.orEmpty()
            val folge = einzelbilder(aufnahmen, bilder, { melde(l, Umwandlungsstand(l.raum, (it * 0.2).toFloat())) }, { l.abbruch })
            val kerne = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4); val ziel = ablage.baustelle(l.raum)
            OnnxNetze(modell(app, "tiefe.onnx"), modell(app, "moebel.onnx"), kerne).use { netze ->
                val e = Umwandlung(netze, { melde(l, Umwandlungsstand(l.raum, (0.2 + it * 0.8).toFloat())) }, { l.abbruch })
                    .rechne(folge.dateien.size, ziel, folge.einzelne) { i -> Imgcodecs.imread(folge.dateien[i].path).also { m -> if (m.empty()) throw IOException("Bild $i nicht lesbar") } }
                Log.i("Umwandlung", "${e.verbunden}/${e.bilder} Bilder, ${e.gegenstaende} Gegenstände, ${(System.currentTimeMillis() - beginn) / 1000} s")
            }
            if (l.abbruch) return@synchronized
            ablage.szeneUebernehmen(l.raum); melde(l, null)
        } catch (_: InterruptedException) {
            Log.i("Umwandlung", "abgebrochen")
        } catch (e: UmwandlungFehlgeschlagen) {
            scheitern(l, e, when (e.grund) { Hindernis.ZU_WENIG_BILDER -> R.string.zu_wenig_bilder; Hindernis.NICHT_VERBUNDEN -> R.string.nicht_verbunden; Hindernis.KEIN_GRUNDRISS -> R.string.kein_grundriss })
        } catch (e: OutOfMemoryError) {
            scheitern(l, e, R.string.umwandlung_speicher)
        } catch (e: Exception) { // OpenCV und ONNX Runtime melden Fehler mit eigenen Ausnahmen
            scheitern(l, e, R.string.umwandlung_fehler)
        } finally {
            bilder.deleteRecursively()
        }
    }

    private fun scheitern(l: Lauf, e: Throwable, @StringRes text: Int) { Log.e("Umwandlung", "gescheitert", e); melde(l, Umwandlungsstand(l.raum, 0f, text)) }

    /** ONNX Runtime liest aus einer Datei, deshalb liegt das Netz einmal ausgepackt neben den Daten. */
    private fun modell(app: Context, name: String): String {
        val ordner = File(app.noBackupFilesDir, "modelle").apply { mkdirs() }; val fassung = app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime
        val ziel = File(ordner, "$fassung-$name"); if (ziel.isFile) return ziel.path
        ordner.listFiles()?.filter { it.name.endsWith("-$name") || it.extension == "neu" }?.forEach { it.delete() }
        val neu = File(ordner, "$name.neu"); app.assets.open("modelle/$name").use { q -> neu.outputStream().use { q.copyTo(it) } }
        if (!neu.renameTo(ziel)) throw IOException("$name nicht ausgepackt"); return ziel.path
    }
}
