package com.olitt.fotos.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.olitt.fotos.Prefs
import com.olitt.fotos.askIgnoreBattery
import com.olitt.fotos.isIgnoringBattery
import com.olitt.fotos.localIpv4
import com.olitt.fotos.server.ServerService
import kotlinx.coroutines.delay

@Composable
fun ServerStatusTab(onStart: () -> Unit, onChangeMode: () -> Unit) {
    val ctx = LocalContext.current
    val running by ServerService.running.collectAsState()
    val error by ServerService.lastError.collectAsState()
    var ip by remember { mutableStateOf(localIpv4(ctx)) }
    var batteryOk by remember { mutableStateOf(isIgnoringBattery(ctx)) }

    LaunchedEffect(Unit) {
        while (true) {
            ip = localIpv4(ctx)
            batteryOk = isIgnoringBattery(ctx)
            delay(3_000)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Casa", style = MaterialTheme.typography.headlineLarge)

        InfoCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(if (running) Color(0xFF17A35B) else Muted))
                Text(
                    if (running) "Ligado e pronto para receber" else "Desligado",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text("Endereço: ${ip ?: "sem Wi-Fi"}:${ServerService.PORT}", color = Muted)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (running) {
                OutlinedButton(onClick = { ServerService.stop(ctx) }, modifier = Modifier.fillMaxWidth()) { Text("Desligar") }
            } else {
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("Ligar") }
            }
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Blue).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("PIN para conectar", style = MaterialTheme.typography.titleLarge, color = Color.White)
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "PIN ${Prefs.serverPin(ctx)}" },
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Prefs.serverPin(ctx).forEach { digit ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("$digit", style = MaterialTheme.typography.headlineMedium, color = Navy) }
                }
            }
            Text("Digite no Olitt Fotos do outro celular.", color = Color.White)
        }

        if (!batteryOk) {
            InfoCard {
                Text("Economia de bateria ligada", style = MaterialTheme.typography.titleMedium)
                Text("O Android pode desligar o servidor para poupar bateria. Toque abaixo e escolha Permitir.", color = Muted)
                Button(onClick = { askIgnoreBattery(ctx) }, modifier = Modifier.fillMaxWidth()) { Text("Resolver") }
            }
        }

        UpdateCard()

        TextButton(onClick = onChangeMode) { Text("Trocar a função deste celular") }
    }
}
