package cat.ona.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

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
                    items(saved) { b -> ListItem(headlineContent = { Text(b.episode.title) },
                        supportingContent = { Text("Reprèn a " + playbackTime(b.position)) },
                        modifier = Modifier.clickable { play(b.episode) }) }
                }
                if (show == null && shows.isNotEmpty()) {
                    item { Text("Programes", style = MaterialTheme.typography.titleMedium) }
                    items(shows) { s -> TextButton({ show = s }) { Text(s.name) } }
                }
                if (show != null) item { TextButton({ show = null }) { Text("‹ Resultats de la cerca") } }
                item { Text(if (show != null) show!!.name else if (query.isBlank()) "Últims episodis" else "Resultats", style = MaterialTheme.typography.titleMedium) }
                items(rows, key = { it.key }) { ep ->
                    ListItem(headlineContent = { Text(ep.title) }, supportingContent = { Text(ep.show) },
                        modifier = Modifier.clickable { play(ep) })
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
