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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RaumSeite(ablage: Ablage, id: String, zurueck: () -> Unit, betreten: () -> Unit) {
    val ctx = LocalContext.current
    val umfang = rememberCoroutineScope()
    var raum by remember { mutableStateOf(ablage.raum(id)) }
    var kopiert by remember { mutableStateOf(false) }
    var loeschen by remember { mutableStateOf(false) }
    var sichern by rememberSaveable { mutableStateOf(false) }
    var aufnahmeWeg by remember { mutableStateOf<File?>(null) }
    // Die Kamera-App kann unseren Prozess verdrängen, deshalb bleibt der Zielpfad gesichert.
    var ziel by rememberSaveable { mutableStateOf<String?>(null) }

    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) {
        // Manche Kamera-Apps melden Abbruch, obwohl das Video da ist. Es zählt, ob etwas in der Datei steht.
        ziel?.let { p -> File(p).takeIf { f -> f.length() == 0L }?.delete() }
        ziel = null; raum = ablage.raum(id)
    }
    val auswahl = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isNotEmpty()) umfang.launch {
            kopiert = true
            val ok = withContext(Dispatchers.IO) { uris.map { kopieren(ctx, it, ablage, id) }.all { it } }
            kopiert = false; raum = ablage.raum(id)
            if (!ok) Toast.makeText(ctx, R.string.kopieren_fehler, Toast.LENGTH_LONG).show()
        }
    }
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
                        if (!r.fertig) Text(stringResource(R.string.stand_wartet), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(r.aufnahmen, key = { it.name }) { f ->
                Vorschau(f, Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = stringResource(R.string.loeschen)) { aufnahmeWeg = f })
            }
        }
    }
    if (sichern) SichernDialog(ablage, setOf(id)) { sichern = false }
    if (loeschen) LoeschDialog(stringResource(R.string.raum_loeschen_frage), { loeschen = false }) { ablage.raumLoeschen(id); zurueck() }
    aufnahmeWeg?.let { f -> LoeschDialog(stringResource(R.string.aufnahme_loeschen_frage), { aufnahmeWeg = null }) { f.delete(); raum = ablage.raum(id); aufnahmeWeg = null } }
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
