package com.olitt.fotos.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.core.view.WindowCompat
import android.view.WindowManager
import coil.compose.AsyncImage
import com.olitt.fotos.R
import com.olitt.fotos.server.Gallery
import com.olitt.fotos.server.StoredPhoto

/** Foto em tela cheia: arraste para o lado para ver a próxima, dois toques para dar zoom. */
@Composable
fun PhotoViewer(
    photos: List<StoredPhoto>,
    start: Int,
    onDismiss: () -> Unit,
    onEdit: ((StoredPhoto) -> Unit)? = null,
    onShare: (StoredPhoto) -> Unit,
    onTrash: ((StoredPhoto) -> Unit)? = null,
    onUpload: ((StoredPhoto) -> Unit)? = null,
    isSaved: (StoredPhoto) -> Boolean = { false },
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val pager = rememberPagerState(initialPage = start) { photos.size }
        val current = photos.getOrNull(pager.currentPage) ?: return@Dialog
        (LocalView.current.parent as? DialogWindowProvider)?.window?.let { window ->
            SideEffect {
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
            }
        }
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) {
                    Icon(painterResource(R.drawable.ic_back), contentDescription = "Voltar", tint = Color.White)
                }
                Column {
                    Text(Gallery.fullDate(current.takenAt), style = MaterialTheme.typography.titleSmall, color = Color.White)
                    Text(current.device, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
                }
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                key = { i -> photos.getOrNull(i)?.id ?: i },
            ) { page ->
                photos.getOrNull(page)?.let { ZoomableImage(it.uri) }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (onUpload != null) {
                    if (isSaved(current)) {
                        ViewerAction(painterResource(R.drawable.ic_check), "Guardada") {}
                    } else {
                        ViewerAction(painterResource(R.drawable.ic_backup), "Enviar") { onUpload(current) }
                    }
                }
                if (onEdit != null) {
                    ViewerAction(painterResource(R.drawable.ic_edit), "Editar") { onEdit(current) }
                }
                ViewerAction(painterResource(R.drawable.ic_share), "Compartilhar") { onShare(current) }
                if (onTrash != null) {
                    ViewerAction(painterResource(R.drawable.ic_trash), "Lixeira") { onTrash(current) }
                }
            }
        }
    }
}

@Composable
private fun ViewerAction(icon: Painter, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}

@Composable
private fun ZoomableImage(uri: Uri) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val drag = if (scale > 1f) {
        Modifier.pointerInput(Unit) {
            detectDragGestures { change, amount ->
                change.consume()
                offset += amount
            }
        }
    } else Modifier
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1f) 1f else 2.5f
                    offset = Offset.Zero
                })
            }
            .then(drag),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = uri,
            contentDescription = "Foto",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
        )
    }
}
