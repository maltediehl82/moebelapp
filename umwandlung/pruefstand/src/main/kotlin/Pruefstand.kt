package app.moebelapp.umwandlung

import org.opencv.imgcodecs.Imgcodecs
import java.io.File

/** Aufruf: Bildordner, Modellordner, Zielordner, höchste Bilderzahl */
fun main(a: Array<String>) {
    nu.pattern.OpenCV.loadLocally(); PROTOKOLL = ::println; val t0 = System.currentTimeMillis()
    val dateien = File(a[0]).listFiles()!!.filter { it.extension == "jpg" }.sorted().let { l -> val n = a.getOrNull(3)?.toInt() ?: 56; if (l.size <= n) l else (0 until n).map { l[it * (l.size - 1) / (n - 1)] } }
    OnnxNetze("${a[1]}/tiefe.onnx", "${a[1]}/moebel_f16.onnx", 2).use { netze ->
        val e = Umwandlung(netze).rechne(dateien.size, File(a[2])) { Imgcodecs.imread(dateien[it].path) }
        println("${e.verbunden}/${e.bilder} Bilder, ${e.gegenstaende} Gegenstände, fehlende Wand %.1f m, %.0f s".format(e.fehlendeWand, (System.currentTimeMillis() - t0) / 1000.0))
    }
}
