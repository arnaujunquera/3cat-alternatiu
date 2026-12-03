package cat.ona.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import java.io.ByteArrayOutputStream

@UnstableApi
internal fun Channel.item(context: Context, broadcast: StreamResolver.Broadcast): MediaItem {
    val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
    requireNotNull(context.getDrawable(artworkResource)).apply {
        setBounds(0, 0, bitmap.width, bitmap.height)
        draw(Canvas(bitmap))
    }
    val image = ByteArrayOutputStream().use {
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        it.toByteArray()
    }
    bitmap.recycle()
    return MediaItem.Builder().setMediaId(id).setUri(broadcast.url)
        .setMimeType(MimeTypes.APPLICATION_M3U8)
        .setMediaMetadata(MediaMetadata.Builder().setTitle(label).setArtist(broadcast.programme)
            .setSubtitle(broadcast.programme).setIsPlayable(true).setIsBrowsable(false)
            .setMediaType(if (video) MediaMetadata.MEDIA_TYPE_TV_CHANNEL else MediaMetadata.MEDIA_TYPE_RADIO_STATION)
            .setArtworkData(image, MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()).build()
}

@UnstableApi
internal class PausedBroadcast(context: Context) : Player.Listener {
    private val prefs = context.getSharedPreferences("paused_broadcast", Context.MODE_PRIVATE)
    val channel get() = Channel.fromId(prefs.getString("channel", null))
    fun clear() { prefs.edit().clear().apply() }

    override fun onEvents(player: Player, events: Player.Events) {
        val id = player.currentMediaItem?.mediaId ?: return
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return
        val window = timeline.getWindow(player.currentMediaItemIndex, Timeline.Window())
        if (window.isPlaceholder || window.windowStartTimeMs == C.TIME_UNSET || window.durationMs <= 0) return
        if (player.playWhenReady && channel?.id == id) {
            val position = prefs.getLong("instant", 0) - window.windowStartTimeMs
            clear()
            if (position in 0..window.durationMs && window.isSeekable) player.seekTo(position)
            else player.seekToDefaultPosition()
        } else if (!player.playWhenReady && (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) ||
                events.contains(Player.EVENT_POSITION_DISCONTINUITY) && channel?.id == id)) {
            prefs.edit().putString("channel", id)
                .putLong("instant", window.windowStartTimeMs + player.currentPosition).apply()
        }
    }
}
