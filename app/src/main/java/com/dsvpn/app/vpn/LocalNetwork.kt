package com.dsvpn.app.vpn

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.system.Os
import android.system.OsConstants
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Android 17 drops traffic to local network addresses until the user grants a permission.
 * Blocked connections only time out, so the app has to check for itself.
 */
object LocalNetwork {

    fun isBlocked(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN &&
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED

    /** Without a DNS lookup, so a hostname that resolves to a local address is not recognised. */
    fun isLocalHost(host: String): Boolean =
        host.trimEnd('.').endsWith(".local", ignoreCase = true) || parseIp(host)?.let(::isLocal) == true

    fun isLocal(address: InetAddress): Boolean = when {
        address.isLoopbackAddress -> false
        address.isSiteLocalAddress || address.isLinkLocalAddress -> true
        // Carrier-grade NAT, 100.64.0.0/10.
        address is Inet4Address ->
            address.address.let { it[0].toInt() == 100 && (it[1].toInt() and 0xc0) == 0x40 }
        // Unique local addresses, fc00::/7.
        address is Inet6Address -> (address.address[0].toInt() and 0xfe) == 0xfc
        else -> false
    }

    /** Unlike InetAddress.getByName(), never falls back to a DNS lookup. */
    private fun parseIp(text: String): InetAddress? =
        listOf(OsConstants.AF_INET, OsConstants.AF_INET6)
            .firstNotNullOfOrNull { family -> runCatching { Os.inet_pton(family, text) }.getOrNull() }
}

class LocalNetworkBlockedException : Exception("Android is blocking local network access")
