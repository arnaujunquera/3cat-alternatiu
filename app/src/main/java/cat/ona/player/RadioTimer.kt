package cat.ona.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import kotlinx.coroutines.*
import com.google.common.util.concurrent.SettableFuture
import android.os.Bundle
import android.os.CountDownTimer
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

@UnstableApi
internal class RadioTimer(private val context: Context, private val scope: CoroutineScope) :
    MediaLibrarySession.Callback, Player.Listener {
    companion object {
        val durations = listOf(1, 5, 15, 30, 45, 60)
        val command = SessionCommand("cat.ona.player.SLEEP_TIMER", Bundle.EMPTY)
        const val MINUTES = "minutes"
        const val DEADLINE = "sleepTimerElapsedRealtime"
    }

    private var countdown: CountDownTimer? = null
    private var owner: MediaSession? = null

    override fun onPlaybackResumption(session: MediaSession, controller: MediaSession.ControllerInfo):
        ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
        val job = scope.launch {
            try {
                val channel = requireNotNull(PausedBroadcast(context).channel)
                val item = channel.item(context, StreamResolver.resolve(channel))
                future.set(MediaSession.MediaItemsWithStartPosition(listOf(item), 0, C.TIME_UNSET))
            } catch (e: Exception) { future.setException(e) }
        }
        job.invokeOnCompletion { if (!future.isDone) future.cancel(false) }
        return future
    }

    override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
        if (controller.packageName != context.packageName && !controller.isTrusted) {
            return MediaSession.ConnectionResult.reject()
        }
        val result = super<MediaLibrarySession.Callback>.onConnect(session, controller)
        if (controller.packageName != context.packageName) return result
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(result.availableSessionCommands.buildUpon().add(command).build())
            .build()
    }

    override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo,
                                 customCommand: SessionCommand, args: Bundle): ListenableFuture<SessionResult> {
        if (customCommand != command) return super<MediaLibrarySession.Callback>.onCustomCommand(session, controller, customCommand, args)
        val minutes = args.getInt(MINUTES, -1)
        if (minutes != 0 && (minutes !in durations || Channel.fromId(session.player.currentMediaItem?.mediaId)?.video != false)) {
            return Futures.immediateFuture(SessionResult(SessionError.ERROR_BAD_VALUE))
        }
        cancel()
        if (minutes > 0) {
            val durationMs = minutes * 60_000L
            owner = session
            session.setSessionExtras(Bundle().apply { putLong(DEADLINE, SystemClock.elapsedRealtime() + durationMs) })
            countdown = object : CountDownTimer(durationMs, 1000) {
                override fun onTick(millisUntilFinished: Long) = Unit
                override fun onFinish() {
                    if (Channel.fromId(session.player.currentMediaItem?.mediaId)?.video == false) session.player.pause()
                    this@RadioTimer.cancel()
                }
            }.start()
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (mediaItem != null && Channel.fromId(mediaItem.mediaId)?.video != false) cancel()
    }

    fun cancel() {
        countdown?.cancel()
        countdown = null
        owner?.setSessionExtras(Bundle.EMPTY)
        owner = null
    }
}
