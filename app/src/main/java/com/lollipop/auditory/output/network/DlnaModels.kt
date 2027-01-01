package com.lollipop.auditory.output.network

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.net.URL

data class DlnaProtocolInfo(
    val protocol: String,
    val network: String,
    val contentFormat: String,
    val additional: String,
) {
    val mimeType: String get() = contentFormat.substringBefore(';')
    val supportsAudio: Boolean get() = mimeType.startsWith("audio/")
}

data class DlnaRenderer(
    val udn: String,
    val friendlyName: String,
    val manufacturer: String,
    val modelName: String,
    val location: String,
    val controlUrl: String,
    val eventUrl: String?,
    val renderingControlUrl: String?,
    val connectionManagerUrl: String?,
    val protocolInfo: List<DlnaProtocolInfo> = emptyList(),
    val supportsNextUri: Boolean = true,
    val supportsSeek: Boolean = true,
) {
    val displayName: String
        get() = friendlyName.ifBlank { modelName.ifBlank { udn } }
}

object DlnaModels {

    fun parseDeviceDescription(xml: String, location: String): DlnaRenderer? {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(xml.reader())
        var inDevice = false
        var friendlyName = ""
        var manufacturer = ""
        var modelName = ""
        var udn = ""
        var controlUrl: String? = null
        var eventUrl: String? = null
        var renderingControlUrl: String? = null
        var connectionManagerUrl: String? = null
        var serviceType = ""
        var serviceControl: String? = null
        var serviceEvent: String? = null
        var inService = false
        var isRenderer = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name.lowercase()) {
                    "device" -> inDevice = true
                    "devicetype" -> if (inDevice && readText(parser).contains("MediaRenderer")) isRenderer = true
                    "friendlyname" -> if (inDevice && !inService) friendlyName = readText(parser)
                    "manufacturer" -> if (inDevice && !inService) manufacturer = readText(parser)
                    "modelname" -> if (inDevice && !inService) modelName = readText(parser)
                    "udn" -> if (inDevice && !inService) udn = readText(parser)
                    "service" -> {
                        inService = true
                        serviceType = ""
                        serviceControl = null
                        serviceEvent = null
                    }
                    "servicetype" -> if (inService) serviceType = readText(parser)
                    "controlurl" -> if (inService) serviceControl = readText(parser)
                    "eventsuburl" -> if (inService) serviceEvent = readText(parser)
                }
            } else if (event == XmlPullParser.END_TAG && parser.name.lowercase() == "service") {
                val ctrl = resolveUrl(location, serviceControl)
                val evt = resolveUrl(location, serviceEvent)
                when {
                    serviceType.contains("AVTransport", true) -> {
                        controlUrl = ctrl
                        eventUrl = evt
                    }
                    serviceType.contains("RenderingControl", true) -> renderingControlUrl = ctrl
                    serviceType.contains("ConnectionManager", true) -> connectionManagerUrl = ctrl
                }
                inService = false
            }
            event = parser.next()
        }
        if (!isRenderer || controlUrl == null) return null
        return DlnaRenderer(
            udn = udn.ifBlank { location },
            friendlyName = friendlyName,
            manufacturer = manufacturer,
            modelName = modelName,
            location = location,
            controlUrl = controlUrl!!,
            eventUrl = eventUrl,
            renderingControlUrl = renderingControlUrl,
            connectionManagerUrl = connectionManagerUrl,
        )
    }

    private fun readText(parser: XmlPullParser): String {
        val sb = StringBuilder()
        var event = parser.next()
        while (event != XmlPullParser.END_TAG) {
            if (event == XmlPullParser.TEXT) sb.append(parser.text.orEmpty())
            event = parser.next()
        }
        return sb.toString().trim()
    }

    private fun resolveUrl(base: String, relative: String?): String? {
        if (relative.isNullOrBlank()) return null
        return runCatching { URL(URL(base), relative).toString() }.getOrNull()
    }

    fun parseProtocolInfo(text: String): List<DlnaProtocolInfo> {
        if (text.isBlank()) return emptyList()
        return text.split('\n', '\r', ',').mapNotNull { line ->
            val parts = line.trim().split(':')
            if (parts.size < 3) return@mapNotNull null
            val protocol = parts[0]
            val network = parts[1]
            val format = parts[2]
            val additional = if (parts.size > 3) parts.drop(3).joinToString(":") else ""
            DlnaProtocolInfo(protocol, network, format, additional)
        }
    }

    fun buildDidl(
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        mimeType: String,
        url: String,
        albumArtUri: String? = null,
    ): String {
        fun esc(value: String): String = value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
        val duration = formatDuration(durationMs)
        val art = if (albumArtUri != null) {
            "<upnp:albumArtURI>${esc(albumArtUri)}</upnp:albumArtURI>"
        } else ""
        return """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="1" parentID="0" restricted="1"><dc:title>${esc(title)}</dc:title><dc:creator>${esc(artist)}</dc:creator><upnp:artist>${esc(artist)}</upnp:artist><upnp:album>${esc(album)}</upnp:album><upnp:class>object.item.audioItem.musicTrack</upnp:class>$art<res protocolInfo="http-get:*:${esc(mimeType)}:*" duration="${duration}">${esc(url)}</res></item></DIDL-Lite>"""
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000).coerceAtLeast(0)
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return "%d:%02d:%02d".format(h, m, s)
    }

    fun parseLastChange(xml: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        if (xml.isBlank()) return result
        return runCatching {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(xml.reader())
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val name = parser.name
                    if (name.startsWith("TransportState") || name == "Volume" || name == "Mute" ||
                        name == "CurrentTrackDuration" || name == "AVTransportURI"
                    ) {
                        val value = parser.getAttributeValue(null, "val")
                        if (value != null) result[name] = value
                    }
                }
                event = parser.next()
            }
            result
        }.getOrDefault(result)
    }

}
