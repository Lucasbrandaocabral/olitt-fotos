package com.olitt.fotos.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.olitt.fotos.R
import com.olitt.fotos.server.StoredPhoto

/** Miniatura quadrada. Toque abre, toque longo seleciona. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoThumb(
    photo: StoredPhoto,
    selected: Boolean,
    caption: String? = null,
    saved: Boolean = false,
    waiting: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = RoundedCornerShape(if (selected) 14.dp else 6.dp)
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(PanelHigh)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(photo.uri).size(360).crossfade(true).build(),
            contentDescription = "Foto de ${photo.device}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (caption != null) {
            Text(
                caption,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (saved || waiting) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(5.dp).size(22.dp).clip(CircleShape)
                    .background(if (saved) AccentDeep else Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                if (saved) {
                    Icon(Icons.Filled.Check, "Guardada", tint = Color.White, modifier = Modifier.size(14.dp))
                } else {
                    Icon(painterResource(R.drawable.ic_backup), "Na fila", tint = Color.White, modifier = Modifier.size(14.dp))
                }
            }
        }
        if (selected) {
            Box(Modifier.fillMaxSize().background(Accent.copy(alpha = 0.25f)).border(3.dp, Accent, shape))
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape).background(Accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, contentDescription = "Selecionada", tint = Ink, modifier = Modifier.size(16.dp))
            }
        }
    }
}

/** Barra que aparece no topo quando há fotos selecionadas. */
@Composable
fun SelectionBar(count: Int, onClear: () -> Unit, actions: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Panel).padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClear) { Icon(Icons.Filled.Close, contentDescription = "Cancelar seleção") }
        Text(
            if (count == 1) "1 selecionada" else "$count selecionadas",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
fun EmptyState(icon: Painter, title: String, text: String) {
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = Muted, modifier = Modifier.size(56.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(text, color = Muted, textAlign = TextAlign.Center)
    }
}
