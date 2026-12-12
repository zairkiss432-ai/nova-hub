package com.novahub.app.data

import android.content.Context
import androidx.compose.runtime.*
import com.novahub.app.BuildConfig
import org.json.JSONArray
import org.json.JSONObject

data class Note(val id: String, val title: String, val body: String, val updated: Long, val deleted: Boolean = false) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("body", body)
        .put("updated", updated).put("deleted", deleted)

    companion object {
        fun from(o: JSONObject) = Note(
            o.getString("id"), o.optString("title"), o.optString("body"),
            o.optLong("updated"), o.optBoolean("deleted")
        )
    }
}

data class Bookmark(val title: String, val url: String)

/** Preferencias y datos locales. Todo lo que cambia la UI es estado observable de Compose. */
class Prefs(private val ctx: Context) {
    private val sp = ctx.getSharedPreferences("nova", Context.MODE_PRIVATE)

    var token by mutableStateOf(sp.getString("token", "") ?: "")
        private set
    var userJson by mutableStateOf(sp.getString("user", "") ?: "")
        private set
    var guest by mutableStateOf(sp.getBoolean("guest", false))
        private set
    var serverUrl by mutableStateOf(
        sp.getString("server", null)?.takeUnless { it.contains("10.0.2.2") && !BuildConfig.API_URL.contains("10.0.2.2") }
            ?: BuildConfig.API_URL
    )
        private set
    var themeId by mutableStateOf(sp.getString("theme", "nova") ?: "nova")
        private set
    var accent by mutableIntStateOf(sp.getInt("accent", 0)) // 0 = el del tema
        private set
    var customBg by mutableStateOf(sp.getBoolean("custombg", false))
        private set
    var bgVersion by mutableIntStateOf(0)
        private set
    var searchEngine by mutableStateOf(sp.getString("engine", "ddg") ?: "ddg")
        private set
    var iconId by mutableStateOf(sp.getString("icon", "nova") ?: "nova")
        private set
    var notes by mutableStateOf(readNotes())
        private set
    var interests by mutableStateOf((sp.getString("interests", "") ?: "").split(",").filter { it.isNotBlank() }.toSet())
    var bookmarks by mutableStateOf(readBookmarks())
        private set

    var lastNotifId: Int
        get() = sp.getInt("notif_last", 0)
        set(v) { sp.edit().putInt("notif_last", v).apply() }
    var notifInitialized: Boolean
        get() = sp.getBoolean("notif_init", false)
        set(v) { sp.edit().putBoolean("notif_init", v).apply() }

    fun putSession(token: String, userJson: String) {
        this.token = token; this.userJson = userJson
        sp.edit().putString("token", token).putString("user", userJson).apply()
    }
    fun putUserJson(json: String) { userJson = json; sp.edit().putString("user", json).apply() }
    fun putGuest(v: Boolean) { guest = v; sp.edit().putBoolean("guest", v).apply() }
    fun putServer(url: String) {
        val clean = url.trim().trimEnd('/')
        serverUrl = clean; sp.edit().putString("server", clean).apply()
    }
    fun putTheme(id: String) { themeId = id; sp.edit().putString("theme", id).apply() }
    fun putAccent(argb: Int) { accent = argb; sp.edit().putInt("accent", argb).apply() }
    fun putCustomBg(v: Boolean) { customBg = v; bgVersion++; sp.edit().putBoolean("custombg", v).apply() }
    fun putInterests(v: Set<String>) { interests = v; sp.edit().putString("interests", v.joinToString(",")).apply() }
    fun putEngine(e: String) { searchEngine = e; sp.edit().putString("engine", e).apply() }
    fun putIcon(id: String) { iconId = id; sp.edit().putString("icon", id).apply() }

    // ---- Notas (se conservan las borradas como "lápidas" para sincronizar bien) ----
    private fun readNotes(): List<Note> = try {
        val a = JSONArray(sp.getString("notes", "[]"))
        (0 until a.length()).map { Note.from(a.getJSONObject(it)) }
    } catch (e: Exception) { emptyList() }

    fun saveNotes(list: List<Note>) {
        notes = list
        sp.edit().putString("notes", JSONArray(list.map { it.toJson() }).toString()).apply()
    }
    fun upsertNote(n: Note) = saveNotes(notes.filter { it.id != n.id } + n)
    fun deleteNote(id: String) = saveNotes(notes.map { if (it.id == id) it.copy(deleted = true, updated = System.currentTimeMillis(), title = "", body = "") else it })

    // ---- Marcadores ----
    private fun readBookmarks(): List<Bookmark> = try {
        val a = JSONArray(sp.getString("bookmarks", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Bookmark(o.optString("title"), o.optString("url")) } }
    } catch (e: Exception) { emptyList() }

    fun saveBookmarks(list: List<Bookmark>) {
        bookmarks = list
        sp.edit().putString("bookmarks", JSONArray(list.map { JSONObject().put("title", it.title).put("url", it.url) }).toString()).apply()
    }

    // ---- Mini apps creadas con IA (el HTML vive en archivos; aquí solo el índice) ----
    var miniApps by mutableStateOf(readMiniApps())
    private fun readMiniApps(): List<Pair<String, String>> = try {
        val a = JSONArray(sp.getString("miniapps", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("id") to o.optString("name") } }
    } catch (e: Exception) { emptyList() }
    fun saveMiniApps(list: List<Pair<String, String>>) {
        miniApps = list
        sp.edit().putString("miniapps", JSONArray(list.map { JSONObject().put("id", it.first).put("name", it.second) }).toString()).apply()
    }

    // ---- Tareas ----
    var tasks by mutableStateOf(readTasks())
    private fun readTasks(): List<Pair<String, Boolean>> = try {
        val a = JSONArray(sp.getString("tasks", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> o.optString("t") to o.optBoolean("d") } }
    } catch (e: Exception) { emptyList() }
    fun saveTasks(list: List<Pair<String, Boolean>>) {
        tasks = list
        sp.edit().putString("tasks", JSONArray(list.map { JSONObject().put("t", it.first).put("d", it.second) }).toString()).apply()
    }

    // ---- Ciudad del clima ----
    var weatherCity by mutableStateOf(sp.getString("wcity", "Buenos Aires|-34.6037|-58.3816") ?: "Buenos Aires|-34.6037|-58.3816")
    fun putWeatherCity(v: String) { weatherCity = v; sp.edit().putString("wcity", v).apply() }

    fun clearUserData() {
        putSession("", "")
    }
}
