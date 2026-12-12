package com.novahub.app.features

import android.annotation.SuppressLint
import android.webkit.WebSettings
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

private fun cleanHtml(raw: String): String {
    var t = raw.trim()
    val fence = Regex("```(?:html)?\\s*([\\s\\S]*?)```").find(t)
    if (fence != null) t = fence.groupValues[1].trim()
    val i = t.indexOf("<!doctype", ignoreCase = true).takeIf { it >= 0 } ?: t.indexOf("<html", ignoreCase = true)
    return if (i > 0) t.substring(i) else t
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AppView(html: String) {
    AndroidView(factory = { c ->
        WebView(c).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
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

    BackHandler(enabled = running) { running = false }

    if (running && html != null) {
        ScreenScaffold(title.ifBlank { "Mini app" }, { running = false }) { pad -> Box(Modifier.padding(pad)) { AppView(html!!) } }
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
                    html = out; title = idea.trim().take(30); savedId = null; running = true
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
                            html = out; savedId = null; change = ""; running = true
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
