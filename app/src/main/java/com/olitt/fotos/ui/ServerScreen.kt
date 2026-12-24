package com.olitt.fotos.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.olitt.fotos.Prefs
import com.olitt.fotos.askIgnoreBattery
import com.olitt.fotos.isIgnoringBattery
import com.olitt.fotos.localIpv4
import com.olitt.fotos.notificationPermissions
import com.olitt.fotos.server.PhotoStore
import com.olitt.fotos.server.ServerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun ServerScreen(onChangeMode: () -> Unit) {
    val ctx = LocalContext.current
    val running by ServerService.running.collectAsState()
    val error by ServerService.lastError.collectAsState()
    var total by remember { mutableIntStateOf(0) }
    var ip by remember { mutableStateOf(localIpv4(ctx)) }
    var batteryOk by remember { mutableStateOf(isIgnoringBattery(ctx)) }

    val askNotifications = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { ServerService.start(ctx) }

    fun startServer() {
        val perms = notificationPermissions()
        if (perms.isEmpty()) ServerService.start(ctx) else askNotifications.launch(perms)
    }

    // Liga sozinho na primeira vez e atualiza os números a cada 5 segundos.
    LaunchedEffect(Unit) {
        if (!ServerService.running.value && Prefs.serverEnabled(ctx)) {
            startServer()
        }
        while (true) {
            total = withContext(Dispatchers.IO) { runCatching { PhotoStore.count(ctx) }.getOrDefault(0) }
            ip = localIpv4(ctx)
            batteryOk = isIgnoringBattery(ctx)
            delay(5_000)
        }
    }

    Page("Celular que guarda as fotos") {
        InfoCard {
            Text(
                if (running) "🟢  Servidor ligado" else "⚪  Servidor desligado",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text("Fotos guardadas: $total")
            Text("Endereço: ${ip ?: "sem Wi-Fi"}:${ServerService.PORT}")
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }

        InfoCard {
            Text("PIN para conectar", style = MaterialTheme.typography.titleMedium)
            Text(
                Prefs.serverPin(ctx).chunked(3).joinToString(" "),
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text("Digite este número no outro celular, no app Olitt Fotos.")
        }

        if (!batteryOk) {
            InfoCard {
                Text("⚠️  Economia de bateria ligada", fontWeight = FontWeight.Bold)
                Text("O Android pode desligar o servidor para economizar bateria. Toque abaixo e escolha \"Permitir\".")
                Button(onClick = { askIgnoreBattery(ctx) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Não economizar bateria neste app")
                }
            }
        }

        InfoCard {
            Text("Dicas", fontWeight = FontWeight.Bold)
            Text("• Deixe este celular sempre no carregador e conectado ao Wi-Fi de casa.")
            Text("• As fotos ficam na galeria deste celular, na pasta OlittFotos.")
            Text("• Se o celular reiniciar, o servidor liga sozinho.")
        }

        if (running) {
            OutlinedButton(onClick = { ServerService.stop(ctx) }, modifier = Modifier.fillMaxWidth()) {
                Text("Desligar servidor")
            }
        } else {
            Button(onClick = { startServer() }, modifier = Modifier.fillMaxWidth()) {
                Text("Ligar servidor")
            }
        }

        TextButton(onClick = onChangeMode) { Text("Trocar a função deste celular") }
    }
}
