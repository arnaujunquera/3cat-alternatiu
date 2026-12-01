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
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController

internal fun playbackTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
internal fun TransportControls(player: Player, playing: Boolean, seekable: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        SeekButton(player, -60, seekable)
        SeekButton(player, -15, seekable)
        FilledIconButton(
            onClick = {
                if (player.playWhenReady && player.playerError == null) player.pause() else {
                    if (player.playbackState == Player.STATE_IDLE) player.prepare()
                    player.play()
                }
            },
            modifier = Modifier.size(60.dp),
            enabled = player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)
        ) {
            Icon(painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                if (playing) "Pausa" else "Reprodueix", Modifier.size(32.dp))
        }
        SeekButton(player, 15, seekable)
        SeekButton(player, 60, seekable)
    }
}

@Composable
private fun SeekButton(player: Player, seconds: Long, enabled: Boolean) {
    val amount = kotlin.math.abs(seconds)
    val description = if (seconds < 0) "Retrocedeix $amount segons" else "Avança $amount segons"
    FilledTonalIconButton(enabled = enabled, onClick = {
        seekTarget(player.currentPosition, seconds * 1000, player.duration)?.let(player::seekTo)
    }) {
        Text((if (seconds < 0) "−" else "+") + amount,
            Modifier.clearAndSetSemantics { contentDescription = description },
            style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun TimelineControls(p: Player, position: Long, duration: Long, seekable: Boolean) {
    var dragging by remember(p.currentMediaItem?.mediaId) { mutableStateOf<Float?>(null) }
    val fraction = if (seekable) (position.toDouble() / duration).toFloat().coerceIn(0f, 1f) else 0f
    Slider(value = dragging ?: fraction, onValueChange = { dragging = it }, enabled = seekable,
        onValueChangeFinished = {
            val window = p.duration
            if (window > 0 && p.isCurrentMediaItemSeekable && p.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
                dragging?.let { p.seekTo((it.toDouble() * window).toLong().coerceIn(0L, window)) }
            }
            dragging = null
        })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(if (seekable) playbackTime(dragging?.let { (it.toDouble() * duration).toLong() } ?: position)
             else "Sense finestra temporal", style = MaterialTheme.typography.labelMedium)
        if (seekable) Text(playbackTime(duration), style = MaterialTheme.typography.labelMedium)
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
