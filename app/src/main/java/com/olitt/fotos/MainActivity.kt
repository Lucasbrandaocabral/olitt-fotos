package com.olitt.fotos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.olitt.fotos.client.UploadWorker
import com.olitt.fotos.server.ServerService
import com.olitt.fotos.ui.ChooseModeScreen
import com.olitt.fotos.ui.ClientScreen
import com.olitt.fotos.ui.FullScreenHost
import com.olitt.fotos.ui.OlittTheme
import com.olitt.fotos.ui.ServerHome
import com.olitt.fotos.update.UpdateWorker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val clear = android.graphics.Color.TRANSPARENT
        val light = SystemBarStyle.light(clear, clear)
        enableEdgeToEdge(statusBarStyle = light, navigationBarStyle = light)
        UpdateWorker.schedule(this)
        setContent { OlittTheme { FullScreenHost { App() } } }
    }
}

@Composable
private fun App() {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf(Prefs.mode(ctx)) }

    fun changeMode(newMode: String?) {
        // Ao trocar de modo, desliga o que o modo anterior deixava rodando.
        ServerService.stop(ctx)
        UploadWorker.cancelAll(ctx)
        Prefs.setMode(ctx, newMode)
        // Ao escolher "guardar fotos", o servidor já liga ao abrir a tela.
        if (newMode == Prefs.MODE_SERVER) Prefs.setServerEnabled(ctx, true)
        mode = newMode
    }

    when (mode) {
        Prefs.MODE_SERVER -> ServerHome(onChangeMode = { changeMode(null) })
        Prefs.MODE_CLIENT -> ClientScreen(onChangeMode = { changeMode(null) })
        else -> ChooseModeScreen(onChoose = { changeMode(it) })
    }
}
