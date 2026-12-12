package com.novahub.app.features

import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.novahub.app.G
import com.novahub.app.data.objs
import com.novahub.app.ui.*
import kotlinx.coroutines.delay
import org.json.JSONArray
import kotlin.random.Random

// ---------------------------------------------------------------- Mini juegos
@Composable
fun GamesScreen(nav: NavController) {
    var game by remember { mutableStateOf<String?>(null) }
    ScreenScaffold(
        when (game) { "ttt" -> "Tres en raya"; "mem" -> "Memoria"; "num" -> "Adivina el número"; else -> "Mini juegos" },
        { if (game != null) game = null else nav.popBackStack() }
    ) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (game) {
                "ttt" -> TicTacToe()
                "mem" -> MemoryGame()
                "num" -> GuessNumber()
                else -> {
                    NeonCard(Modifier.fillMaxWidth(), onClick = { game = "ttt" }) { Text("⭕ Tres en raya", fontWeight = FontWeight.Bold); Text("Contra la computadora (¡no es fácil de vencer!)", fontSize = 13.sp) }
                    NeonCard(Modifier.fillMaxWidth(), onClick = { game = "mem" }) { Text("🃏 Memoria", fontWeight = FontWeight.Bold); Text("Encuentra todas las parejas", fontSize = 13.sp) }
                    NeonCard(Modifier.fillMaxWidth(), onClick = { game = "num" }) { Text("🔢 Adivina el número", fontWeight = FontWeight.Bold); Text("Del 1 al 100 con pistas", fontSize = 13.sp) }
                }
            }
        }
    }
}

private val LINES = listOf(
    intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8), intArrayOf(0, 3, 6),
    intArrayOf(1, 4, 7), intArrayOf(2, 5, 8), intArrayOf(0, 4, 8), intArrayOf(2, 4, 6)
)

private fun winner(b: List<String>): String? {
    for (l in LINES) if (b[l[0]].isNotEmpty() && b[l[0]] == b[l[1]] && b[l[1]] == b[l[2]]) return b[l[0]]
    return null
}

/** Minimax: la IA juega "O", el jugador "X". */
private fun minimax(b: MutableList<String>, aiTurn: Boolean): Int {
    winner(b)?.let { return if (it == "O") 1 else -1 }
    if (b.none { it.isEmpty() }) return 0
    var best = if (aiTurn) -2 else 2
    for (i in 0..8) if (b[i].isEmpty()) {
        b[i] = if (aiTurn) "O" else "X"
        val s = minimax(b, !aiTurn)
        b[i] = ""
        best = if (aiTurn) maxOf(best, s) else minOf(best, s)
    }
    return best
}

private fun aiMove(b: MutableList<String>): Int {
    var bestScore = -2; var move = -1
    for (i in 0..8) if (b[i].isEmpty()) {
        b[i] = "O"; val s = minimax(b, false); b[i] = ""
        if (s > bestScore) { bestScore = s; move = i }
    }
    return move
}

@Composable
private fun TicTacToe() {
    var board by remember { mutableStateOf(List(9) { "" }) }
    val w = winner(board)
    val full = board.none { it.isEmpty() }
    fun tap(i: Int) {
        if (board[i].isNotEmpty() || winner(board) != null) return
        val b = board.toMutableList(); b[i] = "X"
        if (winner(b) == null && b.any { it.isEmpty() }) b[aiMove(b)] = "O"
        board = b
    }
    Text(when { w == "X" -> "🎉 ¡Ganaste!"; w == "O" -> "🤖 Ganó la computadora"; full -> "🤝 Empate"; else -> "Tu turno (X)" },
        fontSize = 20.sp, fontWeight = FontWeight.Bold)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in 0..2) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in 0..2) {
                val i = r * 3 + c
                NeonCard(Modifier.size(96.dp), onClick = { tap(i) }) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(board[i], fontSize = 38.sp, fontWeight = FontWeight.Black) }
                }
            }
        }
    }
    Button(onClick = { board = List(9) { "" } }) { Text("Reiniciar") }
}

@Composable
private fun MemoryGame() {
    val emojis = remember { listOf("🚀", "🌙", "⭐", "🔮", "🎧", "🧠", "🪐", "⚡") }
    var cards by remember { mutableStateOf((emojis + emojis).shuffled()) }
    var up by remember { mutableStateOf(setOf<Int>()) }
    var matched by remember { mutableStateOf(setOf<Int>()) }
    var moves by remember { mutableIntStateOf(0) }

    LaunchedEffect(up) {
        if (up.size == 2) {
            delay(700)
            val (a, b) = up.toList()
            if (cards[a] == cards[b]) matched = matched + a + b
            up = emptySet()
        }
    }
    Text(if (matched.size == cards.size) "🎉 ¡Completado en $moves movimientos!" else "Movimientos: $moves", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (r in 0..3) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in 0..3) {
                val i = r * 4 + c
                val show = i in up || i in matched
                NeonCard(Modifier.size(72.dp), onClick = {
                    if (!show && up.size < 2) { up = up + i; if (up.size == 2) moves++ }
                }) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(if (show) cards[i] else "❔", fontSize = 26.sp) } }
            }
        }
    }
    Button(onClick = { cards = (emojis + emojis).shuffled(); up = emptySet(); matched = emptySet(); moves = 0 }) { Text("Reiniciar") }
}

@Composable
private fun GuessNumber() {
    var target by remember { mutableIntStateOf(Random.nextInt(1, 101)) }
    var guess by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("Adivina un número entre 1 y 100") }
    var tries by remember { mutableIntStateOf(0) }
    Text(hint, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    OutlinedTextField(guess, { guess = it.filter(Char::isDigit).take(3) }, label = { Text("Tu número") }, singleLine = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            val g = guess.toIntOrNull() ?: return@Button
            tries++
            hint = when { g < target -> "📈 Más alto"; g > target -> "📉 Más bajo"; else -> "🎉 ¡Correcto en $tries intentos!" }
            guess = ""
        }) { Text("Probar") }
        OutlinedButton(onClick = { target = Random.nextInt(1, 101); tries = 0; hint = "Nuevo juego: adivina entre 1 y 100" }) { Text("Reiniciar") }
    }
}

// ---------------------------------------------------------------- Trivia
@Composable
fun TriviaScreen(nav: NavController) {
    data class Q(val q: String, val opts: List<String>, val correct: Int)
    var qs by remember { mutableStateOf<List<Q>>(emptyList()) }
    var idx by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableIntStateOf(-1) }
    val st = remember { AsyncState() }
    val scope = rememberCoroutineScope()

    fun load() = st.launch(scope) {
        val a = G.api.arr("GET", "/api/content/trivia?n=8")
        qs = a.objs().map { o ->
            Q(o.getString("question"), o.getJSONArray("options").let { j -> (0 until j.length()).map { j.getString(it) } }, o.getInt("correct"))
        }
        idx = 0; score = 0; chosen = -1
    }
    LaunchedEffect(Unit) { load() }

    ScreenScaffold("Preguntas", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (st.loading) Loading()
            st.error?.let { ErrorBox(it) { load() } }
            if (qs.isNotEmpty()) {
                if (idx >= qs.size) {
                    Text("🏆 Puntaje: $score / ${qs.size}", fontSize = 26.sp, fontWeight = FontWeight.Black)
                    Button(onClick = { load() }) { Text("Jugar de nuevo") }
                } else {
                    val q = qs[idx]
                    Text("Pregunta ${idx + 1} de ${qs.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinearProgressIndicator(progress = { (idx + 1f) / qs.size }, Modifier.fillMaxWidth())
                    Text(q.q, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    q.opts.forEachIndexed { i, o ->
                        val mark = when { chosen < 0 -> ""; i == q.correct -> " ✅"; i == chosen -> " ❌"; else -> "" }
                        NeonCard(Modifier.fillMaxWidth(), onClick = {
                            if (chosen < 0) { chosen = i; if (i == q.correct) score++ }
                        }) { Text(o + mark) }
                    }
                    if (chosen >= 0) Button(onClick = { idx++; chosen = -1 }) { Text(if (idx == qs.size - 1) "Ver resultado" else "Siguiente") }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Noticias y curiosidades
@Composable
fun NewsScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var news by remember { mutableStateOf<List<Triple<String, String, String>>>(emptyList()) }
    var facts by remember { mutableStateOf<List<String>>(emptyList()) }
    val st = remember { AsyncState() }

    fun load() = st.launch(scope) {
        if (tab == 0) {
            news = G.api.arr("GET", "/api/content/news").objs().map { Triple(it.getString("title"), it.optString("summary"), it.getString("link")) }
        } else {
            facts = G.api.arr("GET", "/api/content/curiosities").objs().map { it.getString("text") }
        }
    }
    LaunchedEffect(tab) { load() }

    ScreenScaffold("Noticias y curiosidades", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(tab, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                Tab(tab == 0, { tab = 0 }, text = { Text("📰 Noticias") })
                Tab(tab == 1, { tab = 1 }, text = { Text("💡 Curiosidades") })
            }
            LazyColumn(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (st.loading) item { Loading() }
                st.error?.let { e -> item { ErrorBox(e) { load() } } }
                if (tab == 0) itemsIndexed(news) { _, n ->
                    NeonCard(Modifier.fillMaxWidth(), onClick = { ctx.openUrl(n.third) }) {
                        Text(n.first, fontWeight = FontWeight.Bold)
                        if (n.second.isNotBlank()) Text(n.second, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else itemsIndexed(facts) { _, f -> NeonCard(Modifier.fillMaxWidth()) { Text("💡 $f") } }
                item { if (tab == 1) OutlinedButton(onClick = { load() }) { Text("🔄 Más curiosidades") } }
            }
        }
    }
}

// ---------------------------------------------------------------- Música
private data class Track(val uri: Uri, val name: String)

private fun fileName(ctx: android.content.Context, uri: Uri): String =
    ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
        val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (c.moveToFirst() && i >= 0) c.getString(i) else null
    } ?: "Pista"

private fun mmss(ms: Int): String = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)

@Composable
fun MusicScreen(nav: NavController) {
    val ctx = LocalContext.current
    var tracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var idx by remember { mutableIntStateOf(-1) }
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableIntStateOf(0) }
    var dur by remember { mutableIntStateOf(0) }
    var prepared by remember { mutableStateOf(false) }
    val player = remember { MediaPlayer() }
    DisposableEffect(Unit) { onDispose { runCatching { player.release() } } }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) tracks = tracks + uris.map { Track(it, fileName(ctx, it)) }
    }

    fun play(i: Int) {
        if (i !in tracks.indices) return
        idx = i; prepared = false; playing = false
        try {
            player.reset()
            player.setDataSource(ctx, tracks[i].uri)
            player.setOnPreparedListener { it.start(); prepared = true; playing = true; dur = it.duration }
            player.setOnCompletionListener { playing = false; if (i + 1 < tracks.size) play(i + 1) }
            player.setOnErrorListener { _, _, _ -> ctx.toast("No se pudo reproducir esta pista"); playing = false; true }
            player.prepareAsync()
        } catch (e: Exception) { ctx.toast("No se pudo reproducir esta pista") }
    }

    LaunchedEffect(playing) {
        while (playing) {
            pos = runCatching { player.currentPosition }.getOrDefault(0)
            delay(400)
        }
    }

    ScreenScaffold("Música", { nav.popBackStack() }, actions = {
        TextButton(onClick = { pick.launch(arrayOf("audio/*")) }) { Text("➕ Agregar") }
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp)) {
            if (tracks.isEmpty()) {
                Centered("🎵", "Tu música", "Agrega canciones de tu dispositivo para reproducirlas.", "Agregar canciones") { pick.launch(arrayOf("audio/*")) }
            } else {
                NeonCard(Modifier.fillMaxWidth()) {
                    Text(tracks.getOrNull(idx)?.name ?: "Elige una pista", fontWeight = FontWeight.Bold, maxLines = 2)
                    Slider(value = pos.toFloat(), onValueChange = { pos = it.toInt() },
                        onValueChangeFinished = { if (prepared) runCatching { player.seekTo(pos) } },
                        valueRange = 0f..maxOf(dur, 1).toFloat(), enabled = prepared)
                    Row { Text(mmss(pos), fontSize = 12.sp); Spacer(Modifier.weight(1f)); Text(mmss(dur), fontSize = 12.sp) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { play(if (idx > 0) idx - 1 else 0) }) { Text("⏮") }
                        Button(onClick = {
                            if (idx < 0) play(0)
                            else if (playing) { player.pause(); playing = false } else if (prepared) { player.start(); playing = true }
                        }) { Text(if (playing) "⏸" else "▶") }
                        Button(onClick = { if (idx + 1 < tracks.size) play(idx + 1) }) { Text("⏭") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(tracks) { i, t ->
                        NeonCard(Modifier.fillMaxWidth(), onClick = { play(i) }) { Text((if (i == idx) "▶ " else "") + t.name, maxLines = 1) }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Video
@Composable
fun VideoScreen(nav: NavController) {
    val ctx = LocalContext.current
    var source by remember { mutableStateOf<Uri?>(null) }
    var url by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) source = it }
    ScreenScaffold("Videos", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AndroidView(
                factory = { c ->
                    VideoView(c).apply {
                        val mc = MediaController(c); mc.setAnchorView(this); setMediaController(mc)
                        setOnErrorListener { _, _, _ -> ctx.toast("No se pudo reproducir el video"); true }
                    }
                },
                update = { vv ->
                    val s = source
                    if (s != null && vv.tag != s) { vv.tag = s; vv.setVideoURI(s); vv.setOnPreparedListener { it.start() } }
                },
                modifier = Modifier.fillMaxWidth().height(240.dp).then(Modifier)
            )
            Button(onClick = { pick.launch(arrayOf("video/*")) }, modifier = Modifier.fillMaxWidth()) { Text("📂 Abrir video del dispositivo") }
            OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("O pega un enlace directo (https://…mp4)") })
            OutlinedButton(onClick = {
                if (url.startsWith("http://") || url.startsWith("https://")) source = Uri.parse(url.trim()) else ctx.toast("Ingresa un enlace http(s)")
            }, modifier = Modifier.fillMaxWidth()) { Text("▶ Reproducir enlace") }
        }
    }
}
