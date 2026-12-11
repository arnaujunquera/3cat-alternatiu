package cat.ona.player

import android.app.PictureInPictureParams
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import androidx.media3.common.DeviceInfo
import androidx.media3.common.C
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
class MainActivity : AppCompatActivity() {
    private var controller by mutableStateOf<MediaController?>(null)
    private var error by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(false)
    private var pip by mutableStateOf(false)
    private var castReady by mutableStateOf(false)
    private var request: Job? = null
    private var revision by mutableIntStateOf(0)
    private var videoBounds: Rect? = null
    private var appliedPipBounds: Rect? = null
    private var appliedAutoEnter: Boolean? = null
    private lateinit var future: com.google.common.util.concurrent.ListenableFuture<MediaController>
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            revision++
            updatePip()
        }
    }
    private fun canPip(): Boolean {
        val p = controller ?: return false
        return packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
            (Channel.fromId(p.currentMediaItem?.mediaId)?.video == true || p.currentMediaItem?.mediaId?.startsWith("video:") == true) &&
            p.deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_LOCAL && p.playWhenReady &&
            (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING)
    }
    private fun updatePip() {
        if (Build.VERSION.SDK_INT < 31 || isInPictureInPictureMode ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val auto = canPip()
        if (auto == appliedAutoEnter && videoBounds == appliedPipBounds) return
        setPictureInPictureParams(pipParams().setAutoEnterEnabled(auto).build())
        appliedAutoEnter = auto
        appliedPipBounds = videoBounds
    }

    private fun pipParams() = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).apply {
        videoBounds?.let { setSourceRectHint(it) }
    }
    private fun enterFloating(): Boolean {
        if (!canPip() || isFinishing || isDestroyed) return false
        return try { enterPictureInPictureMode(pipParams().build()) } catch (_: IllegalStateException) { false }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && canPip()) {
            enterFloating()
        }
    }
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pip = isInPictureInPictureMode
        if (!pip) {
            appliedAutoEnter = null
            updatePip()
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pip = isInPictureInPictureMode
        CastContext.getSharedInstance(this, java.util.concurrent.ForkJoinPool.commonPool())
            .addOnSuccessListener { if (!isDestroyed) castReady = true }
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        future = MediaController.Builder(this, token).buildAsync()
        future.addListener({
            if (!isDestroyed) {
                try { controller = future.get().also { it.addListener(listener) }; updatePip() }
                catch (_: Exception) { error = "No s'ha pogut connectar al reproductor." }
            }
        }, ContextCompat.getMainExecutor(this))
        setContent {
            MaterialTheme(colorScheme = OnaColors) {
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
    private fun select(channel: Channel) = select(channel, false)
    private fun select(channel: Channel, resume: Boolean) {
        val p = controller ?: return
        request?.cancel()
        error = null
        loading = true
        request = lifecycleScope.launch {
            try {
                val broadcast = StreamResolver.resolve(channel)
                if (!resume) PausedBroadcast(this@MainActivity).clear()
                val item = channel.item(this@MainActivity, broadcast)
                ContinueWatching(this@MainActivity).save(p)
                p.setMediaItem(item)
                p.prepare()
                p.play()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Error resolent el directe." }
            finally { if (kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]?.isActive == true) loading = false }
        }
    }
    private fun selectEpisode(ep: Episode) {
        val p = controller ?: return
        request?.cancel()
        loading = true
        error = null
        request = lifecycleScope.launch {
            try {
                val item = ep.resolve()
                val saved = ContinueWatching(this@MainActivity)
                saved.save(p)
                p.setMediaItem(item, saved.position(ep.key))
                p.prepare()
                p.play()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.localizedMessage ?: "No s’ha pogut obrir el contingut." }
            finally { if (kotlin.coroutines.coroutineContext[Job]?.isActive == true) loading = false }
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
        }, modifier = modifier.onGloballyPositioned { coordinates ->
            if (!isInPictureInPictureMode) {
                val bounds = coordinates.boundsInWindow()
                videoBounds = Rect(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt())
                    .takeUnless { it.isEmpty }
                updatePip()
            }
        }, onReset = null, update = { it.player = p }, onRelease = { it.player = null })
    }
    @Composable
    private fun PlayerScreen(p: MediaController) {
        var tick by remember { mutableIntStateOf(0) }
        LaunchedEffect(p) { while (true) { tick++; delay(500) } }
        @Suppress("UNUSED_VARIABLE") val refresh = tick + revision
        val channel = Channel.fromId(p.currentMediaItem?.mediaId)
        val remote = p.deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE
        val episode = p.currentMediaItem?.mediaId?.contains(':') == true
        val video = (channel?.video == true || p.currentMediaItem?.mediaId?.startsWith("video:") == true) && !remote
        var catalogue by rememberSaveable { mutableStateOf(false) }
        val library = remember { ContinueWatching(this@MainActivity) }
        val saved = remember(catalogue, p.currentMediaItem?.mediaId, p.playbackState) { library.list() }
        val prefs = remember { getSharedPreferences("channels", MODE_PRIVATE) }
        var pinned by remember { mutableStateOf(prefs.getStringSet("home", Channel.defaults)?.toSet() ?: Channel.defaults) }
        var picker by rememberSaveable { mutableStateOf(false) }
        val home = Channel.entries.filter { it.id in pinned }
        var programme by remember(channel) { mutableStateOf(p.mediaMetadata.subtitle?.toString()) }
        LaunchedEffect(channel) {
            if (channel != null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    programme = try { StreamResolver.resolve(channel).programme }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { null }
                    delay(60_000)
                }
            }
        }
        val active = p.currentMediaItem != null
        val position = p.currentPosition.coerceAtLeast(0)
        val duration = p.duration
        val seekable = duration > 0 && p.isCurrentMediaItemSeekable &&
            p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
        val live = p.isCurrentMediaItemLive
        val window = remember { Timeline.Window() }
        val timeline = p.currentTimeline
        val index = p.currentMediaItemIndex
        val clock = remember(channel, remote) { LiveEdgeClock() }
        val liveEnd = if (live && duration > 0 && index in 0 until timeline.windowCount) {
            timeline.getWindow(index, window)
            val origin = window.windowStartTimeMs.takeUnless { it == C.TIME_UNSET } ?: window.positionInFirstPeriodMs
            clock.position(origin, window.defaultPositionMs, duration, SystemClock.elapsedRealtime())
        } else duration
        val delayFromLive = if (live) timeshiftMs(position, liveEnd) else 0L
        val canAdvance = !live || delayFromLive > 0
        val playing = p.playWhenReady && p.playerError == null
        var fullscreen by rememberSaveable { mutableStateOf(false) }
        val expanded = fullscreen && video
        val floatingAvailable = canPip()
        LaunchedEffect(video, pip) { if (!video || pip) fullscreen = false }
        DisposableEffect(expanded) {
            val bars = WindowCompat.getInsetsController(this@MainActivity.window, this@MainActivity.window.decorView)
            val previousOrientation = requestedOrientation
            val previousBehavior = bars.systemBarsBehavior
            if (expanded) {
                bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                bars.hide(WindowInsetsCompat.Type.systemBars())
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            onDispose {
                if (expanded) {
                    bars.show(WindowInsetsCompat.Type.systemBars())
                    bars.systemBarsBehavior = previousBehavior
                    requestedOrientation = previousOrientation
                }
            }
        }
        DisposableEffect(video && playing && !pip) {
            val keepOn = video && playing && !pip
            if (keepOn) this@MainActivity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { if (keepOn) this@MainActivity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        BackHandler(enabled = !pip && (expanded || floatingAvailable)) {
            if (expanded) fullscreen = false else if (!enterFloating()) moveTaskToBack(true)
        }
        val openFloating: () -> Unit = {
            if (!enterFloating()) Toast.makeText(this, "Activa la imatge en imatge per a Ona als ajustos d’Android.", Toast.LENGTH_LONG).show()
        }

        if (pip && video) {
            Video(p, Modifier.fillMaxSize())
            return
        }
        if (expanded) {
            var controls by remember { mutableStateOf(true) }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Video(p, Modifier.fillMaxSize())
                Box(Modifier.matchParentSize().clickable(onClickLabel = if (controls) "Amaga els controls" else "Mostra els controls") {
                    controls = !controls
                })
                if (controls) {
                    Surface(Modifier.align(Alignment.TopEnd).displayCutoutPadding().padding(8.dp),
                        shape = MaterialTheme.shapes.large, color = Color.Black.copy(alpha = 0.75f)) {
                        Row {
                            IconButton(enabled = floatingAvailable, onClick = openFloating) {
                                Icon(painterResource(R.drawable.ic_pip), "Finestra flotant")
                            }
                            IconButton(onClick = { fullscreen = false }) {
                                Icon(painterResource(R.drawable.ic_fullscreen_exit), "Surt de pantalla completa")
                            }
                        }
                    }
                    Surface(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(8.dp),
                        shape = MaterialTheme.shapes.extraLarge, color = Color.Black.copy(alpha = 0.75f)) {
                        TransportControls(p, playing, seekable, liveEnd, canAdvance, Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(4.dp))
                    }
                }
            }
            return
        }
        Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OnaHeader(onMore = { picker = true }) {
                    if (castReady) AndroidView(factory = { ctx ->
                        MediaRouteButton(ctx).also { CastButtonFactory.setUpMediaRouteButton(ctx, it) }
                    }, modifier = Modifier.size(48.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { catalogue = true }) { Text("Cerca al catàleg") }
                }
                if (!active) saved.firstOrNull()?.let { b ->
                    TextButton(onClick = { selectEpisode(b.episode) }) { Text("Continua · " + b.episode.title) }
                }
                if (catalogue) CatalogueSheet(saved, { catalogue = false; selectEpisode(it) }, { catalogue = false })
                if (picker) ChannelPicker(pinned, onPin = { c ->
                    pinned = if (c.id in pinned) pinned - c.id else pinned + c.id
                    prefs.edit().putStringSet("home", pinned).apply()
                }, onPlay = { picker = false; select(it) }, onDismiss = { picker = false })
                if (active) {
                    ChannelSwitcher((home + listOfNotNull(channel)).distinct(), channel?.id, ::select)
                } else {
                    PausedBroadcast(this@MainActivity).channel?.let { saved ->
                        FilledTonalButton(onClick = { select(saved, true) }) { Text("Reprèn " + saved.label) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(if (home.isEmpty()) "Tria un directe a «Més canals»" else "Tria un canal", style = MaterialTheme.typography.titleLarge)
                    home.forEach { entry -> ChannelPanel(entry) { select(entry) } }
                }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (video) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                        Video(p, Modifier.fillMaxSize())
                        Surface(Modifier.align(Alignment.BottomEnd).padding(6.dp),
                            shape = MaterialTheme.shapes.extraLarge, color = Color.Black.copy(alpha = 0.75f)) {
                            Row {
                                IconButton(enabled = floatingAvailable, onClick = openFloating) {
                                    Icon(painterResource(R.drawable.ic_pip), "Finestra flotant")
                                }
                                IconButton(onClick = { fullscreen = true }) {
                                    Icon(painterResource(R.drawable.ic_fullscreen), "Pantalla completa")
                                }
                            }
                        }
                    }
                }
                if (active) {
                    if (!video && channel != null) ChannelPanel(channel)
                    if (remote) Text("Reproduint al dispositiu Cast", style = MaterialTheme.typography.labelLarge)
                    if (episode) Text(p.mediaMetadata.title?.toString().orEmpty(), style = MaterialTheme.typography.titleMedium)
                    if (!episode) programme?.let { Text("Ara en antena · " + it, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    val status = when {
                        p.playerError != null -> "Reproducció interrompuda"
                        !p.playWhenReady -> "En pausa"
                        p.playbackState == Player.STATE_BUFFERING -> "Carregant…"
                        live && delayFromLive > 0 -> "En diferit: −" + playbackTime(delayFromLive)
                        live -> "En directe"
                        else -> "Reproducció"
                    }
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.size(7.dp).background(
                                        if (p.isPlaying && live && delayFromLive == 0L) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline, CircleShape))
                                    Text(status, style = MaterialTheme.typography.labelLarge)
                                }
                                val showReturn = live && delayFromLive > 0 && seekable
                                TextButton(
                                    onClick = {
                                        clock.reset()
                                        p.seekToDefaultPosition()
                                    },
                                    enabled = showReturn && p.isCommandAvailable(Player.COMMAND_SEEK_TO_DEFAULT_POSITION),
                                    modifier = Modifier.layout { measurable, constraints ->
                                        // Keep the measured slot at every font size. An unplaced button
                                        // is neither drawn nor exposed as an accessibility action.
                                        val button = measurable.measure(constraints)
                                        layout(button.width, button.height) {
                                            if (showReturn) button.placeRelative(0, 0)
                                        }
                                    }
                                ) { Text("Tornar al directe") }
                            }
                            TimelineControls(p, position, liveEnd, seekable && liveEnd > 0)
                            Spacer(Modifier.height(16.dp))
                            TransportControls(p, playing, seekable, liveEnd, canAdvance, Modifier.fillMaxWidth())
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    if (channel?.video == false) {
                        val remaining = (p.sessionExtras.getLong(RadioTimer.DEADLINE) - SystemClock.elapsedRealtime()).coerceAtLeast(0)
                        TimerControl(p, remaining)
                    }
                }
                (error ?: p.playerError?.let { "Error de reproducció: " + it.errorCodeName })?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                if (!active) Text("Client no oficial de 3Cat", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
