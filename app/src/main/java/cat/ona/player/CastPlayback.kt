package cat.ona.player

import androidx.media3.cast.CastPlayer
import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.cast.MediaItemConverter
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaQueueItem
import com.google.android.gms.cast.framework.CastContext

@UnstableApi
internal class CastPlayback(private val context: CastContext, private val session: MediaSession,
                            private val local: Player, private val timer: RadioTimer, private val bookmarks: ContinueWatching) : SessionAvailabilityListener {
    private val converter = LiveItemConverter()
    private val remote = CastPlayer(context, converter)
    private var lastItem: MediaItem? = null
    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem?.localConfiguration != null) lastItem = mediaItem
        }
    }

    init {
        remote.addListener(listener)
        remote.setSessionAvailabilityListener(this)
        if (remote.isCastSessionAvailable) onCastSessionAvailable()
    }

    override fun onCastSessionAvailable() {
        if (session.player === remote) return
        val resume = local.playWhenReady
        val item = local.currentMediaItem
        local.pause()
        local.removeListener(timer)
        session.player = remote
        remote.addListener(timer)
        if (item != null && context.sessionManager.currentCastSession?.remoteMediaClient?.mediaInfo == null) {
            lastItem = item
            converter.autoplay = resume
            try {
                if (item.mediaId.contains(':')) remote.setMediaItem(item, local.currentPosition) else remote.setMediaItem(item)
                if (resume) remote.play() else remote.pause()
            } finally { converter.autoplay = true }
        }
    }

    override fun onCastSessionUnavailable() {
        if (session.player !== remote) return
        remote.removeListener(timer)
        // The receiver may still be playing after a Wi-Fi interruption. Require a tap
        // before opening audio on the phone.
        local.pause()
        lastItem?.let {
            if (it.mediaId.contains(':')) local.setMediaItem(it, bookmarks.position(it.mediaId)) else local.setMediaItem(it)
            local.prepare()
        }
        local.addListener(timer)
        session.player = local
    }

    fun release() {
        remote.setSessionAvailabilityListener(null)
        remote.removeListener(timer)
        remote.removeListener(listener)
        remote.release()
    }
}

@UnstableApi
private class LiveItemConverter : MediaItemConverter {
    private val delegate = DefaultMediaItemConverter()
    var autoplay = true

    override fun toMediaQueueItem(mediaItem: MediaItem): MediaQueueItem {
        val original = requireNotNull(delegate.toMediaQueueItem(mediaItem).media)
        val info = MediaInfo.Builder(original.contentId)
            .setContentUrl(requireNotNull(mediaItem.localConfiguration).uri.toString()).setContentType(original.contentType)
            .setMetadata(original.metadata).setCustomData(original.customData)
            .setStreamType(if (mediaItem.mediaId.contains(':')) MediaInfo.STREAM_TYPE_BUFFERED else MediaInfo.STREAM_TYPE_LIVE).build()
        return MediaQueueItem.Builder(info).setAutoplay(autoplay).build()
    }

    override fun toMediaItem(item: MediaQueueItem): MediaItem {
        val info = requireNotNull(item.media)
        if (info.customData?.has("mediaItem") == true) return delegate.toMediaItem(item)
        return MediaItem.Builder().setMediaId(info.contentId).setUri(info.contentUrl ?: info.contentId)
            .setMimeType(info.contentType).build()
    }
}
