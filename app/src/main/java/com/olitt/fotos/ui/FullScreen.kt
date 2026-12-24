package com.olitt.fotos.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private var overlay by mutableStateOf<(@Composable () -> Unit)?>(null)

/** Fica por cima de tudo, inclusive das abas. Vai uma vez só, na raiz do app. */
@Composable
fun FullScreenHost(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        content()
        overlay?.invoke()
    }
}

/** Mostra [content] em tela cheia, até sair da composição ou a pessoa voltar. */
@Composable
fun FullScreen(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val current by rememberUpdatedState(content)
    val dismiss by rememberUpdatedState(onDismiss)
    DisposableEffect(Unit) {
        overlay = {
            val view = LocalView.current
            DisposableEffect(Unit) {
                val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
                bars?.isAppearanceLightStatusBars = false
                bars?.isAppearanceLightNavigationBars = false
                onDispose {
                    bars?.isAppearanceLightStatusBars = true
                    bars?.isAppearanceLightNavigationBars = true
                }
            }
            BackHandler { dismiss() }
            // Segura os toques, para não chegarem nas abas de baixo.
            Box(Modifier.fillMaxSize().pointerInput(Unit) {}) { current() }
        }
        onDispose { overlay = null }
    }
}
