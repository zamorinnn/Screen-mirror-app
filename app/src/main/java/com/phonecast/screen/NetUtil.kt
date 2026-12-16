package com.phonecast.screen

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet4Address
import java.net.NetworkInterface

object NetUtil {
    private val skip = listOf("rmnet", "ccmni", "dummy", "tun", "v4-", "lo")

    fun ipv4Addresses(ctx: Context): List<String> {
        val found = mutableListOf<Pair<Int, String>>()
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            if (ifaces != null) {
                for (ni in ifaces.toList()) {
                    val name = ni.name.lowercase()
                    if (!ni.isUp || ni.isLoopback || skip.any { name.startsWith(it) }) continue
                    for (a in ni.inetAddresses.toList()) {
                        if (a is Inet4Address && a.isSiteLocalAddress) {
                            val rank = when {
                                name.startsWith("wlan") -> 0
                                name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap") -> 1
                                else -> 2
                            }
                            a.hostAddress?.let { found.add(rank to it) }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        if (found.isEmpty()) {
            try {
                val cm = ctx.getSystemService(ConnectivityManager::class.java)
                val net = cm.activeNetwork
                if (net != null) {
                    cm.getLinkProperties(net)?.linkAddresses?.forEach { la ->
                        val a = la.address
                        if (a is Inet4Address && a.isSiteLocalAddress) {
                            a.hostAddress?.let { found.add(0 to it) }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        return found.sortedBy { it.first }.map { it.second }.distinct()
    }
}
