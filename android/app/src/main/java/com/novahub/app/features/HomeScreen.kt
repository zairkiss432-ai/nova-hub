package com.novahub.app.features

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.novahub.app.G
import com.novahub.app.data.Access
import com.novahub.app.ui.*
import kotlinx.coroutines.launch

data class Tile(val key: String, val emoji: String, val title: String, val subtitle: String, val category: String)

const val CAT_AI = "Inteligencia Artificial"
const val CAT_FUN = "Entretenimiento"
const val CAT_TOOLS = "Herramientas"

val TILES = listOf(
    Tile("ai_chat", "💬", "Chat inteligente", "Conversa con NOVA", CAT_AI),
    Tile("ai_image", "🎨", "Imágenes IA", "Crea arte desde texto", CAT_AI),
    Tile("ai_text", "✍️", "Generador de textos", "Emails, posts, ideas", CAT_AI),
    Tile("ai_translate", "🌍", "Traductor", "Cualquier idioma", CAT_AI),
    Tile("ai_assistant", "🧠", "Asistente personal", "Organiza tu día", CAT_AI),
    Tile("ai_app", "🧩", "Crear apps", "Describe y la IA la crea", CAT_AI),
    Tile("ai_summary", "📄", "Resumidor", "Resume documentos", CAT_AI),
    Tile("games", "🕹️", "Mini juegos", "3 en raya, memoria…", CAT_FUN),
    Tile("sports", "⚽", "Deportes", "Fútbol, básquet y vóley", CAT_FUN),
    Tile("music", "🎵", "Música", "Reproductor de audio", CAT_FUN),
    Tile("video", "🎬", "Videos", "Archivos o enlaces", CAT_FUN),
    Tile("trivia", "❓", "Preguntas", "Pon a prueba tu mente", CAT_FUN),
    Tile("news", "📰", "Noticias y curiosidades", "Siempre algo nuevo", CAT_FUN),
    Tile("calculator", "🧮", "Calculadora", "Científica avanzada", CAT_TOOLS),
    Tile("converter", "📐", "Conversor", "Unidades y temperatura", CAT_TOOLS),
    Tile("pdf", "📕", "Lector PDF", "Abre y lee PDFs", CAT_TOOLS),
    Tile("notes", "📝", "Bloc de notas", "Con sincronización", CAT_TOOLS),
    Tile("scanner", "📷", "Escáner", "Documentos a PDF + OCR", CAT_TOOLS),
    Tile("code", "💻", "</> Código", "Pega y ejecuta tu código", CAT_TOOLS),
    Tile("qr", "🔳", "Códigos QR", "Crea y escanea", CAT_TOOLS),
    Tile("weather", "🌤️", "Clima", "Pronóstico de 5 días", CAT_TOOLS),
    Tile("tasks", "✅", "Tareas", "Tu lista de pendientes", CAT_TOOLS),
    Tile("timer", "⏱️", "Cronómetro", "Y temporizador", CAT_TOOLS),
    Tile("files", "📁", "Archivos", "Administra tus archivos", CAT_TOOLS),
    Tile("browser", "🌐", "Navegador", "Web integrada", "Internet"),
    Tile("personalize", "🎨", "Personalización", "Temas, fondos, iconos", "Personalización"),
)

@Composable
fun TileCard(t: Tile, nav: NavController, modifier: Modifier = Modifier) {
    val acc = G.access(t.key)
    NeonCard(modifier.fillMaxWidth().heightIn(min = 112.dp), onClick = { nav.navigate(t.key) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.emoji, fontSize = 30.sp)
            Spacer(Modifier.weight(1f))
            when (acc) {
                Access.PREMIUM -> Text("💎", fontSize = 14.sp)
                Access.DISABLED -> Text("🔒", fontSize = 14.sp)
                else -> {}
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(t.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(t.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun TileGrid(tiles: List<Tile>, nav: NavController) {
    val cols = if (LocalConfiguration.current.screenWidthDp >= 600) 4 else 2
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { TileCard(it, nav, Modifier.weight(1f)) }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun HomeScreen(nav: NavController) {
    val pal = LocalPalette.current
    var q by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val glow by rememberInfiniteTransition(label = "glow").animateFloat(
        0.55f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "g"
    )
    fun search() {
        if (q.isBlank()) return
        G.browserQuery = q.trim(); q = ""
        nav.navigate("browser")
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "NOVA HUB",
            style = TextStyle(
                fontSize = 34.sp, fontWeight = FontWeight.Black,
                brush = Brush.horizontalGradient(listOf(pal.primary.copy(alpha = glow), pal.secondary))
            )
        )
        Text(
            G.user?.let { "Hola, ${it.name.substringBefore(' ')} 👋" } ?: "Todo lo que necesitas, en un solo lugar",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(24.dp),
            placeholder = { Text("Buscar en la web o escribir una dirección…") },
            leadingIcon = { Text("🔎") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() })
        )
        if (G.announcement.isNotBlank()) {
            NeonCard(Modifier.fillMaxWidth()) { Text("📢 ${G.announcement}") }
        }
        G.configError?.let { ErrorBox(it) { scope.launch { G.refresh() } } }
        if (G.user?.premium != true && G.loggedIn) {
            NeonCard(Modifier.fillMaxWidth(), onClick = { nav.navigate("premium") }) {
                Text("💎 Pásate a Premium", fontWeight = FontWeight.Bold)
                Text("Sin anuncios, más IA y funciones exclusivas", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        listOf(CAT_AI, CAT_FUN, CAT_TOOLS, "Internet", "Personalización").forEach { cat ->
            Text(cat, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            TileGrid(TILES.filter { it.category == cat }, nav)
        }
        AdBanner()
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun CategoryScreen(nav: NavController, cat: String) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(cat, fontSize = 26.sp, fontWeight = FontWeight.Black)
        if (cat == CAT_AI && G.loggedIn) {
            Text("Usos de IA hoy: ${G.aiUsed}/${G.aiLimit}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TileGrid(TILES.filter { it.category == cat }, nav)
        AdBanner()
    }
}
