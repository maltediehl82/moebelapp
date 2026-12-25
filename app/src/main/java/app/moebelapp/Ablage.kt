package app.moebelapp

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

data class Raum(val id: String, val name: String, val angelegt: Long, val aufnahmen: List<File>, val fertig: Boolean)

data class Moebel(val id: String, val name: String, val breite: Int, val hoehe: Int, val tiefe: Int, val farbe: String, val bild: File, val geschaetzt: Boolean = false)

/**
 * Alle Daten liegen als Dateien im privaten Speicher der App:
 *
 *     raeume/<id>/raum.json, aufnahmen/…, szene/szene.json, anordnung.json
 *     moebel/<id>/moebel.json, bild.jpg
 */
class Ablage(private val wurzel: File) {
    private val raeume get() = File(wurzel, "raeume")
    private val moebel get() = File(wurzel, "moebel")

    fun raeume(): List<Raum> = raeume.unterordner().mapNotNull { raum(it.name) }.sortedByDescending { it.angelegt }

    fun raum(id: String): Raum? {
        val ordner = raumOrdner(id)
        val j = File(ordner, "raum.json").lesen() ?: return null
        val aufnahmen = File(ordner, "aufnahmen").listFiles().orEmpty().filter { it.isFile && it.length() > 0 }.sortedBy { it.name }
        return Raum(id, j.optString("name"), j.optLong("angelegt"), aufnahmen, File(ordner, "szene/szene.json").isFile)
    }

    fun raumAnlegen(name: String, jetzt: Long = System.currentTimeMillis()): Raum {
        val id = neueId()
        File(raumOrdner(id), "raum.json").sichern(JSONObject().put("name", name.trim()).put("angelegt", jetzt).toString())
        return checkNotNull(raum(id))
    }

    fun raumLoeschen(id: String) = raumOrdner(id).deleteRecursively()

    /** Zieldatei für eine neue Aufnahme. Der Zeitstempel im Namen hält die Reihenfolge fest. */
    fun neueAufnahme(raumId: String, endung: String, jetzt: Long = System.currentTimeMillis()): File {
        val ordner = File(raumOrdner(raumId), "aufnahmen").apply { mkdirs() }
        return File(ordner, "$jetzt-${neueId().take(6)}.$endung")
    }

    fun anordnung(raumId: String): JSONObject? = File(raumOrdner(raumId), "anordnung.json").lesen()

    fun anordnungSichern(raumId: String, json: String) = File(raumOrdner(raumId), "anordnung.json").sichern(json)

    fun moebel(): List<Moebel> = moebel.unterordner().mapNotNull { ordner ->
        val j = File(ordner, "moebel.json").lesen() ?: return@mapNotNull null
        Moebel(ordner.name, j.optString("name"), j.optInt("breite"), j.optInt("hoehe"), j.optInt("tiefe"), j.optString("farbe", "#B7B2A8"), File(ordner, "bild.jpg"), j.optBoolean("geschaetzt"))
    }.sortedBy { it.name.lowercase() }

    fun moebelAnlegen(name: String, breite: Int, hoehe: Int, tiefe: Int, farbe: String, geschaetzt: Boolean = false, bildSchreiben: (File) -> Unit): String {
        val id = neueId()
        val ordner = File(moebel, id).apply { mkdirs() }
        bildSchreiben(File(ordner, "bild.jpg"))
        val j = JSONObject().put("name", name.trim()).put("breite", breite).put("hoehe", hoehe).put("tiefe", tiefe).put("farbe", farbe).put("geschaetzt", geschaetzt)
        File(ordner, "moebel.json").sichern(j.toString())
        return id
    }

    fun moebelLoeschen(id: String) = File(moebel, geprueft(id)).deleteRecursively()

    /** Startauftrag für die Raumansicht. [raumId] `null` steht für die Beispielwohnung, [einfuegen] für ein Möbel, das gleich in den Raum soll. */
    fun auftrag(raumId: String?, name: String, basis: String, einfuegen: String? = null): String {
        val liste = JSONArray()
        for (m in moebel()) liste.put(
            JSONObject().put("id", m.id).put("name", m.name).put("farbe", m.farbe).put("geschaetzt", m.geschaetzt).put("bild", "$basis/daten/moebel/${m.id}/bild.jpg")
                .put("masse", JSONArray(listOf(m.breite / 100.0, m.hoehe / 100.0, m.tiefe / 100.0))),
        )
        return JSONObject()
            .put("szene", if (raumId == null) "demo/szene.json" else "$basis/daten/raeume/${geprueft(raumId)}/szene/szene.json")
            .put("name", name)
            .put("anordnung", anordnung(raumId ?: BEISPIEL) ?: JSONObject.NULL)
            .put("moebel", liste)
            .put("einfuegen", einfuegen ?: JSONObject.NULL)
            .toString()
    }

    private fun raumOrdner(id: String) = File(raeume, geprueft(id))

    private fun geprueft(id: String): String {
        require(id.matches(Regex("[a-z0-9-]+"))) { "Ungültige Kennung" }
        return id
    }

    private fun neueId() = UUID.randomUUID().toString()

    private fun File.unterordner() = listFiles().orEmpty().filter { it.isDirectory }

    private fun File.lesen(): JSONObject? = try {
        if (isFile) JSONObject(readText()) else null
    } catch (_: JSONException) {
        null
    } catch (_: IOException) {
        null
    }

    /** Erst daneben schreiben, dann umbenennen: Ein Absturz hinterlässt keine halbe Datei. */
    private fun File.sichern(text: String) {
        checkNotNull(parentFile).mkdirs()
        val neu = File(parentFile, "$name.neu")
        neu.writeText(text)
        if (!neu.renameTo(this)) throw IOException("$name konnte nicht gespeichert werden")
    }

    companion object {
        const val BEISPIEL = "beispiel"
    }
}

/** Liest eine Maßangabe in Zentimetern, auch mit Komma. Ungültiges ergibt `null`. */
fun zentimeter(text: String): Int? =
    text.trim().replace(',', '.').toDoubleOrNull()?.let { Math.round(it).toInt() }?.takeIf { it in 1..600 }
