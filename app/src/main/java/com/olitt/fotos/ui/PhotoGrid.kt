package com.olitt.fotos.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.olitt.fotos.R
import com.olitt.fotos.Thumb
import kotlinx.coroutines.delay

/** O que a grade precisa saber de cada foto. */
data class Tile(
    val id: Long,
    val uri: Uri,
    val description: String,
    val caption: String? = null,
    val saved: Boolean = false,
    val waiting: Boolean = false,
)

private fun LazyGridState.photoAt(p: Offset): Long? = layoutInfo.visibleItemsInfo.firstOrNull {
    p.x >= it.offset.x && p.x < it.offset.x + it.size.width && p.y >= it.offset.y && p.y < it.offset.y + it.size.height
}?.key as? Long

/**
 * Grade de fotos com a seleção das galerias: toque abre, segurar seleciona,
 * e arrastar sem soltar vai marcando todas no caminho (rolando a tela nas pontas).
 */
@Composable
fun <T> PhotoGrid(
    groups: Map<String, List<T>>,
    idOf: (T) -> Long,
    tileOf: (T) -> Tile,
    selected: Set<Long>,
    onSelect: (Set<Long>) -> Unit,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    selectOnTap: Boolean = false,
) {
    val state = rememberLazyGridState()
    val haptic = LocalHapticFeedback.current
    val order = remember(groups) { groups.values.flatMap { list -> list.map(idOf) } }
    val positions = remember(order) { HashMap<Long, Int>(order.size * 2).apply { order.forEachIndexed { i, id -> put(id, i) } } }

    val currentOrder by rememberUpdatedState(order)
    val currentPositions by rememberUpdatedState(positions)
    val currentSelected by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val open by rememberUpdatedState(onOpen)

    var scrollSpeed by remember { mutableFloatStateOf(0f) }
    var finger by remember { mutableStateOf<Offset?>(null) }
    var anchor by remember { mutableStateOf<Long?>(null) }
    var before by remember { mutableStateOf(emptySet<Long>()) }

    fun toggle(id: Long) = select(if (id in currentSelected) currentSelected - id else currentSelected + id)
    fun selectUntil(p: Offset) {
        val from = currentPositions[anchor ?: return] ?: return
        val to = currentPositions[state.photoAt(p) ?: return] ?: return
        val next = before + currentOrder.subList(minOf(from, to), maxOf(from, to) + 1)
        if (next != currentSelected) select(next)
    }

    LaunchedEffect(scrollSpeed) {
        while (scrollSpeed != 0f) {
            state.scrollBy(scrollSpeed)
            finger?.let { selectUntil(it) }
            delay(16)
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        state = state,
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.isConsumed) return@awaitEachGesture // botão do cabeçalho ou rolagem em andamento
                val id = state.photoAt(down.position) ?: return@awaitEachGesture
                val held = awaitLongPressOrCancellation(down.id)
                if (held == null) {
                    val tap = currentEvent.changes.all { it.changedToUpIgnoreConsumed() }
                    if (tap) {
                        if (selectOnTap || currentSelected.isNotEmpty()) toggle(id) else open(id)
                    }
                    return@awaitEachGesture
                }
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                before = currentSelected
                anchor = id
                select(before + id)
                val edge = 72.dp.toPx()
                try {
                    // Passada inicial: a grade decide antes da rolagem normal.
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                        val p = change.position
                        finger = p
                        scrollSpeed = when {
                            p.y < edge -> -(edge - p.y).coerceAtMost(edge) / 4
                            p.y > size.height - edge -> (p.y - (size.height - edge)).coerceAtMost(edge) / 4
                            else -> 0f
                        }
                        selectUntil(p)
                    }
                } finally {
                    scrollSpeed = 0f
                    finger = null
                    anchor = null
                }
            }
        },
        contentPadding = PaddingValues(bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        groups.forEach { (label, list) ->
            if (label.isNotEmpty()) {
                item(key = "dia-$label", span = { GridItemSpan(maxLineSpan) }, contentType = "dia") {
                    val ids = remember(list) { list.map(idOf) }
                    val all = selected.isNotEmpty() && selected.containsAll(ids)
                    Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onSelect(if (all) selected - ids.toSet() else selected + ids) }) {
                            Text(if (all) "Desmarcar" else "Selecionar", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            items(list, key = { idOf(it) }, contentType = { "foto" }) { photo ->
                val tile = tileOf(photo)
                PhotoTile(
                    tile = tile,
                    selecting = selected.isNotEmpty(),
                    isSelected = tile.id in selected,
                    onTap = { if (selectOnTap || currentSelected.isNotEmpty()) toggle(tile.id) else open(tile.id) },
                    onHold = { toggle(tile.id) },
                )
            }
        }
    }
}

@Composable
private fun PhotoTile(tile: Tile, selecting: Boolean, isSelected: Boolean, onTap: () -> Unit, onHold: () -> Unit) {
    Box(
        Modifier
            .aspectRatio(1f)
            .background(if (isSelected) Blue else MistHigh)
            // Os toques são tratados pela grade; isto é para o leitor de tela.
            .semantics(mergeDescendants = true) {
                contentDescription = tile.description + when {
                    tile.saved -> ", guardada"
                    tile.waiting -> ", na fila"
                    else -> ""
                }
                selected = isSelected
                onClick { onTap(); true }
                onLongClick { onHold(); true }
            }
    ) {
        AsyncImage(
            model = remember(tile.uri) { Thumb(tile.uri, 320) },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isSelected) 9.dp else 0.dp)
                .clip(RoundedCornerShape(if (isSelected) 12.dp else 0.dp)),
        )
        if (tile.caption != null) {
            Text(
                tile.caption,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(50))
                    .background(Navy.copy(alpha = 0.8f)).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        if (tile.saved || tile.waiting) {
            Dot(
                if (tile.saved) R.drawable.ic_check else R.drawable.ic_backup,
                fill = if (tile.saved) Sun else Color.White,
                tint = Navy,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
        if (isSelected) {
            Dot(R.drawable.ic_check, fill = Blue, tint = Color.White, modifier = Modifier.align(Alignment.TopStart))
        } else if (selecting) {
            Box(
                Modifier.align(Alignment.TopStart).padding(6.dp).size(24.dp).clip(CircleShape)
                    .background(Navy.copy(alpha = 0.25f)).border(2.dp, Color.White, CircleShape)
            )
        }
    }
}

@Composable
private fun Dot(icon: Int, fill: Color, tint: Color, modifier: Modifier = Modifier) {
    Box(modifier.padding(6.dp).size(24.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
    }
}

/** Mesma altura do título e da barra de seleção, para a grade não pular. */
val HeaderHeight = 84.dp

/** Barra que aparece no topo quando há itens selecionados. */
@Composable
fun SelectionBar(count: Int, onClear: () -> Unit, onAll: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = HeaderHeight).background(MistHigh).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClear) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Cancelar seleção") }
        Text("$count", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (onAll != null) TextButton(onClick = onAll) { Text("Marcar tudo") }
        actions()
    }
}

@Composable
fun EmptyState(title: String, text: String) {
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        OlittMark(Modifier.size(96.dp), ring = MistHigh)
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(text, color = Muted, textAlign = TextAlign.Center)
    }
}
