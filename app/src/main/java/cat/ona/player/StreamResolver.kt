package cat.ona.player

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI

enum class Channel(val id: String, val label: String, val video: Boolean) {
    TV3("tv3", "TV3", true),
    RADIO("cr", "Catalunya Ràdio", false)
}

object StreamResolver {
    suspend fun resolve(channel: Channel): String = withContext(Dispatchers.IO) {
        val geo = JSONObject(read("https://dinamics.ccma.cat/geo.json")).getString("geo")
        require(geo.isNotBlank()) { "No s'ha pogut determinar la disponibilitat territorial." }
        val url = "https://api-media.ccma.cat/pvideo/media.jsp?media=video&versio=vast&idint=" +
            channel.id + "&profile=pc_3cat&desplacament=0"
        val payload = JSONObject(read(url)).get("media")
        val media = when (payload) {
            is JSONArray -> (0 until payload.length()).mapNotNull { payload.optJSONObject(it) }
            is JSONObject -> listOf(payload)
            else -> emptyList()
        }
        val stream = media.firstOrNull {
            it.optString("geo") == geo && it.optString("format").equals("HLS", true)
        }?.optString("url") ?: error("No hi ha cap directe HLS disponible per a aquesta ubicació.")
        val parsed = URI(stream)
        require(parsed.scheme == "https" && parsed.host != null && parsed.userInfo == null) {
            "L'adreça del directe no és HTTPS vàlida."
        }
        stream
    }

    private fun read(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.instanceFollowRedirects = false
        try {
            check(conn.responseCode in 200..299) { "El servei ha respost amb HTTP " + conn.responseCode }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { conn.disconnect() }
    }
}
