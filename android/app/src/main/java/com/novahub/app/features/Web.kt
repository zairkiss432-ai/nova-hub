package com.novahub.app.features

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.novahub.app.G
import com.novahub.app.data.Bookmark
import com.novahub.app.ui.*
import org.json.JSONArray
import org.json.JSONObject

private val QUICK = listOf(
    "Google" to "https://www.google.com", "YouTube" to "https://www.youtube.com",
    "Wikipedia" to "https://es.wikipedia.org", "Maps" to "https://maps.google.com",
    "GitHub" to "https://github.com", "Noticias BBC" to "https://www.bbc.com/mundo",
    "Clima" to "https://wttr.in", "Traductor" to "https://translate.google.com",
)

private val ENGINES = mapOf(
    "ddg" to ("DuckDuckGo" to "https://duckduckgo.com/?q="),
    "google" to ("Google" to "https://www.google.com/search?q="),
    "bing" to ("Bing" to "https://www.bing.com/search?q="),
)

/** Convierte lo escrito en una URL o en una búsqueda. */
fun smartUrl(input: String): String {
    val t = input.trim()
    if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*").matches(t)) return if (t.startsWith("http", true)) t else "https://duckduckgo.com/?q=" + Uri.encode(t)
    if (!t.contains(' ') && Regex("^[\\w-]+(\\.[\\w-]+)+(:\\d+)?(/.*)?$").matches(t)) return "https://$t"
    return (ENGINES[G.prefs.searchEngine] ?: ENGINES.getValue("ddg")).second + Uri.encode(t)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var web by remember { mutableStateOf<WebView?>(null) }
    var input by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }
    var canBack by remember { mutableStateOf(false) }
    var canFwd by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf(true) }
    var showBookmarks by remember { mutableStateOf(false) }
    var aiQuestion by remember { mutableStateOf<String?>(null) }
    var aiAnswer by remember { mutableStateOf("") }
    val ai = remember { AsyncState() }

    fun load(text: String) {
        if (text.isBlank()) return
        start = false
        val u = smartUrl(text)
        input = u
        web?.loadUrl(u)
    }

    LaunchedEffect(web, G.browserQuery) {
        val q = G.browserQuery
        if (web != null && q != null) { G.browserQuery = null; load(q) }
    }
    BackHandler(enabled = !start) {
        if (canBack) web?.goBack() else start = true
    }
    var landscape by remember { mutableStateOf(false) }
    val activity = remember(ctx) {
        var c = ctx
        while (c is ContextWrapper && c !is Activity) c = c.baseContext
        c as? Activity
    }
    var fsView by remember { mutableStateOf<View?>(null) }
    var fsCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    fun exitFullscreen() {
        val act = activity ?: return
        val v = fsView ?: return
        (v.parent as? ViewGroup)?.removeView(v)
        fsView = null
        runCatching { fsCallback?.onCustomViewHidden() }
        fsCallback = null
        WindowInsetsControllerCompat(act.window, act.window.decorView).show(WindowInsetsCompat.Type.systemBars())
        act.requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR
    }
    BackHandler(enabled = fsView != null) { exitFullscreen() }
    // En el navegador la pantalla gira con el sensor (aunque el giro automático esté bloqueado)
    // o se fuerza en horizontal con el botón.
    LaunchedEffect(landscape) {
        activity?.requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_SENSOR
    }
    DisposableEffect(Unit) {
        onDispose {
            exitFullscreen()
            web?.destroy()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val bookmarked = G.prefs.bookmarks.any { it.url == url }

    ScreenScaffold("Navegador", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f), singleLine = true,
                    placeholder = { Text("Buscar o escribir dirección") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
                    keyboardActions = KeyboardActions(onGo = { load(input) }))
                TextButton(onClick = { load(input) }) { Text("Ir") }
                TextButton(onClick = { landscape = !landscape }) { Text(if (landscape) "↕" else "↔") }
            }
            if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, Modifier.fillMaxWidth())
            Box(Modifier.weight(1f)) {
                AndroidView(
                    factory = { c ->
                        WebView(c).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                                    val s = r.url.scheme ?: return true
                                    if (s == "http" || s == "https") return false
                                    runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, r.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                    return true
                                }
                                override fun onPageStarted(v: WebView, u: String, f: Bitmap?) { url = u; input = u; start = false }
                                override fun onPageFinished(v: WebView, u: String) { canBack = v.canGoBack(); canFwd = v.canGoForward() }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(v: WebView, p: Int) { progress = p }
                                override fun onShowCustomView(view: View, cb: CustomViewCallback) {
                                    val act = activity
                                    if (act == null || fsView != null) { cb.onCustomViewHidden(); return }
                                    view.setBackgroundColor(android.graphics.Color.BLACK)
                                    (act.window.decorView as FrameLayout).addView(
                                        view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                    )
                                    fsView = view; fsCallback = cb
                                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    WindowInsetsControllerCompat(act.window, act.window.decorView).apply {
                                        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                        hide(WindowInsetsCompat.Type.systemBars())
                                    }
                                }
                                override fun onHideCustomView() { exitFullscreen() }
                            }
                            setDownloadListener { dl, _, _, _, _ ->
                                runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(dl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            }
                            web = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                if (start) StartPage(onOpen = { load(it) })
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { web?.goBack() }, enabled = canBack && !start) { Text("◀") }
                TextButton(onClick = { web?.goForward() }, enabled = canFwd && !start) { Text("▶") }
                TextButton(onClick = { if (!start) web?.reload() }) { Text("⟳") }
                TextButton(onClick = { start = true }) { Text("🏠") }
                TextButton(onClick = {
                    if (url.isBlank() || start) return@TextButton
                    val list = G.prefs.bookmarks
                    if (bookmarked) G.prefs.saveBookmarks(list.filter { it.url != url })
                    else G.prefs.saveBookmarks(list + Bookmark(web?.title?.ifBlank { null } ?: url, url))
                }) { Text(if (bookmarked) "⭐" else "☆") }
                TextButton(onClick = { showBookmarks = true }) { Text("📚") }
                TextButton(onClick = {
                    if (!G.loggedIn) ctx.toast("Inicia sesión para usar la búsqueda con IA")
                    else aiQuestion = input.takeIf { it.isNotBlank() && !it.startsWith("http") } ?: ""
                }) { Text("🤖") }
            }
        }
    }

    if (showBookmarks) {
        AlertDialog(onDismissRequest = { showBookmarks = false }, title = { Text("Marcadores") },
            text = {
                if (G.prefs.bookmarks.isEmpty()) Text("Aún no tienes marcadores. Toca ☆ en una página.")
                else LazyColumn {
                    items(G.prefs.bookmarks) { b ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable { showBookmarks = false; load(b.url) }.padding(vertical = 6.dp)) {
                                Text(b.title, maxLines = 1, fontWeight = FontWeight.Bold)
                                Text(b.url, maxLines = 1, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { G.prefs.saveBookmarks(G.prefs.bookmarks.filter { it.url != b.url }) }) { Text("✕") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBookmarks = false }) { Text("Cerrar") } })
    }

    aiQuestion?.let { q0 ->
        var q by remember { mutableStateOf(q0) }
        AlertDialog(onDismissRequest = { aiQuestion = null; aiAnswer = "" }, title = { Text("🤖 Búsqueda inteligente") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("¿Qué quieres saber?") })
                    if (ai.loading) Loading()
                    ai.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (aiAnswer.isNotEmpty()) Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) { Text(aiAnswer) }
                }
            },
            confirmButton = {
                TextButton(enabled = !ai.loading && q.isNotBlank(), onClick = {
                    ai.launch(scope) {
                        val msgs = JSONArray().put(JSONObject().put("role", "user").put("content", q))
                        val r = G.api.obj("POST", "/api/ai/chat", JSONObject().put("messages", msgs).put("text", q), 90000)
                        aiAnswer = r.optString("text")
                        if (r.has("used")) G.aiUsed = r.optInt("used")
                    }
                }) { Text("Preguntar") }
            },
            dismissButton = { TextButton(onClick = { aiQuestion = null; aiAnswer = "" }) { Text("Cerrar") } })
    }
}

@Composable
private fun StartPage(onOpen: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Accesos rápidos", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        QUICK.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (n, u) ->
                    NeonCard(Modifier.weight(1f), onClick = { onOpen(u) }) { Text(n, fontWeight = FontWeight.Bold) }
                }
            }
        }
        if (G.prefs.bookmarks.isNotEmpty()) {
            Text("Marcadores", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            G.prefs.bookmarks.forEach { b ->
                NeonCard(Modifier.fillMaxWidth(), onClick = { onOpen(b.url) }) { Text(b.title, maxLines = 1); Text(b.url, maxLines = 1, fontSize = 11.sp) }
            }
        }
        Text("Buscador", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ENGINES.forEach { (id, p) -> FilterChip(G.prefs.searchEngine == id, { G.prefs.putEngine(id) }, label = { Text(p.first) }) }
        }
    }
}
