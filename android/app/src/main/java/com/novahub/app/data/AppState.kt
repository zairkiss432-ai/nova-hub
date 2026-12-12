package com.novahub.app.data

import android.content.Context
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class User(
    val id: Int, val email: String, val name: String, val role: String,
    val avatar: String?, val premium: Boolean, val premiumUntil: Long
) {
    companion object {
        fun from(o: JSONObject) = User(
            o.getInt("id"), o.getString("email"), o.getString("name"), o.optString("role", "user"),
            if (o.isNull("avatar")) null else o.optString("avatar").ifEmpty { null },
            o.optBoolean("premium"), o.optLong("premiumUntil")
        )
    }
}

data class Feature(val key: String, val name: String, val category: String, val enabled: Boolean, val premiumOnly: Boolean)
data class Ad(val id: Int, val title: String, val body: String, val url: String)
data class Plan(val id: Int, val name: String, val price: String, val days: Int, val description: String, val amount: Double = 0.0)

enum class Access { OK, DISABLED, PREMIUM }

/** Estado global de la aplicación: sesión, configuración remota (funciones, anuncios, planes). */
class AppState(val ctx: Context, val prefs: Prefs, val api: Api) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var user by mutableStateOf<User?>(null)
    var features by mutableStateOf<Map<String, Feature>>(emptyMap())
    var ads by mutableStateOf<List<Ad>>(emptyList())
    var plans by mutableStateOf<List<Plan>>(emptyList())
    var paymentsEnabled by mutableStateOf(false)
    var announcement by mutableStateOf("")
    var aiUsed by mutableIntStateOf(0)
    var aiLimit by mutableIntStateOf(0)
    var configError by mutableStateOf<String?>(null)
    var refreshing by mutableStateOf(false)

    /** Ruta pedida desde fuera (widget) y búsqueda pendiente para el navegador. */
    var pendingRoute by mutableStateOf<String?>(null)
    var browserQuery by mutableStateOf<String?>(null)

    init {
        if (prefs.userJson.isNotEmpty()) {
            user = try { User.from(JSONObject(prefs.userJson)) } catch (e: Exception) { null }
        }
    }

    val loggedIn get() = user != null && prefs.token.isNotEmpty()

    fun access(key: String): Access {
        val f = features[key] ?: return Access.OK // sin configuración (offline) → permitido
        if (!f.enabled) return Access.DISABLED
        if (f.premiumOnly && user?.premium != true) return Access.PREMIUM
        return Access.OK
    }

    private fun setUser(u: User?, raw: JSONObject? = null) {
        user = u
        prefs.putUserJson(raw?.toString() ?: "")
    }

    suspend fun refresh() {
        refreshing = true
        try {
            val c = api.obj("GET", "/api/config")
            features = c.getJSONArray("features").objs().associate {
                it.getString("key") to Feature(it.getString("key"), it.getString("name"), it.getString("category"),
                    it.getBoolean("enabled"), it.getBoolean("premiumOnly"))
            }
            ads = c.getJSONArray("ads").objs().map { Ad(it.getInt("id"), it.getString("title"), it.getString("body"), it.optString("url")) }
            paymentsEnabled = c.optBoolean("payments", false)
            plans = c.getJSONArray("plans").objs().map {
                Plan(it.getInt("id"), it.getString("name"), it.getString("price"), it.getInt("days"), it.optString("description"), it.optDouble("amount", 0.0).let { a -> if (a.isNaN()) 0.0 else a })
            }
            announcement = c.optString("announcement")
            configError = null
            if (prefs.token.isNotEmpty()) {
                try {
                    val me = api.obj("GET", "/api/me")
                    val u = me.getJSONObject("user")
                    setUser(User.from(u), u)
                    me.optJSONObject("ai")?.let { aiUsed = it.optInt("used"); aiLimit = it.optInt("limit") }
                } catch (e: ApiException) {
                    if (e.code == 401 || e.code == 403) logout()
                }
            }
        } catch (e: ApiException) {
            configError = e.message
        } finally {
            refreshing = false
        }
    }

    suspend fun login(email: String, password: String) {
        val r = api.obj("POST", "/api/auth/login", JSONObject().put("email", email.trim()).put("password", password))
        applySession(r)
    }

    suspend fun register(name: String, email: String, password: String) {
        val r = api.obj("POST", "/api/auth/register",
            JSONObject().put("name", name.trim()).put("email", email.trim()).put("password", password))
        applySession(r)
    }

    private suspend fun applySession(r: JSONObject) {
        val u = r.getJSONObject("user")
        prefs.putSession(r.getString("token"), u.toString())
        user = User.from(u)
        prefs.putGuest(false)
        refresh()
        runCatching { syncPull(); syncPush() }
    }

    fun logout() {
        prefs.clearUserData()
        user = null
        aiUsed = 0; aiLimit = 0
    }

    fun updateUser(raw: JSONObject) = setUser(User.from(raw), raw)

    /** Registra el uso de una función en el historial (no bloquea la UI). */
    fun track(type: String, detail: String = "") {
        if (!loggedIn) return
        scope.launch {
            runCatching {
                api.obj("POST", "/api/activity", JSONObject().put("type", type).put("detail", detail))
            }
        }
    }

    // ---------- Sincronización en la nube (notas, marcadores, ajustes) ----------
    suspend fun syncPush() {
        val data = JSONObject()
            .put("notes", JSONArray(prefs.notes.map { it.toJson() }))
            .put("bookmarks", JSONArray(prefs.bookmarks.map { JSONObject().put("title", it.title).put("url", it.url) }))
            .put("settings", JSONObject().put("theme", prefs.themeId).put("accent", prefs.accent).put("engine", prefs.searchEngine))
        api.obj("PUT", "/api/sync", JSONObject().put("data", data), 60000)
    }

    suspend fun syncPull() {
        val r = api.obj("GET", "/api/sync", null, 60000)
        val d = r.optJSONObject("data") ?: return
        // Notas: gana la versión más reciente de cada id
        val merged = prefs.notes.associateBy { it.id }.toMutableMap()
        d.optJSONArray("notes")?.objs()?.forEach { o ->
            val n = runCatching { Note.from(o) }.getOrNull() ?: return@forEach
            val local = merged[n.id]
            if (local == null || n.updated > local.updated) merged[n.id] = n
        }
        prefs.saveNotes(merged.values.sortedByDescending { it.updated })
        // Marcadores: unión por URL
        val bms = prefs.bookmarks.toMutableList()
        d.optJSONArray("bookmarks")?.objs()?.forEach { o ->
            val url = o.optString("url")
            if (url.isNotEmpty() && bms.none { it.url == url }) bms.add(Bookmark(o.optString("title"), url))
        }
        prefs.saveBookmarks(bms)
        d.optJSONObject("settings")?.let { s ->
            if (s.has("theme")) prefs.putTheme(s.optString("theme", prefs.themeId))
            if (s.has("accent")) prefs.putAccent(s.optInt("accent", prefs.accent))
            if (s.has("engine")) prefs.putEngine(s.optString("engine", prefs.searchEngine))
        }
    }

    fun newId(): String = UUID.randomUUID().toString()
}
