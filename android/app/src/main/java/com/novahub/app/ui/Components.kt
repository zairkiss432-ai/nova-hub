package com.novahub.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.novahub.app.G
import com.novahub.app.data.Access
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

fun Context.copyText(text: String) {
    (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("NOVA HUB", text))
    toast("Copiado")
}

fun Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) { toast("No se pudo abrir el enlace") }
}

/** Estado de una operación asíncrona con carga y error. */
class AsyncState {
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    fun launch(scope: CoroutineScope, block: suspend () -> Unit) {
        if (loading) return
        loading = true; error = null
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Error inesperado" }
            finally { loading = false }
        }
    }
}

@Composable
fun NovaBackground(content: @Composable BoxScope.() -> Unit) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val bmp = remember(G.prefs.customBg, G.prefs.bgVersion) {
        if (G.prefs.customBg) {
            val f = File(ctx.filesDir, "bg.jpg")
            if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        } else null
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(pal.bgTop, pal.bgBottom)))) {
        if (bmp != null) {
            Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = 0.4f)
            Box(Modifier.fillMaxSize().background(Color(0x9905030C)))
        }
        GlowOrbs()
        content()
    }
}

/** Luces de neón que flotan despacio detrás de la interfaz. */
@Composable
private fun GlowOrbs() {
    val pal = LocalPalette.current
    val t = rememberInfiniteTransition(label = "orbs")
    val a by t.animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(0f, 1f, infiniteRepeatable(tween(19000, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension * 0.85f
        val c1 = Offset(size.width * (0.15f + 0.5f * a), size.height * (0.12f + 0.12f * b))
        val c2 = Offset(size.width * (0.9f - 0.5f * b), size.height * (0.8f - 0.15f * a))
        drawCircle(Brush.radialGradient(listOf(pal.primary.copy(alpha = 0.28f), Color.Transparent), c1, r), r, c1)
        drawCircle(Brush.radialGradient(listOf(pal.secondary.copy(alpha = 0.22f), Color.Transparent), c2, r), r, c2)
    }
}

@Composable
fun NeonCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(20.dp)
    var m = modifier.clip(shape).background(Color(0xCC120D24))
        .border(1.dp, Brush.linearGradient(listOf(pal.primary.copy(alpha = .7f), pal.secondary.copy(alpha = .35f))), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(16.dp), content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold) },
                navigationIcon = { if (onBack != null) TextButton(onClick = onBack) { Text("←", fontSize = 24.sp) } },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        content = content
    )
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
fun ErrorBox(msg: String, onRetry: (() -> Unit)? = null) {
    NeonCard(Modifier.fillMaxWidth()) {
        Text("⚠️ $msg", color = MaterialTheme.colorScheme.error)
        if (onRetry != null) { Spacer(Modifier.height(8.dp)); OutlinedButton(onClick = onRetry) { Text("Reintentar") } }
    }
}

@Composable
fun Centered(emoji: String, title: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 56.sp)
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(16.dp)); Button(onClick = onAction) { Text(action) } }
    }
}

/** Controla acceso por función (desactivada / Premium) y sesión; registra el uso en el historial. */
@Composable
fun Gate(key: String, nav: NavController, title: String, login: Boolean = false, content: @Composable () -> Unit) {
    val back: () -> Unit = { nav.popBackStack() }
    val access = G.access(key)
    when {
        access == Access.DISABLED -> ScreenScaffold(title, back) { p ->
            Box(Modifier.padding(p)) { Centered("🚧", "Función desactivada", "El administrador la desactivó temporalmente.") }
        }
        access == Access.PREMIUM -> ScreenScaffold(title, back) { p ->
            Box(Modifier.padding(p)) {
                Centered("💎", "Función Premium", "Disponible solo para usuarios Premium.", "Ver Premium") { nav.navigate("premium") }
            }
        }
        login && !G.loggedIn -> ScreenScaffold(title, back) { p ->
            Box(Modifier.padding(p)) {
                Centered("🔐", "Inicia sesión", "Esta función necesita una cuenta.", "Iniciar sesión") { nav.navigate("auth") }
            }
        }
        else -> {
            LaunchedEffect(key) { G.track(key) }
            content()
        }
    }
}

/** Anuncio propio (administrado desde el panel). No se muestra a usuarios Premium. */
@Composable
fun AdBanner(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val ads = G.ads
    if (G.user?.premium == true || ads.isEmpty()) return
    val ad = remember(ads) { ads.random() }
    val scope = rememberCoroutineScope()
    NeonCard(modifier.fillMaxWidth(), onClick = {
        scope.launch { runCatching { G.api.obj("POST", "/api/ads/${ad.id}/click") } }
        if (ad.url.startsWith("http")) ctx.openUrl(ad.url)
    }) {
        Text("PUBLICIDAD", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(ad.title, fontWeight = FontWeight.Bold)
        Text(ad.body, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
