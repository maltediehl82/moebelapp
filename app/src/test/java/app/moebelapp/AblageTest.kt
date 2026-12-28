package app.moebelapp

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AblageTest {
    @get:Rule val ordner = TemporaryFolder()
    private val ablage by lazy { Ablage(ordner.root) }

    @Test fun `Raum mit Aufnahmen wird wiedergefunden`() {
        val r = ablage.raumAnlegen("  Wohnzimmer ", jetzt = 5)
        ablage.neueAufnahme(r.id, "mp4", jetzt = 2).writeText("b")
        ablage.neueAufnahme(r.id, "jpg", jetzt = 1).writeText("a")
        ablage.neueAufnahme(r.id, "mp4", jetzt = 3).createNewFile() // abgebrochene Aufnahme
        val neu = ablage.raeume().single()
        assertEquals("Wohnzimmer", neu.name)
        assertEquals(listOf("jpg", "mp4"), neu.aufnahmen.map { it.extension })
        assertFalse(neu.fertig)
        ablage.raumLoeschen(r.id)
        assertTrue(ablage.raeume().isEmpty())
    }

    @Test fun `Auftrag enthält Möbel in Metern und die letzte Anordnung`() {
        val r = ablage.raumAnlegen("Bad")
        val id = ablage.moebelAnlegen("Schrank", 90, 200, 45, "#112233") { it.writeText("bild") }
        ablage.anordnungSichern(r.id, """{"version":1}""")
        val j = JSONObject(ablage.auftrag(r.id, "Bad", "https://x"))
        val m = j.getJSONArray("moebel").getJSONObject(0)
        assertTrue(j.isNull("einfuegen"))
        assertEquals(id, m.getString("id"))
        assertEquals(id, JSONObject(ablage.auftrag(r.id, "Bad", "https://x", id)).getString("einfuegen"))
        assertEquals(0.9, m.getJSONArray("masse").getDouble(0), 1e-9)
        assertEquals(1, j.getJSONObject("anordnung").getInt("version"))
        assertEquals("https://x/daten/raeume/${r.id}/szene/szene.json", j.getString("szene"))
        assertTrue(JSONObject(ablage.auftrag(null, "Beispiel", "https://x")).isNull("anordnung"))
    }

    @Test fun `Neue Umwandlung ersetzt den Raum erst bei Erfolg und behält eigene Möbel`() {
        val r = ablage.raumAnlegen("Flur"); assertThrows(java.io.IOException::class.java) { ablage.szeneUebernehmen(r.id) }
        val luecke = """{"version":1,"hinweise":[{"art":"wand","wand":1,"von":1,"bis":2.5},{"art":"bilder","anzahl":3}]}"""
        File(ablage.baustelle(r.id), "szene.json").writeText(luecke); ablage.szeneUebernehmen(r.id)
        assertTrue(ablage.raum(r.id)!!.fertig); assertEquals(listOf(1.5) to 3, ablage.maengel(r.id))
        ablage.anordnungSichern(r.id, """{"version":1,"massstab":{"faktor":2},"raum":{"luecken":[]},"teile":{"sofa1":{"x":1},"neu-1":{"x":2,"d":{"name":"Schrank"}}}}""")
        assertEquals(emptyList<Double>() to 3, ablage.maengel(r.id))
        ablage.baustelle(r.id); assertThrows(java.io.IOException::class.java) { ablage.szeneUebernehmen(r.id) }
        assertTrue(ablage.raum(r.id)!!.fertig)
        File(ablage.baustelle(r.id), "szene.json").writeText("""{"version":1,"hinweise":[]}"""); ablage.szeneUebernehmen(r.id)
        val a = ablage.anordnung(r.id)!!; assertEquals(setOf("neu-1"), a.getJSONObject("teile").keys().asSequence().toSet()); assertFalse(a.has("massstab")); assertFalse(a.has("raum"))
        assertEquals(emptyList<Double>() to 0, ablage.maengel(r.id))
    }

    @Test fun `Beschädigte Dateien werden übergangen`() {
        File(ordner.root, "raeume/kaputt").mkdirs()
        File(ordner.root, "raeume/kaputt/raum.json").writeText("{halb")
        assertTrue(ablage.raeume().isEmpty())
    }

    @Test fun `Kennungen können den Ordner nicht verlassen`() {
        assertThrows(IllegalArgumentException::class.java) { ablage.raumLoeschen("../moebel") }
    }

    @Test fun `Maße in Zentimetern`() {
        assertEquals(121, zentimeter(" 120,6 "))
        assertNull(zentimeter("0"))
        assertNull(zentimeter("9999"))
        assertNull(zentimeter("breit"))
    }
}
