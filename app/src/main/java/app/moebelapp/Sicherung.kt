package app.moebelapp

import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Die Datei ist keine Sicherung der Möbelapp oder stammt aus einer neueren Fassung. */
class KeineSicherung : IOException("Keine lesbare Sicherung")

/**
 * Packt Räume samt eingefügter eigener Möbel in eine ZIP-Datei und liest sie wieder ein:
 *
 *     sicherung.json                  Kennzeichen und Fassung
 *     raeume/<id>/…, moebel/<id>/…    wie in [Ablage]
 */
class Sicherung(private val wurzel: File) {
    private val raeume get() = File(wurzel, "raeume")
    private val moebel get() = File(wurzel, "moebel")

    /** [beispielSzene] macht aus der umgeräumten Beispielwohnung einen eigenständigen Raum. */
    fun schreiben(ziel: OutputStream, ids: Collection<String>, mitAufnahmen: Boolean, beispielName: String = "", beispielSzene: ByteArray? = null) {
        ZipOutputStream(ziel.buffered()).use { zip ->
            zip.eintrag("sicherung.json", JSONObject().put("format", FORMAT).put("fassung", 1).toString().toByteArray())
            val benutzt = mutableSetOf<String>()
            for (id in ids) {
                require(id.matches(KENNUNG))
                val ordner = File(raeume, id)
                if (id == Ablage.BEISPIEL) {
                    zip.eintrag("raeume/$id/raum.json", JSONObject().put("name", beispielName).put("angelegt", System.currentTimeMillis()).toString().toByteArray())
                    zip.eintrag("raeume/$id/szene/szene.json", checkNotNull(beispielSzene))
                }
                val anordnung = File(ordner, "anordnung.json").takeIf { it.isFile }?.readText().orEmpty()
                moebel.listFiles().orEmpty().filter { it.isDirectory && it.name in anordnung }.mapTo(benutzt) { it.name }
                zip.ordner(ordner, "raeume/$id") { mitAufnahmen || !it.startsWith("aufnahmen/") }
            }
            for (id in benutzt) zip.ordner(File(moebel, id), "moebel/$id") { true }
        }
    }

    /**
     * Fügt die Räume einer Sicherung hinzu und gibt ihre Namen zurück. Vorhandenes wird nie überschrieben:
     * Gibt es einen Raum schon, kommt der geladene als Kopie dazu.
     */
    fun lesen(quelle: InputStream): List<String> {
        val zwischen = File(wurzel, "laden-${UUID.randomUUID()}")
        try {
            auspacken(quelle, zwischen)
            val kopf = json(File(zwischen, "sicherung.json"))
            if (kopf?.optString("format") != FORMAT || kopf.optInt("fassung") != 1) throw KeineSicherung()

            for (neu in File(zwischen, "moebel").unterordner()) {
                val ziel = File(moebel, neu.name)
                if (!ziel.exists() && json(File(neu, "moebel.json")) != null) neu.verschieben(ziel)
            }
            val namen = raeume.unterordner().mapNotNull { json(File(it, "raum.json"))?.optString("name") }.toMutableSet()
            val geladen = mutableListOf<String>()
            for (neu in File(zwischen, "raeume").unterordner()) {
                val datei = File(neu, "raum.json")
                val j = json(datei) ?: continue
                val name = j.optString("name").ifBlank { "Raum" }.take(60)
                val frei = generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name ($it)" }.first { it !in namen }
                datei.writeText(j.put("name", frei).toString())
                val id = if (neu.name == Ablage.BEISPIEL || File(raeume, neu.name).exists()) UUID.randomUUID().toString() else neu.name
                neu.verschieben(File(raeume, id))
                namen += frei; geladen += frei
            }
            if (geladen.isEmpty()) throw KeineSicherung()
            return geladen
        } finally {
            zwischen.deleteRecursively()
        }
    }

    private fun auspacken(quelle: InputStream, ziel: File) = try {
        ZipInputStream(quelle.buffered()).use { zip ->
            var anzahl = 0
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.isDirectory) continue
                // Fremde Dateien könnten Pfade wie ../ enthalten: Nur das eigene Schema wird ausgepackt.
                if (!e.name.matches(ERLAUBT) || ++anzahl > 20_000) throw KeineSicherung()
                val datei = File(ziel, e.name)
                checkNotNull(datei.parentFile).mkdirs()
                datei.outputStream().use { zip.copyTo(it) }
            }
        }
    } catch (_: ZipException) {
        throw KeineSicherung()
    }

    private fun ZipOutputStream.eintrag(name: String, inhalt: ByteArray) {
        putNextEntry(ZipEntry(name)); write(inhalt); closeEntry()
    }

    private fun ZipOutputStream.ordner(ordner: File, unter: String, nehmen: (String) -> Boolean) {
        for (f in ordner.walkTopDown().filter { it.isFile && !it.name.endsWith(".neu") }) {
            val pfad = f.relativeTo(ordner).invariantSeparatorsPath
            if (!nehmen(pfad)) continue
            putNextEntry(ZipEntry("$unter/$pfad")); f.inputStream().use { it.copyTo(this) }; closeEntry()
        }
    }

    private fun json(f: File) = try {
        if (f.isFile) JSONObject(f.readText()) else null
    } catch (_: JSONException) {
        null
    }

    private fun File.unterordner() = listFiles().orEmpty().filter { it.isDirectory }

    private fun File.verschieben(ziel: File) {
        checkNotNull(ziel.parentFile).mkdirs()
        if (!renameTo(ziel)) throw IOException("${ziel.name} konnte nicht angelegt werden")
    }

    private companion object {
        const val FORMAT = "moebelapp"
        val KENNUNG = Regex("[a-z0-9-]+")
        val ERLAUBT = Regex("sicherung\\.json|(raeume|moebel)/[a-z0-9-]+(/[A-Za-z0-9_-][A-Za-z0-9_.-]*){1,4}")
    }
}
