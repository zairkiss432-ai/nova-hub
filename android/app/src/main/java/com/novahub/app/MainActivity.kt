package com.novahub.app

import android.Manifest
import android.content.Intent
import android.graphics.Color as AColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.*
import com.novahub.app.features.*
import com.novahub.app.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT)
        )
        G.pendingRoute = intent?.getStringExtra("route")
        setContent {
            NovaTheme {
                val askPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= 33) askPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                NovaRoot()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        G.pendingRoute = intent.getStringExtra("route")
    }
}

private val TOP_LEVEL = listOf(
    Triple("home", "🏠", "Inicio"),
    Triple("cat_ai", "🤖", "IA"),
    Triple("cat_fun", "🎮", "Ocio"),
    Triple("cat_tools", "🛠️", "Útiles"),
    Triple("profile", "👤", "Perfil"),
)

@Composable
fun NovaRoot() {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val showBar = TOP_LEVEL.any { it.first == route }
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val start = if (G.loggedIn || G.prefs.guest) "home" else "auth"

    LaunchedEffect(Unit) {
        G.refresh()
        checkNotifications(ctx)
    }
    LaunchedEffect(G.pendingRoute) {
        val r = G.pendingRoute ?: return@LaunchedEffect
        G.pendingRoute = null
        if (r != "home") nav.navigate(r) { launchSingleTop = true }
    }

    fun go(r: String) = nav.navigate(r) {
        popUpTo("home") { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    NovaBackground {
        if (wide && showBar) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail(containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                    Spacer(Modifier.weight(1f))
                    TOP_LEVEL.forEach { (r, emoji, label) ->
                        NavigationRailItem(selected = route == r, onClick = { go(r) },
                            icon = { Text(emoji) }, label = { Text(label) })
                    }
                    Spacer(Modifier.weight(1f))
                }
                Box(Modifier.weight(1f)) { Host(nav, start) }
            }
        } else {
            Scaffold(
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                contentWindowInsets = WindowInsets(0),
                bottomBar = {
                    if (showBar) NavigationBar(containerColor = androidx.compose.ui.graphics.Color(0xF0120D24)) {
                        TOP_LEVEL.forEach { (r, emoji, label) ->
                            NavigationBarItem(selected = route == r, onClick = { go(r) },
                                icon = { Text(emoji) }, label = { Text(label) })
                        }
                    }
                }
            ) { pad -> Box(Modifier.padding(pad)) { Host(nav, start) } }
        }
    }
}

@Composable
private fun Host(nav: androidx.navigation.NavHostController, start: String) {
    NavHost(
        nav, startDestination = start,
        enterTransition = { fadeIn(tween(250)) + slideInHorizontally(tween(250)) { it / 12 } },
        exitTransition = { fadeOut(tween(150)) },
        popEnterTransition = { fadeIn(tween(250)) },
        popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { it / 12 } }
    ) {
        composable("auth") { AuthScreen(nav) }
        composable("home") { HomeScreen(nav) }
        composable("profile") { ProfileScreen(nav) }
        composable("premium") { PremiumScreen(nav) }
        composable("history") { Gate("history", nav, "Historial", login = true) { HistoryScreen(nav) } }
        composable("cat_ai") { CategoryScreen(nav, CAT_AI) }
        composable("cat_fun") { CategoryScreen(nav, CAT_FUN) }
        composable("cat_tools") { CategoryScreen(nav, CAT_TOOLS) }
        features(nav)
    }
}

private fun NavGraphBuilder.features(nav: NavController) {
    composable("ai_chat") { Gate("ai_chat", nav, "Chat inteligente", true) { ChatScreen(nav, false) } }
    composable("ai_assistant") { Gate("ai_assistant", nav, "Asistente personal", true) { ChatScreen(nav, true) } }
    composable("ai_image") { Gate("ai_image", nav, "Generador de imágenes", true) { ImageScreen(nav) } }
    composable("ai_text") { Gate("ai_text", nav, "Generador de textos", true) { TextGenScreen(nav) } }
    composable("ai_translate") { Gate("ai_translate", nav, "Traductor", true) { TranslateScreen(nav) } }
    composable("ai_summary") { Gate("ai_summary", nav, "Resumidor", true) { SummaryScreen(nav) } }
    composable("sports") { Gate("sports", nav, "Deportes") { SportsScreen(nav) } }
    composable("games") { Gate("games", nav, "Mini juegos") { GamesScreen(nav) } }
    composable("music") { Gate("music", nav, "Música") { MusicScreen(nav) } }
    composable("video") { Gate("video", nav, "Videos") { VideoScreen(nav) } }
    composable("trivia") { Gate("trivia", nav, "Preguntas") { TriviaScreen(nav) } }
    composable("news") { Gate("news", nav, "Curiosidades y noticias") { NewsScreen(nav) } }
    composable("calculator") { Gate("calculator", nav, "Calculadora") { CalcScreen(nav) } }
    composable("converter") { Gate("converter", nav, "Conversor") { ConverterScreen(nav) } }
    composable("pdf") { Gate("pdf", nav, "Lector PDF") { PdfScreen(nav) } }
    composable("notes") { Gate("notes", nav, "Bloc de notas") { NotesScreen(nav) } }
    composable("scanner") { Gate("scanner", nav, "Escáner") { ScannerScreen(nav) } }
    composable("ai_app") { Gate("ai_app", nav, "Crear apps con IA", login = true) { MiniAppsScreen(nav) } }
    composable("code") { Gate("code", nav, "Código") { CodeScreen(nav) } }
    composable("qr") { Gate("qr", nav, "Códigos QR") { QrScreen(nav) } }
    composable("weather") { Gate("weather", nav, "Clima") { WeatherScreen(nav) } }
    composable("tasks") { Gate("tasks", nav, "Tareas") { TasksScreen(nav) } }
    composable("timer") { Gate("timer", nav, "Cronómetro y temporizador") { TimerScreen(nav) } }
    composable("files") { Gate("files", nav, "Archivos") { FilesScreen(nav) } }
    composable("browser") { Gate("browser", nav, "Navegador") { BrowserScreen(nav) } }
    composable("personalize") { PersonalizeScreen(nav) }
}
