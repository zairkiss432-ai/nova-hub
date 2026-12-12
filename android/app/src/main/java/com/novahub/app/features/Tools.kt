package com.novahub.app.features

import android.content.Context
import android.media.RingtoneManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.novahub.app.G
import com.novahub.app.data.Note
import com.novahub.app.ui.*
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.*

// ---------------------------------------------------------------- Calculadora
object Calc {
    class CalcError(msg: String) : Exception(msg)

    fun eval(src: String, deg: Boolean): Double {
        val p = Parser(src.replace("×", "*").replace("÷", "/").replace("−", "-").replace("π", "pi").replace("√", "sqrt"), deg)
        val v = p.expr()
        p.skip()
        if (p.i < p.s.length) throw CalcError("Expresión inválida")
        if (v.isNaN() || v.isInfinite()) throw CalcError("Resultado no válido")
        return v
    }

    fun format(v: Double): String {
        if (v == v.roundToLong().toDouble() && abs(v) < 1e15) return v.roundToLong().toString()
        return BigDecimal(v).round(MathContext(12)).stripTrailingZeros().let {
            if (abs(v) >= 1e15 || abs(v) < 1e-6) it.toString() else it.toPlainString()
        }
    }

    class Parser(val s: String, val deg: Boolean) {
        var i = 0
        private fun peek(): Char = if (i < s.length) s[i] else '\u0000'
        fun skip() { while (peek() == ' ') i++ }

        fun expr(): Double {
            var v = term()
            while (true) {
                skip()
                when (peek()) { '+' -> { i++; v += term() }; '-' -> { i++; v -= term() }; else -> return v }
            }
        }

        private fun term(): Double {
            var v = factor()
            while (true) {
                skip()
                when (peek()) {
                    '*' -> { i++; v *= factor() }
                    '/' -> { i++; val d = factor(); if (d == 0.0) throw CalcError("División por cero"); v /= d }
                    else -> return v
                }
            }
        }

        private fun factor(): Double {
            skip()
            if (peek() == '-') { i++; return -factor() }
            if (peek() == '+') { i++; return factor() }
            val base = postfix()
            skip()
            if (peek() == '^') { i++; return base.pow(factor()) }
            return base
        }

        private fun postfix(): Double {
            var v = primary()
            while (true) {
                skip()
                when (peek()) {
                    '%' -> { i++; v /= 100 }
                    '!' -> { i++; v = fact(v) }
                    else -> return v
                }
            }
        }

        private fun fact(n: Double): Double {
            if (n < 0 || n != floor(n) || n > 170) throw CalcError("Factorial inválido")
            var r = 1.0; for (k in 2..n.toInt()) r *= k; return r
        }

        private fun primary(): Double {
            skip()
            val c = peek()
            if (c == '(') {
                i++; val v = expr(); skip()
                if (peek() != ')') throw CalcError("Falta cerrar paréntesis")
                i++; return v
            }
            if (c.isDigit() || c == '.') {
                val st = i
                while (peek().isDigit() || peek() == '.') i++
                return s.substring(st, i).toDoubleOrNull() ?: throw CalcError("Número inválido")
            }
            if (c.isLetter()) {
                val st = i
                while (peek().isLetter()) i++
                val name = s.substring(st, i)
                when (name) { "pi" -> return PI; "e" -> return E }
                skip()
                if (peek() != '(') throw CalcError("Función desconocida: $name")
                i++; val a = expr(); skip()
                if (peek() != ')') throw CalcError("Falta cerrar paréntesis")
                i++
                val r = if (deg) Math.toRadians(a) else a
                return when (name) {
                    "sqrt" -> if (a < 0) throw CalcError("Raíz de negativo") else sqrt(a)
                    "cbrt" -> Math.cbrt(a)
                    "sin" -> sin(r); "cos" -> cos(r); "tan" -> tan(r)
                    "asin" -> if (deg) Math.toDegrees(asin(a)) else asin(a)
                    "acos" -> if (deg) Math.toDegrees(acos(a)) else acos(a)
                    "atan" -> if (deg) Math.toDegrees(atan(a)) else atan(a)
                    "ln" -> if (a <= 0) throw CalcError("ln de no positivo") else ln(a)
                    "log" -> if (a <= 0) throw CalcError("log de no positivo") else log10(a)
                    "abs" -> abs(a); "exp" -> exp(a)
                    else -> throw CalcError("Función desconocida: $name")
                }
            }
            throw CalcError("Expresión inválida")
        }
    }
}

@Composable
fun CalcScreen(nav: NavController) {
    var expr by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var deg by remember { mutableStateOf(true) }
    val history = remember { mutableStateListOf<String>() }

    fun press(t: String) { expr += t }
    fun equals() {
        if (expr.isBlank()) return
        try {
            val r = Calc.format(Calc.eval(expr, deg))
            history.add(0, "$expr = $r"); result = r; expr = r
        } catch (e: Calc.CalcError) { result = "⚠ ${e.message}" }
    }
    val rows = listOf(
        listOf("sin(", "cos(", "tan(", "ln(", "log("),
        listOf("√(", "^", "(", ")", "!"),
        listOf("7", "8", "9", "÷", "C"),
        listOf("4", "5", "6", "×", "⌫"),
        listOf("1", "2", "3", "−", "%"),
        listOf("0", ".", "π", "+", "="),
    )
    ScreenScaffold("Calculadora", { nav.popBackStack() }, actions = {
        TextButton(onClick = { deg = !deg }) { Text(if (deg) "DEG" else "RAD") }
    }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonCard(Modifier.fillMaxWidth()) {
                Text(expr.ifEmpty { "0" }, fontSize = 30.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth(), maxLines = 2)
                Text(result, fontSize = 16.sp, color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
            }
            rows.forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    r.forEach { k ->
                        val op = k in listOf("÷", "×", "−", "+", "=", "C", "⌫")
                        val m = Modifier.weight(1f).height(56.dp)
                        val click = {
                            when (k) { "C" -> { expr = ""; result = "" }; "⌫" -> { expr = expr.dropLast(1) }; "=" -> equals(); else -> press(k) }
                            Unit
                        }
                        if (op) Button(click, m, contentPadding = PaddingValues(0.dp)) { Text(k, fontSize = 20.sp) }
                        else FilledTonalButton(click, m, contentPadding = PaddingValues(0.dp)) { Text(k, fontSize = if (k.length > 2) 14.sp else 20.sp) }
                    }
                }
            }
            if (history.isNotEmpty()) {
                Text("Historial", fontWeight = FontWeight.Bold)
                history.take(8).forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace) }
            }
        }
    }
}

// ---------------------------------------------------------------- Conversor
private class Un(val name: String, val f: Double)

private val UNITS: Map<String, List<Un>> = linkedMapOf(
    "Longitud" to listOf(Un("Metro", 1.0), Un("Kilómetro", 1000.0), Un("Centímetro", 0.01), Un("Milímetro", 0.001), Un("Milla", 1609.344), Un("Yarda", 0.9144), Un("Pie", 0.3048), Un("Pulgada", 0.0254)),
    "Masa" to listOf(Un("Kilogramo", 1.0), Un("Gramo", 0.001), Un("Miligramo", 1e-6), Un("Tonelada", 1000.0), Un("Libra", 0.45359237), Un("Onza", 0.028349523)),
    "Volumen" to listOf(Un("Litro", 1.0), Un("Mililitro", 0.001), Un("Metro cúbico", 1000.0), Un("Galón (US)", 3.785411784), Un("Taza (US)", 0.2365882365), Un("Onza fluida (US)", 0.0295735296)),
    "Área" to listOf(Un("Metro²", 1.0), Un("Kilómetro²", 1e6), Un("Hectárea", 1e4), Un("Acre", 4046.8564224), Un("Pie²", 0.09290304), Un("Pulgada²", 0.00064516)),
    "Velocidad" to listOf(Un("m/s", 1.0), Un("km/h", 1 / 3.6), Un("mph", 0.44704), Un("Nudo", 0.514444444)),
    "Tiempo" to listOf(Un("Segundo", 1.0), Un("Minuto", 60.0), Un("Hora", 3600.0), Un("Día", 86400.0), Un("Semana", 604800.0)),
    "Datos" to listOf(Un("Byte", 1.0), Un("KB", 1024.0), Un("MB", 1048576.0), Un("GB", 1073741824.0), Un("TB", 1099511627776.0)),
    "Temperatura" to listOf(Un("Celsius", 0.0), Un("Fahrenheit", 0.0), Un("Kelvin", 0.0)),
)

private fun convert(cat: String, v: Double, from: Un, to: Un): Double {
    if (cat == "Temperatura") {
        val c = when (from.name) { "Fahrenheit" -> (v - 32) * 5 / 9; "Kelvin" -> v - 273.15; else -> v }
        return when (to.name) { "Fahrenheit" -> c * 9 / 5 + 32; "Kelvin" -> c + 273.15; else -> c }
    }
    return v * from.f / to.f
}

@Composable
fun ConverterScreen(nav: NavController) {
    var cat by remember { mutableStateOf("Longitud") }
    val units = UNITS.getValue(cat)
    var from by remember(cat) { mutableStateOf(units[0]) }
    var to by remember(cat) { mutableStateOf(units[1]) }
    var input by remember { mutableStateOf("1") }
    val v = input.replace(',', '.').toDoubleOrNull()
    val out = v?.let { Calc.format(convert(cat, it, from, to)) } ?: "—"

    @Composable
    fun RowScope.UnitPicker(label: String, sel: Un, onSel: (Un) -> Unit) {
        var open by remember { mutableStateOf(false) }
        Box(Modifier.weight(1f)) {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("$label: ${sel.name}", maxLines = 1) }
            DropdownMenu(open, { open = false }) {
                units.forEach { u -> DropdownMenuItem(text = { Text(u.name) }, onClick = { onSel(u); open = false }) }
            }
        }
    }

    ScreenScaffold("Conversor de unidades", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UNITS.keys.forEach { FilterChip(cat == it, { cat = it }, label = { Text(it) }) }
            }
            OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), label = { Text("Valor") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UnitPicker("De", from) { from = it }
                UnitPicker("A", to) { to = it }
            }
            OutlinedButton(onClick = { val t = from; from = to; to = t }) { Text("⇅ Intercambiar") }
            NeonCard(Modifier.fillMaxWidth()) {
                Text("$input ${from.name} =", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$out ${to.name}", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ---------------------------------------------------------------- Notas
@Composable
fun NotesScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf<Note?>(null) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    val sync = remember { AsyncState() }

    fun open(n: Note?) {
        editing = n ?: Note(G.newId(), "", "", System.currentTimeMillis())
        title = n?.title ?: ""; body = n?.body ?: ""
    }
    fun saveAndClose() {
        val n = editing ?: return
        if (title.isNotBlank() || body.isNotBlank()) G.prefs.upsertNote(n.copy(title = title.trim(), body = body, updated = System.currentTimeMillis()))
        editing = null
    }

    if (editing != null) {
        androidx.activity.compose.BackHandler { saveAndClose() }
        ScreenScaffold("Nota", { saveAndClose() }, actions = {
            TextButton(onClick = { G.prefs.deleteNote(editing!!.id); editing = null }) { Text("🗑 Borrar") }
        }) { pad ->
            Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Título") }, singleLine = true)
                OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth().weight(1f), label = { Text("Escribe aquí…") })
            }
        }
        return
    }

    val shown = G.prefs.notes.filter { !it.deleted && (query.isBlank() || it.title.contains(query, true) || it.body.contains(query, true)) }
        .sortedByDescending { it.updated }
    ScreenScaffold("Bloc de notas", { nav.popBackStack() }, actions = {
        if (G.loggedIn) TextButton(onClick = {
            sync.launch(scope) { G.syncPull(); G.syncPush(); ctx.toast("Notas sincronizadas ☁️") }
        }) { Text(if (sync.loading) "…" else "☁️ Sync") }
        TextButton(onClick = { open(null) }) { Text("➕ Nueva") }
    }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Buscar notas…") })
            sync.error?.let { ErrorBox(it) }
            if (shown.isEmpty()) Centered("📝", "Sin notas", "Crea tu primera nota con “Nueva”.")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = { it.id }) { n ->
                    NeonCard(Modifier.fillMaxWidth(), onClick = { open(n) }) {
                        Text(n.title.ifBlank { "(sin título)" }, fontWeight = FontWeight.Bold)
                        Text(n.body, maxLines = 2, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Cronómetro y temporizador
private fun alarm(ctx: Context) {
    runCatching {
        RecreateRingtone.play(ctx)
        val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400), -1))
    }
}

private object RecreateRingtone {
    fun play(ctx: Context) {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        RingtoneManager.getRingtone(ctx, uri)?.play()
    }
}

private fun clock(ms: Long): String {
    val cs = (ms / 10) % 100; val s = (ms / 1000) % 60; val m = (ms / 60000) % 60; val h = ms / 3600000
    return if (h > 0) "%d:%02d:%02d.%02d".format(h, m, s, cs) else "%02d:%02d.%02d".format(m, s, cs)
}

@Composable
fun TimerScreen(nav: NavController) {
    var tab by remember { mutableIntStateOf(0) }
    ScreenScaffold("Cronómetro y temporizador", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(tab, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                Tab(tab == 0, { tab = 0 }, text = { Text("⏱ Cronómetro") })
                Tab(tab == 1, { tab = 1 }, text = { Text("⏳ Temporizador") })
            }
            if (tab == 0) Stopwatch() else Countdown()
        }
    }
}

@Composable
private fun Stopwatch() {
    var running by remember { mutableStateOf(false) }
    var base by remember { mutableLongStateOf(0L) }       // acumulado antes de la última pausa
    var startAt by remember { mutableLongStateOf(0L) }
    var shown by remember { mutableLongStateOf(0L) }
    val laps = remember { mutableStateListOf<Long>() }
    LaunchedEffect(running) {
        while (running) { shown = base + SystemClock.elapsedRealtime() - startAt; delay(30) }
    }
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(clock(shown), fontSize = 52.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (running) { base += SystemClock.elapsedRealtime() - startAt; running = false }
                else { startAt = SystemClock.elapsedRealtime(); running = true }
            }) { Text(if (running) "Pausar" else if (shown > 0) "Reanudar" else "Iniciar") }
            OutlinedButton(onClick = { if (running) laps.add(0, shown) }, enabled = running) { Text("Vuelta") }
            OutlinedButton(onClick = { running = false; base = 0; shown = 0; laps.clear() }) { Text("Reiniciar") }
        }
        LazyColumn {
            items(laps.size) { i -> Text("Vuelta ${laps.size - i}:  ${clock(laps[i])}", fontFamily = FontFamily.Monospace, modifier = Modifier.padding(4.dp)) }
        }
    }
}

@Composable
private fun Countdown() {
    val ctx = LocalContext.current
    var min by remember { mutableStateOf("5") }
    var sec by remember { mutableStateOf("0") }
    var left by remember { mutableLongStateOf(0L) }
    var running by remember { mutableStateOf(false) }
    var endAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(running) {
        while (running) {
            left = max(0L, endAt - SystemClock.elapsedRealtime())
            if (left == 0L) { running = false; alarm(ctx); ctx.toast("⏰ ¡Tiempo!") }
            delay(100)
        }
    }
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(clock(left).substringBeforeLast('.'), fontSize = 56.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        if (!running) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(min, { min = it.filter(Char::isDigit).take(3) }, Modifier.width(100.dp), label = { Text("Min") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(sec, { sec = it.filter(Char::isDigit).take(2) }, Modifier.width(100.dp), label = { Text("Seg") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (running) { running = false }
                else {
                    val total = (min.toLongOrNull() ?: 0) * 60000 + (sec.toLongOrNull() ?: 0) * 1000
                    val t = if (left > 0) left else total
                    if (t > 0) { endAt = SystemClock.elapsedRealtime() + t; left = t; running = true }
                }
            }) { Text(if (running) "Pausar" else if (left > 0) "Reanudar" else "Iniciar") }
            OutlinedButton(onClick = { running = false; left = 0 }) { Text("Reiniciar") }
        }
    }
}
