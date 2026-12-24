package com.olitt.fotos

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.olitt.fotos.server.ServerService

/** Liga o servidor sozinho quando o celular reinicia. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (Prefs.mode(context) == Prefs.MODE_SERVER && Prefs.serverEnabled(context)) {
            ServerService.start(context)
        }
        // No modo celular, o WorkManager já reagenda o backup automático sozinho.
    }
}
