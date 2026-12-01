package cat.ona.player

import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@UnstableApi
class MainActivity : ComponentActivity() {
    private var controller by mutableStateOf<MediaController?>(null)
    private var error by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(false)
    private var pip by mutableStateOf(false)
    private var request: Job? = null
    private lateinit var future: com.google.common.util.concurrent.ListenableFuture<MediaController>
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) { updatePip() }
    }
    private fun canPip(): Boolean {
        val p = controller ?: return false
        return packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
            p.currentMediaItem?.mediaId == Channel.TV3.id && p.playWhenReady &&
            (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING)
    }
    private fun updatePip() {
        if (Build.VERSION.SDK_INT >= 31 && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            setPictureInPictureParams(PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9)).setAutoEnterEnabled(canPip()).build())
        }
    }
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && canPip()) {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
        }
    }
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        future = MediaController.Builder(this, token).buildAsync()
        future.addListener({
            if (!isDestroyed) {
                try { controller = future.get().also { it.addListener(listener) }; updatePip() }
                catch (_: Exception) { error = "No s'ha pogut connectar al reproductor." }
            }
        }, ContextCompat.getMainExecutor(this))
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    val p = controller
                    if (p == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(error ?: "Connectant al reproductor…")
                        }
                    } else PlayerScreen(p)
                }
            }
        }
    }
    private fun select(channel: Channel) {
        val p = controller ?: return
        request?.cancel()
        error = null
        loading = true
        request = lifecycleScope.launch {
            try {
                val url = StreamResolver.resolve(channel)
                val item = MediaItem.Builder().setMediaId(channel.id).setUri(url)
                    .setMimeType(MimeTypes.APPLICATION_M3U8)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(channel.label).build()).build()
                p.setMediaItem(item)
                p.prepare()
                p.play()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Error resolent el directe." }
            finally { if (kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]?.isActive == true) loading = false }
        }
    }
    override fun onDestroy() {
        request?.cancel()
        controller?.removeListener(listener)
        if (::future.isInitialized) MediaController.releaseFuture(future)
        super.onDestroy()
    }

    @Composable
    private fun Video(p: Player, modifier: Modifier) {
        AndroidView(factory = { context ->
            PlayerView(context).apply { useController = false; player = p }
        }, modifier = modifier, onReset = null, update = { it.player = p }, onRelease = { it.player = null })
    }
    @Composable
    private fun PlayerScreen(p: Player) {
        var tick by remember { mutableIntStateOf(0) }
        LaunchedEffect(p) { while (true) { tick++; delay(500) } }
        @Suppress("UNUSED_VARIABLE") val refresh = tick
        val video = p.currentMediaItem?.mediaId == Channel.TV3.id
        val active = p.currentMediaItem != null
        val position = p.currentPosition.coerceAtLeast(0)
        val duration = p.duration
        val seekable = duration > 0 && p.isCurrentMediaItemSeekable &&
            p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
        val live = p.isCurrentMediaItemLive
        val window = remember { Timeline.Window() }
        val timeline = p.currentTimeline
        val index = p.currentMediaItemIndex
        val delayFromLive = if (live && index in 0 until timeline.windowCount) {
            timeshiftMs(position, timeline.getWindow(index, window).defaultPositionMs)
        } else 0L
        var dragging by remember(p.currentMediaItem?.mediaId) { mutableStateOf<Float?>(null) }

        if (pip && video) {
            Video(p, Modifier.fillMaxSize())
            return
        }
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("ona.", style = MaterialTheme.typography.headlineLarge)
            Text("Directes", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Channel.entries.forEach { channel ->
                    FilterChip(selected = p.currentMediaItem?.mediaId == channel.id,
                        onClick = { select(channel) }, label = { Text(channel.label) })
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (video) Video(p, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            Text(p.mediaMetadata.title?.toString() ?: "Tria un canal", style = MaterialTheme.typography.headlineSmall)
            if (active) {
                Text(when {
                    p.playbackState == Player.STATE_BUFFERING -> "Carregant…"
                    !p.playWhenReady -> "En pausa"
                    live && delayFromLive > 0 -> "En diferit: −" + format(delayFromLive)
                    live -> "En directe"
                    else -> "Reproducció"
                })
                Slider(value = dragging ?: if (seekable) (position.toDouble() / duration).toFloat().coerceIn(0f,1f) else 0f,
                    onValueChange = { dragging = it }, enabled = seekable,
                    onValueChangeFinished = {
                        val windowDuration = p.duration
                        if (windowDuration > 0 && p.isCurrentMediaItemSeekable &&
                            p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
                            dragging?.let { p.seekTo((it.toDouble() * windowDuration).toLong().coerceIn(0L, windowDuration)) }
                        }
                        dragging = null
                    })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (seekable) format(position) else "Sense finestra temporal")
                    if (seekable) Text(format(duration))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(-60L, -15L, 15L, 60L).forEach { s ->
                        TextButton(enabled = seekable, onClick = {
                            seekTarget(p.currentPosition,s*1000,p.duration)?.let { p.seekTo(it) }
                        }) { Text((if (s>0) "+" else "−") + kotlin.math.abs(s) + " s") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { if (p.playWhenReady) p.pause() else {
                        if (p.playbackState == Player.STATE_IDLE) p.prepare()
                        p.play()
                    } }) { Text(if (p.playWhenReady) "Pausa" else "Reprodueix") }
                    OutlinedButton(enabled = live && p.isCommandAvailable(Player.COMMAND_SEEK_TO_DEFAULT_POSITION),
                        onClick = { p.seekToDefaultPosition() }) { Text("Tornar al directe") }
                }
            }
            (error ?: p.playerError?.let { "Error de reproducció: " + it.errorCodeName })?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            Text("Client experimental no oficial · 0.1-dev", style = MaterialTheme.typography.labelSmall)
        }
    }
    private fun format(ms: Long): String {
        val s = ms.coerceAtLeast(0) / 1000
        return "%d:%02d".format(s / 60, s % 60)
    }
}
