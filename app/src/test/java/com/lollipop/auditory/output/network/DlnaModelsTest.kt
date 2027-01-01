package com.lollipop.auditory.output.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DlnaModelsTest {

    @Test
    fun parseProtocolInfoExtractsAudioEntries() {
        val text = "http-get:*:audio/flac:*,http-get:*:audio/mpeg:DLNA.ORG_PN=MP3\r\nhttp-get:*:audio/wav:*"
        val entries = DlnaModels.parseProtocolInfo(text)
        assertEquals(3, entries.size)
        assertTrue(entries.any { it.mimeType == "audio/flac" })
        assertTrue(entries.any { it.mimeType == "audio/mpeg" && it.additional.contains("MP3") })
        assertTrue(entries.any { it.mimeType == "audio/wav" })
    }

    @Test
    fun buildDidlEscapesTextAndIncludesResAndCover() {
        val didl = DlnaModels.buildDidl(
            title = "A & B <C>",
            artist = "Artist",
            album = "Album",
            durationMs = 3_723_000L,
            mimeType = "audio/wav",
            url = "http://192.168.1.2:8080/media/token/id?mode=wav",
            albumArtUri = "http://192.168.1.2:8080/cover/token/id",
        )
        assertTrue(didl.contains("A &amp; B &lt;C&gt;"))
        assertTrue(didl.contains("duration=\"1:02:03\""))
        assertTrue(didl.contains("upnp:albumArtURI"))
        assertTrue(didl.contains("object.item.audioItem.musicTrack"))
    }

    @Test
    fun formatDurationPadsFields() {
        assertEquals("0:00:00", DlnaModels.formatDuration(0L))
        assertEquals("0:01:05", DlnaModels.formatDuration(65_000L))
        assertEquals("1:00:00", DlnaModels.formatDuration(3_600_000L))
    }

    @Test
    fun soapEnvelopeEscapesArgumentsAndExtractsValues() {
        val envelope = DlnaSoap.buildEnvelope(
            "urn:schemas-upnp-org:service:AVTransport:1",
            "SetAVTransportURI",
            listOf("InstanceID" to "0", "CurrentURI" to "http://a/b?x=1&y=2"),
        )
        assertTrue(envelope.contains("http://a/b?x=1&amp;y=2"))
        assertEquals(
            "PLAYING",
            DlnaSoap.extractTag(
                "<s:Envelope><s:Body><u:GetTransportInfoResponse><CurrentTransportState>PLAYING</CurrentTransportState></u:GetTransportInfoResponse></s:Body></s:Envelope>",
                "CurrentTransportState",
            ),
        )
        val error = DlnaSoap.parseUpnpError("<errorCode>714</errorCode><errorDescription>Illegal MIME-type</errorDescription>")
        assertEquals(714, error?.first)
        assertNull(DlnaSoap.parseUpnpError("<ok/>"))
    }

    @Test
    fun parseHeaderValueIsCaseInsensitive() {
        val headers = "HTTP/1.1 200 OK\r\nlocation: http://192.168.1.2:1234/desc.xml\r\nExt:\r\n"
        assertEquals("http://192.168.1.2:1234/desc.xml", DlnaSoap.parseHeaderValue(headers, "LOCATION"))
    }

}
