package app.moebelapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val ablage = Ablage(File(filesDir, "daten"))
        setContent { Gestaltung { App(ablage) } }
    }
}

/** Wege durch die App als Text, damit sie einen Neustart des Prozesses überstehen: `art/kennung/möbel`. */
@Composable
private fun App(ablage: Ablage) {
    var weg by rememberSaveable { mutableStateOf("start") }
    var moebelReiter by rememberSaveable { mutableStateOf(false) }
    val teile = weg.split('/')
    val kennung = teile.getOrElse(1) { "" }
    val zurStartseite = { weg = "start" }

    when (teile[0]) {
        "raum" -> {
            BackHandler(onBack = zurStartseite)
            RaumSeite(ablage, kennung, zurueck = zurStartseite, betreten = { weg = "ansicht/$kennung" })
        }
        "ansicht" -> {
            val name = if (kennung.isEmpty()) stringResource(R.string.beispiel) else remember(kennung) { ablage.raum(kennung)?.name.orEmpty() }
            RaumAnsicht(
                ablage, kennung.ifEmpty { null }, name,
                einfuegen = teile.getOrNull(2), eingefuegt = { weg = "ansicht/$kennung" }, neuesMoebel = { weg = "moebel-fuer-raum/$kennung" },
            ) { weg = if (kennung.isEmpty()) "start" else "raum/$kennung" }
        }
        "neues-moebel" -> {
            BackHandler(onBack = zurStartseite)
            MoebelSeite(ablage, zurueck = zurStartseite, gespeichert = { zurStartseite() })
        }
        "moebel-fuer-raum" -> {
            val zumRaum = { weg = "ansicht/$kennung" }
            BackHandler(onBack = zumRaum)
            MoebelSeite(ablage, zurueck = zumRaum, gespeichert = { weg = "ansicht/$kennung/$it" })
        }
        else -> StartSeite(
            ablage, moebelReiter, { moebelReiter = it },
            beispiel = { weg = "ansicht" }, raum = { weg = "raum/$it" }, neuesMoebel = { weg = "neues-moebel" },
        )
    }
}
