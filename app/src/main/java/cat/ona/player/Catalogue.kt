package cat.ona.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder
import java.text.Normalizer

internal data class Episode(val key: String, val title: String, val show: String) {
    val video get() = key.startsWith("video:")
}

private fun folded(value: String) = Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "")

internal data class CatalogueShow(val id: Long, val name: String)

internal suspend fun searchShows(video: Boolean, query: String) = withContext(Dispatchers.IO) {
    val type = if (video) "programestv" else "programesradio"
    val q = URLEncoder.encode(query.trim(), "UTF-8")
    val items = JSONObject(StreamResolver.read("https://api.3cat.cat/cercador/$type?_format=json&items_pagina=60&text=$q"))
        .getJSONObject("resposta").getJSONObject("items").getJSONArray("item")
    val term = folded(query.trim())
    (0 until items.length()).map { items.getJSONObject(it) }
        .map { CatalogueShow(it.getLong("id"), it.getString("titol")) }
        .filter { folded(it.name).contains(term) }
        .sortedBy { folded(it.name) != term }
}

internal suspend fun searchEpisodes(video: Boolean, query: String, page: Int, show: CatalogueShow?) = withContext(Dispatchers.IO) {
    val kind = if (video) "video" else "audio"
    val q = URLEncoder.encode(query.trim(), "UTF-8")
    val filter = if (show == null) "text=$q" else (if (video) "programatv_id=" else "programaradio_id=") + show.id
    val response = JSONObject(StreamResolver.read("https://api.3cat.cat/cercador/${kind}s?_format=json&items_pagina=40&pagina=$page&$filter")).getJSONObject("resposta")
    val items = response.getJSONObject("items").getJSONArray("item")
    val results = (0 until items.length()).mapNotNull { i ->
        val row = items.getJSONObject(i)
        val id = row.optLong("id")
        if (id <= 0) return@mapNotNull null
        Episode("$kind:$id", row.getString("titol"), row.optJSONObject("programes")?.optJSONArray("programa")
            ?.optJSONObject(0)?.optString("titol").orEmpty())
    }.sortedByDescending { folded(it.show).contains(folded(query)) || folded(it.title).contains(folded(query)) }
    results to (page < response.getJSONObject("paginacio").optInt("total_pagines"))
}

internal suspend fun Episode.resolve() = withContext(Dispatchers.IO) {
    val geo = JSONObject(StreamResolver.read("https://dinamics.ccma.cat/geo.json")).getString("geo")
    val zones = listOf("CATALUNYA", "ESPANYA", "TOTS")
    require(geo in zones)
    val kind = key.substringBefore(':')
    val id = key.substringAfter(':').toLong()
    val data = JSONObject(StreamResolver.read("https://api-media.ccma.cat/pvideo/media.jsp?media=$kind&versio=vast&idint=$id&profile=pc_3cat"))
    val media = data.optJSONArray("media") ?: JSONArray().put(data.optJSONObject("media"))
    val sources = (0 until media.length()).mapNotNull(media::optJSONObject)
    val url = zones.drop(zones.indexOf(geo)).firstNotNullOfOrNull { zone ->
        sources.filter { it.optString("geo") == zone && it.optString("format").uppercase() in setOf("HLS","MP4","MP3") }.firstNotNullOfOrNull { source ->
            val urls = source.optJSONArray("url")
            val file = if (urls == null) source.opt("url") as? String else
                (0 until urls.length()).mapNotNull(urls::optJSONObject).sortedByDescending { it.optBoolean("active") }.firstOrNull()?.optString("file")
            file?.takeIf { runCatching { URI(it).let { uri -> uri.scheme == "https" && uri.host != null && uri.userInfo == null } }.getOrDefault(false) }
        }
    } ?: error("Aquest contingut no està disponible en aquesta ubicació.")
    MediaItem.Builder().setMediaId(key).setUri(Uri.parse(url)).setMimeType(when {
        Uri.parse(url).path.orEmpty().endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
        video -> MimeTypes.VIDEO_MP4
        else -> MimeTypes.AUDIO_MPEG
    }).setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(show).build()).build()
}

internal data class Bookmark(val episode: Episode, val position: Long, val updated: Long)
internal class ContinueWatching(context: Context) {
    private val prefs = context.getSharedPreferences("continueWatching", Context.MODE_PRIVATE)
    fun list() = prefs.all.mapNotNull { (key, value) ->
        runCatching { JSONObject(value as String).let {
            Bookmark(Episode(key, it.getString("title"), it.optString("show")), it.getLong("pos"), it.getLong("time"))
        } }.getOrNull()
    }.sortedByDescending { it.updated }
    fun position(key: String) = prefs.getString(key, null)?.let { JSONObject(it).optLong("pos") } ?: 0L
    fun save(player: Player) {
        val item = player.currentMediaItem ?: return
        if (!item.mediaId.contains(':')) return
        val pos = player.currentPosition
        if (player.playbackState == Player.STATE_ENDED || player.duration > 0 && pos >= player.duration - 1500) {
            prefs.edit().remove(item.mediaId).apply()
        } else if (pos >= 1000 && pos != position(item.mediaId)) {
            prefs.edit().putString(item.mediaId, JSONObject().put("title", item.mediaMetadata.title.toString())
                .put("show", item.mediaMetadata.artist?.toString().orEmpty()).put("pos", pos)
                .put("time", System.currentTimeMillis()).toString()).apply()
        }
    }
}
