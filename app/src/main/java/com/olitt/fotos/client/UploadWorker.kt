package com.olitt.fotos.client

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.olitt.fotos.Prefs
import com.olitt.fotos.hasPhotoPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Envia as fotos novas para o celular-servidor. Roda em segundo plano. */
class UploadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val c = applicationContext
        if (!hasPhotoPermission(c)) {
            Prefs.setStatus(c, "Sem permissão para ler as fotos. Abra o app e permita.")
            return@withContext Result.failure()
        }
        var host = Prefs.host(c) ?: return@withContext Result.failure()
        var port = Prefs.port(c)
        val pin = Prefs.pin(c)

        // O IP do servidor pode mudar. Se não responder, procura de novo na rede.
        if (Api.ping(host, port) == null) {
            Prefs.setStatus(c, "Procurando o celular-servidor na rede...")
            val found = Discovery.findOnce(c, 15_000)
            if (found == null || Api.ping(found.host, found.port) == null) {
                Prefs.setStatus(c, "Servidor não encontrado. Ele está ligado e no mesmo Wi-Fi?")
                return@withContext Result.retry()
            }
            host = found.host
            port = found.port
            Prefs.updateAddress(c, host, port)
        }

        val device = Prefs.deviceName(c)
        var sent = 0
        while (!isStopped) {
            val batch = PhotoScanner.after(c, Prefs.lastId(c))
            if (batch.isEmpty()) break
            for (photo in batch) {
                if (isStopped) break
                Prefs.setStatus(c, "Enviando ${photo.name}...")
                try {
                    if (!Api.has(host, port, pin, device, photo)) {
                        Api.upload(c, host, port, pin, device, photo)
                    }
                } catch (e: PinException) {
                    Prefs.setStatus(c, "O servidor recusou o PIN. Conecte de novo.")
                    return@withContext Result.failure()
                } catch (e: Exception) {
                    Prefs.setStatus(c, "Falha ao enviar ${photo.name}. Vou tentar de novo daqui a pouco.")
                    return@withContext Result.retry()
                }
                Prefs.setLastId(c, photo.id)
                Prefs.addSent(c, 1)
                sent++
            }
        }

        Prefs.setLastBackup(c, System.currentTimeMillis())
        Prefs.setStatus(c, if (sent == 0) "Tudo em dia ✔" else "$sent foto(s) enviada(s) ✔")
        Result.success()
    }

    companion object {
        private const val AUTO = "backup-automatico"
        private const val NOW = "backup-agora"

        /** Backup automático: a cada 1 hora, só no Wi-Fi. */
        fun setAuto(ctx: Context, on: Boolean) {
            Prefs.setAutoBackup(ctx, on)
            val wm = WorkManager.getInstance(ctx)
            if (!on) {
                wm.cancelUniqueWork(AUTO)
                return
            }
            val request = PeriodicWorkRequestBuilder<UploadWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
                .build()
            wm.enqueueUniquePeriodicWork(AUTO, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun runNow(ctx: Context) {
            Prefs.setStatus(ctx, "Começando o envio...")
            val request = OneTimeWorkRequestBuilder<UploadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancelAll(ctx: Context) {
            val wm = WorkManager.getInstance(ctx)
            wm.cancelUniqueWork(AUTO)
            wm.cancelUniqueWork(NOW)
        }
    }
}
