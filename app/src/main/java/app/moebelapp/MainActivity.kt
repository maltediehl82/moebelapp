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

/** Wege durch die App als Text, damit sie einen Neustart des Prozesses überstehen: `art/kennung`. */
@Composable
private fun App(ablage: Ablage) {
    var weg by rememberSaveable { mutableStateOf("start") }
    var moebelReiter by rememberSaveable { mutableStateOf(false) }
    val kennung = weg.substringAfter('/', "")
    val zurStartseite = { weg = "start" }

    when (weg.substringBefore('/')) {
        "raum" -> {
            BackHandler(onBack = zurStartseite)
            RaumSeite(ablage, kennung, zurueck = zurStartseite, betreten = { weg = "ansicht/$kennung" })
        }
        "ansicht" -> {
            val name = if (kennung.isEmpty()) stringResource(R.string.beispiel) else remember(kennung) { ablage.raum(kennung)?.name.orEmpty() }
            RaumAnsicht(ablage, kennung.ifEmpty { null }, name) { weg = if (kennung.isEmpty()) "start" else "raum/$kennung" }
        }
        "neues-moebel" -> {
            BackHandler(onBack = zurStartseite)
            MoebelSeite(ablage, zurueck = zurStartseite)
        }
        else -> StartSeite(
            ablage, moebelReiter, { moebelReiter = it },
            beispiel = { weg = "ansicht" }, raum = { weg = "raum/$it" }, neuesMoebel = { weg = "neues-moebel" },
        )
    }
}
