package com.olitt.fotos.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.olitt.fotos.Prefs
import com.olitt.fotos.client.Api
import com.olitt.fotos.client.Discovery
import com.olitt.fotos.client.FoundServer
import com.olitt.fotos.client.SentStore
import com.olitt.fotos.client.UploadWorker
import com.olitt.fotos.server.ServerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ClientScreen(onChangeMode: () -> Unit) {
    val ctx = LocalContext.current
    var connected by remember { mutableStateOf(Prefs.host(ctx) != null) }

    if (connected) {
        ClientHome(
            onForget = {
                UploadWorker.cancelAll(ctx)
                Prefs.clearServer(ctx)
                Prefs.setStatus(ctx, "")
                connected = false
            },
            onChangeMode = onChangeMode,
        )
    } else {
        ConnectToServer(onConnected = { connected = true }, onChangeMode = onChangeMode)
    }
}

@Composable
private fun ConnectToServer(onConnected: () -> Unit, onChangeMode: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val found = remember { mutableStateListOf<FoundServer>() }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf(ServerService.PORT.toString()) }
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // Procura o servidor na rede enquanto esta tela estiver aberta.
    DisposableEffect(Unit) {
        val discovery = Discovery(ctx)
        discovery.start { server ->
            if (found.none { it.host == server.host && it.port == server.port }) found += server
            if (host.isBlank()) {
                host = server.host
                port = server.port.toString()
            }
        }
        onDispose { discovery.stop() }
    }

    Page("Conectar", subtitle = "Encontre o celular que guarda as fotos") {
        Text("Abra o Olitt Fotos no celular antigo, toque em \"Guardar as fotos\" e deixe os dois no mesmo Wi-Fi.")

        InfoCard {
            if (found.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Procurando na rede...")
                }
            } else {
                Text("Encontrado na rede:", fontWeight = FontWeight.Bold)
                found.forEach { s ->
                    TextButton(onClick = { host = s.host; port = s.port.toString() }) {
                        Text("${s.name} — ${s.host}")
                    }
                }
            }
        }

        OutlinedTextField(
            value = host,
            onValueChange = { host = it.trim() },
            label = { Text("Endereço do servidor (ex.: 192.168.0.227)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = pin,
            onValueChange = { v -> pin = v.filter { it.isDigit() }.take(6) },
            label = { Text("PIN (aparece na tela do outro celular)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth(),
        )

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Button(
            enabled = !busy && host.isNotBlank() && pin.length == 6,
            onClick = {
                busy = true
                error = null
                scope.launch {
                    val p = port.toIntOrNull() ?: ServerService.PORT
                    val result = withContext(Dispatchers.IO) {
                        val name = Api.ping(host, p) ?: return@withContext "Não achei o servidor nesse endereço."
                        if (!Api.checkPin(host, p, pin)) return@withContext "PIN incorreto."
                        SentStore.get(ctx).clear()
                        Prefs.saveServer(ctx, host, p, pin, name)
                        null
                    }
                    busy = false
                    if (result == null) onConnected() else error = result
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (busy) "Conectando..." else "Conectar") }

        TextButton(onClick = onChangeMode) { Text("Trocar a função deste celular") }
    }
}
