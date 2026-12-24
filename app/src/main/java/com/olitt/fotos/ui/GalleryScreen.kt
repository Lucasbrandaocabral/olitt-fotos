package com.olitt.fotos.ui

import android.content.IntentSender
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.olitt.fotos.R
import com.olitt.fotos.server.Gallery
import com.olitt.fotos.server.ServerService
import com.olitt.fotos.server.StoredPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun GalleryScreen() {
    val ctx = LocalContext.current
    val received by ServerService.receivedThisSession.collectAsState()
    var reload by remember { mutableIntStateOf(0) }
    var photos by remember { mutableStateOf<List<StoredPhoto>?>(null) }
    var device by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var viewing by remember { mutableStateOf<Long?>(null) }
    var confirmLegacy by remember { mutableStateOf<List<StoredPhoto>?>(null) }

    LaunchedEffect(received, reload) {
        photos = withContext(Dispatchers.IO) {
            runCatching { Gallery.load(ctx, trashed = false) }.getOrDefault(emptyList())
        }
    }
    // Pega também fotos editadas ou apagadas por outros apps.
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            reload++
        }
    }

    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        selected = emptySet()
        viewing = null
        reload++
    }
    fun launch(sender: IntentSender) = confirm.launch(IntentSenderRequest.Builder(sender).build())

    fun moveToTrash(list: List<StoredPhoto>) {
        if (list.isEmpty()) return
        val sender = Gallery.trashRequest(ctx, list, toTrash = true)
        if (sender != null) launch(sender) else confirmLegacy = list
    }

    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    val all = photos ?: return
    val devices = remember(all) { all.map { it.device }.distinct().sorted() }
    val shown = remember(all, device) { if (device == null) all else all.filter { it.device == device } }
    val groups = remember(shown) { Gallery.groupByDay(shown) { it.takenAt } }
    val chosen = shown.filter { it.id in selected }

    Column(Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            SelectionBar(count = chosen.size, onClear = { selected = emptySet() }) {
                IconButton(onClick = { Gallery.share(ctx, chosen) }) {
                    Icon(Icons.Filled.Share, contentDescription = "Compartilhar")
                }
                IconButton(onClick = { moveToTrash(chosen) }) {
                    Icon(painterResource(R.drawable.ic_trash), contentDescription = "Mover para a lixeira")
                }
            }
        } else {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
                Text("Fotos", style = MaterialTheme.typography.headlineLarge)
                Text(
                    if (shown.size == 1) "1 foto guardada" else "${shown.size} fotos guardadas",
                    color = Muted,
                )
            }
            if (devices.size > 1) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(selected = device == null, onClick = { device = null }, label = { Text("Todos") })
                    devices.forEach { d ->
                        FilterChip(selected = device == d, onClick = { device = d }, label = { Text(d) })
                    }
                }
            }
        }

        if (shown.isEmpty()) {
            EmptyState(
                icon = painterResource(R.drawable.ic_photos),
                title = "Nenhuma foto ainda",
                text = "Abra o Olitt Fotos no celular do dia a dia e conecte usando o PIN da aba Servidor.",
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(108.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                groups.forEach { (label, list) ->
                    item(key = "dia-$label", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            label,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 8.dp),
                        )
                    }
                    items(list, key = { it.id }) { photo ->
                        val toggle = {
                            selected = if (photo.id in selected) selected - photo.id else selected + photo.id
                        }
                        PhotoThumb(
                            photo = photo,
                            selected = photo.id in selected,
                            onClick = { if (selected.isEmpty()) viewing = photo.id else toggle() },
                            onLongClick = toggle,
                        )
                    }
                }
            }
        }
    }

    val start = if (viewing == null) -1 else shown.indexOfFirst { it.id == viewing }
    if (start >= 0) {
        PhotoViewer(
            photos = shown,
            start = start,
            onDismiss = { viewing = null },
            onEdit = { Gallery.edit(ctx, it) },
            onShare = { Gallery.share(ctx, listOf(it)) },
            onTrash = { moveToTrash(listOf(it)) },
        )
    }

    confirmLegacy?.let { list ->
        AlertDialog(
            onDismissRequest = { confirmLegacy = null },
            title = { Text(if (list.size == 1) "Apagar esta foto?" else "Apagar ${list.size} fotos?") },
            text = { Text("Este celular usa Android 10, que não tem lixeira. Não dá para desfazer.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLegacy = null
                    val sender = Gallery.deleteLegacy(ctx, list)
                    if (sender != null) launch(sender) else {
                        selected = emptySet()
                        viewing = null
                        reload++
                    }
                }) { Text("Apagar de vez", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmLegacy = null }) { Text("Cancelar") } },
        )
    }
}
