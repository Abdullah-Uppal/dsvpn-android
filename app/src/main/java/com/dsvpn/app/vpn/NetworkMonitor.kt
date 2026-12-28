package com.dsvpn.app.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Tracks whether a network other than the VPN itself is available. */
class NetworkMonitor(context: Context) {

    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()
    private val networks = mutableSetOf<Network>()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = lock.withLock {
            networks += network
            changed.signalAll()
        }

        override fun onLost(network: Network) = lock.withLock {
            networks -= network
        }
    }

    val isOnline: Boolean get() = lock.withLock { networks.isNotEmpty() }

    fun start() {
        // NetworkRequest.Builder excludes VPN networks by default.
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        connectivityManager.registerNetworkCallback(request, callback)
    }

    fun stop() = connectivityManager.unregisterNetworkCallback(callback)

    /** Blocks until a network is available or the timeout passes. */
    @Throws(InterruptedException::class)
    fun awaitOnline(timeoutMillis: Long) = lock.withLock {
        var remaining = TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
        while (networks.isEmpty() && remaining > 0) remaining = changed.awaitNanos(remaining)
    }
}
