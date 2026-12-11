package cat.ona.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy.LoadErrorInfo
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import kotlinx.coroutines.*

@UnstableApi
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaLibrarySession? = null
    private lateinit var local: ExoPlayer
    private var cast: CastPlayback? = null
    private lateinit var timer: RadioTimer

    override fun onCreate() {
        super.onCreate()
        val retryPolicy = object : DefaultLoadErrorHandlingPolicy(12) {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorInfo): Long {
                val http = loadErrorInfo.exception as? InvalidResponseCodeException
                if (http?.responseCode in listOf(401, 403, 451)) return C.TIME_UNSET
                return super.getRetryDelayMsFor(loadErrorInfo)
            }
        }
        val sources = DefaultMediaSourceFactory(this).setLoadErrorHandlingPolicy(retryPolicy)
        val player = ExoPlayer.Builder(this).setMediaSourceFactory(sources)
            .setWakeMode(C.WAKE_MODE_NETWORK).build().apply {
            setAudioAttributes(AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            setHandleAudioBecomingNoisy(true)
        }
        val activity = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        local = player
        val bookmarks = ContinueWatching(this)
        player.addListener(object : androidx.media3.common.Player.Listener {
            override fun onEvents(player: androidx.media3.common.Player, events: androidx.media3.common.Player.Events) {
                if (session?.player === player) bookmarks.save(player)
            }
        })
        scope.launch {
            while (isActive) {
                delay(3000)
                session?.player?.let(bookmarks::save)
            }
        }
        timer = RadioTimer(this, scope)
        player.addListener(PausedBroadcast(this))
        player.addListener(timer)
        session = MediaLibrarySession.Builder(this, player, timer).setSessionActivity(activity).build()
        com.google.android.gms.cast.framework.CastContext.getSharedInstance(this, java.util.concurrent.ForkJoinPool.commonPool())
            .addOnSuccessListener { context ->
                session?.let { cast = CastPlayback(context, it, local, timer, bookmarks) }
            }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onDestroy() {
        session?.player?.let { ContinueWatching(this).save(it) }
        scope.cancel()
        timer.cancel()
        session?.release()
        cast?.release()
        local.removeListener(timer)
        local.release()
        session = null
        super.onDestroy()
    }
}
