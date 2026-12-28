package app.moebelapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartSeite(
    ablage: Ablage, moebelReiter: Boolean, reiter: (Boolean) -> Unit,
    beispiel: () -> Unit, raum: (String) -> Unit, neuesMoebel: () -> Unit,
) {
    var raeume by remember { mutableStateOf(ablage.raeume()) }
    var moebel by remember { mutableStateOf(ablage.moebel()) }
    var neuerRaum by rememberSaveable { mutableStateOf(false) }
    var loeschen by remember { mutableStateOf<Moebel?>(null) }
    var sichern by rememberSaveable { mutableStateOf(false) }
    var lizenzen by rememberSaveable { mutableStateOf(false) }
    var laedt by remember { mutableStateOf(false) }
    val laden = rememberLaden({ laedt = it }) { raeume = ablage.raeume(); moebel = ablage.moebel() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (moebelReiter) R.string.moebel else R.string.raeume), style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    if (!moebelReiter) {
                        TextButton(laden, enabled = !laedt) { Text(stringResource(R.string.laden)) }
                        TextButton({ sichern = true }, enabled = !laedt) { Text(stringResource(R.string.sichern)) }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(!moebelReiter, { reiter(false) }, { Icon(painterResource(R.drawable.ic_raum), null) }, label = { Text(stringResource(R.string.raeume)) })
                NavigationBarItem(moebelReiter, { reiter(true) }, { Icon(painterResource(R.drawable.ic_moebel), null) }, label = { Text(stringResource(R.string.moebel)) })
            }
        },
        floatingActionButton = {
            val beschriftung = stringResource(if (moebelReiter) R.string.neues_moebel else R.string.neuer_raum)
            ExtendedFloatingActionButton(
                text = { Text(beschriftung) },
                // Vorlesefunktionen beachten bei diesem Knopf nur das Symbol, nicht den Text.
                icon = { Icon(painterResource(if (moebelReiter) R.drawable.ic_plus else R.drawable.ic_video), beschriftung) },
                onClick = { if (moebelReiter) neuesMoebel() else neuerRaum = true },
            )
        },
    ) { rand ->
        LazyColumn(
            Modifier.fillMaxSize().padding(rand),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (laedt) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (!moebelReiter) {
                item {
                    Karte(beispiel) {
                        Column {
                            Image(painterResource(R.drawable.vorschau_beispiel), null, Modifier.fillMaxWidth().aspectRatio(1.8f), contentScale = ContentScale.Crop)
                            Column(Modifier.padding(16.dp)) {
                                Text(stringResource(R.string.beispiel), style = MaterialTheme.typography.titleLarge)
                                Text(stringResource(R.string.beispiel_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (raeume.isEmpty()) item { Leer(stringResource(R.string.keine_raeume)) }
                items(raeume, key = { it.id }) { r ->
                    Karte({ raum(r.id) }) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (r.fertig) stringResource(R.string.stand_fertig) else pluralStringResource(R.plurals.anzahl_aufnahmen, r.aufnahmen.size, r.aufnahmen.size),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item { TextButton({ lizenzen = true }) { Text(stringResource(R.string.lizenzen)) } }
            } else {
                if (moebel.isEmpty()) item { Leer(stringResource(R.string.keine_moebel)) }
                items(moebel, key = { it.id }) { m ->
                    Karte(null) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Vorschau(m.bild, Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)))
                            Spacer(Modifier.size(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.name, style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.masse, m.breite, m.hoehe, m.tiefe), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton({ loeschen = m }) { Icon(painterResource(R.drawable.ic_loeschen), stringResource(R.string.loeschen)) }
                        }
                    }
                }
            }
        }
    }

    if (lizenzen) LizenzDialog { lizenzen = false }
    if (sichern) SichernDialog(ablage, null) { sichern = false }
    if (neuerRaum) NameDialog(schliessen = { neuerRaum = false }) { name -> neuerRaum = false; raum(ablage.raumAnlegen(name).id) }
    loeschen?.let { m ->
        LoeschDialog(stringResource(R.string.moebel_loeschen_frage), { loeschen = null }) {
            ablage.moebelLoeschen(m.id); moebel = ablage.moebel(); raeume = ablage.raeume(); loeschen = null
        }
    }
}

@Composable
private fun Karte(tippen: (() -> Unit)?, inhalt: @Composable () -> Unit) = Card(
    modifier = Modifier.clip(CardDefaults.shape).then(if (tippen != null) Modifier.clickable(onClick = tippen) else Modifier),
    colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerLow),
) { inhalt() }

@Composable
private fun Leer(text: String) =
    Text(text, Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
