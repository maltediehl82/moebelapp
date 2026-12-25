package app.moebelapp

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate

/**
 * Fragt, was gesichert wird, und öffnet dann den Speicherdialog von Android. Dort stehen der
 * Gerätespeicher und die Cloud-Dienste zur Wahl, die der Nutzer auf dem Handy eingerichtet hat.
 */
@Composable
fun SichernDialog(ablage: Ablage, vorgewaehlt: Set<String>?, schliessen: () -> Unit) {
    val ctx = LocalContext.current
    val umfang = rememberCoroutineScope()
    val beispiel = stringResource(R.string.beispiel)
    val raeume = remember { ablage.raeume() }
    val auswahlliste = remember { raeume.map { it.id to it.name } + (Ablage.BEISPIEL to beispiel) }
    var gewaehlt by rememberSaveable { mutableStateOf((vorgewaehlt ?: raeume.map { it.id }.toSet().ifEmpty { setOf(Ablage.BEISPIEL) }).toList()) }
    var mitAufnahmen by rememberSaveable { mutableStateOf(true) }
    var laeuft by remember { mutableStateOf(false) }
    val groesse = raeume.filter { it.id in gewaehlt }.sumOf { r -> r.aufnahmen.sumOf { it.length() } }

    val ort = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) umfang.launch {
            laeuft = true
            val ok = withContext(Dispatchers.IO + NonCancellable) { raeumeSichern(ctx, uri, gewaehlt, mitAufnahmen, beispiel) }
            laeuft = false
            Toast.makeText(ctx, if (ok) R.string.sichern_fertig else R.string.sichern_fehler, Toast.LENGTH_LONG).show()
            if (ok) schliessen()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!laeuft) schliessen() },
        title = { Text(stringResource(R.string.sichern_titel)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for ((id, name) in auswahlliste) Haken(name, id in gewaehlt) { gewaehlt = if (it) gewaehlt + id else gewaehlt - id }
                if (groesse > 0) {
                    HorizontalDivider()
                    Haken(stringResource(R.string.mit_aufnahmen, android.text.format.Formatter.formatShortFileSize(ctx, groesse)), mitAufnahmen) { mitAufnahmen = it }
                }
                Text(stringResource(R.string.sichern_text))
                if (laeuft) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton({
                try {
                    ort.launch("Moebelapp ${LocalDate.now()}.zip")
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(ctx, R.string.sichern_fehler, Toast.LENGTH_LONG).show()
                }
            }, enabled = gewaehlt.isNotEmpty() && !laeuft) { Text(stringResource(R.string.ort_waehlen)) }
        },
        dismissButton = { TextButton(schliessen, enabled = !laeuft) { Text(stringResource(R.string.abbrechen)) } },
    )
}

@Composable
private fun Haken(text: String, an: Boolean, wechseln: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(an, role = Role.Checkbox, onValueChange = wechseln),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Checkbox(an, null)
    Text(text)
}

/** Gibt eine Funktion zurück, die den Öffnen-Dialog von Android zeigt und die gewählte Sicherung einliest. */
@Composable
fun rememberLaden(status: (Boolean) -> Unit, geladen: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val umfang = rememberCoroutineScope()
    val oeffnen = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) umfang.launch {
            status(true)
            val meldung = withContext(Dispatchers.IO + NonCancellable) { raeumeLaden(ctx, uri) }
            status(false)
            Toast.makeText(ctx, meldung, Toast.LENGTH_LONG).show()
            geladen()
        }
    }
    return {
        try {
            // Manche Cloud-Dienste melden ZIP-Dateien unter anderem Namen.
            oeffnen.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(ctx, R.string.laden_fehler, Toast.LENGTH_LONG).show()
        }
    }
}

fun raeumeSichern(ctx: Context, uri: Uri, ids: Collection<String>, mitAufnahmen: Boolean, beispielName: String): Boolean = try {
    val szene = ctx.assets.open("viewer/demo/szene.json").use { it.readBytes() }
    // „wt“ kürzt eine vorhandene Datei, damit beim Überschreiben keine alten Reste bleiben.
    val ziel = ctx.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Kein Zugriff")
    ziel.use { Sicherung(File(ctx.filesDir, "daten")).schreiben(it, ids, mitAufnahmen, beispielName, szene) }
    true
} catch (_: IOException) {
    false
} catch (_: SecurityException) {
    false
}

fun raeumeLaden(ctx: Context, uri: Uri): String = try {
    val quelle = ctx.contentResolver.openInputStream(uri) ?: throw IOException("Kein Zugriff")
    val namen = quelle.use { Sicherung(File(ctx.filesDir, "daten")).lesen(it) }
    ctx.getString(R.string.laden_fertig, namen.joinToString(", "))
} catch (_: KeineSicherung) {
    ctx.getString(R.string.laden_fremd)
} catch (_: IOException) {
    ctx.getString(R.string.laden_fehler)
} catch (_: SecurityException) {
    ctx.getString(R.string.laden_fehler)
}
