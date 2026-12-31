package com.tvtap.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.Inet4Address

/** Finds devices advertising ADB on the Wi-Fi, so the TV's IP address can change freely. */
class TvFinder(context: Context, private val onFound: (name: String, address: TvAddress) -> Unit) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val pending = ArrayDeque<NsdServiceInfo>()
    private var isResolving = false
    private var listener: NsdManager.DiscoveryListener? = null

    fun start() {
        if (listener != null) return
        listener = Discovery().also { nsd.discoverServices(SERVICE, NsdManager.PROTOCOL_DNS_SD, it) }
    }

    fun stop() {
        val active = listener ?: return
        listener = null
        pending.clear()
        try {
            nsd.stopServiceDiscovery(active)
        } catch (_: IllegalArgumentException) {
            // Discovery never started, so there is nothing to stop.
        }
    }

    // Older Android versions only allow one lookup at a time.
    @Suppress("DEPRECATION")
    private fun resolveNext() {
        if (isResolving) return
        val next = pending.removeFirstOrNull() ?: return
        isResolving = true
        nsd.resolveService(next, object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, code: Int) = finish(null)
            override fun onServiceResolved(info: NsdServiceInfo) = finish(info)
        })
    }

    private fun finish(info: NsdServiceInfo?) {
        main.post {
            isResolving = false
            val host = info?.let(::ipv4)
            if (host != null && listener != null) onFound(info.serviceName, TvAddress(host, info.port))
            resolveNext()
        }
    }

    @Suppress("DEPRECATION")
    private fun ipv4(info: NsdServiceInfo): String? {
        val all = if (Build.VERSION.SDK_INT >= 34) info.hostAddresses else listOfNotNull(info.host)
        return all.firstOrNull { it is Inet4Address }?.hostAddress
    }

    private inner class Discovery : NsdManager.DiscoveryListener {
        override fun onServiceFound(info: NsdServiceInfo) {
            main.post { pending.addLast(info); resolveNext() }
        }
        override fun onServiceLost(info: NsdServiceInfo) = Unit
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onStartDiscoveryFailed(type: String, code: Int) { main.post { listener = null } }
        override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
    }

    private companion object { const val SERVICE = "_adb._tcp" }
}
