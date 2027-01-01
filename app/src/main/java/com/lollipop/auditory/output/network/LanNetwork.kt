package com.lollipop.auditory.output.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Socket
import java.net.URL

/**
 * 局域网访问辅助：当手机关联到无互联网的 Wi-Fi 或同时使用蜂窝网络时，
 * 默认网络可能不是 Wi-Fi，需要把发现与控制请求显式绑定到局域网网络。
 */
object LanNetwork {

    fun lanNetwork(context: Context): Network? {
        val manager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        return runCatching {
            manager.allNetworks.firstOrNull { network ->
                val capabilities = manager.getNetworkCapabilities(network) ?: return@firstOrNull false
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            }
        }.getOrNull()
    }

    fun bindSocket(context: Context, socket: DatagramSocket): Boolean {
        val network = lanNetwork(context) ?: return false
        return runCatching {
            network.bindSocket(socket)
            true
        }.getOrDefault(false)
    }

    fun bindSocket(context: Context, socket: Socket): Boolean {
        val network = lanNetwork(context) ?: return false
        return runCatching {
            network.bindSocket(socket)
            true
        }.getOrDefault(false)
    }

    fun openConnection(context: Context, url: String, connectTimeout: Int, readTimeout: Int): HttpURLConnection? {
        val parsed = runCatching { URL(url) }.getOrNull() ?: return null
        val connection = runCatching {
            val network = lanNetwork(context)
            if (network != null) {
                network.openConnection(parsed) as HttpURLConnection
            } else {
                parsed.openConnection() as HttpURLConnection
            }
        }.getOrNull() ?: return null
        connection.connectTimeout = connectTimeout
        connection.readTimeout = readTimeout
        return connection
    }

}
