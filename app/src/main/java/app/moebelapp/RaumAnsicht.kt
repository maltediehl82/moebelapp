package app.moebelapp

import android.annotation.SuppressLint
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

private const val BASIS = "https://${WebViewAssetLoader.DEFAULT_DOMAIN}"
private const val SEITE = "$BASIS/assets/viewer/index.html"

/** Zeigt die 3D-Raumansicht aus `assets/viewer`. Sie bekommt nur Dateien der App zu sehen, nichts aus dem Netz. */
@Composable
fun RaumAnsicht(ablage: Ablage, raumId: String?, name: String, einfuegen: String?, eingefuegt: () -> Unit, neuesMoebel: () -> Unit, zurueck: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    val schliessen by rememberUpdatedState(zurueck)
    val dunkel = isSystemInDarkTheme()
    val fenster = LocalActivity.current?.window

    // Heller Text in den Systemleisten, solange der dunkle Hintergrund zu sehen ist.
    DisposableEffect(fenster, dunkel) {
        val leisten = fenster?.let { WindowCompat.getInsetsController(it, it.decorView) }
        leisten?.isAppearanceLightStatusBars = false; leisten?.isAppearanceLightNavigationBars = false
        onDispose { leisten?.isAppearanceLightStatusBars = !dunkel; leisten?.isAppearanceLightNavigationBars = !dunkel }
    }
    BackHandler { web?.evaluateJavascript("!!(window.zurueckTaste&&window.zurueckTaste())") { if (it != "true") schliessen() } ?: schliessen() }

    Box(Modifier.fillMaxSize().background(Nacht).safeDrawingPadding()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                @SuppressLint("SetJavaScriptEnabled")
                val w = WebView(ctx).apply {
                    // Ohne feste Größe rechnet die WebView mit Bildschirmhöhe null, dann schrumpfen Menüs.
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    if (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) WebView.setWebContentsDebuggingEnabled(true)
                    setBackgroundColor(ctx.getColor(R.color.nacht))
                    settings.javaScriptEnabled = true
                    settings.allowContentAccess = false
                    settings.textZoom = 100
                    val lader = WebViewAssetLoader.Builder()
                        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
                        .addPathHandler("/daten/", WebViewAssetLoader.InternalStoragePathHandler(ctx, File(ctx.filesDir, "daten").apply { mkdirs() }))
                        .build()
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
                            lader.shouldInterceptRequest(request.url) ?: WebResourceResponse("text/plain", "utf-8", 404, "Nicht vorhanden", emptyMap(), ByteArrayInputStream(ByteArray(0)))

                        // Alles sperren außer der Ansicht selbst: Nach einem Aufmaß lädt sie sich neu.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.toString() != SEITE

                        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                            Log.e("Raumansicht", "Darstellung beendet, Absturz: ${detail.didCrash()}")
                            web = null; schliessen(); return true
                        }
                    }
                    addJavascriptInterface(Bruecke(ablage, raumId, name, einfuegen, eingefuegt, neuesMoebel) { schliessen() }, "MoebelApp")
                    loadUrl(SEITE)
                }
                web = w; w
            },
            onRelease = { it.destroy() },
        )
    }
}

/** Von JavaScript aufgerufen, läuft auf einem eigenen Thread der WebView. */
private class Bruecke(
    private val ablage: Ablage, private val raumId: String?, private val name: String,
    private var einfuegen: String?, private val eingefuegt: () -> Unit, private val neuesMoebel: () -> Unit, private val schliessen: () -> Unit,
) {
    private val haupt = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun start(): String {
        // Nur beim ersten Start einfügen, nicht noch einmal nach dem Neuaufbau durch ein Aufmaß.
        val neu = einfuegen
        einfuegen = null
        if (neu != null) haupt.post(eingefuegt)
        return ablage.auftrag(raumId, name, BASIS, neu)
    }

    @JavascriptInterface
    fun neuesMoebel() {
        haupt.post(neuesMoebel)
    }

    @JavascriptInterface
    fun speichern(json: String) = try {
        ablage.anordnungSichern(raumId ?: Ablage.BEISPIEL, json)
    } catch (_: IOException) {
        // Voller Speicher: Der vorige Stand bleibt erhalten.
    }

    @JavascriptInterface
    fun zurueck() {
        haupt.post(schliessen)
    }
}
