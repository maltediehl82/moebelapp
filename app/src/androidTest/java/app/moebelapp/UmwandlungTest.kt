package app.moebelapp

import android.graphics.Bitmap
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Wandelt ein gerendertes Video der Beispielwohnung auf dem Gerät um, mit denselben Netzen wie beim Nutzer. */
@RunWith(AndroidJUnit4::class)
class UmwandlungTest {
    private val instr = InstrumentationRegistry.getInstrumentation(); private val ctx = instr.targetContext

    private fun warte(id: String): Umwandlungsstand? {
        val ende = System.currentTimeMillis() + 15 * 60_000; var zuletzt = -1
        while (Umwandler.laeuft(id)) {
            val p = ((Umwandler.stand?.anteil ?: 0f) * 10).toInt(); if (p != zuletzt) { Log.i("Rundgang", "Umwandlung ${p * 10} %"); zuletzt = p }
            assertTrue("Umwandlung dauert zu lange", System.currentTimeMillis() < ende); Thread.sleep(500)
        }
        return Umwandler.stand
    }

    @Test fun videoWirdZumRaum() {
        val ablage = Ablage(File(ctx.cacheDir, "umwandlung-${System.nanoTime()}")); val r = ablage.raumAnlegen("Probe")
        instr.context.assets.open("testvideo.mp4").use { q -> ablage.neueAufnahme(r.id, "mp4").outputStream().use { q.copyTo(it) } }
        val beginn = System.currentTimeMillis(); Umwandler.starten(ctx, ablage, r.id)
        assertNull(warte(r.id)); Log.i("Rundgang", "Umwandlung fertig nach ${(System.currentTimeMillis() - beginn) / 1000} s")
        val s = JSONObject(File(ctx.cacheDir, "x").parentFile!!.walk().first { it.name == "szene.json" && r.id in it.path }.readText())
        val u = s.getJSONObject("raum").getJSONArray("umriss"); val x = (0 until u.length()).map { u.getJSONArray(it).getDouble(0) }; val z = (0 until u.length()).map { u.getJSONArray(it).getDouble(1) }
        val seiten = listOf(x.max() - x.min(), z.max() - z.min()).sorted(); Log.i("Rundgang", "Umriss $u, ${s.getJSONArray("gegenstaende").length()} Gegenstände, Mängel ${ablage.maengel(r.id)}")
        // Die Beispielwohnung ist 7,4 × 5,6 m groß; der vorläufige Maßstab darf etwas abweichen, das Verhältnis nicht.
        assertTrue("Seiten $seiten", seiten[1] / seiten[0] in 1.1..1.5 && seiten[1] in 5.5..9.0); assertTrue(s.getJSONArray("gegenstaende").length() >= 6)
        assertEquals("offen", s.getString("massstab")); assertTrue(s.getJSONObject("raum").getJSONArray("wandbilder").length() >= 3)
    }

    @Test fun einzelnesFotoWirdVerstaendlichAbgelehnt() {
        val ablage = Ablage(File(ctx.cacheDir, "foto-${System.nanoTime()}")); val r = ablage.raumAnlegen("Probe")
        ablage.neueAufnahme(r.id, "jpg").outputStream().use { Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        Umwandler.starten(ctx, ablage, r.id); assertEquals(R.string.zu_wenig_bilder, warte(r.id)?.fehler); Umwandler.meldungWeg()
    }
}
