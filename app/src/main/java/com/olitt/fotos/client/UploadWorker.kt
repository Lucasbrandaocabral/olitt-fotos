package com.olitt.fotos.client

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.olitt.fotos.Prefs
import com.olitt.fotos.R
import com.olitt.fotos.hasPhotoPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private enum class Outcome { SENT, GONE, FAILED, BAD_PIN }

data class UploadProgress(val done: Int, val total: Int)

/** Envia as fotos para o celular-servidor: as escolhidas à mão e as dos álbuns automáticos. */
class UploadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                send()
            } finally {
                progress.value = null
            }
        }
    }

    private suspend fun send(): Result {
        val c = applicationContext
        if (!hasPhotoPermission(c)) {
            Prefs.setStatus(c, "Sem permissão para ler as fotos. Abra o app e permita.")
            return Result.failure()
        }
        var host = Prefs.host(c) ?: return Result.failure()
        var port = Prefs.port(c)
        val pin = Prefs.pin(c)
        val device = Prefs.deviceName(c)
        val store = SentStore.get(c)

        // O IP do servidor pode mudar. Se não responder, procura de novo na rede.
        if (Api.ping(host, port) == null) {
            Prefs.setStatus(c, "Procurando o celular-servidor na rede...")
            val found = Discovery.findOnce(c, 15_000)
            if (found == null || Api.ping(found.host, found.port) == null) {
                Prefs.setStatus(c, "Servidor não encontrado. Ele está ligado e no mesmo Wi-Fi?")
                return Result.retry()
            }
            host = found.host
            port = found.port
            Prefs.updateAddress(c, host, port)
        }

        val photos = PhotoScanner.all(c)
        try {
            applyServerList(store, photos, Api.savedKeys(host, port, pin, device))
        } catch (e: PinException) {
            Prefs.setStatus(c, "O servidor recusou o PIN. Conecte de novo.")
            return Result.failure()
        } catch (e: Exception) {
            Prefs.setStatus(c, "Não consegui falar com o servidor. Vou tentar de novo daqui a pouco.")
            return Result.retry()
        }

        val sent = store.sent()
        val queue = store.queue()
        val todo = photos.filter { it.id in queue || (isAuto(c, it) && it.id !in sent) }
        if (todo.size > 1 && tags.contains(NOW)) {
            // Mantém o envio vivo com a tela apagada. Se o Android não deixar, segue mesmo assim.
            runCatching { setForeground(foregroundInfo(todo.size)) }
        }

        var done = 0
        var failures = 0
        // Três por vez: bem mais rápido no Wi-Fi do que uma de cada vez.
        for (group in todo.chunked(3)) {
            if (isStopped) return Result.retry()
            progress.value = UploadProgress(done, todo.size)
            Prefs.setStatus(c, "Enviando ${done + 1} de ${todo.size}")
            val results = coroutineScope {
                group.map { photo ->
                    async {
                        // Foto apagada ou corrompida não tem tamanho: pula.
                        val size = PhotoScanner.realSize(c, photo) ?: return@async Outcome.GONE
                        val exact = photo.copy(size = size)
                        try {
                            // A lista do servidor já foi conferida; só pergunta de novo se o tamanho mudou.
                            if (size == photo.size || !Api.has(host, port, pin, device, exact)) {
                                Api.upload(c, host, port, pin, device, exact)
                            }
                            store.markSent(photo.id, size)
                            Outcome.SENT
                        } catch (e: PinException) {
                            Outcome.BAD_PIN
                        } catch (e: Exception) {
                            Outcome.FAILED
                        }
                    }
                }.awaitAll()
            }
            if (Outcome.BAD_PIN in results) {
                Prefs.setStatus(c, "O servidor recusou o PIN. Conecte de novo.")
                return Result.failure()
            }
            group.zip(results).filter { it.second == Outcome.GONE }.forEach { store.dequeue(it.first.id) }
            done += results.count { it == Outcome.SENT }
            failures += results.count { it == Outcome.FAILED }
            if (failures >= 3) {
                Prefs.setStatus(c, "O envio parou no meio. Vou continuar daqui a pouco.")
                return Result.retry()
            }
        }

        if (failures > 0) {
            Prefs.setStatus(c, "Algumas fotos falharam. Vou tentar de novo daqui a pouco.")
            return Result.retry()
        }
        Prefs.setLastBackup(c, System.currentTimeMillis())
        Prefs.setStatus(c, when (done) { 0 -> ""; 1 -> "1 foto enviada agora"; else -> "$done fotos enviadas agora" })
        return Result.success()
    }

    private fun foregroundInfo(total: Int): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("envio", "Envio de fotos", NotificationManager.IMPORTANCE_LOW))
        val notification = NotificationCompat.Builder(applicationContext, "envio")
            .setSmallIcon(R.drawable.ic_stat_olitt)
            .setContentTitle("Enviando $total fotos")
            .setContentText("Guardando no celular da casa")
            .setProgress(0, 0, true)
            .setOngoing(true)
            .build()
        return ForegroundInfo(3, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    companion object {
        private const val AUTO = "backup-automatico"
        private const val NOW = "backup-agora"

        /** Só um envio ou conferência por vez. */
        private val mutex = Mutex()

        val progress = MutableStateFlow<UploadProgress?>(null)

        fun isAuto(ctx: Context, photo: Photo): Boolean =
            Prefs.autoBackup(ctx) && (Prefs.autoAll(ctx) || photo.albumId in Prefs.autoAlbums(ctx))

        /** Marca como guardadas as que estão no servidor e como removidas as que foram apagadas lá. */
        private fun applyServerList(store: SentStore, photos: List<Photo>, onServer: Set<String>) {
            val sent = store.sent()
            val changes = HashMap<Long, SentStore.Sent>()
            for (p in photos) {
                val before = sent[p.id]
                val size = before?.size ?: p.size
                val there = p.key(size) in onServer
                if (there && before?.saved != true) changes[p.id] = SentStore.Sent(true, size)
                if (!there && before?.saved == true) changes[p.id] = SentStore.Sent(false, size)
            }
            store.put(changes)
        }

        /** Confere com o servidor o que está guardado. Não envia nada. */
        suspend fun refresh(ctx: Context, photos: List<Photo>) = withContext(Dispatchers.IO) {
            val host = Prefs.host(ctx) ?: return@withContext
            if (!mutex.tryLock()) return@withContext // já tem um envio acontecendo
            try {
                val keys = Api.savedKeys(host, Prefs.port(ctx), Prefs.pin(ctx), Prefs.deviceName(ctx))
                applyServerList(SentStore.get(ctx), photos, keys)
            } catch (e: Exception) {
                // Servidor fora do ar: fica valendo o que o celular já sabia.
            } finally {
                mutex.unlock()
            }
        }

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

        /** Envia as fotos escolhidas agora. */
        fun sendPhotos(ctx: Context, ids: Collection<Long>) {
            if (ids.isEmpty()) return
            SentStore.get(ctx).enqueue(ids)
            runNow(ctx)
        }

        fun runNow(ctx: Context) {
            Prefs.setStatus(ctx, "Começando o envio...")
            val request = OneTimeWorkRequestBuilder<UploadWorker>()
                .addTag(NOW)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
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
