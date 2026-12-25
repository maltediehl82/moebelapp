package app.moebelapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class SchaetzungTest {
    /** Fotografiert ein Rechteck b × h aus Entfernung 3, um [quer] und [hoch] gedreht. */
    private fun foto(b: Double, h: Double, quer: Double, hoch: Double, f: Double = 1600.0) =
        listOf(-1 to -1, 1 to -1, 1 to 1, -1 to 1).map { (i, j) ->
            val x = i * b / 2; val y = j * h / 2
            val x1 = x * cos(quer); val z1 = x * sin(quer)
            val y2 = y * cos(hoch) - z1 * sin(hoch); val z2 = y * sin(hoch) + z1 * cos(hoch) + 3
            Punkt(1000 + f * x1 / z2, 750 + f * y2 / z2)
        }

    @Test fun `Seitenverhältnis stimmt gerade und schräg`() {
        for ((q, h) in listOf(0.0 to 0.0, 0.6 to 0.0, 0.5 to 0.3, -0.7 to 0.2))
            assertEquals("Winkel $q $h", 0.5, seitenverhaeltnis(foto(0.8, 1.6, q, h), 2000, 1500), 0.01)
    }

    @Test fun `Art aus Name oder Form`() {
        assertEquals(MoebelArt.TISCH, artRaten("Couchtisch Eiche", 2.0))
        assertEquals(MoebelArt.KOMMODE, artRaten("Nachttisch", 1.0))
        assertEquals(MoebelArt.SCHRANK, artRaten("", 0.5))
        assertEquals(MoebelArt.SOFA, artRaten("", 2.5))
    }

    @Test fun `Schätzung bleibt üblich und hält das Seitenverhältnis`() {
        assertEquals(Masse(100, 200, 60), masseSchaetzen(MoebelArt.SCHRANK, 0.5))
        for (a in MoebelArt.entries) for (v in listOf(0.1, 0.5, 1.0, 2.5, 8.0)) assertTrue("$a $v", masseSchaetzen(a, v).hoehe in a.hoehen)
    }

    @Test fun `Ein bekanntes Maß zieht das andere nach`() {
        assertEquals(Masse(80, 160, 60), masseSchaetzen(MoebelArt.SCHRANK, 0.5, breite = 80))
        assertEquals(Masse(110, 220, 60), masseSchaetzen(MoebelArt.SCHRANK, 0.5, hoehe = 220))
        assertEquals(Masse(80, 202, 60), masseSchaetzen(MoebelArt.SCHRANK, 0.5, 80, 202))
    }

    @Test fun `Möbel vor weißem Grund wird gefunden, vor unruhigem nicht`() {
        val p = IntArray(100 * 100) { i -> if (i % 100 in 30..59 && i / 100 in 20..89) 0x704020 else 0xFFFFFF }
        p[205] = 0 // Störpunkt
        val r = checkNotNull(umriss(p, 100, 100))
        listOf(.3f, .2f, .6f, .9f).forEachIndexed { i, w -> assertEquals(w, r[i], 0.001f) }
        assertNull(umriss(IntArray(100 * 100) { it * 7919 }, 100, 100))
        assertNull(umriss(IntArray(100 * 100) { 0xFFFFFF }, 100, 100))
    }
}
