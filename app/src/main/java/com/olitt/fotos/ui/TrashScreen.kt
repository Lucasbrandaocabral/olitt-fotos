package com.olitt.fotos.ui

import android.content.IntentSender
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.olitt.fotos.R
import com.olitt.fotos.server.Gallery
import com.olitt.fotos.server.StoredPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun TrashScreen() {
    val ctx = LocalContext.current
    if (!Gallery.trashSupported) {
        EmptyState(
            "Lixeira indisponível",
            "A lixeira precisa do Android 11 ou mais novo. Neste celular, as fotos são apagadas direto.",
        )
        return
    }

    var reload by remember { mutableIntStateOf(0) }
    var photos by remember { mutableStateOf<List<StoredPhoto>?>(null) }
    var selected by remember { mutableStateOf(setOf<Long>()) }

    LaunchedEffect(reload) {
        photos = withContext(Dispatchers.IO) {
            runCatching { Gallery.load(ctx, trashed = true) }.getOrDefault(emptyList())
        }
    }

    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        selected = emptySet()
        reload++
    }
    fun launch(sender: IntentSender?) {
        if (sender != null) confirm.launch(IntentSenderRequest.Builder(sender).build())
    }

    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    val all = photos ?: return
    val chosen = all.filter { it.id in selected }

    Column(Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            SelectionBar(chosen.size, onClear = { selected = emptySet() }, onAll = { selected = all.map { it.id }.toSet() }) {
                IconButton(onClick = { launch(Gallery.trashRequest(ctx, chosen, toTrash = false)) }) {
                    Icon(painterResource(R.drawable.ic_restore), contentDescription = "Restaurar", tint = Blue)
                }
                IconButton(onClick = { launch(Gallery.deleteForeverRequest(ctx, chosen)) }) {
                    Icon(
                        painterResource(R.drawable.ic_trash),
                        contentDescription = "Apagar de vez",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        } else {
            Row(
                Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Lixeira", style = MaterialTheme.typography.headlineLarge)
                    Text("Toque nas fotos para restaurar ou apagar de vez.", color = Muted)
                }
                if (all.isNotEmpty()) {
                    TextButton(onClick = { launch(Gallery.deleteForeverRequest(ctx, all)) }) { Text("Esvaziar") }
                }
            }
        }

        if (all.isEmpty()) {
            EmptyState(
                "Lixeira vazia",
                "As fotos que você apagar ficam aqui por cerca de 30 dias antes de sumir de vez.",
            )
        } else {
            PhotoGrid(
                groups = remember(all) { mapOf("" to all) },
                idOf = { it.id },
                tileOf = { Tile(it.id, it.uri, "Foto de ${it.device}", caption = daysLeft(it.expiresAt)) },
                selected = selected,
                onSelect = { selected = it },
                onOpen = {},
                modifier = Modifier.weight(1f),
                selectOnTap = true,
            )
        }
    }
}

private fun daysLeft(expiresAt: Long): String? {
    if (expiresAt <= 0) return null
    val days = ((expiresAt - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0)
    return if (days == 1L) "1 dia" else "$days dias"
}
