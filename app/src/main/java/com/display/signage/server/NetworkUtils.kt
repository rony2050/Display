package com.display.signage.server

import java.net.Inet4Address
import java.net.NetworkInterface

object NetworkUtils {
    fun getLocalIpAddress(): String {
        val candidates = mutableListOf<Pair<Int, String>>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val name = iface.name.lowercase()
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        val score = when {
                            name.startsWith("eth") && addr.isSiteLocalAddress -> 100
                            name.startsWith("wlan") && addr.isSiteLocalAddress -> 90
                            addr.isSiteLocalAddress -> 70
                            else -> 30
                        }
                        candidates += score to ip
                    }
                }
            }
        }
        return candidates.maxByOrNull { it.first }?.second ?: "127.0.0.1"
    }

    fun buildServerUrl(ip: String, port: Int): String = "http://$ip:$port"
}
