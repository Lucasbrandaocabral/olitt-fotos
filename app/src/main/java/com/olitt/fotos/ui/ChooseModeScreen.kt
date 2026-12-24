package com.olitt.fotos.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.olitt.fotos.Prefs
import com.olitt.fotos.R

@Composable
fun ChooseModeScreen(onChoose: (String) -> Unit) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = false
        onDispose { bars?.isAppearanceLightStatusBars = true }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Blue)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        OlittMark(Modifier.padding(top = 20.dp, bottom = 12.dp).size(148.dp), ring = Color.White, background = Blue)
        Text("Suas fotos,\nguardadas em casa.", style = MaterialTheme.typography.displaySmall, color = Color.White)
        Text(
            "Aquele celular parado na gaveta vira o álbum da família. Sem mensalidade.",
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
        )
        Text(
            "Este celular vai...",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.padding(top = 16.dp),
        )
        ModeCard(Sun, R.drawable.ic_phone, "Enviar as fotos", "É o meu celular do dia a dia") { onChoose(Prefs.MODE_CLIENT) }
        ModeCard(Paper, R.drawable.ic_server, "Guardar as fotos", "É o celular antigo que fica em casa") { onChoose(Prefs.MODE_SERVER) }
    }
}

@Composable
private fun ModeCard(color: Color, icon: Int, title: String, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(color)
            .clickable(onClick = onClick)
            .padding(22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = Navy, modifier = Modifier.size(36.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Navy)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Navy)
        }
    }
}
