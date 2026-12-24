package com.olitt.fotos.ui

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.olitt.fotos.Prefs
import com.olitt.fotos.R
import com.olitt.fotos.Thumb
import com.olitt.fotos.client.Album
import com.olitt.fotos.client.Photo
import com.olitt.fotos.client.PhotoScanner
import com.olitt.fotos.client.SentStore
import com.olitt.fotos.client.UploadWorker
import com.olitt.fotos.hasOnlyPartialPhotoAccess
import com.olitt.fotos.hasPhotoPermission
import com.olitt.fotos.notificationPermissions
import com.olitt.fotos.photoPermissions
import com.olitt.fotos.server.Gallery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/** O que as abas precisam saber sobre as fotos deste celular. */
private data class Library(
    val photos: List<Photo> = emptyList(),
    val saved: Set<Long> = emptySet(),
    val queue: Set<Long> = emptySet(),
    val albums: List<Album> = emptyList(),
    val savedInAlbum: Map<String, Int> = emptyMap(),
    val savedCount: Int = 0,
) {
    fun missing(list: List<Photo> = photos) = list.filter { it.id !in saved }
}

/** Fotos já filtradas e separadas por dia, prontas para a grade. */
private class GridData(val shown: List<Photo>, val groups: Map<String, List<Photo>>, val missing: List<Photo>)

private enum class PhotoFilter(val label: String) { ALL("Todas"), MISSING("Faltam guardar"), SAVED("Guardadas") }

/** Celular do dia a dia: abas Fotos, Álbuns e Backup. */
@Composable
fun ClientHome(onForget: () -> Unit, onChangeMode: () -> Unit) {
    val ctx = LocalContext.current
    var hasPermission by remember { mutableStateOf(hasPhotoPermission(ctx)) }
    var photos by remember { mutableStateOf<List<Photo>?>(null) }
    var library by remember { mutableStateOf<Library?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var choiceDone by remember { mutableStateOf(Prefs.choiceDone(ctx)) }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = hasPhotoPermission(ctx)
        reload++
    }
    fun askPermission() = ask.launch(photoPermissions() + notificationPermissions())

    LaunchedEffect(Unit) {
        if (!hasPermission) askPermission()
        UploadWorker.setAuto(ctx, Prefs.autoBackup(ctx))
        while (true) {
            delay(60_000)
            hasPermission = hasPhotoPermission(ctx)
            reload++
        }
    }
    // Avisa quando entra ou sai foto do celular, em vez de ficar relendo tudo.
    DisposableEffect(Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reload++
            }
        }
        ctx.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        onDispose { ctx.contentResolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(reload, hasPermission) {
        if (hasPermission) {
            if (photos != null) delay(1_500) // junta várias mudanças seguidas em uma leitura só
            val old = photos
            val list = withContext(Dispatchers.IO) {
                val new = runCatching { PhotoScanner.all(ctx) }.getOrDefault(emptyList())
                if (new == old) old else new
            }
            photos = list
            UploadWorker.refresh(ctx, list)
        }
    }
    LaunchedEffect(photos) {
        val list = photos ?: return@LaunchedEffect
        val albums = withContext(Dispatchers.Default) { PhotoScanner.albums(list) }
        // Durante um envio grande, atualiza a tela no máximo uma vez por segundo.
        SentStore.changes.collect {
            val old = library
            library = withContext(Dispatchers.IO) {
                val store = SentStore.get(ctx)
                val saved = store.sent().filterValues { it.saved }.keys.toSet()
                val queue = store.queue()
                if (old != null && old.photos === list && old.saved == saved && old.queue == queue) old
                else Library(
                    photos = list,
                    saved = saved,
                    queue = queue,
                    albums = albums,
                    savedInAlbum = albums.associate { a -> a.id to a.photos.count { it.id in saved } },
                    savedCount = list.count { it.id in saved },
                )
            }
            delay(1_000)
        }
    }

    if (!hasPermission) {
        Page("Suas fotos", subtitle = "Falta só uma permissão") {
            Text("O Olitt Fotos precisa ver as fotos deste celular para você escolher quais guardar.")
            Button(onClick = { askPermission() }, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("Permitir") }
            TextButton(onClick = onChangeMode) { Text("Trocar a função deste celular") }
        }
        return
    }

    val lib = library
    if (lib == null) {
        Box(Modifier.fillMaxSize().background(Ink), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    if (!choiceDone) {
        ChooseWhatToKeep(total = lib.photos.size) { all, goTo ->
            Prefs.setAutoAll(ctx, all)
            UploadWorker.setAuto(ctx, all)
            if (all) UploadWorker.runNow(ctx)
            Prefs.setChoiceDone(ctx, true)
            tab = goTo
            choiceDone = true
        }
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                listOf(
                    "Fotos" to R.drawable.ic_photos,
                    "Álbuns" to R.drawable.ic_album,
                    "Backup" to R.drawable.ic_backup,
                ).forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(painterResource(icon), contentDescription = null) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> PhotosTab("Fotos", lib.photos, lib)
                    1 -> AlbumsTab(lib)
                    else -> BackupTab(lib, onAskPermission = { askPermission() }, onForget = onForget, onChangeMode = onChangeMode)
                }
            }
            UploadBar()
        }
    }
}

/** Primeira pergunta depois de conectar. */
@Composable
private fun ChooseWhatToKeep(total: Int, onChoose: (all: Boolean, tab: Int) -> Unit) {
    Page("O que você quer guardar?", subtitle = "Dá para mudar quando quiser") {
        ChoiceCard("Todas as fotos", "As $total fotos deste celular e as novas, sozinho pelo Wi-Fi.") { onChoose(true, 2) }
        ChoiceCard("Alguns álbuns", "Você liga os álbuns, como Câmera ou WhatsApp, e eles vão sozinhos.") { onChoose(false, 1) }
        ChoiceCard("Só as que eu escolher", "Nada vai sozinho. Você seleciona as fotos e toca em enviar.") { onChoose(false, 0) }
    }
}

@Composable
private fun ChoiceCard(title: String, text: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Panel).clickable(onClick = onClick).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(text, color = Muted)
    }
}

/** Faixa de progresso acima das abas enquanto envia. */
@Composable
private fun UploadBar() {
    val progress by UploadWorker.progress.collectAsState()
    val p = progress ?: return
    Column(Modifier.fillMaxWidth().background(PanelHigh).padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text("Enviando ${(p.done + 1).coerceAtMost(p.total)} de ${p.total}", style = MaterialTheme.typography.labelLarge)
        LinearProgressIndicator(
            progress = { if (p.total == 0) 0f else p.done.toFloat() / p.total },
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}

/** Grade de fotos com seleção. Serve para "todas as fotos" e para um álbum aberto. */
@Composable
private fun PhotosTab(title: String, photos: List<Photo>, lib: Library, onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    var filter by remember { mutableStateOf(PhotoFilter.ALL) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var viewing by remember { mutableStateOf<Long?>(null) }

    var data by remember { mutableStateOf<GridData?>(null) }
    LaunchedEffect(photos, lib.saved, filter) {
        data = withContext(Dispatchers.Default) {
            val missing = lib.missing(photos)
            val shown = when (filter) {
                PhotoFilter.ALL -> photos
                PhotoFilter.MISSING -> missing
                PhotoFilter.SAVED -> photos.filter { it.id in lib.saved }
            }
            GridData(shown, Gallery.groupByDay(shown) { it.takenAt }, missing)
        }
    }
    val shown = data?.shown ?: emptyList()
    val groups = data?.groups ?: emptyMap()
    val missing = data?.missing ?: emptyList()

    BackHandler(enabled = onBack != null && selected.isEmpty()) { onBack?.invoke() }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }

    fun send(ids: Collection<Long>) {
        UploadWorker.sendPhotos(ctx, ids.filter { it !in lib.saved })
        selected = emptySet()
    }

    Column(Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            SelectionBar(count = selected.size, onClear = { selected = emptySet() }) {
                TextButton(onClick = { selected = shown.map { it.id }.toSet() }) { Text("Todas") }
                Button(
                    enabled = selected.any { it !in lib.saved },
                    onClick = { send(selected) },
                    modifier = Modifier.padding(end = 8.dp),
                ) { Text("Enviar") }
            }
        } else {
            Row(
                Modifier.padding(start = if (onBack == null) 20.dp else 4.dp, end = 12.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar") }
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (data == null) " " else "${photos.size - missing.size} de ${photos.size} guardadas", color = Muted)
                }
                if (missing.isNotEmpty()) {
                    Button(onClick = { send(missing.map { it.id }) }) { Text("Enviar todas") }
                }
            }
        }
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PhotoFilter.entries.forEach { f ->
                FilterChip(selected = filter == f, onClick = { filter = f; selected = emptySet() }, label = { Text(f.label) })
            }
        }

        if (data == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (shown.isEmpty()) {
            EmptyState(
                painterResource(R.drawable.ic_photos),
                if (filter == PhotoFilter.MISSING) "Tudo guardado" else "Nada por aqui",
                when (filter) {
                    PhotoFilter.ALL -> "Não achei fotos neste celular."
                    PhotoFilter.MISSING -> "Todas estas fotos já estão no celular da casa."
                    PhotoFilter.SAVED -> "Segure o dedo em uma foto para selecionar e enviar."
                },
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
                        val ids = remember(list) { list.map { it.id } }
                        val allChosen = selected.isNotEmpty() && selected.containsAll(ids)
                        Row(Modifier.padding(start = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { selected = if (allChosen) selected - ids.toSet() else selected + ids }) {
                                Text(if (allChosen) "Desmarcar" else "Selecionar")
                            }
                        }
                    }
                    items(list, key = { it.id }) { photo ->
                        val toggle = {
                            selected = if (photo.id in selected) selected - photo.id else selected + photo.id
                        }
                        PhotoThumb(
                            photo = remember(photo) { photo.toView() },
                            selected = photo.id in selected,
                            saved = photo.id in lib.saved,
                            waiting = photo.id in lib.queue,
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
            photos = remember(shown) { shown.map { it.toView() } },
            start = start,
            onDismiss = { viewing = null },
            onShare = { Gallery.share(ctx, listOf(it)) },
            onUpload = { send(listOf(it.id)) },
            isSaved = { it.id in lib.saved },
        )
    }
}

@Composable
private fun AlbumsTab(lib: Library) {
    val ctx = LocalContext.current
    val albums = lib.albums
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var auto by remember { mutableStateOf(Prefs.autoBackup(ctx)) }
    var all by remember { mutableStateOf(Prefs.autoAll(ctx)) }
    var chosen by remember { mutableStateOf(Prefs.autoAlbums(ctx)) }

    val album = albums.firstOrNull { it.id == open }
    if (album != null) {
        PhotosTab(album.title, album.photos, lib, onBack = { open = null })
        return
    }

    fun setAlbum(a: Album, on: Boolean) {
        val current = when {
            !auto -> emptySet()
            all -> albums.map { it.id }.toSet()
            else -> chosen
        }
        chosen = if (on) current + a.id else current - a.id
        all = false
        auto = chosen.isNotEmpty()
        Prefs.setAutoAll(ctx, false)
        Prefs.setAutoAlbums(ctx, chosen)
        UploadWorker.setAuto(ctx, auto)
        if (on) UploadWorker.runNow(ctx)
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(horizontal = 4.dp)) {
                Text("Álbuns", style = MaterialTheme.typography.headlineMedium)
                Text("Ligue um álbum para ele ir sozinho pelo Wi-Fi, ou abra para escolher fotos.", color = Muted)
            }
        }
        items(albums, key = { it.id }) { a ->
            val savedCount = lib.savedInAlbum[a.id] ?: 0
            Column {
                AsyncImage(
                    model = Thumb(a.photos.first().uri, 480),
                    contentDescription = "Abrir álbum ${a.title}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp))
                        .background(PanelHigh).clickable { open = a.id },
                )
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$savedCount de ${a.photos.size}", style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                    Switch(checked = auto && (all || a.id in chosen), onCheckedChange = { setAlbum(a, it) })
                }
            }
        }
    }
}

@Composable
private fun BackupTab(lib: Library, onAskPermission: () -> Unit, onForget: () -> Unit, onChangeMode: () -> Unit) {
    val ctx = LocalContext.current
    var status by remember { mutableStateOf(Prefs.status(ctx)) }
    var lastBackup by remember { mutableStateOf(Prefs.lastBackup(ctx)) }
    var partial by remember { mutableStateOf(hasOnlyPartialPhotoAccess(ctx)) }
    var auto by remember { mutableStateOf(Prefs.autoBackup(ctx)) }
    var all by remember { mutableStateOf(Prefs.autoAll(ctx)) }
    val albumCount = remember { Prefs.autoAlbums(ctx).size }

    LaunchedEffect(Unit) {
        while (true) {
            status = Prefs.status(ctx)
            lastBackup = Prefs.lastBackup(ctx)
            partial = hasOnlyPartialPhotoAccess(ctx)
            delay(1_000)
        }
    }

    val total = lib.photos.size
    val savedCount = lib.savedCount

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text("Backup", style = MaterialTheme.typography.headlineMedium)
            Text("Guardando em ${Prefs.serverName(ctx).replace('_', ' ')}", color = Muted)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { if (total == 0) 0f else savedCount.toFloat() / total },
                modifier = Modifier.size(200.dp),
                strokeWidth = 12.dp,
                color = Accent,
                trackColor = PanelHigh,
                strokeCap = StrokeCap.Round,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$savedCount", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text("de $total guardadas", color = Muted)
            }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (status.isNotBlank()) Text(status, textAlign = TextAlign.Center)
            val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            Text(
                "Último backup: " + if (lastBackup == 0L) "ainda não" else format.format(Date(lastBackup)),
                style = MaterialTheme.typography.bodySmall,
                color = Muted,
            )
        }

        if (partial) {
            InfoCard {
                Text("Você liberou só algumas fotos", style = MaterialTheme.typography.titleMedium)
                Text("Para ver todas aqui, escolha \"Permitir tudo\".", color = Muted)
                OutlinedButton(onClick = onAskPermission, modifier = Modifier.fillMaxWidth()) { Text("Liberar todas") }
            }
        }

        InfoCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Guardar tudo sozinho", style = MaterialTheme.typography.titleMedium)
                    Text(
                        when {
                            auto && all -> "Todas as fotos, pelo Wi-Fi, mais ou menos a cada hora"
                            auto -> "Agora: só $albumCount álbum(ns) que você ligou"
                            else -> "Agora: só as fotos que você escolher"
                        },
                        color = Muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Switch(checked = auto && all, onCheckedChange = { on ->
                    all = on
                    auto = on || albumCount > 0
                    Prefs.setAutoAll(ctx, on)
                    UploadWorker.setAuto(ctx, auto)
                    if (on) UploadWorker.runNow(ctx)
                })
            }
        }

        UpdateCard()

        TextButton(onClick = onForget) { Text("Desconectar deste servidor") }
        TextButton(onClick = onChangeMode) { Text("Trocar a função deste celular") }
    }
}
