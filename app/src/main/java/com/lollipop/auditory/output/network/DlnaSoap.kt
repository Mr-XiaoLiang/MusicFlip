package com.lollipop.auditory.output.network

import java.io.File
import java.io.RandomAccessFile

/** 纯文本 XML 解析与构造辅助，供 DLNA 各模块共用并支持 JVM 单测。 */
object DlnaSoap {

    fun buildEnvelope(serviceType: String, action: String, args: List<Pair<String, String>>): String {
        val body = args.joinToString("") { (key, value) ->
            "<$key>${escapeXml(value)}</$key>"
        }
        return """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:$action xmlns:u="$serviceType">$body</u:$action></s:Body></s:Envelope>"""
    }

    fun escapeXml(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    fun extractTag(xml: String, tag: String): String? {
        val regex = Regex("<(?:[A-Za-z0-9]+:)?$tag[^>]*>(.*?)</(?:[A-Za-z0-9]+:)?$tag>", RegexOption.DOT_MATCHES_ALL)
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim()
    }

    fun parseUpnpError(xml: String): Pair<Int, String>? {
        val code = extractTag(xml, "errorCode")?.toIntOrNull() ?: return null
        val description = extractTag(xml, "errorDescription").orEmpty()
        return code to description
    }

    fun buildDidl(
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        mimeType: String,
        url: String,
        albumArtUri: String? = null,
    ): String = DlnaModels.buildDidl(title, artist, album, durationMs, mimeType, url, albumArtUri)

    fun formatDuration(durationMs: Long): String = DlnaModels.formatDuration(durationMs)

    fun resolveUrl(base: String, relative: String?): String? {
        if (relative.isNullOrBlank()) return null
        if (relative.startsWith("http://") || relative.startsWith("https://")) return relative
        return runCatching { java.net.URL(java.net.URL(base), relative).toString() }.getOrNull()
    }

    fun parseHeaderValue(headers: String, name: String): String? {
        return headers.lineSequence()
            .firstOrNull { it.startsWith("$name:", true) }
            ?.substringAfter(':')
            ?.trim()
    }

    fun localIpAddress(): String? {
        return runCatching {
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            val preferred = interfaces.filter { iface ->
                val lower = iface.name.lowercase()
                lower.startsWith("wlan") || lower.startsWith("en") || lower.startsWith("eth")
            }
            val order = if (preferred.isNotEmpty()) preferred + (interfaces - preferred.toSet()) else interfaces
            order.asSequence()
                .filter { iface ->
                    val lower = iface.name.lowercase()
                    !lower.startsWith("tun") && !lower.startsWith("ppp")
                }
                .flatMap { it.inetAddresses.toList().asSequence() }
                .filterIsInstance<java.net.Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
    }

}
