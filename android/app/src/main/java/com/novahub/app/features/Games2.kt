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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun OriginalGame(key: String) {
    when (key) {
        "meteor" -> MeteorGame()
        "pulse" -> PulseGame()
        "maze" -> CometMaze()
        "tower" -> TowerGame()
        "stroop" -> ColorClash()
        "pattern" -> PatternGame()
        "lights" -> StarsOff()
        "duel" -> DuelGame()
    }
}

// ---------------------------------------------------------------- Esquiva meteoros
private class Rock(val x: Float, var y: Float, val v: Float, val star: Boolean)

@Composable
private fun MeteorGame() {
    var shipX by remember { mutableFloatStateOf(0.5f) }
    var rocks by remember { mutableStateOf(listOf<Rock>()) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var dead by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        var tick = 0
        while (running) {
            delay(30)
            tick++
            val moved = rocks.onEach { it.y += it.v }.filter { it.y < 1.1f }
            val keep = mutableListOf<Rock>(); var hit = false
            for (r in moved) {
                if (abs(r.x - shipX) < 0.08f && abs(r.y - 0.9f) < 0.06f) { if (r.star) score += 5 else hit = true } else keep.add(r)
            }
            if (tick % (18 - min(10, score / 10)) == 0) {
                keep.add(Rock(Random.nextFloat() * 0.9f + 0.05f, -0.05f, 0.012f + Random.nextFloat() * 0.012f + min(0.01f, score * 0.0002f), Random.nextInt(6) == 0))
            }
            rocks = keep
            if (tick % 10 == 0) score++
            if (hit) { dead = true; running = false; if (score > best) best = score }
        }
    }
    Text("Puntos: $score   ·   Récord: $best", fontWeight = FontWeight.Bold)
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF050310))
            .pointerInput(Unit) { detectDragGestures { _, d -> shipX = (shipX + d.x / size.width).coerceIn(0.05f, 0.95f) } }
    ) {
        for (r in rocks) {
            drawCircle(if (r.star) Color(0xFFFACC15) else Color(0xFF9A92C4), size.width * if (r.star) 0.035f else 0.05f, Offset(r.x * size.width, r.y * size.height))
        }
        drawCircle(Color(0xFF38BDF8), size.width * 0.045f, Offset(shipX * size.width, 0.9f * size.height))
        drawCircle(Color(0xFF8B5CF6), size.width * 0.025f, Offset(shipX * size.width, 0.9f * size.height - size.width * 0.04f))
    }
    Text("Arrastra el dedo para mover la nave · ⭐ da +5 · evita las rocas", fontSize = 12.sp, textAlign = TextAlign.Center)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = { shipX = (shipX - 0.12f).coerceIn(0.05f, 0.95f) }) { Text("◀") }
        Button(onClick = { shipX = (shipX + 0.12f).coerceIn(0.05f, 0.95f) }) { Text("▶") }
    }
    if (!running) Button(onClick = { rocks = emptyList(); score = 0; dead = false; shipX = 0.5f; running = true }) { Text(if (dead) "💥 Reintentar" else "Despegar") }
}

// ---------------------------------------------------------------- Pulso
@Composable
private fun PulseGame() {
    var angle by remember { mutableFloatStateOf(0f) }
    var target by remember { mutableFloatStateOf(120f) }
    var speed by remember { mutableFloatStateOf(4f) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(0) }
    var lives by remember { mutableIntStateOf(3) }
    var running by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("Toca cuando la aguja pase por la zona verde") }

    LaunchedEffect(running) { while (running) { delay(16); angle = (angle + speed) % 360f } }
    fun hit() {
        if (!running) return
        val d = abs(((angle - target + 540f) % 360f) - 180f)
        if (d < 20f) { score++; speed += 0.35f; target = Random.nextFloat() * 360f; msg = "¡Perfecto!" }
        else {
            lives--; msg = "Fallaste"
            if (lives <= 0) { running = false; if (score > best) best = score; msg = "💀 Fin. Hiciste $score" }
        }
    }
    Text("Aciertos: $score   ·   Vidas: ${"❤️".repeat(max(lives, 0))}   ·   Récord: $best", fontWeight = FontWeight.Bold)
    Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
        val cx = size.width / 2f; val cy = size.height / 2f; val r = size.width * 0.38f
        drawCircle(Color(0xFF1C1340), r, Offset(cx, cy), style = Stroke(width = 30f))
        drawArc(Color(0xFF22C55E), target - 20f - 90f, 40f, false, Offset(cx - r, cy - r), Size(2 * r, 2 * r), style = Stroke(width = 30f))
        val a = Math.toRadians((angle - 90f).toDouble())
        drawLine(Color(0xFF38BDF8), Offset(cx, cy), Offset(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat()), strokeWidth = 10f)
        drawCircle(Color(0xFF8B5CF6), 16f, Offset(cx, cy))
    }
    Text(msg, textAlign = TextAlign.Center)
    if (running) Button(onClick = { hit() }, Modifier.fillMaxWidth().height(70.dp)) { Text("¡AHORA!", fontSize = 24.sp, fontWeight = FontWeight.Black) }
    else Button(onClick = { score = 0; lives = 3; speed = 4f; angle = 0f; target = Random.nextFloat() * 360f; msg = "Toca cuando la aguja pase por la zona verde"; running = true }) { Text("Empezar") }
}

// ---------------------------------------------------------------- Laberinto del cometa
private fun genMaze(n: Int): List<Int> {
    val w = IntArray(n * n) { 15 }; val vis = BooleanArray(n * n)
    val st = mutableListOf(0); vis[0] = true
    while (st.isNotEmpty()) {
        val c = st.last(); val r = c / n; val col = c % n
        val nb = mutableListOf<Int>()
        if (r > 0 && !vis[c - n]) nb.add(0)
        if (col < n - 1 && !vis[c + 1]) nb.add(1)
        if (r < n - 1 && !vis[c + n]) nb.add(2)
        if (col > 0 && !vis[c - 1]) nb.add(3)
        if (nb.isEmpty()) { st.removeAt(st.lastIndex); continue }
        val d = nb.random()
        val nx = when (d) { 0 -> c - n; 1 -> c + 1; 2 -> c + n; else -> c - 1 }
        w[c] = w[c] and (1 shl d).inv(); w[nx] = w[nx] and (1 shl ((d + 2) % 4)).inv()
        vis[nx] = true; st.add(nx)
    }
    return w.toList()
}

@Composable
private fun CometMaze() {
    var level by remember { mutableIntStateOf(1) }
    val n = min(6 + level, 14)
    var walls by remember { mutableStateOf(genMaze(6 + 1)) }
    var pos by remember { mutableIntStateOf(0) }
    var moves by remember { mutableIntStateOf(0) }

    fun go(d: Int) {
        if ((walls[pos] and (1 shl d)) != 0) return
        pos = when (d) { 0 -> pos - n; 1 -> pos + 1; 2 -> pos + n; else -> pos - 1 }
        moves++
        if (pos == n * n - 1) { level++; moves = 0; pos = 0; walls = genMaze(min(6 + level, 14)) }
    }
    Text("Nivel $level   ·   Pasos: $moves", fontWeight = FontWeight.Bold)
    Canvas(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color(0xFF0B0718))
            .pointerInput(pos, level) {
                var dx = 0f; var dy = 0f
                detectDragGestures(
                    onDragStart = { dx = 0f; dy = 0f },
                    onDragEnd = {
                        if (abs(dx) > 30f || abs(dy) > 30f) {
                            if (abs(dx) > abs(dy)) go(if (dx > 0) 1 else 3) else go(if (dy > 0) 2 else 0)
                        }
                    }
                ) { _, d -> dx += d.x; dy += d.y }
            }
    ) {
        val c = size.width / n
        drawRect(Color(0xFF22C55E), Offset((n - 1) * c + 4f, (n - 1) * c + 4f), Size(c - 8f, c - 8f))
        for (i in 0 until n * n) {
            val x = (i % n) * c; val y = (i / n) * c; val w = walls[i]
            val col = Color(0xFF8B5CF6)
            if (w and 1 != 0) drawLine(col, Offset(x, y), Offset(x + c, y), 4f)
            if (w and 2 != 0) drawLine(col, Offset(x + c, y), Offset(x + c, y + c), 4f)
            if (w and 4 != 0) drawLine(col, Offset(x, y + c), Offset(x + c, y + c), 4f)
            if (w and 8 != 0) drawLine(col, Offset(x, y), Offset(x, y + c), 4f)
        }
        drawCircle(Color(0xFF38BDF8), c * 0.3f, Offset((pos % n) * c + c / 2, (pos / n) * c + c / 2))
    }
    Text("Lleva el cometa a la esquina verde. Desliza el dedo o usa los botones.", fontSize = 12.sp, textAlign = TextAlign.Center)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(onClick = { go(0) }) { Text("▲") }
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            Button(onClick = { go(3) }) { Text("◀") }
            Button(onClick = { go(1) }) { Text("▶") }
        }
        Button(onClick = { go(2) }) { Text("▼") }
    }
    OutlinedButton(onClick = { level = 1; moves = 0; pos = 0; walls = genMaze(7) }) { Text("Reiniciar") }
}

// ---------------------------------------------------------------- Torre de bloques
@Composable
private fun TowerGame() {
    var stack by remember { mutableStateOf(listOf(0.3f to 0.4f)) }
    var px by remember { mutableFloatStateOf(0f) }
    var dir by remember { mutableFloatStateOf(1f) }
    var over by remember { mutableStateOf(false) }
    var best by remember { mutableIntStateOf(0) }
    val cur = stack.last().second

    LaunchedEffect(over, stack) {
        while (!over) {
            delay(16)
            val sp = 0.008f + stack.size * 0.0003f
            var nx = px + dir * sp
            if (nx < 0f) { nx = 0f; dir = 1f }
            if (nx > 1f - cur) { nx = 1f - cur; dir = -1f }
            px = nx
        }
    }
    fun drop() {
        if (over) { stack = listOf(0.3f to 0.4f); px = 0f; over = false; return }
        val top = stack.last()
        val l = max(px, top.first); val r = min(px + cur, top.first + top.second)
        if (r - l <= 0.005f) { over = true; if (stack.size - 1 > best) best = stack.size - 1 }
        else stack = stack + (l to (r - l))
    }
    Text("Pisos: ${stack.size - 1}   ·   Récord: $best", fontWeight = FontWeight.Bold)
    Canvas(Modifier.fillMaxWidth().aspectRatio(0.8f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0B0718)).clickable { drop() }) {
        val bh = size.height / 14f
        val vis = stack.takeLast(13)
        vis.forEachIndexed { i, b ->
            val hue = ((stack.size - vis.size + i) * 17f) % 360f
            drawRect(Color.hsv(hue, 0.6f, 1f), Offset(b.first * size.width, size.height - (i + 1) * bh), Size(b.second * size.width, bh - 3f))
        }
        if (!over) drawRect(Color.White, Offset(px * size.width, size.height - (vis.size + 1) * bh), Size(cur * size.width, bh - 3f))
    }
    Button(onClick = { drop() }, Modifier.fillMaxWidth().height(60.dp)) { Text(if (over) "💥 Reintentar" else "Soltar bloque", fontSize = 20.sp) }
}

// ---------------------------------------------------------------- Choque de colores
@Composable
private fun ColorClash() {
    val names = remember { listOf("ROJO", "VERDE", "AZUL", "AMARILLO", "VIOLETA", "NARANJA") }
    val cols = remember { listOf(Color(0xFFEF4444), Color(0xFF22C55E), Color(0xFF3B82F6), Color(0xFFFACC15), Color(0xFFA855F7), Color(0xFFFB923C)) }
    fun newRound(): Pair<Int, Int> { val w = Random.nextInt(6); var ink = Random.nextInt(6); while (ink == w) ink = Random.nextInt(6); return w to ink }
    var round by remember { mutableStateOf(newRound()) }
    var options by remember { mutableStateOf((listOf(round.second) + (0..5).filter { it != round.second }.shuffled().take(3)).shuffled()) }
    var running by remember { mutableStateOf(false) }
    var left by remember { mutableIntStateOf(30) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(0) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        while (left > 0) { delay(1000); left-- }
        running = false; if (score > best) best = score
    }
    Text("⏱ $left s   ·   Puntos: $score   ·   Récord: $best", fontWeight = FontWeight.Bold)
    Text("Elige el COLOR de la tinta, no lo que dice la palabra", fontSize = 13.sp, textAlign = TextAlign.Center)
    if (running) {
        Text(names[round.first], fontSize = 52.sp, fontWeight = FontWeight.Black, color = cols[round.second])
        for (row in options.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (o in row) Button(onClick = {
                if (o == round.second) score++ else if (score > 0) score--
                round = newRound(); options = (listOf(round.second) + (0..5).filter { it != round.second }.shuffled().take(3)).shuffled()
            }, Modifier.width(150.dp)) { Text(names[o]) }
        }
    } else Button(onClick = { score = 0; left = 30; round = newRound(); options = (listOf(round.second) + (0..5).filter { it != round.second }.shuffled().take(3)).shuffled(); running = true }) { Text("¡Empezar!") }
}

// ---------------------------------------------------------------- Patrón relámpago
@Composable
private fun PatternGame() {
    var round by remember { mutableIntStateOf(0) }
    var target by remember { mutableStateOf(setOf<Int>()) }
    var picked by remember { mutableStateOf(setOf<Int>()) }
    var showing by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var best by remember { mutableIntStateOf(0) }
    LaunchedEffect(round) {
        if (round == 0) return@LaunchedEffect
        target = (0 until 16).shuffled().take(min(2 + round, 10)).toSet(); picked = emptySet(); showing = true
        delay(1000L + round * 120L); showing = false
    }
    fun tap(i: Int) {
        if (showing || round == 0 || over) return
        if (i in target) { picked = picked + i; if (picked == target) { if (round > best) best = round; round++ } }
        else over = true
    }
    Text(if (over) "💀 Llegaste a la ronda $round" else if (round == 0) "Memoriza las luces y repítelas" else if (showing) "Memoriza..." else "Ahora tú", fontWeight = FontWeight.Bold)
    Text("Ronda: $round   ·   Récord: $best")
    for (r in 0..3) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (c in 0..3) {
            val i = r * 4 + c
            val color = when {
                showing && i in target -> Color(0xFF38BDF8)
                i in picked -> Color(0xFF22C55E)
                over && i in target -> Color(0xFFFB7185)
                else -> Color(0xFF2A1F4D)
            }
            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(color).clickable { tap(i) })
        }
    }
    Button(onClick = { over = false; picked = emptySet(); target = emptySet(); round = 0; round = 1 }) { Text(if (round == 0) "Empezar" else "Reiniciar") }
}

// ---------------------------------------------------------------- Apaga las estrellas
private fun toggleStars(b: List<Boolean>, i: Int): List<Boolean> {
    val n = b.toMutableList(); val r = i / 5; val c = i % 5
    fun flip(rr: Int, cc: Int) { if (rr in 0..4 && cc in 0..4) n[rr * 5 + cc] = !n[rr * 5 + cc] }
    flip(r, c); flip(r - 1, c); flip(r + 1, c); flip(r, c - 1); flip(r, c + 1)
    return n
}

private fun newStars(): List<Boolean> {
    var b = List(25) { false }
    repeat(8) { b = toggleStars(b, Random.nextInt(25)) }
    if (b.none { it }) b = toggleStars(b, 12)
    return b
}

@Composable
private fun StarsOff() {
    var board by remember { mutableStateOf(newStars()) }
    var moves by remember { mutableIntStateOf(0) }
    val won = board.none { it }
    Text(if (won) "🎉 ¡Cielo apagado en $moves toques!" else "Toques: $moves", fontWeight = FontWeight.Bold)
    Text("Cada toque cambia esa estrella y las de al lado. Apágalas todas.", fontSize = 12.sp, textAlign = TextAlign.Center)
    for (r in 0..4) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (c in 0..4) {
            val i = r * 5 + c
            Box(
                Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (board[i]) Color(0xFF8B5CF6) else Color(0xFF1C1340))
                    .clickable { if (!won) { board = toggleStars(board, i); moves++ } },
                contentAlignment = Alignment.Center
            ) { Text(if (board[i]) "⭐" else "", fontSize = 26.sp) }
        }
    }
    OutlinedButton(onClick = { board = newStars(); moves = 0 }) { Text("Nuevo cielo") }
}

// ---------------------------------------------------------------- Duelo de reflejos (2 jugadores)
@Composable
private fun DuelGame() {
    var state by remember { mutableStateOf("idle") }
    var s1 by remember { mutableIntStateOf(0) }
    var s2 by remember { mutableIntStateOf(0) }
    var msg by remember { mutableStateOf("Cada jugador toca su lado cuando todo se ponga verde") }
    LaunchedEffect(state) { if (state == "wait") { delay(Random.nextLong(2000, 5000)); state = "go" } }
    fun win(p: Int, text: String) { if (p == 1) s1++ else s2++; msg = text; state = "done" }
    fun press(p: Int) {
        val other = if (p == 1) 2 else 1
        when (state) {
            "wait" -> win(other, "Jugador $p se adelantó. ¡Punto para el $other!")
            "go" -> win(p, "¡Jugador $p fue más rápido!")
        }
    }
    val bg = when (state) { "go" -> Color(0xFF22C55E); "wait" -> Color(0xFFEF4444); else -> Color(0xFF2A1F4D) }
    Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(20.dp)).background(bg).clickable { press(2) }, contentAlignment = Alignment.Center) {
        Text("JUGADOR 2\n$s2", Modifier.rotate(180f), fontSize = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    }
    Text(msg, textAlign = TextAlign.Center)
    if (state == "idle" || state == "done") Button(onClick = { state = "wait"; msg = "Esperen el verde..." }) { Text(if (state == "idle") "Empezar" else "Otra ronda") }
    Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(20.dp)).background(bg).clickable { press(1) }, contentAlignment = Alignment.Center) {
        Text("JUGADOR 1\n$s1", fontSize = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    }
    OutlinedButton(onClick = { s1 = 0; s2 = 0; state = "idle"; msg = "Cada jugador toca su lado cuando todo se ponga verde" }) { Text("Reiniciar marcador") }
}
