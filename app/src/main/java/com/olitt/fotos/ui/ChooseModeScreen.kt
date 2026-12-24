package com.olitt.fotos.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.olitt.fotos.Prefs

@Composable
fun ChooseModeScreen(onChoose: (String) -> Unit) {
    Page("Olitt Fotos") {
        Text(
            "Use um celular antigo para guardar as fotos da família, sem pagar nuvem. " +
                "Instale este app nos dois celulares e escolha a função de cada um:",
            style = MaterialTheme.typography.bodyLarge,
        )
        ModeCard(
            title = "📦  Este celular vai GUARDAR as fotos",
            text = "Escolha no celular antigo. Ele fica em casa, no carregador e no Wi-Fi, recebendo as fotos.",
            onClick = { onChoose(Prefs.MODE_SERVER) },
        )
        ModeCard(
            title = "📱  Este é o meu celular do dia a dia",
            text = "Escolha no celular que tira as fotos. Ele envia as fotos novas sozinho quando estiver no Wi-Fi de casa.",
            onClick = { onChoose(Prefs.MODE_CLIENT) },
        )
    }
}

@Composable
private fun ModeCard(title: String, text: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(text, modifier = Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
