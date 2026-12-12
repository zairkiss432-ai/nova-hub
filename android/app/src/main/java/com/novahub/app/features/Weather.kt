package com.novahub.app.features

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.novahub.app.G
import com.novahub.app.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

private suspend fun httpJson(url: String): JSONObject = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 15000; c.readTimeout = 20000
        if (c.responseCode != 200) throw Exception("El servicio del clima no respondió")
        JSONObject(c.inputStream.bufferedReader().readText())
    } finally { c.disconnect() }
}

private fun wmo(code: Int): Pair<String, String> = when (code) {
    0 -> "☀️" to "Despejado"
    1, 2 -> "🌤️" to "Poco nublado"
    3 -> "☁️" to "Nublado"
    45, 48 -> "🌫️" to "Niebla"
    51, 53, 55, 56, 57 -> "🌦️" to "Llovizna"
    61, 63, 65, 66, 67 -> "🌧️" to "Lluvia"
    71, 73, 75, 77 -> "❄️" to "Nieve"
    80, 81, 82 -> "🌧️" to "Chubascos"
    85, 86 -> "🌨️" to "Nevada"
    95, 96, 99 -> "⛈️" to "Tormenta"
    else -> "🌡️" to "—"
}

private class Day(val label: String, val code: Int, val max: Int, val min: Int, val rain: Int)
private class Wx(val temp: Int, val feels: Int, val hum: Int, val wind: Int, val code: Int, val days: List<Day>)

@Composable
fun WeatherScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val st = remember { AsyncState() }
    var query by remember { mutableStateOf("") }
    var wx by remember { mutableStateOf<Wx?>(null) }
    val parts = G.prefs.weatherCity.split("|")
    val cityName = parts.getOrElse(0) { "Buenos Aires" }
    val lat = parts.getOrElse(1) { "-34.6037" }
    val lon = parts.getOrElse(2) { "-58.3816" }

    fun load() = st.launch(scope) {
        val j = httpJson(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&timezone=auto&forecast_days=5" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m,weather_code" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max"
        )
        val c = j.getJSONObject("current"); val d = j.getJSONObject("daily")
        val names = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")
        val days = (0 until d.getJSONArray("time").length()).map { i ->
            val date = LocalDate.parse(d.getJSONArray("time").getString(i))
            Day(if (i == 0) "Hoy" else names[date.dayOfWeek.value - 1] + " " + date.dayOfMonth,
                d.getJSONArray("weather_code").getInt(i), Math.round(d.getJSONArray("temperature_2m_max").getDouble(i)).toInt(),
                Math.round(d.getJSONArray("temperature_2m_min").getDouble(i)).toInt(), d.getJSONArray("precipitation_probability_max").optInt(i))
        }
        wx = Wx(Math.round(c.getDouble("temperature_2m")).toInt(), Math.round(c.getDouble("apparent_temperature")).toInt(),
            c.getInt("relative_humidity_2m"), Math.round(c.getDouble("wind_speed_10m")).toInt(), c.getInt("weather_code"), days)
    }
    fun search() = st.launch(scope) {
        if (query.isBlank()) return@launch
        val j = httpJson("https://geocoding-api.open-meteo.com/v1/search?count=1&language=es&name=" + URLEncoder.encode(query.trim(), "UTF-8"))
        val r = j.optJSONArray("results")?.optJSONObject(0) ?: throw Exception("No encontré esa ciudad")
        G.prefs.putWeatherCity("${r.getString("name")}${r.optString("country").let { if (it.isBlank()) "" else ", $it" }}|${r.getDouble("latitude")}|${r.getDouble("longitude")}")
        query = ""
    }
    LaunchedEffect(G.prefs.weatherCity) { load() }

    ScreenScaffold("Clima", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.weight(1f), singleLine = true, label = { Text("Buscar ciudad") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }))
                Button(onClick = { search() }, enabled = !st.loading) { Text("Ir") }
            }
            if (st.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            st.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            wx?.let { w ->
                NeonCard(Modifier.fillMaxWidth()) {
                    Text(cityName, fontWeight = FontWeight.Bold)
                    Text("${wmo(w.code).first} ${w.temp}°", fontSize = 56.sp, fontWeight = FontWeight.Black)
                    Text(wmo(w.code).second, fontSize = 16.sp)
                    Text("Sensación ${w.feels}° · Humedad ${w.hum}% · Viento ${w.wind} km/h", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Próximos días", fontWeight = FontWeight.Bold)
                w.days.forEach { d ->
                    NeonCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Text(d.label, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            Text("${wmo(d.code).first}  ${d.min}° / ${d.max}°", fontWeight = FontWeight.Bold)
                            Text("   💧${d.rain}%", fontSize = 12.sp)
                        }
                    }
                }
            }
            Text("Datos de Open-Meteo", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
