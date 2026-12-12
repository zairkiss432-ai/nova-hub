package com.novahub.app.features

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.novahub.app.G
import com.novahub.app.data.ApiException
import com.novahub.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private fun applyQuota(r: JSONObject) {
    if (r.has("used")) G.aiUsed = r.optInt("used")
    if (r.has("limit")) G.aiLimit = r.optInt("limit")
}

@Composable
private fun QuotaLine() {
    if (G.aiLimit > 0)
        Text("Usos de IA hoy: ${G.aiUsed}/${G.aiLimit}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

data class Msg(val role: String, val content: String)

@Composable
fun ChatScreen(nav: NavController, assistant: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val msgs: SnapshotStateList<Msg> = remember { mutableStateListOf() }
    var input by remember { mutableStateOf("") }
    val st = remember { AsyncState() }
    val list = rememberLazyListState()
    val path = if (assistant) "/api/ai/assistant" else "/api/ai/chat"

    LaunchedEffect(msgs.size, st.loading) { if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.size) }

    fun send() {
        val t = input.trim()
        if (t.isEmpty() || st.loading) return
        msgs.add(Msg("user", t)); input = ""
        st.launch(scope) {
            val arr = JSONArray(msgs.map { JSONObject().put("role", it.role).put("content", it.content) })
            val r = G.api.obj("POST", path, JSONObject().put("messages", arr).put("text", t), 90000)
            applyQuota(r)
            msgs.add(Msg("assistant", r.optString("text").ifEmpty { "(sin respuesta)" }))
        }
    }

    ScreenScaffold(if (assistant) "Asistente personal" else "Chat inteligente", { nav.popBackStack() },
        actions = { TextButton(onClick = { msgs.clear() }) { Text("Limpiar") } }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().imePadding()) {
            LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (msgs.isEmpty()) item {
                    Text(
                        if (assistant) "Soy tu asistente personal. Pídeme planificar tu día, redactar mensajes o ayudarte a decidir."
                        else "¡Hola! Soy NOVA. Pregúntame lo que quieras.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)
                    )
                }
                items(msgs) { m ->
                    val mine = m.role == "user"
                    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                        Column(
                            Modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(18.dp))
                                .background(if (mine) MaterialTheme.colorScheme.primary.copy(alpha = .85f) else Color(0xFF1C1340))
                                .clickable { if (!mine) ctx.copyText(m.content) }.padding(12.dp)
                        ) { Text(m.content) }
                    }
                }
                item {
                    if (st.loading) Loading()
                    st.error?.let { ErrorBox(it) }
                }
            }
            QuotaLine()
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Escribe un mensaje…") },
                    maxLines = 4, shape = RoundedCornerShape(24.dp))
                Spacer(Modifier.width(8.dp))
                Button(onClick = { send() }, enabled = !st.loading) { Text("➤") }
            }
        }
    }
}

@Composable
fun ImageScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var prompt by remember { mutableStateOf("") }
    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    val st = remember { AsyncState() }

    fun generate() {
        if (prompt.isBlank()) return
        st.launch(scope) {
            val r = G.api.obj("POST", "/api/ai/image", JSONObject().put("prompt", prompt.trim()), 30000)
            applyQuota(r)
            val url = r.getString("url")
            bmp = withContext(Dispatchers.IO) {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 20000; c.readTimeout = 120000
                try {
                    if (c.responseCode != 200) throw ApiException("El generador de imágenes no respondió (${c.responseCode})")
                    BitmapFactory.decodeStream(c.inputStream) ?: throw ApiException("No se pudo leer la imagen generada")
                } finally { c.disconnect() }
            }
        }
    }

    fun save(b: Bitmap) {
        try {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "NOVA_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/NOVA HUB")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: throw Exception()
            ctx.contentResolver.openOutputStream(uri)!!.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            ctx.toast("Guardada en Imágenes/NOVA HUB")
        } catch (e: Exception) { ctx.toast("No se pudo guardar la imagen") }
    }

    ScreenScaffold("Generador de imágenes", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(prompt, { prompt = it }, Modifier.fillMaxWidth(), label = { Text("Describe tu imagen") },
                placeholder = { Text("Un gato astronauta en neón violeta, estilo cyberpunk") }, minLines = 3)
            Button(onClick = { generate() }, enabled = !st.loading, modifier = Modifier.fillMaxWidth()) { Text("🎨 Generar") }
            QuotaLine()
            if (st.loading) { Loading(); Text("Creando tu imagen, puede tardar hasta un minuto…", fontSize = 12.sp) }
            st.error?.let { ErrorBox(it) }
            bmp?.let { b ->
                Image(b.asImageBitmap(), "Imagen generada", Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)))
                OutlinedButton(onClick = { save(b) }, modifier = Modifier.fillMaxWidth()) { Text("💾 Guardar en galería") }
            }
        }
    }
}

@Composable
private fun ChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { FilterChip(selected == it, { onSelect(it) }, label = { Text(it) }) }
    }
}

@Composable
private fun ResultCard(text: String) {
    val ctx = LocalContext.current
    NeonCard(Modifier.fillMaxWidth()) {
        SelectionContainer { Text(text) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { ctx.copyText(text) }) { Text("📋 Copiar") }
    }
}

@Composable
fun TextGenScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf("Email") }
    var tone by remember { mutableStateOf("Profesional") }
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    val st = remember { AsyncState() }
    ScreenScaffold("Generador de textos", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Tipo", fontWeight = FontWeight.Bold)
            ChipRow(listOf("Email", "Post redes", "Historia", "Poema", "Descripción", "Discurso"), kind) { kind = it }
            Text("Tono", fontWeight = FontWeight.Bold)
            ChipRow(listOf("Profesional", "Amistoso", "Divertido", "Formal", "Persuasivo"), tone) { tone = it }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("¿Sobre qué quieres escribir?") }, minLines = 4)
            Button(onClick = {
                st.launch(scope) {
                    val r = G.api.obj("POST", "/api/ai/text", JSONObject().put("kind", kind).put("tone", tone).put("text", text), 90000)
                    applyQuota(r); result = r.optString("text")
                }
            }, enabled = !st.loading && text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("✨ Generar") }
            QuotaLine()
            if (st.loading) Loading()
            st.error?.let { ErrorBox(it) }
            if (result.isNotEmpty()) ResultCard(result)
        }
    }
}

@Composable
fun TranslateScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    var to by remember { mutableStateOf("Inglés") }
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    val st = remember { AsyncState() }
    ScreenScaffold("Traductor", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Traducir a", fontWeight = FontWeight.Bold)
            ChipRow(listOf("Inglés", "Español", "Francés", "Alemán", "Italiano", "Portugués", "Japonés", "Chino", "Árabe", "Ruso", "Coreano"), to) { to = it }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Texto") }, minLines = 4)
            Button(onClick = {
                st.launch(scope) {
                    val r = G.api.obj("POST", "/api/ai/translate", JSONObject().put("to", to).put("text", text), 90000)
                    applyQuota(r); result = r.optString("text")
                }
            }, enabled = !st.loading && text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("🌍 Traducir") }
            QuotaLine()
            if (st.loading) Loading()
            st.error?.let { ErrorBox(it) }
            if (result.isNotEmpty()) ResultCard(result)
        }
    }
}

@Composable
fun SummaryScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var length by remember { mutableStateOf("medio") }
    var result by remember { mutableStateOf("") }
    val st = remember { AsyncState() }
    val read = remember { AsyncState() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) read.launch(scope) { text = DocText.read(ctx, uri) }
    }
    ScreenScaffold("Resumidor de documentos", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { pick.launch(arrayOf("application/pdf", "text/*", "image/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text("📂 Abrir PDF, texto o imagen")
            }
            if (read.loading) { Loading(); Text("Leyendo documento…", fontSize = 12.sp) }
            read.error?.let { ErrorBox(it) }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("O pega el texto aquí") }, minLines = 6, maxLines = 12)
            ChipRow(listOf("corto", "medio", "largo"), length) { length = it }
            Button(onClick = {
                st.launch(scope) {
                    val r = G.api.obj("POST", "/api/ai/summarize", JSONObject().put("text", text.take(30000)).put("length", length), 120000)
                    applyQuota(r); result = r.optString("text")
                }
            }, enabled = !st.loading && text.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("📄 Resumir") }
            QuotaLine()
            if (st.loading) Loading()
            st.error?.let { ErrorBox(it) }
            if (result.isNotEmpty()) ResultCard(result)
        }
    }
}
