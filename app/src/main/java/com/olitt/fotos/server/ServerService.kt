package com.olitt.fotos.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.olitt.fotos.MainActivity
import com.olitt.fotos.Prefs
import com.olitt.fotos.R
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Serviço que fica rodando no celular-servidor: recebe fotos pelo Wi-Fi,
 * se anuncia na rede (para o outro celular achar sozinho) e mantém o Wi-Fi acordado.
 */
class ServerService : Service() {

    companion object {
        const val PORT = 8765
        const val NSD_TYPE = "_olittfotos._tcp"
        private const val CHANNEL = "servidor"
        private const val NOTIF_ID = 1
        private const val TAG = "OlittServer"

        val running = MutableStateFlow(false)
        val receivedThisSession = MutableStateFlow(0)
        val lastError = MutableStateFlow<String?>(null)

        fun onPhotoReceived() = receivedThisSession.update { it + 1 }

        fun start(ctx: Context) {
            Prefs.setServerEnabled(ctx, true)
            ContextCompat.startForegroundService(ctx, Intent(ctx, ServerService::class.java))
        }

        fun stop(ctx: Context) {
            Prefs.setServerEnabled(ctx, false)
            ctx.stopService(Intent(ctx, ServerService::class.java))
        }
    }

    private var http: PhotoServer? = null
    private var nsdListener: NsdManager.RegistrationListener? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        if (http == null) startServer()
        return START_STICKY
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Servidor de fotos", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_olitt)
            .setContentTitle("Olitt Fotos está guardando suas fotos")
            .setContentText("Servidor ligado. Deixe este celular no carregador e no Wi-Fi.")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun startServer() {
        try {
            val server = PhotoServer(applicationContext, PORT)
            server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
            http = server
            acquireLocks()
            registerNsd()
            lastError.value = null
            running.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Falha ao ligar o servidor", e)
            lastError.value = "Não consegui ligar o servidor: ${e.message}"
            running.value = false
            stopSelf()
        }
    }

    private fun acquireLocks() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OlittFotos:servidor").apply {
            setReferenceCounted(false)
            acquire()
        }
        val wm = applicationContext.getSystemService(WifiManager::class.java)
        wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "OlittFotos:wifi").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun registerNsd() {
        val nsd = getSystemService(NsdManager::class.java) ?: return
        val info = NsdServiceInfo().apply {
            serviceName = "Olitt Fotos (${Prefs.deviceName(this@ServerService)})"
            serviceType = NSD_TYPE
            port = PORT
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, code: Int) {
                Log.w(TAG, "Falha ao anunciar na rede: $code")
            }
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, code: Int) {}
        }
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onSuccess { nsdListener = listener }
    }

    override fun onDestroy() {
        http?.stop()
        http = null
        nsdListener?.let { l -> runCatching { getSystemService(NsdManager::class.java)?.unregisterService(l) } }
        nsdListener = null
        runCatching { wakeLock?.release() }
        runCatching { wifiLock?.release() }
        running.value = false
        super.onDestroy()
    }
}
