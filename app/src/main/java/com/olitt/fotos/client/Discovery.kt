package com.olitt.fotos.client

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import com.olitt.fotos.server.ServerService
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class FoundServer(val name: String, val host: String, val port: Int)

/** Procura o celular-servidor na rede Wi-Fi (mDNS / NSD), sem precisar digitar IP. */
class Discovery(ctx: Context) {
    private val nsd = ctx.applicationContext.getSystemService(NsdManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var listener: NsdManager.DiscoveryListener? = null

    fun start(onFound: (FoundServer) -> Unit) {
        stop()
        val l = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType.contains("olittfotos")) resolve(serviceInfo, onFound)
            }
        }
        listener = l
        runCatching { nsd.discoverServices(ServerService.NSD_TYPE, NsdManager.PROTOCOL_DNS_SD, l) }
    }

    @Suppress("DEPRECATION")
    private fun resolve(info: NsdServiceInfo, onFound: (FoundServer) -> Unit) {
        runCatching {
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val host = serviceInfo.host?.hostAddress ?: return
                    val found = FoundServer(serviceInfo.serviceName, host, serviceInfo.port)
                    main.post { onFound(found) }
                }
            })
        }
    }

    fun stop() {
        listener?.let { l -> runCatching { nsd.stopServiceDiscovery(l) } }
        listener = null
    }

    companion object {
        /** Procura por até [timeoutMs] e devolve o primeiro servidor encontrado. */
        suspend fun findOnce(ctx: Context, timeoutMs: Long): FoundServer? = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val d = Discovery(ctx)
                d.start { found ->
                    d.stop()
                    if (cont.isActive) cont.resume(found)
                }
                cont.invokeOnCancellation { d.stop() }
            }
        }
    }
}
