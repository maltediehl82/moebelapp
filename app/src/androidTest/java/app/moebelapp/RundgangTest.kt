package app.moebelapp

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.geometry.Offset
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

private const val LAGE = "[window.alt,window.__pruef?.def()?.raum.hoehe,location.href,document.readyState,document.getElementById('laden')?.textContent,!!window.MoebelApp,!!window.__pruef,navigator.userAgent,innerWidth+'x'+innerHeight].join(' | ')"

/** Geht auf einem echten Android durch die App und legt Bildschirmfotos ab. */
@RunWith(AndroidJUnit4::class)
class RundgangTest {
    @get:Rule val regel = createAndroidComposeRule<MainActivity>()
    private val instr = InstrumentationRegistry.getInstrumentation()

    private fun foto(name: String) {
        regel.waitForIdle(); Thread.sleep(1500)
        val ordner = File(instr.targetContext.getExternalFilesDir(null), "bilder").apply { mkdirs() }
        instr.uiAutomation.takeScreenshot()?.let { b -> File(ordner, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private fun suche(v: View): WebView? = v as? WebView ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { suche(g.getChildAt(it)) } }

    private fun js(code: String): String {
        val fertig = CountDownLatch(1); var ergebnis = "keine Antwort"
        instr.runOnMainSync { suche(regel.activity.window.decorView)?.evaluateJavascript(code) { ergebnis = it; fertig.countDown() } ?: run { ergebnis = "keine WebView"; fertig.countDown() } }
        fertig.await(20, TimeUnit.SECONDS); return ergebnis
    }

    private fun warte(code: String, sekunden: Int = 240) {
        val beginn = System.currentTimeMillis(); var meldung = beginn
        regel.waitForIdle() // Die Testuhr zeichnet die neue Seite sonst nicht.
        while (js(code) != "true") {
            val jetzt = System.currentTimeMillis()
            if (jetzt > meldung) { Log.i("Rundgang", "${(jetzt - beginn) / 1000} s: ${js(LAGE)}"); meldung = jetzt + 15_000 }
            assertTrue("Zeit abgelaufen: $code", jetzt < beginn + sekunden * 1000); Thread.sleep(500)
        }
        Log.i("Rundgang", "nach ${(System.currentTimeMillis() - beginn) / 1000} s erfüllt: $code")
    }

    @Test fun beispielwohnungUmraeumen() {
        val a = regel.activity
        val front = entzerren(
            Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF227755.toInt()) },
            listOf(Offset(.1f, .1f), Offset(.9f, .2f), Offset(.9f, .8f), Offset(.1f, .9f)), 90, 180,
        )
        assertEquals(700, front.width); assertEquals(0xFF227755.toInt(), front.getPixel(350, 700))
        Ablage(File(a.filesDir, "daten")).moebelAnlegen("Testschrank", 90, 180, 40, "#227755") { f -> f.outputStream().use { front.compress(Bitmap.CompressFormat.JPEG, 90, it) } }

        foto("1-start")
        regel.onNodeWithText(a.getString(R.string.beispiel)).performClick()
        warte("!!window.__pruef && !document.getElementById('laden')")
        foto("2-raum")
        js("__pruef.waehle(__pruef.teile.get('sessel'));document.getElementById('weg').click()")
        js("document.getElementById('neu').click()")
        foto("3-menue")
        assertEquals("Menü nicht ganz sichtbar", "true", js("(()=>{const r=document.getElementById('lager').getBoundingClientRect(),l=document.getElementById('liste').getBoundingClientRect();return r.top>=0&&r.bottom<=innerHeight+1&&l.height>innerHeight*0.5})()"))
        js("[...document.querySelectorAll('#liste button')].find(b=>b.textContent.includes('Sessel')&&b.textContent.includes('zurückholen')).click()")
        assertEquals("false", js("__pruef.teile.get('sessel').weg"))
        js("document.getElementById('wzu').click();document.getElementById('neu').click()")
        js("[...document.querySelectorAll('#liste button')].find(b=>b.textContent.includes('Testschrank')).click()")
        warte("[...__pruef.teile.values()].some(t=>t.extra&&!!t.g.children.find(k=>k.material&&k.material.map&&k.material.map.image&&k.material.map.image.width===700))", 30)
        foto("3-schrank")
        assertTrue(File(a.filesDir, "daten/raeume/beispiel/anordnung.json").readText().contains("Testschrank"))
        js("document.getElementById('wzu').click();document.getElementById('massstab').click()")
        foto("4-aufmass")
        js("window.alt=1;const e=document.getElementById('alaenge');e.value='1,1';e.dispatchEvent(new Event('input'));document.getElementById('aok').click()")
        warte("!window.alt && !!window.__pruef && !document.getElementById('laden') && Math.abs(__pruef.def().raum.hoehe-2.86)<0.01")
        assertEquals("0.9", js("[...__pruef.teile.values()].find(t=>t.extra).b"))

        js("document.getElementById('neu').click()")
        js("[...document.querySelectorAll('#liste button')].find(b=>b.textContent.includes('aus einem Bild')).click()")
        regel.waitUntil(10_000) { regel.onAllNodes(hasText(a.getString(R.string.foto_auswaehlen))).fetchSemanticsNodes().isNotEmpty() }
        regel.onNodeWithContentDescription(a.getString(R.string.zurueck)).performClick()
        warte("!!window.__pruef && !document.getElementById('laden')")
        js("document.getElementById('zurueck').click()")
        regel.waitUntil(10_000) { regel.onAllNodes(hasContentDescription(a.getString(R.string.neuer_raum))).fetchSemanticsNodes().isNotEmpty() }

        // Umgeräumte Beispielwohnung sichern, wieder laden und als eigenen Raum betreten
        regel.onNodeWithText(a.getString(R.string.sichern)).performClick()
        foto("6-sichern")
        regel.onNodeWithText(a.getString(R.string.abbrechen)).performClick()
        val datei = Uri.fromFile(File(a.cacheDir, "sicherung.zip"))
        assertTrue(raeumeSichern(a, datei, listOf(Ablage.BEISPIEL), true, "Kopie"))
        assertEquals(a.getString(R.string.laden_fertig, "Kopie"), raeumeLaden(a, datei))
        val kopie = Ablage(File(a.filesDir, "daten")).raeume().single()
        regel.activityRule.scenario.recreate()
        regel.onNode(hasText("Kopie")).performScrollTo().performClick()
        regel.onNodeWithText(a.getString(R.string.raum_oeffnen)).performClick()
        warte("!!window.__pruef && !document.getElementById('laden') && [...__pruef.teile.values()].some(t=>t.extra&&!t.weg)")
        assertTrue(kopie.fertig)
        js("document.getElementById('zurueck').click()")
        regel.waitUntil(10_000) { regel.onAllNodes(hasText(a.getString(R.string.raum_oeffnen))).fetchSemanticsNodes().isNotEmpty() }
        regel.onNodeWithContentDescription(a.getString(R.string.zurueck)).performClick()

        // Raum mit Fotooberflächen: Bild im GLB-Modell und Bild auf dem Boden
        val paket = File(a.cacheDir, "testraum.zip")
        instr.context.assets.open("testraum.zip").use { q -> paket.outputStream().use { q.copyTo(it) } }
        assertEquals(a.getString(R.string.laden_fertig, "Testraum"), raeumeLaden(a, Uri.fromFile(paket)))
        regel.activityRule.scenario.recreate()
        regel.onNode(hasText("Testraum")).performScrollTo().performClick()
        regel.onNodeWithText(a.getString(R.string.raum_oeffnen)).performClick()
        warte("!!window.__pruef && !document.getElementById('laden') && (()=>{const b=[];__pruef.szene.traverse(o=>{const i=o.material&&o.material.map&&o.material.map.image;if(i&&i.width===96)b.push(1)});return b.length>=2})()")
        js("__pruef.waehle(__pruef.teile.get('truhe'));document.getElementById('massauf').click();document.getElementById('mb').value='150';document.getElementById('mok').click()")
        assertEquals("1.5", js("__pruef.teile.get('truhe').b"))
        assertTrue(File(a.filesDir, "daten/raeume/testraum/anordnung.json").readText().contains("\"m\":[1.5"))
        js("document.getElementById('zurueck').click()")
        regel.waitUntil(10_000) { regel.onAllNodes(hasText(a.getString(R.string.raum_oeffnen))).fetchSemanticsNodes().isNotEmpty() }
        regel.onNodeWithContentDescription(a.getString(R.string.zurueck)).performClick()

        regel.onNodeWithContentDescription(a.getString(R.string.neuer_raum)).performClick()
        regel.onNodeWithText(a.getString(R.string.anlegen)).performClick()
        foto("5-aufnahme")
        regel.onNodeWithText(a.getString(R.string.video_aufnehmen)).assertExists()
    }
}
