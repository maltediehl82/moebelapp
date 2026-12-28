package app.moebelapp

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RaumSeite(ablage: Ablage, id: String, zurueck: () -> Unit, betreten: () -> Unit) {
    val ctx = LocalContext.current
    val umfang = rememberCoroutineScope()
    var raum by remember { mutableStateOf(ablage.raum(id)) }
    var kopiert by remember { mutableStateOf(false) }
    var loeschen by remember { mutableStateOf(false) }
    var sichern by rememberSaveable { mutableStateOf(false) }
    var neuUmwandeln by rememberSaveable { mutableStateOf(false) }
    val stand = Umwandler.stand?.takeIf { it.raum == id }; val laeuft = stand != null && stand.fehler == null
    val umwandeln = { Umwandler.starten(ctx, ablage, id) }
    var aufnahmeWeg by remember { mutableStateOf<File?>(null) }
    // Die Kamera-App kann unseren Prozess verdrängen, deshalb bleibt der Zielpfad gesichert.
    var ziel by rememberSaveable { mutableStateOf<String?>(null) }

    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) {
        // Manche Kamera-Apps melden Abbruch, obwohl das Video da ist. Es zählt, ob etwas in der Datei steht.
        ziel?.let { p -> File(p).takeIf { f -> f.length() == 0L }?.delete() }
        ziel = null; val vorher = raum?.aufnahmen?.size ?: 0; raum = ablage.raum(id)
        // Der erste Raum entsteht ohne weiteres Zutun. Ein fertiger wird nur auf Wunsch ersetzt.
        if (raum?.let { it.aufnahmen.size > vorher && !it.fertig } == true) umwandeln()
    }
    val auswahl = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isNotEmpty()) umfang.launch {
            kopiert = true
            val ok = withContext(Dispatchers.IO) { uris.map { kopieren(ctx, it, ablage, id) }.all { it } }
            kopiert = false; raum = ablage.raum(id)
            if (raum?.let { it.aufnahmen.isNotEmpty() && !it.fertig } == true) umwandeln()
            if (!ok) Toast.makeText(ctx, R.string.kopieren_fehler, Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(laeuft) { raum = ablage.raum(id) }
    val sicht = LocalView.current
    DisposableEffect(laeuft) { sicht.keepScreenOn = laeuft; onDispose { sicht.keepScreenOn = false } }
    val r = raum ?: run { LaunchedEffect(Unit) { zurueck() }; return }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(r.name) },
            navigationIcon = { IconButton(zurueck) { Icon(painterResource(R.drawable.ic_zurueck), stringResource(R.string.zurueck)) } },
            actions = {
                TextButton({ sichern = true }) { Text(stringResource(R.string.sichern)) }
                IconButton({ loeschen = true }) { Icon(painterResource(R.drawable.ic_loeschen), stringResource(R.string.loeschen)) }
            },
        )
    }) { rand ->
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp), Modifier.fillMaxSize().padding(rand), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (laeuft) Karte {
                        Text(stringResource(R.string.umwandlung_laeuft), style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator({ stand.anteil }, Modifier.fillMaxWidth())
                        Text(stringResource(schritt(stand.anteil), (stand.anteil * 100).toInt()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stringResource(R.string.umwandlung_offen_lassen), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton({ Umwandler.abbrechen() }) { Text(stringResource(R.string.abbrechen)) }
                    }
                    stand?.fehler?.let { f ->
                        Karte {
                            Text(stringResource(R.string.umwandlung_gescheitert), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(f))
                        }
                    }
                    val (luecken, ohne) = remember(r, laeuft) { if (r.fertig) ablage.maengel(id) else emptyList<Double>() to 0 }
                    if (!laeuft && (luecken.isNotEmpty() || ohne > 0)) Karte {
                        Text(stringResource(R.string.unvollstaendig), style = MaterialTheme.typography.titleMedium)
                        if (luecken.isNotEmpty()) Text(pluralStringResource(R.plurals.wand_fehlt, luecken.size, luecken.size, String.format(Locale.GERMANY, "%.1f", luecken.sum())))
                        if (ohne > 0) Text(pluralStringResource(R.plurals.bilder_ohne, ohne, ohne))
                    }
                    if (r.fertig) Button(betreten, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.raum_oeffnen)) }
                    Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.tipps_titel), style = MaterialTheme.typography.titleMedium)
                            for ((i, t) in listOf(R.string.tipp_1, R.string.tipp_2, R.string.tipp_3, R.string.tipp_4).withIndex()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("${i + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(stringResource(t))
                            }
                        }
                    }
                    Button({
                        val f = ablage.neueAufnahme(id, "mp4"); ziel = f.path
                        try {
                            kamera.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.dateien", f))
                        } catch (_: ActivityNotFoundException) {
                            ziel = null; Toast.makeText(ctx, R.string.keine_kamera, Toast.LENGTH_LONG).show()
                        }
                    }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.video_aufnehmen)) }
                    OutlinedButton(
                        { auswahl.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = !kopiert,
                    ) { Text(stringResource(R.string.auswaehlen)) }
                    if (kopiert) { Text(stringResource(R.string.wird_gespeichert)); LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if (r.aufnahmen.isNotEmpty()) {
                        Text(stringResource(R.string.aufnahmen), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
                        if (!laeuft) OutlinedButton({ if (r.fertig) neuUmwandeln = true else umwandeln() }, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = !kopiert) { Text(stringResource(if (r.fertig) R.string.neu_umwandeln else R.string.umwandeln)) }
                    }
                }
            }
            items(r.aufnahmen, key = { it.name }) { f ->
                Vorschau(f, Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = stringResource(R.string.loeschen)) { aufnahmeWeg = f })
            }
        }
    }
    if (sichern) SichernDialog(ablage, setOf(id)) { sichern = false }
    if (loeschen) LoeschDialog(stringResource(R.string.raum_loeschen_frage), { loeschen = false }) { if (laeuft) Umwandler.abbrechen(); ablage.raumLoeschen(id); zurueck() }
    if (neuUmwandeln) AlertDialog(
        onDismissRequest = { neuUmwandeln = false },
        title = { Text(stringResource(R.string.neu_umwandeln_frage)) }, text = { Text(stringResource(R.string.neu_umwandeln_text)) },
        confirmButton = { TextButton({ neuUmwandeln = false; umwandeln() }) { Text(stringResource(R.string.neu_umwandeln)) } },
        dismissButton = { TextButton({ neuUmwandeln = false }) { Text(stringResource(R.string.abbrechen)) } },
    )
    aufnahmeWeg?.let { f -> LoeschDialog(stringResource(R.string.aufnahme_loeschen_frage), { aufnahmeWeg = null }) { f.delete(); raum = ablage.raum(id); aufnahmeWeg = null } }
}

@Composable
private fun Karte(inhalt: @Composable () -> Unit) = Card(colors = CardDefaults.cardColors(MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { inhalt() }
}

private fun schritt(anteil: Float) = when {
    anteil < 0.2f -> R.string.schritt_bilder
    anteil < 0.48f -> R.string.schritt_erkennen
    anteil < 0.86f -> R.string.schritt_wege
    else -> R.string.schritt_flaechen
}

private fun kopieren(ctx: Context, uri: Uri, ablage: Ablage, raumId: String): Boolean {
    val typ = ctx.contentResolver.getType(uri).orEmpty()
    val ziel = ablage.neueAufnahme(raumId, MimeTypeMap.getSingleton().getExtensionFromMimeType(typ) ?: if (typ.startsWith("image/")) "jpg" else "mp4")
    return try {
        val quelle = ctx.contentResolver.openInputStream(uri) ?: return false
        quelle.use { q -> ziel.outputStream().use { q.copyTo(it) } }
        true
    } catch (_: IOException) {
        ziel.delete(); false
    } catch (_: SecurityException) {
        ziel.delete(); false
    }
}
