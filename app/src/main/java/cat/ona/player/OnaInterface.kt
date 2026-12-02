package cat.ona.player

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val OnaColors = darkColorScheme(
    primary = Color(0xFFFFB090), onPrimary = Color(0xFF351B12),
    secondary = Color(0xFFC1C9D8), background = Color(0xFF101316),
    surface = Color(0xFF101316), surfaceContainer = Color(0xFF1C2126),
    surfaceContainerHigh = Color(0xFF252A30), onSurface = Color(0xFFF6F4EF),
    onSurfaceVariant = Color(0xFFB8C0C7), outline = Color(0xFF687179)
)

@Composable
internal fun OnaHeader(onMore: () -> Unit, castButton: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(30.dp)) {
            listOf(0.35f, 0.72f, 1f, 0.53f).forEachIndexed { index, height ->
                val x = size.width * (0.13f + index * 0.245f)
                val half = size.height * 0.38f * height
                drawLine(OnaColors.primary, Offset(x, center.y - half), Offset(x, center.y + half),
                    strokeWidth = 3.5.dp.toPx(), cap = StrokeCap.Round)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text("ona.", fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-2).sp)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onMore) { Text("Més canals") }
        castButton()
    }
}

@Composable
internal fun ChannelSwitcher(channels: List<Channel>, current: String?, onSelect: (Channel) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
        .horizontalScroll(rememberScrollState()).selectableGroup().padding(4.dp)) {
        channels.forEach { channel ->
            val selected = current == channel.id
            Box(Modifier.clip(RoundedCornerShape(12.dp))
                .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                .selectable(selected, role = Role.Tab, onClick = { onSelect(channel) })
                .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center) {
                Text(channel.label, style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ChannelPanel(channel: Channel, onSelect: (() -> Unit)? = null) {
    val video = channel.video
    val background = if (video) Color(0xFF203746) else Color(0xFF492F2B)
    val ink = if (video) Color(0xFFA9D7E6) else Color(0xFFFFBE9E)
    val shape = RoundedCornerShape(20.dp)
    val content: @Composable () -> Unit = {
        Box(contentAlignment = Alignment.CenterStart) {
            Canvas(Modifier.matchParentSize().clip(shape)) {
                for (i in 1..6) {
                    if (video) {
                        val width = size.height * (0.55f + i * 0.36f)
                        val height = width * 0.63f
                        drawRoundRect(ink.copy(alpha = 0.25f),
                            Offset(size.width * 1.04f - width / 2, size.height * 0.62f - height / 2),
                            Size(width, height), CornerRadius(8.dp.toPx()),
                            style = Stroke(width = 1.4.dp.toPx()))
                    } else {
                        drawCircle(ink.copy(alpha = 0.24f), size.height * (0.18f + i * 0.23f),
                            Offset(size.width * 1.04f, size.height * 0.87f), style = Stroke(width = 1.4.dp.toPx()))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 126.dp).padding(20.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (video) "Televisió" else "Ràdio", color = ink, style = MaterialTheme.typography.labelLarge)
                    Text(channel.label, color = Color.White, style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp)
                }
                if (onSelect != null) {
                    Box(Modifier.size(40.dp).background(background, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_play), null, tint = ink)
                    }
                }
            }
        }
    }
    if (onSelect == null) Surface(shape = shape, color = background, content = content)
    else Surface(onClick = onSelect, shape = shape, color = background, content = content)
}
