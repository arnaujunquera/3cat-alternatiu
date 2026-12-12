package cat.ona.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
private fun CatalogueRow(title: String, source: String, image: String?, video: Boolean,
                         progress: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(88.dp, 52.dp).clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Image(painterResource(if (video) R.drawable.ic_media_television else R.drawable.ic_media_radio),
                contentDescription = null, modifier = Modifier.size(36.dp))
            if (image != null) AsyncImage(model = image, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
        Column(Modifier.weight(1f)) {
            if (source.isNotBlank()) Text(source, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (progress != null) Text(progress, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogueSheet(saved: List<Bookmark>, play: (Episode) -> Unit, close: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var video by rememberSaveable { mutableStateOf(true) }
    var show by remember(query, video) { mutableStateOf<CatalogueShow?>(null) }
    var shows by remember(query, video) { mutableStateOf(emptyList<CatalogueShow>()) }
    LaunchedEffect(query, video) {
        if (query.isNotBlank()) {
            delay(300)
            try { shows = searchShows(video, query) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { shows = emptyList() }
        }
    }
    var page by remember(query, video, show) { mutableIntStateOf(1) }
    var retry by remember { mutableIntStateOf(0) }
    var rows by remember(query, video, show) { mutableStateOf(emptyList<Episode>()) }
    var more by remember(query, video) { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(query, video, page, retry, show) {
        loading = true
        failed = false
        try {
            delay(300)
            val (items, next) = searchEpisodes(video, query, page, show)
            rows = ((if (page == 1) emptyList() else rows) + items).distinctBy { it.key }
            more = next
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
        finally { loading = false }
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).imePadding()) {
            Text("Catàleg", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Cerca un programa o un episodi") },
                modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(video, { video = true }, { Text("Televisió") })
                FilterChip(!video, { video = false }, { Text("Ràdio i pòdcasts") })
            }
            LazyColumn {
                if (query.isBlank() && saved.isNotEmpty()) {
                    item { Text("Continua", style = MaterialTheme.typography.titleMedium) }
                    items(saved) { b -> CatalogueRow(b.episode.title, b.episode.show, b.episode.image, b.episode.video,
                        "Reprèn a " + playbackTime(b.position)) { play(b.episode) } }
                }
                if (show == null && shows.isNotEmpty()) {
                    item { Text("Programes", style = MaterialTheme.typography.titleMedium) }
                    items(shows) { s -> CatalogueRow(s.name, "", s.image, video) { show = s } }
                }
                if (show != null) item { TextButton({ show = null }) { Text("‹ Resultats de la cerca") } }
                item { Text(if (show != null) show!!.name else if (query.isBlank()) "Últims episodis" else "Resultats", style = MaterialTheme.typography.titleMedium) }
                show?.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                    item { Text(summary, style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 6.dp)) }
                }
                items(rows, key = { it.key }) { ep ->
                    CatalogueRow(ep.title, ep.show, ep.image, video) { play(ep) }
                }
                item { when {
                    loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    failed -> TextButton({ retry++ }) { Text("No s’ha pogut carregar. Torna-ho a provar") }
                    rows.isEmpty() -> Text("Cap resultat per a aquesta cerca")
                    more -> TextButton({ page++ }) { Text("Més resultats") }
                } }
            }
        }
    }
}
