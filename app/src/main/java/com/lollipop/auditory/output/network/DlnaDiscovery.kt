package com.lollipop.auditory.output.network

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

/** SSDP 发现与设备描述、协议能力协商。 */
object DlnaDiscovery {

    private const val SSDP_ADDRESS = "239.255.255.250"
    private const val SSDP_PORT = 1900
    private const val DEVICE_SEARCH = "urn:schemas-upnp-org:device:MediaRenderer:1"

    suspend fun discover(context: Context, timeoutMs: Int = 2500): List<DlnaRenderer> = withContext(Dispatchers.IO) {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifi?.createMulticastLock("musicflip-dlna-discovery")?.apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
        try {
            val locations = linkedSetOf<String>()
            val socket = DatagramSocket(null).apply {
                reuseAddress = true
                soTimeout = 300
                bind(InetSocketAddress(0))
            }
            val boundLan = LanNetwork.bindSocket(context, socket)
            Log.d("DlnaDiscovery", "lan socket bound=$boundLan")
            try {
                val message = buildMsearch()
                val data = message.toByteArray(Charsets.UTF_8)
                val group = InetAddress.getByName(SSDP_ADDRESS)
                val deadline = System.currentTimeMillis() + timeoutMs
                repeat(2) {
                    val packet = DatagramPacket(data, data.size, group, SSDP_PORT)
                    runCatching { socket.send(packet) }
                }
                // 部分路由器或 Wi-Fi 网络会过滤无线客户端之间的组播，补充本网段单播探测作为回退
                val unicastTargets = localSubnetAddresses()
                Log.d("DlnaDiscovery", "unicast fallback targets=${unicastTargets.size} first=${unicastTargets.firstOrNull()} last=${unicastTargets.lastOrNull()}")
                var sentOk = 0
                var sentFail = 0
                var lastError: String? = null
                unicastTargets.forEach { host ->
                    runCatching {
                        val packet = DatagramPacket(data, data.size, InetAddress.getByName(host), SSDP_PORT)
                        socket.send(packet)
                    }.onSuccess { sentOk++ }.onFailure { sentFail++; lastError = it.toString() }
                }
                Log.d("DlnaDiscovery", "unicast sentOk=$sentOk sentFail=$sentFail lastError=$lastError")
                val buffer = ByteArray(8192)
                var packetCount = 0
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val response = DatagramPacket(buffer, buffer.size)
                        socket.receive(response)
                        packetCount++
                        val text = String(response.data, 0, response.length, Charsets.UTF_8)
                        val location = DlnaSoap.parseHeaderValue(text, "LOCATION")
                        Log.d("DlnaDiscovery", "packet from ${response.address}:${response.port} location=$location")
                        if (!location.isNullOrBlank()) locations.add(location.trim())
                    } catch (_: SocketTimeoutException) {
                        // 继续等待直至超时
                    }
                }
                Log.d("DlnaDiscovery", "search done packets=$packetCount locations=$locations")
            } finally {
                runCatching { socket.close() }
            }
            locations.mapNotNull { location ->
                val renderer = runCatching { fetchRenderer(context, location) }
                    .onFailure { Log.w("DlnaDiscovery", "fetchRenderer failed for $location", it) }
                    .getOrNull()
                Log.d("DlnaDiscovery", "fetchRenderer $location -> ${renderer?.friendlyName}")
                renderer
            }.distinctBy { it.udn }
        } finally {
            runCatching { lock?.release() }
        }
    }

    private fun localSubnetAddresses(): List<String> {
        return runCatching {
            java.net.NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .filter { name ->
                    val lower = name.name.lowercase()
                    !lower.startsWith("tun") && !lower.startsWith("ppp") && !lower.startsWith("rmnet") ||
                        lower.startsWith("wlan") || lower.startsWith("en") || lower.startsWith("eth")
                }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<java.net.Inet4Address>()
                .filter { !it.isLoopbackAddress && it.isSiteLocalAddress }
                .flatMap { address ->
                    val bytes = address.address
                    val prefix = "${bytes[0].toInt() and 0xFF}.${bytes[1].toInt() and 0xFF}.${bytes[2].toInt() and 0xFF}"
                    (1..254).map { "$prefix.$it" }
                }
                .distinct()
        }.getOrDefault(emptyList())
    }

    private fun buildMsearch(): String = buildString {
        append("M-SEARCH * HTTP/1.1\r\n")
        append("HOST: $SSDP_ADDRESS:$SSDP_PORT\r\n")
        append("MAN: \"ssdp:discover\"\r\n")
        append("MX: 2\r\n")
        append("ST: $DEVICE_SEARCH\r\n")
        append("\r\n")
    }

    private fun fetchRenderer(context: Context, location: String): DlnaRenderer? {
        val xml = httpGet(context, location) ?: return null
        val base = DlnaModels.parseDeviceDescription(xml, location) ?: return null
        val protocolInfo = fetchProtocolInfo(context, base)
        return base.copy(protocolInfo = protocolInfo)
    }

    private fun fetchProtocolInfo(context: Context, renderer: DlnaRenderer): List<DlnaProtocolInfo> {
        val url = renderer.connectionManagerUrl ?: return emptyList()
        val serviceType = "urn:schemas-upnp-org:service:ConnectionManager:1"
        return runCatching {
            val envelope = DlnaSoap.buildEnvelope(serviceType, "GetProtocolInfo", emptyList())
            val response = httpPostSoap(context, url, serviceType, "GetProtocolInfo", envelope) ?: return emptyList()
            val sink = DlnaSoap.extractTag(response, "Sink")
            val source = sink ?: DlnaSoap.extractTag(response, "Source") ?: return emptyList()
            DlnaModels.parseProtocolInfo(unescapeXml(source))
        }.getOrDefault(emptyList())
    }

    fun unescapeXml(text: String): String = text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")

    private fun httpGet(context: Context, url: String): String? {
        val connection = LanNetwork.openConnection(context, url, 3000, 3000) ?: return null
        connection.requestMethod = "GET"
        return try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            connection.disconnect()
        }
    }

    fun httpPostSoap(context: Context, url: String, serviceType: String, action: String, envelope: String): String? {
        val connection = LanNetwork.openConnection(context, url, 4000, 5000) ?: return null
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
        connection.setRequestProperty("SOAPACTION", "\"$serviceType#$action\"")
        return try {
            connection.outputStream.use { it.write(envelope.toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            stream?.bufferedReader()?.use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            connection.disconnect()
        }
    }

}
