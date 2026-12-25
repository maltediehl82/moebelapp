package app.moebelapp

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoebelSeite(ablage: Ablage, zurueck: () -> Unit, gespeichert: (String) -> Unit, start: Uri? = null) {
    val ctx = LocalContext.current
    val umfang = rememberCoroutineScope()
    val neu = remember { File(ctx.cacheDir, "neu/moebel.jpg") }
    var quelle by rememberSaveable { mutableStateOf(start) }
    var lauf by rememberSaveable { mutableStateOf(0) }
    var bild by remember { mutableStateOf<Bitmap?>(null) }
    val ecken = remember { mutableStateListOf(Offset(.12f, .12f), Offset(.88f, .12f), Offset(.88f, .88f), Offset(.12f, .88f)) }
    // `null` heißt: noch nichts eingetragen, die Schätzung gilt.
    var eigenerName by rememberSaveable { mutableStateOf<String?>(null) }
    var eigeneArt by rememberSaveable { mutableStateOf<MoebelArt?>(null) }
    var eigenB by rememberSaveable { mutableStateOf<String?>(null) }
    var eigenH by rememberSaveable { mutableStateOf<String?>(null) }
    var eigenT by rememberSaveable { mutableStateOf<String?>(null) }
    var speichert by remember { mutableStateOf(false) }

    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { if (neu.length() > 0) { quelle = Uri.fromFile(neu); lauf++ } }
    val auswahl = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) { quelle = it; lauf++ } }
    LaunchedEffect(quelle, lauf) {
        val q = quelle ?: return@LaunchedEffect
        val neuesBild = withContext(Dispatchers.IO) { laden(ctx, q) }
        val rand = neuesBild?.let { withContext(Dispatchers.Default) { umrissFinden(it) } }
        if (rand != null) for ((i, p) in listOf(Offset(rand[0], rand[1]), Offset(rand[2], rand[1]), Offset(rand[2], rand[3]), Offset(rand[0], rand[3])).withIndex()) ecken[i] = p
        bild = neuesBild
        if (neuesBild == null) { quelle = null; Toast.makeText(ctx, R.string.bild_fehler, Toast.LENGTH_LONG).show() }
    }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(stringResource(R.string.neues_moebel)) },
            navigationIcon = { IconButton(zurueck) { Icon(painterResource(R.drawable.ic_zurueck), stringResource(R.string.zurueck)) } },
        )
    }) { rand ->
        Column(
            Modifier.fillMaxSize().padding(rand).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val foto = bild
            if (foto != null) {
                Text(stringResource(R.string.ecken_text))
                EckenWaehler(foto, ecken, Modifier.align(Alignment.CenterHorizontally))
            } else Text(stringResource(R.string.keine_moebel), color = MaterialTheme.colorScheme.onSurfaceVariant)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({
                    neu.parentFile?.mkdirs(); neu.delete()
                    try {
                        kamera.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.dateien", neu))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(ctx, R.string.keine_kamera, Toast.LENGTH_LONG).show()
                    }
                }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.foto_aufnehmen)) }
                OutlinedButton({ auswahl.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.foto_auswaehlen)) }
            }
            if (foto != null) {
                val verhaeltnis = seitenverhaeltnis(ecken.map { Punkt((it.x * foto.width).toDouble(), (it.y * foto.height).toDouble()) }, foto.width, foto.height)
                val art = eigeneArt ?: artRaten(eigenerName.orEmpty(), verhaeltnis)
                val masse = masseSchaetzen(art, verhaeltnis, eigenB?.let(::zentimeter), eigenH?.let(::zentimeter))
                val name = eigenerName ?: art.titel
                val b = eigenB ?: "${masse.breite}"; val h = eigenH ?: "${masse.hoehe}"; val t = eigenT ?: "${masse.tiefe}"

                Text(stringResource(R.string.art_titel), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (a in MoebelArt.entries) FilterChip(a == art, { eigeneArt = a }, { Text(a.titel) })
                }
                OutlinedTextField(name, { eigenerName = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.moebel_name)) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mass(b, eigenB == null, { eigenB = it }, R.string.breite, Modifier.weight(1f))
                    Mass(h, eigenH == null, { eigenH = it }, R.string.hoehe, Modifier.weight(1f))
                    Mass(t, eigenT == null, { eigenT = it }, R.string.tiefe, Modifier.weight(1f))
                }
                Text(stringResource(R.string.schaetzung_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val breite = zentimeter(b); val hoehe = zentimeter(h); val tiefe = zentimeter(t)
                Button(
                    {
                        if (breite != null && hoehe != null && tiefe != null) umfang.launch {
                            speichert = true
                            val punkte = ecken.toList()
                            val id = withContext(Dispatchers.IO) {
                                try {
                                    val front = entzerren(foto, punkte, breite, hoehe)
                                    ablage.moebelAnlegen(name, breite, hoehe, tiefe, mittlereFarbe(front), geschaetzt = eigenB == null && eigenH == null) { f -> f.outputStream().use { front.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
                                } catch (_: IOException) {
                                    null
                                }
                            }
                            speichert = false
                            if (id != null) gespeichert(id) else Toast.makeText(ctx, R.string.kopieren_fehler, Toast.LENGTH_LONG).show()
                        }
                    },
                    Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    enabled = !speichert && name.isNotBlank() && breite != null && hoehe != null && tiefe != null,
                ) { Text(stringResource(R.string.speichern)) }
            }
        }
    }
}

@Composable
private fun Mass(wert: String, geschaetzt: Boolean, neu: (String?) -> Unit, titel: Int, modifier: Modifier) {
    val falsch = wert.isNotBlank() && zentimeter(wert) == null
    OutlinedTextField(
        wert, { neu(it.take(6)) },
        // Ein geleertes Feld fällt beim Verlassen auf die Schätzung zurück.
        modifier.onFocusChanged { if (!it.isFocused && wert.isBlank()) neu(null) },
        label = { Text(stringResource(titel), maxLines = 1) }, singleLine = true, isError = falsch,
        supportingText = { if (falsch) Text(stringResource(R.string.mass_fehler)) else if (geschaetzt) Text(stringResource(R.string.geschaetzt)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** Foto mit vier ziehbaren Eckpunkten (Anteile 0..1, im Uhrzeigersinn ab links oben). */
@Composable
private fun EckenWaehler(bild: Bitmap, ecken: MutableList<Offset>, modifier: Modifier) {
    val anzeige = remember(bild) { bild.asImageBitmap() }
    Box(modifier.heightIn(max = 420.dp).aspectRatio(bild.width.toFloat() / bild.height, matchHeightConstraintsFirst = bild.height > bild.width)) {
        Image(anzeige, null, Modifier.matchParentSize())
        androidx.compose.foundation.Canvas(Modifier.matchParentSize().pointerInput(bild) {
            var i = 0
            detectDragGestures(onDragStart = { p ->
                i = ecken.indices.minBy { k -> (Offset(ecken[k].x * size.width, ecken[k].y * size.height) - p).getDistance() }
            }) { ereignis, d ->
                ereignis.consume()
                ecken[i] = Offset((ecken[i].x + d.x / size.width).coerceIn(0f, 1f), (ecken[i].y + d.y / size.height).coerceIn(0f, 1f))
            }
        }) {
            val p = ecken.map { Offset(it.x * size.width, it.y * size.height) }
            val pfad = Path().apply { moveTo(p[0].x, p[0].y); p.drop(1).forEach { lineTo(it.x, it.y) }; close() }
            drawPath(pfad, Zollstock.copy(alpha = .18f)); drawPath(pfad, Zollstock, style = Stroke(3.dp.toPx()))
            for (q in p) { drawCircle(Nacht, 13.dp.toPx(), q); drawCircle(Zollstock, 10.dp.toPx(), q) }
        }
    }
}

/** Sucht das Möbel vor einfarbigem Hintergrund, wie bei Produktbildern üblich. */
private fun umrissFinden(bild: Bitmap): FloatArray? {
    val f = 256f / max(bild.width, bild.height)
    val klein = if (f < 1) Bitmap.createScaledBitmap(bild, max(1, (bild.width * f).roundToInt()), max(1, (bild.height * f).roundToInt()), true) else bild
    val p = IntArray(klein.width * klein.height)
    klein.getPixels(p, 0, klein.width, 0, 0, klein.width, klein.height)
    return umriss(p, klein.width, klein.height)
}

private fun laden(ctx: Context, uri: Uri): Bitmap? = try {
    val quelle = if (uri.scheme == "file") ImageDecoder.createSource(File(checkNotNull(uri.path))) else ImageDecoder.createSource(ctx.contentResolver, uri)
    ImageDecoder.decodeBitmap(quelle) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val f = 2048f / max(info.size.width, info.size.height)
        if (f < 1) d.setTargetSize((info.size.width * f).roundToInt().coerceAtLeast(1), (info.size.height * f).roundToInt().coerceAtLeast(1))
    }
} catch (_: IOException) {
    null
} catch (_: SecurityException) {
    null
}

/** Rückt die markierte Front perspektivisch gerade, im Seitenverhältnis der echten Maße. */
fun entzerren(bild: Bitmap, ecken: List<Offset>, breite: Int, hoehe: Int): Bitmap {
    val lang = 1400f / max(breite, hoehe)
    val w = (breite * lang).coerceAtLeast(8f); val h = (hoehe * lang).coerceAtLeast(8f)
    val von = ecken.flatMap { listOf(it.x * bild.width, it.y * bild.height) }.toFloatArray()
    val matrix = Matrix()
    val ziel = Bitmap.createBitmap(w.roundToInt(), h.roundToInt(), Bitmap.Config.ARGB_8888)
    if (!matrix.setPolyToPoly(von, 0, floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, 4)) matrix.setScale(w / bild.width, h / bild.height)
    Canvas(ziel).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(bild, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)) }
    return ziel
}

private fun mittlereFarbe(bild: Bitmap): String {
    var klein = bild
    while (klein.width > 1 || klein.height > 1) klein = Bitmap.createScaledBitmap(klein, max(1, klein.width / 2), max(1, klein.height / 2), true)
    return String.format(Locale.ROOT, "#%06X", klein.getPixel(0, 0) and 0xFFFFFF)
}
