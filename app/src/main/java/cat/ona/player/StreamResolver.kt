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
    RADIO("cr", "Catalunya Ràdio", false),
    INFO_TV("324", "3CatInfo", true),
    ESPORT3("esport3", "Esport3", true),
    SX3("super3", "SX3", true),
    CANAL33("c33", "33", true),
    ICAT("ic", "iCat", false),
    MUSICA("cm", "Catalunya Música", false),
    INFO_RADIO("ci", "Catalunya Informació", false);

    val artworkResource: Int
        get() = if (video) R.drawable.ic_media_television else R.drawable.ic_media_radio

    companion object {
        val defaults = setOf(TV3.id, RADIO.id)
        fun fromId(id: String?) = entries.firstOrNull { it.id == id }
    }
}

object StreamResolver {
    data class Broadcast(val url: String, val programme: String?)

    suspend fun resolve(channel: Channel): Broadcast = withContext(Dispatchers.IO) {
        val geo = JSONObject(read("https://dinamics.ccma.cat/geo.json")).getString("geo")
        require(geo.isNotBlank()) { "No s'ha pogut determinar la disponibilitat territorial." }
        val url = "https://api-media.ccma.cat/pvideo/media.jsp?media=video&versio=vast&idint=" +
            channel.id + "&profile=pc_3cat&desplacament=0"
        val response = JSONObject(read(url))
        Broadcast(selectStream(geo, response), programme(response))
    }

    internal fun programme(response: JSONObject): String? {
        val now = response.optJSONObject("informacio")?.optJSONObject("arafem") ?: return null
        return listOf("programa", "titol").firstNotNullOfOrNull { key ->
            (now.opt(key) as? String)?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    internal fun selectStream(geo: String, response: JSONObject): String {
        val zones = listOf("CATALUNYA", "ESPANYA", "TOTS")
        val zoneIndex = zones.indexOf(geo)
        require(zoneIndex >= 0) { "No s'ha pogut determinar la disponibilitat territorial." }
        val rights = response.optJSONObject("informacio")?.optJSONObject("arafem")
            ?.optJSONObject("drets")?.optJSONObject("geo")
        require(rights == null || rights.optBoolean(geo, false)) {
            "Aquest programa no està disponible en aquesta ubicació."
        }
        val payload = response.opt("media")
        val media = when (payload) {
            is JSONArray -> (0 until payload.length()).mapNotNull { payload.optJSONObject(it) }
            is JSONObject -> listOf(payload)
            else -> emptyList()
        }
        val stream = zones.drop(zoneIndex).firstNotNullOfOrNull { zone ->
            media.firstOrNull {
                it.optString("geo") == zone && it.optString("format").equals("HLS", true)
            }?.optString("url")
        } ?: error("No hi ha cap directe HLS disponible per a aquesta ubicació.")
        val parsed = URI(stream)
        require(parsed.scheme == "https" && parsed.host != null && parsed.userInfo == null) {
            "L'adreça del directe no és HTTPS vàlida."
        }
        return stream
    }

    internal fun read(url: String): String {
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
