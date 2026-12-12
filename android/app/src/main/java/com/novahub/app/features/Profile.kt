package com.novahub.app.features

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.novahub.app.G
import com.novahub.app.data.Access
import com.novahub.app.data.User
import com.novahub.app.data.objs
import com.novahub.app.ui.*
import com.novahub.app.widget.NovaWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.DateFormat
import java.util.Date

// ---------------------------------------------------------------- Registro / inicio de sesión
@Composable
fun AuthScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var showServer by remember { mutableStateOf(false) }
    var server by remember { mutableStateOf(G.prefs.serverUrl) }
    val st = remember { AsyncState() }
    val pal = LocalPalette.current

    fun done() {
        nav.navigate("home") { popUpTo("auth") { inclusive = true }; launchSingleTop = true }
    }
    fun submit() {
        G.prefs.putServer(server)
        st.launch(scope) {
            if (register) G.register(name, email, pass) else G.login(email, pass)
            done()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(24.dp).widthIn(max = 480.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(88.dp).clip(CircleShape).background(Brush.linearGradient(listOf(pal.primary, pal.secondary))), contentAlignment = Alignment.Center) {
            Text("N", fontSize = 48.sp, fontWeight = FontWeight.Black, color = Color.White)
        }
        Text("NOVA HUB", fontSize = 30.sp, fontWeight = FontWeight.Black, color = Color(0xFFECE9FF))
        Text(if (register) "Crea tu cuenta" else "Inicia sesión", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (register) OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nombre") }, singleLine = true)
        OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text(if (register) "Contraseña (mín. 8 caracteres)" else "Contraseña") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        st.error?.let { ErrorBox(it) }
        Button(onClick = { submit() }, enabled = !st.loading && email.isNotBlank() && pass.isNotBlank(), modifier = Modifier.fillMaxWidth().height(50.dp)) {
            if (st.loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(if (register) "Crear cuenta" else "Entrar")
        }
        TextButton(onClick = { register = !register; st.error = null }) {
            Text(if (register) "¿Ya tienes cuenta? Inicia sesión" else "¿No tienes cuenta? Regístrate")
        }
        OutlinedButton(onClick = { G.prefs.putGuest(true); done() }, modifier = Modifier.fillMaxWidth()) { Text("Continuar sin cuenta") }
        Text("Sin cuenta puedes usar las herramientas locales. La IA y la sincronización requieren cuenta.", fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        TextButton(onClick = { showServer = !showServer }) { Text("⚙ Servidor") }
        if (showServer) OutlinedTextField(server, { server = it }, Modifier.fillMaxWidth(), label = { Text("URL del servidor NOVA HUB") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
    }
}

// ---------------------------------------------------------------- Perfil
private fun decodeAvatar(b64: String?): Bitmap? = try {
    if (b64.isNullOrEmpty()) null else Base64.decode(b64, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size) }
} catch (e: Exception) { null }

private fun loadScaled(ctx: android.content.Context, uri: Uri, maxSide: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val raw = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val s = maxSide.toFloat() / maxOf(raw.width, raw.height)
    return if (s < 1f) Bitmap.createScaledBitmap(raw, (raw.width * s).toInt(), (raw.height * s).toInt(), true) else raw
}

@Composable
fun ProfileScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = G.user
    val st = remember { AsyncState() }
    var editName by remember { mutableStateOf(false) }
    var name by remember(user?.name) { mutableStateOf(user?.name ?: "") }
    var showPass by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) st.launch(scope) {
            val b64 = withContext(Dispatchers.IO) {
                val bmp = loadScaled(ctx, uri, 256) ?: throw Exception("No se pudo leer la imagen")
                val out = java.io.ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
                Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            }
            val r = G.api.obj("PUT", "/api/me", JSONObject().put("avatar", b64))
            G.updateUser(r.getJSONObject("user"))
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Perfil", fontSize = 26.sp, fontWeight = FontWeight.Black)
        if (user == null) {
            NeonCard(Modifier.fillMaxWidth()) {
                Text("Estás usando NOVA HUB sin cuenta.", fontWeight = FontWeight.Bold)
                Text("Crea una cuenta para usar la IA, sincronizar tus notas y obtener Premium.", fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { nav.navigate("auth") }) { Text("Iniciar sesión / Registrarme") }
            }
        } else {
            NeonCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val av = remember(user.avatar) { decodeAvatar(user.avatar) }
                    Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary).clickable { pickAvatar.launch("image/*") },
                        contentAlignment = Alignment.Center) {
                        if (av != null) Image(av.asImageBitmap(), "Foto de perfil", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Text(user.name.take(1).uppercase(), fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(user.name, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(user.email, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (user.premium) "💎 Premium" + (if (user.role == "admin") " (admin)" else " hasta " + DateFormat.getDateInstance().format(Date(user.premiumUntil)))
                            else "Plan gratuito", color = MaterialTheme.colorScheme.secondary, fontSize = 13.sp
                        )
                    }
                }
                Text("Toca la foto para cambiarla", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            st.error?.let { ErrorBox(it) }
            if (st.loading) Loading()
            if (editName) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nombre") }, singleLine = true)
                Button(onClick = {
                    st.launch(scope) {
                        val r = G.api.obj("PUT", "/api/me", JSONObject().put("name", name))
                        G.updateUser(r.getJSONObject("user")); editName = false
                    }
                }) { Text("Guardar nombre") }
            }
            if (G.aiLimit > 0) Text("Usos de IA hoy: ${G.aiUsed}/${G.aiLimit}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!user.premium) NeonCard(Modifier.fillMaxWidth(), onClick = { nav.navigate("premium") }) {
                Text("💎 Pásate a Premium", fontWeight = FontWeight.Bold)
                Text("Sin anuncios · Más IA · Imágenes · Escáner · Personalización", fontSize = 13.sp)
            }
            NeonCard(Modifier.fillMaxWidth(), onClick = { nav.navigate("history") }) { Text("🕘 Historial de actividad", fontWeight = FontWeight.Bold) }
            NeonCard(Modifier.fillMaxWidth(), onClick = {
                st.launch(scope) { G.syncPull(); G.syncPush(); ctx.toast("Sincronizado ☁️") }
            }) { Text("☁️ Sincronizar ahora", fontWeight = FontWeight.Bold); Text("Notas, marcadores y ajustes", fontSize = 13.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { editName = !editName }) { Text("Editar nombre") }
                OutlinedButton(onClick = { showPass = true }) { Text("Cambiar contraseña") }
            }
        }
        NeonCard(Modifier.fillMaxWidth(), onClick = { nav.navigate("personalize") }) {
            Text("🎨 Personalización y ajustes", fontWeight = FontWeight.Bold)
            Text("Temas, colores, fondo, icono, widget y servidor", fontSize = 13.sp)
        }
        if (user != null) {
            OutlinedButton(onClick = { G.logout(); nav.navigate("auth") { popUpTo("home") { inclusive = true } } }, modifier = Modifier.fillMaxWidth()) { Text("Cerrar sesión") }
            if (user.role != "admin") TextButton(onClick = { confirmDelete = true }) { Text("Eliminar mi cuenta", color = MaterialTheme.colorScheme.error) }
        }
        Text("NOVA HUB ${com.novahub.app.BuildConfig.VERSION_NAME}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (showPass) {
        var cur by remember { mutableStateOf("") }; var nw by remember { mutableStateOf("") }
        val ps = remember { AsyncState() }
        AlertDialog(onDismissRequest = { showPass = false }, title = { Text("Cambiar contraseña") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(cur, { cur = it }, label = { Text("Actual") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    OutlinedTextField(nw, { nw = it }, label = { Text("Nueva (mín. 8)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    ps.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { TextButton(enabled = !ps.loading, onClick = {
                ps.launch(scope) {
                    G.api.obj("PUT", "/api/me/password", JSONObject().put("current", cur).put("next", nw))
                    showPass = false; ctx.toast("Contraseña actualizada")
                }
            }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { showPass = false }) { Text("Cancelar") } })
    }
    if (confirmDelete) {
        AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("¿Eliminar tu cuenta?") },
            text = { Text("Se borrarán tu cuenta y tus datos en la nube. Esta acción no se puede deshacer.") },
            confirmButton = { TextButton(onClick = {
                confirmDelete = false
                st.launch(scope) {
                    G.api.obj("DELETE", "/api/me")
                    G.logout(); nav.navigate("auth") { popUpTo("home") { inclusive = true } }
                }
            }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } })
    }
}

// ---------------------------------------------------------------- Historial
@Composable
fun HistoryScreen(nav: NavController) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<Triple<String, String, Long>>>(emptyList()) }
    val st = remember { AsyncState() }
    fun load() = st.launch(scope) {
        rows = G.api.arr("GET", "/api/activity").objs().map { Triple(it.getString("type"), it.optString("detail"), it.getLong("ts")) }
    }
    LaunchedEffect(Unit) { load() }
    val names = TILES.associate { it.key to it.title } + mapOf("login" to "Inicio de sesión", "register" to "Registro", "sync" to "Sincronización", "premium" to "Premium")
    ScreenScaffold("Historial de actividad", { nav.popBackStack() }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (st.loading) item { Loading() }
            st.error?.let { e -> item { ErrorBox(e) { load() } } }
            if (!st.loading && rows.isEmpty() && st.error == null) item { Text("Sin actividad todavía.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(rows) { (type, detail, ts) ->
                NeonCard(Modifier.fillMaxWidth()) {
                    Text(names[type] ?: type, fontWeight = FontWeight.Bold)
                    if (detail.isNotBlank()) Text(detail, fontSize = 13.sp, maxLines = 2)
                    Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ts)), fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Premium
@Composable
fun PremiumScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    val st = remember { AsyncState() }
    val user = G.user
    LaunchedEffect(Unit) { G.refresh() }
    ScreenScaffold("Premium", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("💎 NOVA HUB Premium", fontSize = 26.sp, fontWeight = FontWeight.Black)
            if (user?.premium == true) NeonCard(Modifier.fillMaxWidth()) {
                Text("✅ Ya eres Premium", fontWeight = FontWeight.Bold)
                if (user.role != "admin") Text("Vence el " + DateFormat.getDateInstance().format(Date(user.premiumUntil)))
            }
            NeonCard(Modifier.fillMaxWidth()) {
                listOf(
                    "🚫 Sin publicidad", "🤖 Muchos más usos de IA al día",
                    "🎨 Generador de imágenes con IA", "📷 Escáner de documentos con OCR",
                    "🖼️ Fondos, iconos y widgets personalizados",
                ).forEach { Text(it, Modifier.padding(vertical = 2.dp)) }
            }
            Text("Planes", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            if (G.plans.isEmpty()) Text("No hay planes disponibles ahora mismo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            G.plans.forEach { p ->
                NeonCard(Modifier.fillMaxWidth()) {
                    Row { Text(p.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text(p.price, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold) }
                    Text("${p.days} días de acceso", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (p.description.isNotBlank()) Text(p.description, fontSize = 13.sp)
                    if (G.paymentsEnabled && G.loggedIn && p.amount > 0) {
                        Spacer(Modifier.height(6.dp))
                        Button(enabled = !st.loading, onClick = {
                            st.launch(scope) {
                                val r = G.api.obj("POST", "/api/premium/checkout", JSONObject().put("planId", p.id))
                                G.browserQuery = r.getString("url"); nav.navigate("browser")
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("💳 Pagar con Mercado Pago") }
                    }
                }
            }
            if (G.paymentsEnabled && G.loggedIn) {
                OutlinedButton(onClick = {
                    st.launch(scope) {
                        val me = G.api.obj("GET", "/api/me")
                        G.updateUser(me.getJSONObject("user")); G.refresh()
                        ctx.toast(if (G.user?.premium == true) "¡Premium activo! 💎" else "Todavía no se acreditó el pago")
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("🔄 Ya pagué, actualizar") }
            }
            if (!G.loggedIn) {
                Button(onClick = { nav.navigate("auth") }, modifier = Modifier.fillMaxWidth()) { Text("Inicia sesión para activar Premium") }
            } else {
                NeonCard(Modifier.fillMaxWidth()) {
                    Text("Canjear código", fontWeight = FontWeight.Bold)
                    Text("Obtén un código con la compra de un plan y actívalo aquí.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(code, { code = it.uppercase() }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("NOVA-XXXX-XXXX-XXXX") })
                    st.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Spacer(Modifier.height(6.dp))
                    Button(enabled = !st.loading && code.isNotBlank(), onClick = {
                        st.launch(scope) {
                            val r = G.api.obj("POST", "/api/premium/redeem", JSONObject().put("code", code))
                            G.updateUser(r.getJSONObject("user")); G.refresh(); code = ""
                            ctx.toast("¡Premium activado! 💎")
                        }
                    }) { Text("Activar") }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Personalización y ajustes
private fun setLauncherIcon(ctx: android.content.Context, id: String) {
    val target = when (id) { "neon" -> "IconNeon"; "matrix" -> "IconMatrix"; else -> "IconNova" }
    val pm = ctx.packageManager
    // primero habilitar el nuevo y luego deshabilitar los demás, para no quedarse sin icono
    pm.setComponentEnabledSetting(ComponentName(ctx.packageName, "com.novahub.app.$target"),
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
    listOf("IconNova", "IconNeon", "IconMatrix").filter { it != target }.forEach {
        pm.setComponentEnabledSetting(ComponentName(ctx.packageName, "com.novahub.app.$it"),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
}

@Composable
fun PersonalizeScreen(nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = G.prefs
    val adv = G.access("personalize") == Access.OK
    var server by remember { mutableStateOf(p.serverUrl) }
    val st = remember { AsyncState() }

    val pickBg = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) st.launch(scope) {
            withContext(Dispatchers.IO) {
                val bmp = loadScaled(ctx, uri, 1280) ?: throw Exception("No se pudo leer la imagen")
                FileOutputStream(File(ctx.filesDir, "bg.jpg")).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            }
            p.putCustomBg(true)
        }
    }

    ScreenScaffold("Personalización", { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Tema", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PALETTES.forEach { pal ->
                    FilterChip(p.themeId == pal.id, { p.putTheme(pal.id) }, label = { Text(pal.name) },
                        leadingIcon = { Box(Modifier.size(14.dp).clip(CircleShape).background(pal.primary)) })
                }
            }
            Text("Color de acento", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(40.dp).clip(CircleShape).border(2.dp, if (p.accent == 0) Color.White else Color.Transparent, CircleShape)
                    .background(Color(0xFF2A1F4D)).clickable { p.putAccent(0) }, contentAlignment = Alignment.Center) { Text("A") }
                ACCENTS.forEach { c ->
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color(c))
                        .border(2.dp, if (p.accent == c) Color.White else Color.Transparent, CircleShape).clickable { p.putAccent(c) })
                }
            }

            Text("Fondo personalizado" + if (!adv) " 💎" else "", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            if (!adv) Text("Función Premium", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = adv, onClick = { pickBg.launch("image/*") }) { Text("Elegir imagen") }
                if (p.customBg) OutlinedButton(onClick = { p.putCustomBg(false) }) { Text("Quitar") }
            }
            if (st.loading) Loading()
            st.error?.let { ErrorBox(it) }

            Text("Icono de la app" + if (!adv) " 💎" else "", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("nova" to "Violeta", "neon" to "Azul neón", "matrix" to "Verde").forEach { (id, n) ->
                    FilterChip(p.iconId == id, {
                        if (adv) { p.putIcon(id); setLauncherIcon(ctx, id); ctx.toast("Icono cambiado (puede tardar unos segundos)") }
                        else ctx.toast("Función Premium")
                    }, label = { Text(n) })
                }
            }

            Text("Widget" + if (!adv) " 💎" else "", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            OutlinedButton(enabled = adv, onClick = {
                val m = AppWidgetManager.getInstance(ctx)
                if (m.isRequestPinAppWidgetSupported) m.requestPinAppWidget(ComponentName(ctx, NovaWidgetProvider::class.java), null, null)
                else ctx.toast("Tu launcher no permite fijar widgets desde apps. Agrégalo desde la lista de widgets.")
            }) { Text("➕ Agregar widget a la pantalla de inicio") }

            Text("Servidor", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            OutlinedTextField(server, { server = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("URL del backend NOVA HUB") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            Button(onClick = { p.putServer(server); scope.launch { G.refresh() }; ctx.toast("Servidor actualizado") }) { Text("Guardar y reconectar") }
        }
    }
}
