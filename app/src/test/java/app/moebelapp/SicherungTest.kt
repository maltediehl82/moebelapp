package app.moebelapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SicherungTest {
    @get:Rule val ordner = TemporaryFolder()
    private val alt by lazy { ordner.newFolder("alt") }
    private val neu by lazy { ordner.newFolder("neu") }

    private fun packen(ids: List<String>, aufnahmen: Boolean = true) =
        ByteArrayOutputStream().also { Sicherung(alt).schreiben(it, ids, aufnahmen, "Beispiel", "{}".toByteArray()) }.toByteArray()

    @Test fun `Mehrere Räume samt Möbeln wandern auf ein neues Handy`() {
        val a = Ablage(alt); val bad = a.raumAnlegen("Bad"); val flur = a.raumAnlegen("Flur"); a.raumAnlegen("Bleibt hier")
        a.neueAufnahme(bad.id, "mp4").writeText("film")
        val schrank = a.moebelAnlegen("Schrank", 90, 200, 45, "#112233", true) { it.writeText("bild") }
        a.moebelAnlegen("Unbenutzt", 10, 10, 10, "#112233") { it.writeText("bild") }
        a.anordnungSichern(bad.id, """{"bild":"https://x/daten/moebel/$schrank/bild.jpg"}""")
        val namen = Sicherung(neu).lesen(packen(listOf(bad.id, flur.id)).inputStream())
        assertEquals(setOf("Bad", "Flur"), namen.toSet())
        val n = Ablage(neu)
        assertEquals("film", n.raum(bad.id)!!.aufnahmen.single().readText())
        assertEquals(schrank, n.moebel().single().id); assertTrue(n.moebel().single().geschaetzt)
        assertTrue(n.anordnung(bad.id)!!.getString("bild").contains(schrank))
    }

    @Test fun `Vorhandenes wird nie überschrieben`() {
        val a = Ablage(alt); val r = a.raumAnlegen("Bad"); a.anordnungSichern(r.id, """{"v":1}""")
        val datei = packen(listOf(r.id)); a.anordnungSichern(r.id, """{"v":2}""")
        assertEquals(listOf("Bad (2)"), Sicherung(alt).lesen(datei.inputStream()))
        assertEquals(2, a.anordnung(r.id)!!.getInt("v"))
        assertEquals(1, a.anordnung(a.raeume().single { it.name == "Bad (2)" }.id)!!.getInt("v"))
    }

    @Test fun `Aufnahmen bleiben auf Wunsch draußen`() {
        val a = Ablage(alt); val r = a.raumAnlegen("Bad"); a.neueAufnahme(r.id, "mp4").writeText("film")
        Sicherung(neu).lesen(packen(listOf(r.id), false).inputStream())
        assertTrue(Ablage(neu).raum(r.id)!!.aufnahmen.isEmpty())
    }

    @Test fun `Beispielwohnung wird beim Laden ein eigener Raum`() {
        Ablage(alt).anordnungSichern(Ablage.BEISPIEL, """{"v":1}""")
        Sicherung(neu).lesen(packen(listOf(Ablage.BEISPIEL)).inputStream())
        val r = Ablage(neu).raeume().single(); assertTrue(r.fertig); assertEquals("Beispiel", r.name)
    }

    @Test fun `Fremde und gefährliche Dateien werden abgelehnt`() {
        val boese = ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { it.putNextEntry(ZipEntry("raeume/x/../../../boese")); it.write(1) } }.toByteArray()
        val leer = ByteArrayOutputStream().also { b -> ZipOutputStream(b).use { it.putNextEntry(ZipEntry("sicherung.json")); it.write("{}".toByteArray()) } }.toByteArray()
        for (b in listOf(boese, leer, "kein zip".toByteArray())) assertThrows(KeineSicherung::class.java) { Sicherung(neu).lesen(b.inputStream()) }
        assertFalse(File(ordner.root, "boese").exists()); assertTrue(neu.listFiles()!!.isEmpty())
    }
}
