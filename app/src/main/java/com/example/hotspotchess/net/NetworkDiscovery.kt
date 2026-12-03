package com.example.hotspotchess.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import java.net.Inet4Address
import java.net.NetworkInterface

object NetworkDiscovery {
    /** This phone's IPv4 addresses on non-mobile-data interfaces (hotspot/Wi-Fi). */
    fun localIps(): List<String> = try {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && !it.name.startsWith("rmnet") }
            .flatMap { it.inetAddresses.toList() }
            .filter { it is Inet4Address && !it.isLoopbackAddress }
            .map { it.hostAddress ?: "" }
            .filter { it.isNotEmpty() }
    } catch (_: Exception) {
        emptyList()
    }

    @Suppress("DEPRECATION")
    fun defaultHostIp(context: Context): String {
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val g = wm.dhcpInfo.gateway
            if (g != 0) {
                return "${g and 255}.${g shr 8 and 255}.${g shr 16 and 255}.${g shr 24 and 255}"
            }
        } catch (_: Exception) {}
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val networks = listOfNotNull(
                cm.allNetworks.firstOrNull {
                    cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                },
                cm.activeNetwork
            ).distinct()
            for (net in networks) {
                val lp = cm.getLinkProperties(net) ?: continue
                val routeGw = lp.routes.firstOrNull {
                    val gw = it.gateway
                    it.isDefaultRoute && gw is Inet4Address && !gw.isAnyLocalAddress
                }?.gateway?.hostAddress
                if (!routeGw.isNullOrEmpty()) return routeGw
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val dhcp = lp.dhcpServerAddress
                    if (dhcp is Inet4Address && !dhcp.isAnyLocalAddress) {
                        return dhcp.hostAddress ?: ""
                    }
                }
                val dns = lp.dnsServers.firstOrNull { it is Inet4Address && !it.isAnyLocalAddress }?.hostAddress
                if (!dns.isNullOrEmpty()) return dns
                val localV4 = lp.linkAddresses
                    .mapNotNull { it.address as? Inet4Address }
                    .firstOrNull { !it.isLoopbackAddress }
                    ?.hostAddress
                if (!localV4.isNullOrEmpty()) return localV4.substringBeforeLast('.') + ".1"
            }
        } catch (_: Exception) {}
        val local = localIps().firstOrNull { it.matches(Regex("\\d{1,3}(?:\\.\\d{1,3}){3}")) }
        return if (local != null) local.substringBeforeLast('.') + ".1" else ""
    }

    /** Wi-Fi without Internet: make sure sockets use Wi-Fi rather than mobile data. */
    @Suppress("DEPRECATION")
    fun bindToWifi(context: Context) {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.allNetworks.firstOrNull {
                cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            }?.let { cm.bindProcessToNetwork(it) }
        } catch (_: Exception) {}
    }

    fun clearNetworkBinding(context: Context) {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.bindProcessToNetwork(null)
        } catch (_: Exception) {}
    }
}
