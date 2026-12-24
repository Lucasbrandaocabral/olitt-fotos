package com.olitt.fotos

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.olitt.fotos.server.ServerService
import com.olitt.fotos.update.UpdateWorker

/** Liga o servidor sozinho quando o celular reinicia ou quando o app é atualizado. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (Prefs.mode(context) == Prefs.MODE_SERVER && Prefs.serverEnabled(context)) {
            runCatching { ServerService.start(context) }
        }
        UpdateWorker.schedule(context)
        // No modo celular, o WorkManager já reagenda o backup automático sozinho.
    }
}
