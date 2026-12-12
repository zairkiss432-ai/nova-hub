package com.novahub.app.features

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private class League(val name: String, val path: String)
private class SportInfo(val id: String, val label: String, val leagues: List<League>, val moreUrl: String)

private val SPORTS = listOf(
    SportInfo("fut", "⚽ Fútbol", listOf(
        League("Liga Profesional (ARG)", "soccer/arg.1"), League("Champions League", "soccer/uefa.champions"),
        League("Copa Libertadores", "soccer/conmebol.libertadores"), League("Copa Sudamericana", "soccer/conmebol.sudamericana"),
        League("LaLiga", "soccer/esp.1"), League("Premier League", "soccer/eng.1"), League("Serie A", "soccer/ita.1"),
        League("Bundesliga", "soccer/ger.1"), League("Ligue 1", "soccer/fra.1"), League("Brasileirão", "soccer/bra.1"),
        League("Liga MX", "soccer/mex.1"), League("MLS", "soccer/usa.1"), League("Mundial", "soccer/fifa.world")
    ), "https://www.sofascore.com/es-la/football"),
    SportInfo("bas", "🏀 Básquet", listOf(
        League("NBA", "basketball/nba"), League("WNBA", "basketball/wnba"),
        League("NCAA masculino", "basketball/mens-college-basketball"), League("NCAA femenino", "basketball/womens-college-basketball")
    ), "https://www.sofascore.com/es-la/basketball"),
    SportInfo("vol", "🏐 Vóley", listOf(
        League("NCAA femenino", "volleyball/womens-college-volleyball"), League("NCAA masculino", "volleyball/mens-college-volleyball")
    ), "https://www.sofascore.com/es-la/volleyball"),
)

private val FREE = listOf(
    "TV Pública Play (gratis)" to "https://www.tvpublica.com.ar", "Telefe en vivo (gratis)" to "https://www.telefe.com",
    "El Trece en vivo (gratis)" to "https://www.eltrecetv.com.ar", "CONMEBOL TV (YouTube)" to "https://www.youtube.com/@CONMEBOL",
    "Vóley: Volleyball World (YouTube)" to "https://www.youtube.com/@VolleyballWorld", "NBA (YouTube, resúmenes)" to "https://www.youtube.com/@NBA",
    "UEFA (YouTube, resúmenes)" to "https://www.youtube.com/@UEFA", "Pluto TV (canales gratis)" to "https://pluto.tv/latam"
)

private val WATCH = listOf(
    "ESPN / Disney+" to "https://www.disneyplus.com", "TNT Sports" to "https://www.tntsports.com.ar",
    "Paramount+" to "https://www.paramountplus.com", "TV Pública Play" to "https://www.tvpublica.com.ar",
    "NBA League Pass" to "https://www.nba.com/watch", "Volleyball World TV" to "https://www.volleyballworld.tv",
    "YouTube (canales oficiales)" to "https://www.youtube.com", "Twitch" to "https://www.twitch.tv"
)

private class Match(val league: String, val home: String, val away: String, val hs: String, val aws: String, val state: String, val detail: String, val time: String)

private suspend fun fetchLeague(l: League, date: LocalDate): List<Match> = withContext(Dispatchers.IO) {
    val d = date.format(DateTimeFormatter.BASIC_ISO_DATE)
    val c = URL("https://site.api.espn.com/apis/site/v2/sports/${l.path}/scoreboard?dates=$d").openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 15000; c.readTimeout = 20000
        if (c.responseCode != 200) return@withContext emptyList()
        val ev = JSONObject(c.inputStream.bufferedReader().readText()).optJSONArray("events") ?: return@withContext emptyList()
        val out = mutableListOf<Match>()
        for (i in 0 until ev.length()) {
            val e = ev.getJSONObject(i)
            val comp = e.getJSONArray("competitions").getJSONObject(0)
            val cs = comp.getJSONArray("competitors")
            var home = "?"; var away = "?"; var hs = ""; var aws = ""
            for (j in 0 until cs.length()) {
                val t = cs.getJSONObject(j)
                val n = t.getJSONObject("team").optString("displayName", "?")
                if (t.optString("homeAway") == "home") { home = n; hs = t.optString("score", "") } else { away = n; aws = t.optString("score", "") }
            }
            val st = e.getJSONObject("status").getJSONObject("type")
            val raw = e.optString("date")
            val hour = runCatching {
                val iso = if (raw.length == 17) raw.dropLast(1) + ":00Z" else raw
                Instant.parse(iso).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
            }.getOrDefault("")
            out.add(Match(l.name, home, away, hs, aws, st.optString("state"), st.optString("shortDetail"), hour))
        }
        out
    } finally { c.disconnect() }
}

@Composable
fun SportsScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    val st = remember { AsyncState() }
    var sport by remember { mutableIntStateOf(0) }
    var dayOffset by remember { mutableIntStateOf(0) }
    var matches by remember { mutableStateOf<List<Match>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    fun load() = st.launch(scope) {
        val date = LocalDate.now().plusDays(dayOffset.toLong())
        val res = mutableListOf<Match>()
        for (l in SPORTS[sport].leagues) { runCatching { res.addAll(fetchLeague(l, date)) } }
        matches = res.sortedWith(compareBy({ if (it.state == "in") 0 else if (it.state == "pre") 1 else 2 }, { it.time }))
        loaded = true
    }
    LaunchedEffect(sport, dayOffset) { loaded = false; matches = emptyList(); load() }

    ScreenScaffold("Deportes", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                SPORTS.forEachIndexed { i, s -> FilterChip(sport == i, { sport = i }, label = { Text(s.label) }) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(-1 to "Ayer", 0 to "Hoy", 1 to "Mañana", 2 to "Pasado").forEach { (o, t) ->
                    FilterChip(dayOffset == o, { dayOffset = o }, label = { Text(t) })
                }
            }
            if (st.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (loaded && !st.loading && matches.isEmpty()) {
                Text(
                    "No hay partidos de ${SPORTS[sport].label} en esta fecha en las ligas disponibles.",
                    Modifier.padding(16.dp).fillMaxWidth(), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(matches) { m -> MatchCard(m) }
                item {
                    OutlinedButton(onClick = { G.browserQuery = SPORTS[sport].moreUrl; nav.navigate("browser") }, Modifier.fillMaxWidth()) {
                        Text("Ver todas las ligas en el navegador")
                    }
                    Text("🆓 Gratis y legal", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    Text("Señal abierta y canales oficiales. Los partidos grandes suelen estar solo en TV paga.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FREE.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (n, u) ->
                                NeonCard(Modifier.weight(1f), onClick = { G.browserQuery = u; nav.navigate("browser") }) { Text(n, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                            }
                        }
                    }
                    Text("📺 Dónde ver en vivo", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    Text("Plataformas oficiales (la disponibilidad depende de tu país y del partido)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    WATCH.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (n, u) ->
                                NeonCard(Modifier.weight(1f), onClick = { G.browserQuery = u; nav.navigate("browser") }) { Text(n, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Marcadores de ESPN. Se actualizan al abrir o al cambiar de día.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
            }
            Button(onClick = { load() }, Modifier.fillMaxWidth(), enabled = !st.loading) { Text("🔄 Actualizar") }
            st.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun MatchCard(m: Match) {
    NeonCard(Modifier.fillMaxWidth()) {
        Text(m.league, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(m.home, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(m.away, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            if (m.state != "pre") Column(horizontalAlignment = Alignment.End) {
                Text(m.hs, fontWeight = FontWeight.Black, fontSize = 18.sp)
                Text(m.aws, fontWeight = FontWeight.Black, fontSize = 18.sp)
            }
            Spacer(Modifier.width(12.dp))
            when (m.state) {
                "in" -> Text("🔴 ${m.detail}", color = Color(0xFFFB7185), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                "pre" -> Text(m.time, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                else -> Text(m.detail.ifBlank { "Final" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
