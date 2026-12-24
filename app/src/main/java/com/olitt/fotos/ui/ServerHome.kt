package com.olitt.fotos.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.olitt.fotos.Prefs
import com.olitt.fotos.R
import com.olitt.fotos.hasPhotoPermission
import com.olitt.fotos.notificationPermissions
import com.olitt.fotos.photoPermissions
import com.olitt.fotos.server.ServerService

private val tabs = listOf(
    NavItem("Fotos", R.drawable.ic_photos),
    NavItem("Lixeira", R.drawable.ic_trash),
    NavItem("Casa", R.drawable.ic_server),
)

/** Celular que guarda as fotos: abas Fotos, Lixeira e Servidor. */
@Composable
fun ServerHome(onChangeMode: () -> Unit) {
    val ctx = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }

    val askPermissions = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { ServerService.start(ctx) }

    fun startServer() {
        // Sem a permissão de fotos, o app não enxerga as que recebeu antes de ser reinstalado.
        askPermissions.launch(photoPermissions() + notificationPermissions())
    }

    LaunchedEffect(Unit) {
        if (Prefs.serverEnabled(ctx) && (!ServerService.running.value || !hasPhotoPermission(ctx))) startServer()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            OlittNavBar(tabs, tab) { tab = it }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                0 -> GalleryScreen()
                1 -> TrashScreen()
                else -> ServerStatusTab(onStart = { startServer() }, onChangeMode = onChangeMode)
            }
        }
    }
}
