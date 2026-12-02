package cat.ona.player

import android.os.Bundle
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController

internal fun playbackTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
internal fun TransportControls(player: Player, playing: Boolean, seekable: Boolean, liveEnd: Long, forwardEnabled: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        SeekButton(player, forward = false, enabled = seekable, end = liveEnd)
        FilledIconButton(
            onClick = {
                if (player.playWhenReady && player.playerError == null) player.pause() else {
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    player.play()
                }
            },
            modifier = Modifier.size(64.dp),
            enabled = player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)
        ) {
            Icon(painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                if (playing) "Pausa" else "Reprodueix", Modifier.size(32.dp))
        }
        SeekButton(player, forward = true, enabled = seekable && forwardEnabled, end = liveEnd)
    }
}

@Composable
private fun SeekButton(player: Player, forward: Boolean, enabled: Boolean, end: Long) {
    val description = if (forward) "Avança 15 segons" else "Retrocedeix 15 segons"
    IconButton(modifier = Modifier.size(56.dp).semantics { contentDescription = description },
        enabled = enabled, onClick = {
        seekTarget(player.currentPosition, if (forward) 15_000L else -15_000L, end)?.let(player::seekTo)
    }) {
        Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(if (forward) R.drawable.ic_forward_15 else R.drawable.ic_back_15),
                null, Modifier.size(26.dp))
            Text("15 s", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun TimelineControls(p: Player, position: Long, duration: Long, seekable: Boolean) {
    var dragging by remember(p.currentMediaItem?.mediaId) { mutableStateOf<Float?>(null) }
    val fraction = if (seekable) (position.toDouble() / duration).toFloat().coerceIn(0f, 1f) else 0f
    Slider(value = dragging ?: fraction, onValueChange = { dragging = it }, enabled = seekable,
        modifier = Modifier.semantics { contentDescription = "Posició de reproducció" },
        onValueChangeFinished = {
            val window = duration
            if (window > 0 && p.isCurrentMediaItemSeekable && p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
                dragging?.let { p.seekTo((it.toDouble() * window).toLong().coerceIn(0L, window)) }
            }
            dragging = null
        })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(if (seekable) playbackTime(dragging?.let { (it.toDouble() * duration).toLong() } ?: position)
             else "Sense finestra temporal", style = MaterialTheme.typography.labelMedium,
             color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (seekable) Text(playbackTime(duration), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@UnstableApi
@Composable
internal fun TimerControl(controller: MediaController, remainingMs: Long) {
    var open by remember { mutableStateOf(false) }
    val active = remainingMs > 0
    fun setMinutes(minutes: Int) {
        controller.sendCustomCommand(RadioTimer.command, Bundle().apply { putInt(RadioTimer.MINUTES, minutes) })
        open = false
    }
    OutlinedButton(onClick = { open = true }, enabled = controller.isSessionCommandAvailable(RadioTimer.command)) {
        Icon(painterResource(R.drawable.ic_timer), null)
        Spacer(Modifier.width(6.dp))
        Text(if (active) "S’apaga en " + playbackTime(remainingMs + 999) else "Temporitzador")
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Apaga la ràdio d’aquí a…") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                RadioTimer.durations.chunked(3).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        group.forEach { minutes ->
                            OutlinedButton(onClick = { setMinutes(minutes) }, modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp)) { Text("$minutes min") }
                        }
                    }
                }
            }
        },
        dismissButton = { if (active) TextButton(onClick = { setMinutes(0) }) { Text("Desactiva") } },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Tanca") } }
    )
}
