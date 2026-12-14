package com.novahub.app.features

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebViewClient
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.novahub.app.G
import com.novahub.app.ui.*
import org.json.JSONObject
import java.io.File
import java.util.UUID

private const val BASE_HEAD = "<meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
    "<style>html,body{margin:0;min-height:100%;background:#0b0718;color:#ece9ff;font-family:sans-serif}</style>"

private fun cleanHtml(raw: String): String {
    var t = raw.trim()
    val fence = Regex("```(?:html)?\\s*([\\s\\S]*?)```").find(t)
    if (fence != null) t = fence.groupValues[1].trim()
    else if (t.startsWith("```")) t = t.removePrefix("```html").removePrefix("```").trim()
    val i = t.indexOf("<!doctype", ignoreCase = true).takeIf { it >= 0 } ?: t.indexOf("<html", ignoreCase = true)
    if (i > 0) t = t.substring(i)
    val hasTags = Regex("<(body|div|script|main|section|button|canvas|h1|p)\\b", RegexOption.IGNORE_CASE).containsMatchIn(t)
    if (!hasTags) return "<!doctype html><html><head>$BASE_HEAD</head><body><pre style=\"white-space:pre-wrap;padding:16px\">" +
        t.replace("&", "&amp;").replace("<", "&lt;") + "</pre></body></html>"
    // base visual y viewport antes del contenido del modelo (lo que él defina tiene prioridad)
    val head = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(t)
    return if (head != null) t.substring(0, head.range.last + 1) + BASE_HEAD + t.substring(head.range.last + 1)
    else "<!doctype html><html><head>$BASE_HEAD</head><body>$t</body></html>"
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AppView(html: String, onError: (String) -> Unit, onEmpty: () -> Unit) {
    AndroidView(factory = { c ->
        WebView(c).apply {
            setBackgroundColor(android.graphics.Color.parseColor("#0B0718"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) onError(m.message().take(160))
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(v: WebView, url: String?) {
                    v.postDelayed({
                        v.evaluateJavascript("(function(){var b=document.body;return b?(b.innerText.trim().length+':'+b.querySelectorAll('*').length):'-1:0'})()") { r ->
                            val p = r?.trim('"')?.split(":") ?: return@evaluateJavascript
                            if (p.size == 2 && (p[0] == "-1" || (p[0] == "0" && (p[1].toIntOrNull() ?: 0) <= 3))) onEmpty()
                        }
                    }, 900)
                }
            }
            loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        }
    }, modifier = Modifier.fillMaxSize(), onRelease = { it.destroy() })
}

@Composable
fun MiniAppsScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val st = remember { AsyncState() }
    var idea by remember { mutableStateOf("") }
    var html by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var savedId by remember { mutableStateOf<String?>(null) }
    var style by remember { mutableStateOf("Oscuro moderno") }
    var change by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    val dir = remember { File(ctx.filesDir, "miniapps").also { it.mkdirs() } }

    var showCode by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = running) { running = false; showCode = false; problem = null }

    if (running && html != null) {
        ScreenScaffold(title.ifBlank { "Mini app" }, { running = false; showCode = false; problem = null }, actions = {
            TextButton(onClick = { showCode = !showCode }) { Text(if (showCode) "▶" else "</>") }
        }) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                problem?.let { pr ->
                    NeonCard(Modifier.fillMaxWidth().padding(8.dp)) {
                        Text("⚠️ $pr", fontSize = 12.sp)
                        Button(enabled = !st.loading, onClick = {
                            st.launch(scope) {
                                val r = G.api.obj("POST", "/api/ai/app", JSONObject().put("html", html)
                                    .put("text", "La app no funciona o sale vacía. Problema: $pr. Corrígela y asegúrate de que la interfaz se vea al abrir."), 150000)
                                val out = cleanHtml(r.optString("text"))
                                if (out.isNotBlank()) { html = out; problem = null; savedId = null }
                                applyQuota(r)
                            }
                        }) { Text(if (st.loading) "Corrigiendo…" else "🔧 Corregir con IA") }
                    }
                }
                if (showCode) Text(html!!, Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp), fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                else Box(Modifier.weight(1f)) {
                    key(html) { AppView(html!!, { if (problem == null) problem = "Error en la app: $it" }, { if (problem == null) problem = "La app salió vacía." }) }
                }
            }
        }
        return
    }

    ScreenScaffold("Crear apps con IA", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Describe la app que quieres y la IA la crea para que la uses al instante.", fontSize = 14.sp)
            OutlinedTextField(idea, { idea = it }, Modifier.fillMaxWidth(), minLines = 3,
                label = { Text("Ej.: una calculadora de propinas con botones grandes") })
            ChipRow(listOf("Calculadora de propinas", "Contador de hábitos", "Juego de memoria", "Cronómetro de estudio", "Lista de compras", "Juego de preguntas", "Lista de gastos"), "") { idea = it }
            Text("Estilo", fontWeight = FontWeight.Bold)
            ChipRow(listOf("Oscuro moderno", "Claro minimalista", "Colorido y divertido", "Retro pixel", "Elegante"), style) { style = it }
            Button(enabled = !st.loading && idea.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                st.launch(scope) {
                    val r = G.api.obj("POST", "/api/ai/app", JSONObject().put("text", idea.trim()).put("style", style), 150000)
                    val out = cleanHtml(r.optString("text"))
                    if (!out.contains("<")) throw Exception("La IA no devolvió una app válida. Intenta de nuevo.")
                    html = out; title = idea.trim().take(30); savedId = null; problem = null; showCode = false; running = true
                    applyQuota(r)
                }
            }) { Text("✨ Crear app") }
            QuotaLine()
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { code = html ?: ""; editing = !editing }) {
                Text(if (editing) "Cerrar editor de código" else "✍️ Escribir o pegar mi propio código")
            }
            if (editing) {
                OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), minLines = 8, maxLines = 16, label = { Text("Código HTML / CSS / JavaScript") })
                Button(enabled = code.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                    html = code; title = title.ifBlank { "Mi código" }; savedId = null; running = true; editing = false
                }) { Text("▶ Ejecutar mi código") }
            }
            if (st.loading) { Loading(); Text("Puede tardar hasta un minuto…", fontSize = 12.sp) }
            st.error?.let { ErrorBox(it) }
            if (html != null && !running) {
                NeonCard(Modifier.fillMaxWidth()) {
                    Text("Última app creada", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { running = true }) { Text("▶ Abrir") }
                        if (savedId == null) Button(onClick = {
                            val id = UUID.randomUUID().toString()
                            File(dir, "$id.html").writeText(html!!)
                            G.prefs.saveMiniApps(listOf(id to title.ifBlank { "Mi app" }) + G.prefs.miniApps); savedId = id
                            ctx.toast("Guardada en Mis apps")
                        }) { Text("💾 Guardar") }
                        OutlinedButton(onClick = { ctx.copyText(html!!) }) { Text("Copiar código") }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        val f = File(ctx.cacheDir, (title.ifBlank { "mi-app" }.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "mi-app" }) + ".html")
                        f.writeText(html!!)
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/html").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Compartir app"))
                    }, modifier = Modifier.fillMaxWidth()) { Text("📤 Compartir como archivo .html") }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(change, { change = it }, Modifier.fillMaxWidth(), minLines = 2, label = { Text("Pide cambios: «agrega un botón de reiniciar»") })
                    Button(enabled = !st.loading && change.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                        st.launch(scope) {
                            val r = G.api.obj("POST", "/api/ai/app", JSONObject().put("text", change.trim()).put("html", html), 150000)
                            val out = cleanHtml(r.optString("text"))
                            if (!out.contains("<")) throw Exception("La IA no devolvió una app válida. Intenta de nuevo.")
                            html = out; savedId = null; change = ""; problem = null; running = true
                            applyQuota(r)
                        }
                    }) { Text("🔧 Aplicar cambios con IA") }
                }
            }
            Text("Mis apps", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            if (G.prefs.miniApps.isEmpty()) Text("Aún no guardaste ninguna.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            G.prefs.miniApps.forEach { (id, name) ->
                NeonCard(Modifier.fillMaxWidth(), onClick = {
                    val f = File(dir, "$id.html")
                    if (f.exists()) { html = f.readText(); title = name; savedId = id; running = true } else ctx.toast("Archivo no encontrado")
                }) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text("📱 $name", Modifier.weight(1f), maxLines = 1)
                        TextButton(onClick = {
                            File(dir, "$id.html").delete()
                            G.prefs.saveMiniApps(G.prefs.miniApps.filter { it.first != id })
                        }) { Text("🗑️") }
                    }
                }
            }
        }
    }
}

/** Apartado «</>»: pega aquí el código (HTML/CSS/JS) que te dio la IA u otra persona, ejecútalo y guárdalo. */
@Composable
fun CodeScreen(nav: NavController) {
    val ctx = LocalContext.current
    var code by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    val dir = remember { File(ctx.filesDir, "miniapps").also { it.mkdirs() } }

    BackHandler(enabled = running) { running = false; problem = null }
    if (running) {
        val page = remember(code) { cleanHtml(code) }
        ScreenScaffold(name.ifBlank { "Mi código" }, { running = false; problem = null }) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                problem?.let { Text("⚠️ $it", Modifier.padding(10.dp), fontSize = 12.sp) }
                Box(Modifier.weight(1f)) {
                    key(page) { AppView(page, { if (problem == null) problem = "Error en el código: $it" }, { if (problem == null) problem = "El código no muestra nada." }) }
                }
            }
        }
        return
    }

    ScreenScaffold("</> Código", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Pega aquí el código de tu app (HTML, CSS y JavaScript en un solo archivo) y ejecútalo al instante.", fontSize = 14.sp)
            OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), minLines = 10, maxLines = 20, label = { Text("Código") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    val t = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
                    if (t.isNullOrBlank()) ctx.toast("El portapapeles está vacío") else code = t
                }) { Text("📋 Pegar") }
                OutlinedButton(onClick = { code = "" }, enabled = code.isNotEmpty()) { Text("Borrar") }
            }
            Button(enabled = code.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = { problem = null; running = true }) { Text("▶ Ejecutar") }
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nombre para guardarla") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = code.isNotBlank(), onClick = {
                    val id = UUID.randomUUID().toString()
                    File(dir, "$id.html").writeText(cleanHtml(code))
                    G.prefs.saveMiniApps(listOf(id to name.ifBlank { "Mi código" }) + G.prefs.miniApps)
                    ctx.toast("Guardada en Mis apps (Crear apps)")
                }) { Text("💾 Guardar") }
                OutlinedButton(enabled = code.isNotBlank(), onClick = {
                    val f = File(ctx.cacheDir, "mi-codigo.html"); f.writeText(cleanHtml(code))
                    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/html").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Compartir"))
                }) { Text("📤 Compartir") }
            }
        }
    }
}
