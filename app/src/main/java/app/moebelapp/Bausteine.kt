package app.moebelapp

import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Kleines Vorschaubild für Foto oder Video. */
@Composable
fun Vorschau(datei: File, modifier: Modifier = Modifier) {
    val bild by produceState<Bitmap?>(null, datei) {
        value = withContext(Dispatchers.IO) {
            try {
                if (datei.istVideo) ThumbnailUtils.createVideoThumbnail(datei, Size(512, 512), null) else ThumbnailUtils.createImageThumbnail(datei, Size(512, 512), null)
            } catch (_: IOException) {
                null
            }
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        bild?.let { Image(it.asImageBitmap(), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
    }
}

val File.istVideo get() = extension.lowercase() !in setOf("jpg", "jpeg", "png", "webp", "heic", "heif")

@Composable
fun LoeschDialog(frage: String, schliessen: () -> Unit, loeschen: () -> Unit) = AlertDialog(
    onDismissRequest = schliessen,
    title = { Text(frage) },
    text = { Text(stringResource(R.string.endgueltig)) },
    confirmButton = { TextButton(loeschen) { Text(stringResource(R.string.loeschen), color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(schliessen) { Text(stringResource(R.string.abbrechen)) } },
)

@Composable
fun NameDialog(schliessen: () -> Unit, anlegen: (String) -> Unit) {
    val vorschlag = stringResource(R.string.raum_vorschlag)
    var name by rememberSaveable { mutableStateOf(vorschlag) }
    AlertDialog(
        onDismissRequest = schliessen,
        title = { Text(stringResource(R.string.neuer_raum)) },
        text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.raum_name)) }, singleLine = true) },
        confirmButton = { TextButton({ anlegen(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.anlegen)) } },
        dismissButton = { TextButton(schliessen) { Text(stringResource(R.string.abbrechen)) } },
    )
}
