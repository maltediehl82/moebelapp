package app.moebelapp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MoebelSeiteTest {
    @get:Rule val regel = createComposeRule()

    /** Produktbild mit weißem Grund: Maße sind vorgeschätzt, ein bekanntes Maß zieht das andere nach. */
    @Test fun masseWerdenVorgeschaetzt() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val bild = File(ctx.cacheDir, "probe.png")
        Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE); Canvas(this).drawRect(300f, 100f, 700f, 900f, Paint().apply { color = 0xFF7A4A22.toInt() })
        }.let { b -> bild.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val ablage = Ablage(File(ctx.cacheDir, "probe-${System.nanoTime()}")); var id: String? = null
        regel.setContent { Gestaltung { MoebelSeite(ablage, {}, { id = it }, Uri.fromFile(bild)) } }
        regel.waitUntil(20_000) { regel.onAllNodes(hasText("200") and hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        val breite = ctx.getString(R.string.breite)
        regel.onNode(hasText(breite) and hasSetTextAction()).performScrollTo().performTextReplacement("80")
        regel.waitForIdle()
        regel.onNodeWithText(ctx.getString(R.string.speichern)).performScrollTo().performClick()
        regel.waitUntil(20_000) { id != null }
        val m = ablage.moebel().single()
        assertEquals(listOf("Schrank", 80, 60), listOf(m.name, m.breite, m.tiefe)); assertFalse(m.geschaetzt)
        assertTrue("Höhe folgt der Breite: ${m.hoehe}", m.hoehe in 156..164) // Der Rand wird auf etwa 1 % genau gefunden
    }
}
