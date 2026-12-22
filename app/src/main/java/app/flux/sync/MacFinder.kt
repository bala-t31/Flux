package app.flux.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Finds NetPeek on the local network with Bonjour (`_netpeek._tcp`, TXT `v=1`, `id=<mac id>`). */
class MacFinder(context: Context) {
    private val nsd = context.applicationContext.getSystemService(NsdManager::class.java)

    /** Host and port of the Mac with [macId], or null within [timeoutMs]. */
    suspend fun find(macId: String, timeoutMs: Long = 5_000): Pair<String, Int>? {
        var listener: NsdManager.DiscoveryListener? = null
        try {
            return withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine { cont ->
                    var resolving = false
                    val l = object : NsdManager.DiscoveryListener {
                        override fun onDiscoveryStarted(serviceType: String) {}
                        override fun onDiscoveryStopped(serviceType: String) {}
                        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                            if (cont.isActive) cont.resume(null)
                        }
                        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                        override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                            if (resolving) return
                            resolving = true
                            @Suppress("DEPRECATION")
                            nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) { resolving = false }
                                override fun onServiceResolved(info: NsdServiceInfo) {
                                    resolving = false
                                    val attrs = info.attributes
                                    val id = attrs["id"]?.let { String(it, Charsets.UTF_8) }
                                    val v = attrs["v"]?.let { String(it, Charsets.UTF_8) }
                                    @Suppress("DEPRECATION")
                                    val host = info.host?.hostAddress
                                    if (id == macId && (v == null || v == "1") && host != null && cont.isActive) {
                                        cont.resume(host to info.port)
                                    }
                                }
                            })
                        }
                    }
                    listener = l
                    runCatching { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, l) }
                        .onFailure { if (cont.isActive) cont.resume(null) }
                }
            }
        } finally {
            listener?.let { runCatching { nsd.stopServiceDiscovery(it) } }
        }
    }

    companion object {
        const val SERVICE_TYPE = "_netpeek._tcp."
    }
}
