package cat.ona.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChannelPicker(pinned: Set<String>, onPin: (Channel) -> Unit,
                          onPlay: (Channel) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            Text("Més canals", style = MaterialTheme.typography.headlineSmall)
            Text("Toca un canal per reproduir-lo. Marca els que vols a l’inici.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (video in listOf(true, false)) {
                Text(if (video) "Televisió" else "Ràdio", Modifier.padding(top = 16.dp),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Channel.entries.filter { it.video == video }.forEach { channel ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).clickable(onClickLabel = "Reprodueix") { onPlay(channel) }
                            .heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) { Text(channel.label) }
                        Checkbox(checked = channel.id in pinned, onCheckedChange = { onPin(channel) },
                            modifier = Modifier.semantics { contentDescription = channel.label + " a l’inici" })
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
