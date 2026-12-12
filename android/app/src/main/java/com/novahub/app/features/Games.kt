package com.novahub.app.features

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novahub.app.ui.NeonCard
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.log2
import kotlin.random.Random

data class GameInfo(val key: String, val title: String, val desc: String)

val GAME_CATALOG = listOf(
    GameInfo("meteor", "☄️ Esquiva meteoros", "Pilota tu nave entre las rocas"),
    GameInfo("pulse", "🎯 Pulso", "Toca justo en la zona verde"),
    GameInfo("maze", "🌠 Laberinto del cometa", "Laberintos nuevos cada nivel"),
    GameInfo("tower", "🏗️ Torre de bloques", "Apila sin pasarte"),
    GameInfo("stroop", "🌈 Choque de colores", "Tu cerebro contra la tinta"),
    GameInfo("pattern", "💡 Patrón relámpago", "Memoriza las luces"),
    GameInfo("lights", "✨ Apaga las estrellas", "Un rompecabezas de luces"),
    GameInfo("duel", "⚔️ Duelo de reflejos", "2 jugadores en un mismo teléfono"),
    GameInfo("snake", "🐍 Serpiente", "Come, crece y no choques"),
    GameInfo("g2048", "🔢 2048", "Desliza y une los números"),
    GameInfo("mines", "💣 Buscaminas", "Descubre sin explotar"),
    GameInfo("c4", "🔴 Cuatro en línea", "Contra la computadora"),
    GameInfo("ttt", "⭕ Tres en raya", "Contra la computadora (¡no es fácil de vencer!)"),
    GameInfo("mem", "🃏 Memoria", "Encuentra todas las parejas"),
    GameInfo("num", "🎯 Adivina el número", "Del 1 al 100 con pistas"),
    GameInfo("hang", "🔤 Ahorcado", "Adivina la palabra"),
    GameInfo("rps", "✊ Piedra, papel o tijera", "Mejor de muchas rondas"),
    GameInfo("simon", "🎨 Simón dice", "Repite la secuencia de colores"),
    GameInfo("mole", "🔨 Golpea al topo", "30 segundos, ¡rápido!"),
    GameInfo("react", "⚡ Reflejos", "Mide tu tiempo de reacción"),
    GameInfo("math", "➕ Mates rápidas", "Cuentas contra el reloj"),
    GameInfo("scr", "🔀 Ordena la palabra", "Letras desordenadas"),
    GameInfo("dice", "🎲 Dados y moneda", "Suerte al instante"),
    GameInfo("click", "⭐ Nova Clicker", "Junta energía y mejora"),
)

@Composable
fun NewGame(key: String) {
    when (key) {
        "snake" -> SnakeGame()
        "g2048" -> Game2048()
        "mines" -> Minesweeper()
        "c4" -> ConnectFour()
        "hang" -> Hangman()
        "rps" -> RockPaperScissors()
        "simon" -> SimonGame()
        "mole" -> MoleGame()
        "react" -> ReactionGame()
        "math" -> QuickMath()
        "scr" -> WordScramble()
        "dice" -> DiceCoin()
        "click" -> NovaClicker()
        else -> OriginalGame(key)
    }
}

// ---------------------------------------------------------------- Serpiente
@Composable
private fun SnakeGame() {
    val n = 16
    var snake by remember { mutableStateOf(listOf(8 to 8, 7 to 8, 6 to 8)) }
    var nextDir by remember { mutableStateOf(1 to 0) }
    var lastDir by remember { mutableStateOf(1 to 0) }
    var food by remember { mutableStateOf(12 to 8) }
    var score by remember { mutableIntStateOf(0) }
    var dead by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    var best by remember { mutableIntStateOf(0) }

    fun turn(d: Pair<Int, Int>) { if (d.first != -lastDir.first || d.second != -lastDir.second) nextDir = d }
    fun reset() {
        snake = listOf(8 to 8, 7 to 8, 6 to 8); nextDir = 1 to 0; lastDir = 1 to 0; food = 12 to 8
        score = 0; dead = false; started = true
    }

    LaunchedEffect(started, dead) {
        while (started && !dead) {
            delay(190L)
            lastDir = nextDir
            val h = snake.first()
            val nh = (h.first + lastDir.first) to (h.second + lastDir.second)
            if (nh.first !in 0 until n || nh.second !in 0 until n || nh in snake.dropLast(1)) {
                dead = true; if (score > best) best = score
                break
            }
            val ate = nh == food
            snake = listOf(nh) + (if (ate) snake else snake.dropLast(1))
            if (ate) {
                score++
                var f = Random.nextInt(n) to Random.nextInt(n)
                while (f in snake) f = Random.nextInt(n) to Random.nextInt(n)
                food = f
            }
        }
    }

    Text("Puntos: $score   ·   Récord: $best", fontWeight = FontWeight.Bold)
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0B0718))
            .pointerInput(Unit) {
                var dx = 0f; var dy = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDragEnd = { if (abs(dx) > abs(dy)) turn(if (dx > 0) 1 to 0 else -1 to 0) else turn(if (dy > 0) 0 to 1 else 0 to -1) }
                ) { _, d -> dx += d.x; dy += d.y }
            }
    ) {
        val c = size.width / n
        drawRect(Color(0xFFFB7185), Offset(food.first * c + 2f, food.second * c + 2f), Size(c - 4f, c - 4f))
        snake.forEachIndexed { i, p ->
            drawRect(if (i == 0) Color(0xFF38BDF8) else Color(0xFF8B5CF6), Offset(p.first * c + 1f, p.second * c + 1f), Size(c - 2f, c - 2f))
        }
    }
    if (!started || dead) Button(onClick = { reset() }) { Text(if (dead) "💀 Reintentar" else "Empezar") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Button(onClick = { turn(0 to -1) }) { Text("▲") }
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            Button(onClick = { turn(-1 to 0) }) { Text("◀") }
            Button(onClick = { turn(1 to 0) }) { Text("▶") }
        }
        Button(onClick = { turn(0 to 1) }) { Text("▼") }
    }
}

// ---------------------------------------------------------------- 2048
private fun slide(line: List<Int>): Pair<List<Int>, Int> {
    val t = line.filter { it != 0 }
    val out = mutableListOf<Int>(); var gain = 0; var i = 0
    while (i < t.size) {
        if (i + 1 < t.size && t[i] == t[i + 1]) { out.add(t[i] * 2); gain += t[i] * 2; i += 2 } else { out.add(t[i]); i++ }
    }
    while (out.size < 4) out.add(0)
    return out to gain
}

private fun move2048(b: List<Int>, dir: Int): Pair<List<Int>, Int> {
    val nb = b.toMutableList(); var gain = 0
    for (k in 0..3) {
        val idx = when (dir) {
            0 -> (0..3).map { k * 4 + it }
            1 -> (3 downTo 0).map { k * 4 + it }
            2 -> (0..3).map { it * 4 + k }
            else -> (3 downTo 0).map { it * 4 + k }
        }
        val (r, g) = slide(idx.map { b[it] })
        idx.forEachIndexed { j, p -> nb[p] = r[j] }
        gain += g
    }
    return nb to gain
}

private fun addTile(b: List<Int>): List<Int> {
    val empty = b.indices.filter { b[it] == 0 }
    if (empty.isEmpty()) return b
    val n = b.toMutableList(); n[empty.random()] = if (Random.nextInt(10) == 0) 4 else 2
    return n
}

@Composable
private fun Game2048() {
    var board by remember { mutableStateOf(addTile(addTile(List(16) { 0 }))) }
    var score by remember { mutableIntStateOf(0) }
    val over = (0..3).all { move2048(board, it).first == board }
    fun go(d: Int) {
        val (nb, g) = move2048(board, d)
        if (nb != board) { board = addTile(nb); score += g }
    }
    Text("Puntos: $score" + if (over) "   ·   💀 Sin movimientos" else "", fontWeight = FontWeight.Bold)
    Column(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1340)).padding(6.dp)
            .pointerInput(board) {
                var dx = 0f; var dy = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDragEnd = {
                        if (abs(dx) > 40f || abs(dy) > 40f) {
                            if (abs(dx) > abs(dy)) go(if (dx > 0) 1 else 0) else go(if (dy > 0) 3 else 2)
                        }
                    }
                ) { _, d -> dx += d.x; dy += d.y }
            }
    ) {
        for (r in 0..3) Row(Modifier.weight(1f)) {
            for (c in 0..3) {
                val v = board[r * 4 + c]
                val a = if (v == 0) 0.08f else (0.18f + log2(v.toFloat()) * 0.07f).coerceAtMost(1f)
                Box(
                    Modifier.weight(1f).fillMaxHeight().padding(3.dp).clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF8B5CF6).copy(alpha = a)),
                    contentAlignment = Alignment.Center
                ) {
                    if (v != 0) Text(v.toString(), fontWeight = FontWeight.Bold, fontSize = if (v < 100) 28.sp else if (v < 1000) 22.sp else 17.sp)
                }
            }
        }
    }
    Text("Desliza el dedo sobre el tablero o usa los botones", fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { go(0) }) { Text("◀") }
        Button(onClick = { go(2) }) { Text("▲") }
        Button(onClick = { go(3) }) { Text("▼") }
        Button(onClick = { go(1) }) { Text("▶") }
    }
    OutlinedButton(onClick = { board = addTile(addTile(List(16) { 0 })); score = 0 }) { Text("Reiniciar") }
}

// ---------------------------------------------------------------- Buscaminas
@Composable
private fun Minesweeper() {
    val n = 8; val total = 10
    var mines by remember { mutableStateOf(setOf<Int>()) }
    var open by remember { mutableStateOf(setOf<Int>()) }
    var flags by remember { mutableStateOf(setOf<Int>()) }
    var flagMode by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    val won = mines.isNotEmpty() && !over && open.size == n * n - total

    fun near(i: Int): List<Int> {
        val r = i / n; val c = i % n; val l = mutableListOf<Int>()
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val rr = r + dr; val cc = c + dc
            if (rr in 0 until n && cc in 0 until n) l.add(rr * n + cc)
        }
        return l
    }
    fun tap(i: Int) {
        if (over || won || i in open) return
        if (flagMode) { flags = if (i in flags) flags - i else flags + i; return }
        if (i in flags) return
        var m = mines
        if (m.isEmpty()) {
            val safe = near(i).toSet() + i
            m = (0 until n * n).filter { it !in safe }.shuffled().take(total).toSet(); mines = m
        }
        if (i in m) { over = true; open = open + i; return }
        val o = open.toMutableSet(); val stack = mutableListOf(i)
        while (stack.isNotEmpty()) {
            val x = stack.removeAt(stack.lastIndex)
            if (x in o) continue
            o.add(x)
            if (near(x).none { it in m }) near(x).forEach { if (it !in o) stack.add(it) }
        }
        open = o
    }

    Text(
        when { won -> "🎉 ¡Ganaste!"; over -> "💥 ¡Boom!"; else -> "Minas: $total · Banderas: ${flags.size}" },
        fontWeight = FontWeight.Bold
    )
    for (r in 0 until n) Row(Modifier.fillMaxWidth()) {
        for (c in 0 until n) {
            val i = r * n + c
            val isOpen = i in open
            val txt = when {
                over && i in mines -> "💣"
                isOpen -> near(i).count { it in mines }.let { if (it == 0) "" else it.toString() }
                i in flags -> "🚩"
                else -> ""
            }
            Box(
                Modifier.weight(1f).aspectRatio(1f).padding(1.5.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (isOpen) Color(0xFF0B0718) else Color(0xFF2A1F4D)).clickable { tap(i) },
                contentAlignment = Alignment.Center
            ) { Text(txt, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = flagMode, onClick = { flagMode = !flagMode }, label = { Text("🚩 Poner bandera") })
        OutlinedButton(onClick = { mines = emptySet(); open = emptySet(); flags = emptySet(); over = false }) { Text("Reiniciar") }
    }
}

// ---------------------------------------------------------------- Cuatro en línea
private fun c4Win(b: List<Int>, p: Int): Boolean {
    for (r in 0..5) for (c in 0..6) for ((dr, dc) in listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)) {
        var ok = true
        for (k in 0..3) {
            val rr = r + dr * k; val cc = c + dc * k
            if (rr !in 0..5 || cc !in 0..6 || b[rr * 7 + cc] != p) { ok = false; break }
        }
        if (ok) return true
    }
    return false
}

private fun c4Drop(b: List<Int>, col: Int, p: Int): List<Int>? {
    for (r in 5 downTo 0) if (b[r * 7 + col] == 0) { val n = b.toMutableList(); n[r * 7 + col] = p; return n }
    return null
}

@Composable
private fun ConnectFour() {
    var board by remember { mutableStateOf(List(42) { 0 }) }
    var status by remember { mutableStateOf("Tu turno (🔴)") }
    var done by remember { mutableStateOf(false) }
    fun play(col: Int) {
        if (done) return
        val b1 = c4Drop(board, col, 1) ?: return
        board = b1
        if (c4Win(b1, 1)) { status = "🎉 ¡Ganaste!"; done = true; return }
        if (b1.none { it == 0 }) { status = "Empate"; done = true; return }
        val order = listOf(3, 2, 4, 1, 5, 0, 6)
        val pick = order.firstOrNull { c -> c4Drop(b1, c, 2)?.let { c4Win(it, 2) } == true }
            ?: order.firstOrNull { c -> c4Drop(b1, c, 1)?.let { c4Win(it, 1) } == true }
            ?: order.filter { c4Drop(b1, it, 2) != null }.let { if (Random.nextInt(4) == 0) it.random() else it.first() }
        val b2 = c4Drop(b1, pick, 2)!!
        board = b2
        if (c4Win(b2, 2)) { status = "🤖 Ganó la computadora"; done = true }
        else if (b2.none { it == 0 }) { status = "Empate"; done = true }
    }
    Text(status, fontWeight = FontWeight.Bold)
    Row(Modifier.fillMaxWidth()) {
        for (c in 0..6) TextButton(onClick = { play(c) }, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("▼") }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF1D4ED8)).padding(4.dp)) {
        for (r in 0..5) Row(Modifier.fillMaxWidth()) {
            for (c in 0..6) {
                val v = board[r * 7 + c]
                Box(
                    Modifier.weight(1f).aspectRatio(1f).padding(3.dp).clip(CircleShape)
                        .background(when (v) { 1 -> Color(0xFFEF4444); 2 -> Color(0xFFFACC15); else -> Color(0xFF0B0718) })
                )
            }
        }
    }
    OutlinedButton(onClick = { board = List(42) { 0 }; status = "Tu turno (🔴)"; done = false }) { Text("Reiniciar") }
}

// ---------------------------------------------------------------- Ahorcado
@Composable
private fun Hangman() {
    val words = remember {
        listOf("ANDROID", "GALAXIA", "PLANETA", "TECLADO", "MONTAÑA", "CHOCOLATE", "ELEFANTE", "BIBLIOTECA", "AVENTURA",
            "MARIPOSA", "ORDENADOR", "TELEFONO", "ESTRELLA", "DINOSAURIO", "FUTBOL", "GUITARRA", "CASCADA", "ASTRONAUTA")
    }
    var word by remember { mutableStateOf(words.random()) }
    var guessed by remember { mutableStateOf(setOf<Char>()) }
    val wrong = guessed.count { it !in word }
    val won = word.all { it in guessed }
    val lost = wrong >= 6
    Text(word.map { if (it in guessed || lost) it.toString() else "_" }.joinToString(" "), fontSize = 30.sp, fontWeight = FontWeight.Bold)
    Text(
        when { won -> "🎉 ¡Lo lograste!"; lost -> "💀 Perdiste. Era $word"; else -> "Errores: $wrong/6" },
        fontWeight = FontWeight.Bold
    )
    "ABCDEFGHIJKLMNÑOPQRSTUVWXYZ".chunked(7).forEach { rowLetters ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            rowLetters.forEach { ch ->
                Button(
                    onClick = { guessed = guessed + ch }, enabled = ch !in guessed && !won && !lost,
                    contentPadding = PaddingValues(0.dp), modifier = Modifier.size(42.dp)
                ) { Text(ch.toString()) }
            }
        }
    }
    OutlinedButton(onClick = { word = words.random(); guessed = emptySet() }) { Text("Nueva palabra") }
}

// ---------------------------------------------------------------- Piedra, papel o tijera
@Composable
private fun RockPaperScissors() {
    val opts = listOf("✊ Piedra", "✋ Papel", "✌️ Tijera")
    var you by remember { mutableIntStateOf(0) }
    var pc by remember { mutableIntStateOf(0) }
    var last by remember { mutableStateOf("Elige una opción") }
    Text("Tú $you  —  $pc  PC", fontSize = 22.sp, fontWeight = FontWeight.Bold)
    Text(last)
    opts.forEachIndexed { i, label ->
        Button(onClick = {
            val c = Random.nextInt(3)
            last = "Tú: ${opts[i]}   ·   PC: ${opts[c]}\n" + when {
                c == i -> "Empate"
                (i + 1) % 3 == c -> { pc++; "Gana la PC" }
                else -> { you++; "¡Ganaste!" }
            }
        }, Modifier.fillMaxWidth()) { Text(label, fontSize = 20.sp) }
    }
    OutlinedButton(onClick = { you = 0; pc = 0; last = "Elige una opción" }) { Text("Reiniciar") }
}

// ---------------------------------------------------------------- Simón dice
@Composable
private fun SimonGame() {
    val colors = listOf(Color(0xFFEF4444), Color(0xFF22C55E), Color(0xFF3B82F6), Color(0xFFFACC15))
    var seq by remember { mutableStateOf(listOf<Int>()) }
    var lit by remember { mutableIntStateOf(-1) }
    var pos by remember { mutableIntStateOf(0) }
    var accepting by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("Pulsa Empezar") }
    var best by remember { mutableIntStateOf(0) }

    LaunchedEffect(seq) {
        if (seq.isEmpty()) return@LaunchedEffect
        accepting = false; msg = "Mira..."
        delay(600)
        for (c in seq) { lit = c; delay(450); lit = -1; delay(200) }
        pos = 0; accepting = true; msg = "Tu turno"
    }
    fun tap(c: Int) {
        if (!accepting) return
        if (c == seq[pos]) {
            pos++
            if (pos == seq.size) { accepting = false; if (seq.size > best) best = seq.size; seq = seq + Random.nextInt(4) }
        } else {
            accepting = false; msg = "💀 Fallaste en el nivel ${seq.size}"; seq = emptyList()
        }
    }
    Text("$msg   ·   Nivel: ${seq.size}   ·   Récord: $best", fontWeight = FontWeight.Bold)
    for (r in 0..1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (c in 0..1) {
            val id = r * 2 + c
            Box(
                Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(20.dp))
                    .background(colors[id].copy(alpha = if (lit == id) 1f else 0.4f)).clickable { tap(id) }
            )
        }
    }
    Button(onClick = { seq = listOf(Random.nextInt(4)) }) { Text(if (seq.isEmpty()) "Empezar" else "Reiniciar") }
}

// ---------------------------------------------------------------- Topos
@Composable
private fun MoleGame() {
    var running by remember { mutableStateOf(false) }
    var mole by remember { mutableIntStateOf(-1) }
    var score by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(30) }
    var best by remember { mutableIntStateOf(0) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var elapsed = 0
        while (elapsed < 30000) {
            mole = Random.nextInt(9); left = (30000 - elapsed) / 1000
            delay(700); elapsed += 700
        }
        mole = -1; left = 0; running = false
        if (score > best) best = score
    }
    Text("⏱ $left s   ·   Puntos: $score   ·   Récord: $best", fontWeight = FontWeight.Bold)
    for (r in 0..2) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (c in 0..2) {
            val i = r * 3 + c
            NeonCard(Modifier.size(96.dp), onClick = { if (running && i == mole) { score++; mole = -1 } }) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(if (i == mole) "🐹" else "", fontSize = 34.sp) }
            }
        }
    }
    Button(onClick = { score = 0; left = 30; running = false }, enabled = !running) { Text("Reiniciar puntos") }
    Button(onClick = { score = 0; running = true }, enabled = !running) { Text("¡Empezar!") }
}

// ---------------------------------------------------------------- Reflejos
@Composable
private fun ReactionGame() {
    var state by remember { mutableStateOf("idle") }
    var t0 by remember { mutableLongStateOf(0L) }
    var ms by remember { mutableLongStateOf(0L) }
    var best by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state) {
        if (state == "wait") { delay(Random.nextLong(1500, 4500)); t0 = System.currentTimeMillis(); state = "go" }
    }
    val color = when (state) { "go" -> Color(0xFF22C55E); "wait" -> Color(0xFFEF4444); else -> Color(0xFF2A1F4D) }
    val label = when (state) {
        "idle" -> "Toca para empezar"; "wait" -> "Espera el verde..."; "go" -> "¡YA!"
        "early" -> "¡Muy pronto! Toca para reintentar"; else -> "$ms ms\nToca para repetir"
    }
    if (best > 0) Text("Mejor tiempo: $best ms", fontWeight = FontWeight.Bold)
    Box(
        Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(24.dp)).background(color).clickable {
            when (state) {
                "idle", "early", "result" -> state = "wait"
                "wait" -> state = "early"
                "go" -> { ms = System.currentTimeMillis() - t0; if (best == 0L || ms < best) best = ms; state = "result" }
            }
        },
        contentAlignment = Alignment.Center
    ) { Text(label, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

// ---------------------------------------------------------------- Mates rápidas
private class MathQ(val text: String, val options: List<Int>, val answer: Int)

private fun newMathQ(): MathQ {
    val a = Random.nextInt(2, 13); val b = Random.nextInt(2, 13)
    val (t, ans) = when (Random.nextInt(3)) {
        0 -> "$a + $b" to (a + b)
        1 -> "${a + b} - $b" to a
        else -> "$a × $b" to (a * b)
    }
    val opts = mutableSetOf(ans)
    while (opts.size < 4) { val x = ans + Random.nextInt(-6, 7); if (x > 0) opts.add(x) }
    return MathQ(t, opts.shuffled(), ans)
}

@Composable
private fun QuickMath() {
    var q by remember { mutableStateOf(newMathQ()) }
    var running by remember { mutableStateOf(false) }
    var left by remember { mutableIntStateOf(30) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(0) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (left > 0) { delay(1000); left-- }
        running = false; if (score > best) best = score
    }
    Text("⏱ $left s   ·   Aciertos: $score   ·   Récord: $best", fontWeight = FontWeight.Bold)
    Text(if (running) q.text + " = ?" else "¿Listo?", fontSize = 40.sp, fontWeight = FontWeight.Black)
    if (running) {
        for (row in q.options.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (o in row) Button(onClick = { if (o == q.answer) score++ else if (score > 0) score--; q = newMathQ() }, Modifier.width(140.dp)) {
                Text(o.toString(), fontSize = 22.sp)
            }
        }
    } else Button(onClick = { score = 0; left = 30; q = newMathQ(); running = true }) { Text("¡Empezar!") }
}

// ---------------------------------------------------------------- Ordena la palabra
@Composable
private fun WordScramble() {
    val words = remember {
        listOf("COMPUTADORA", "ESCUELA", "VENTANA", "NARANJA", "CAMINATA", "RELOJ", "MUSICA", "PLAYA", "CUADERNO", "GALLETA",
            "CIUDAD", "VOLCAN", "MOCHILA", "PELICULA", "JIRAFA", "BICICLETA")
    }
    fun mix(w: String): String { var s = w.toList().shuffled().joinToString(""); while (s == w) s = w.toList().shuffled().joinToString(""); return s }
    var word by remember { mutableStateOf(words.random()) }
    var mixed by remember { mutableStateOf(mix(word)) }
    var answer by remember { mutableStateOf("") }
    var score by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf("Ordena las letras") }
    Text("Puntos: $score", fontWeight = FontWeight.Bold)
    Text(mixed.toList().joinToString(" "), fontSize = 32.sp, fontWeight = FontWeight.Black)
    Text(msg)
    OutlinedTextField(answer, { answer = it.uppercase() }, label = { Text("Tu respuesta") }, singleLine = true)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            if (answer.trim() == word) {
                score++; msg = "🎉 ¡Correcto!"; word = words.random(); mixed = mix(word); answer = ""
            } else msg = "❌ Intenta otra vez"
        }) { Text("Comprobar") }
        OutlinedButton(onClick = { msg = "Era $word"; word = words.random(); mixed = mix(word); answer = "" }) { Text("Saltar") }
    }
}

// ---------------------------------------------------------------- Dados y moneda
@Composable
private fun DiceCoin() {
    var dice by remember { mutableStateOf(listOf(1, 1)) }
    var coin by remember { mutableStateOf("—") }
    val faces = listOf("⚀", "⚁", "⚂", "⚃", "⚄", "⚅")
    Text("Dados", fontWeight = FontWeight.Bold)
    Text(dice.joinToString("  ") { faces[it - 1] }, fontSize = 70.sp)
    Text("Suma: ${dice.sum()}")
    Button(onClick = { dice = listOf(Random.nextInt(1, 7), Random.nextInt(1, 7)) }) { Text("🎲 Tirar dados") }
    Spacer(Modifier.height(12.dp))
    Text("Moneda", fontWeight = FontWeight.Bold)
    Text(coin, fontSize = 40.sp, fontWeight = FontWeight.Black)
    Button(onClick = { coin = if (Random.nextBoolean()) "🪙 Cara" else "🪙 Cruz" }) { Text("Lanzar moneda") }
}

// ---------------------------------------------------------------- Nova Clicker
@Composable
private fun NovaClicker() {
    var energy by remember { mutableLongStateOf(0L) }
    var perClick by remember { mutableIntStateOf(1) }
    var auto by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); energy += auto } }
    val clickCost = 25L * perClick * perClick
    val autoCost = 50L * (auto + 1)
    Text("⚡ $energy", fontSize = 40.sp, fontWeight = FontWeight.Black)
    Text("+$perClick por toque   ·   +$auto por segundo")
    Box(
        Modifier.size(180.dp).clip(CircleShape).background(Color(0xFF8B5CF6)).clickable { energy += perClick },
        contentAlignment = Alignment.Center
    ) { Text("⭐", fontSize = 80.sp) }
    Button(onClick = { if (energy >= clickCost) { energy -= clickCost; perClick++ } }, enabled = energy >= clickCost, modifier = Modifier.fillMaxWidth()) {
        Text("Más fuerza (+1 por toque) — $clickCost ⚡")
    }
    Button(onClick = { if (energy >= autoCost) { energy -= autoCost; auto++ } }, enabled = energy >= autoCost, modifier = Modifier.fillMaxWidth()) {
        Text("Generador (+1 por segundo) — $autoCost ⚡")
    }
}
