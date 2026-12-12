package com.novahub.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ApiException(message: String, val code: Int = 0) : Exception(message)

/** Cliente HTTP mínimo (sin dependencias externas) para el backend de NOVA HUB. */
class Api(private val prefs: Prefs) {

    private suspend fun raw(method: String, path: String, body: JSONObject?, timeoutMs: Int): Any =
        withContext(Dispatchers.IO) {
            val conn = try {
                URL(prefs.serverUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
            } catch (e: Exception) {
                throw ApiException("La dirección del servidor no es válida")
            }
            try {
                conn.requestMethod = method
                conn.connectTimeout = 40000
                conn.readTimeout = timeoutMs
                conn.setRequestProperty("Accept", "application/json")
                if (prefs.token.isNotEmpty()) conn.setRequestProperty("Authorization", "Bearer ${prefs.token}")
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code >= 400) conn.errorStream else conn.inputStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                val parsed: Any = try { JSONTokener(text).nextValue() } catch (e: Exception) { JSONObject() }
                if (code >= 400) {
                    val msg = (parsed as? JSONObject)?.optString("error").orEmpty()
                    throw ApiException(msg.ifEmpty { "Error del servidor ($code)" }, code)
                }
                parsed
            } catch (e: ApiException) {
                throw e
            } catch (e: IOException) {
                throw ApiException("Sin conexión con el servidor. Revisa tu Internet o la dirección del servidor en Ajustes.")
            } finally {
                conn.disconnect()
            }
        }

    suspend fun obj(method: String, path: String, body: JSONObject? = null, timeoutMs: Int = 60000): JSONObject =
        raw(method, path, body, timeoutMs) as? JSONObject ?: JSONObject()

    suspend fun arr(method: String, path: String, body: JSONObject? = null, timeoutMs: Int = 60000): JSONArray =
        raw(method, path, body, timeoutMs) as? JSONArray ?: JSONArray()
}

fun JSONArray.objs(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
