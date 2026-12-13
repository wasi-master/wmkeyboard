package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.settings.sink.CertPin
import com.wasimaster.wmkeyboard.core.settings.sink.PinningTrustManager
import com.wasimaster.wmkeyboard.core.settings.sink.ServerCertificate
import com.wasimaster.wmkeyboard.core.settings.sink.WebDavSink
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Trusting one certificate for one WebDAV server (#1834). The two here are throwaway ones with no key kept. */
class ServerCertificateTest {

    private fun read(pem: String): X509Certificate =
        CertificateFactory.getInstance("X.509").generateCertificate(pem.trimIndent().byteInputStream()) as X509Certificate

    @Test
    fun `what is shown is what openssl prints`() {
        val shown = ServerCertificate.of("nas-a.local:8443", read(NAS_A))
        assertEquals(
            "AA:21:93:8A:F0:C7:B5:58:63:AA:BC:A4:C8:AF:87:35:38:86:7F:EC:25:02:6C:69:C2:01:73:55:09:2B:FC:82",
            shown.fingerprint,
        )
        assertEquals("nas-a.local:8443", shown.host)
        assertEquals("nas-a.local", shown.subject)
        assertEquals("nas-a.local", shown.issuer)
        assertEquals(NOT_BEFORE, shown.notBeforeMs)
        assertEquals(NOT_AFTER, shown.notAfterMs)
        assertFalse(shown.outOfDate(NOT_BEFORE + 1))
        assertTrue(shown.outOfDate(NOT_BEFORE - 1))
        assertTrue(shown.outOfDate(NOT_AFTER + 1))
    }

    @Test
    fun `only the trusted certificate is accepted`() {
        val trusted = read(NAS_A)
        val trust = PinningTrustManager(CertPin(CertPin.of(trusted)) { error("a trusted one is never replaced") })
        trust.checkServerTrusted(arrayOf(trusted), "ECDHE_ECDSA")
        assertThrows(CertificateException::class.java) {
            trust.checkServerTrusted(arrayOf(read(NAS_B)), "ECDHE_ECDSA")
        }
        assertThrows(CertificateException::class.java) { trust.checkServerTrusted(emptyArray(), "ECDHE_ECDSA") }
    }

    @Test
    fun `something that is not a pin has no fingerprint`() {
        assertEquals("", ServerCertificate.fingerprintOf(""))
        assertEquals("", ServerCertificate.fingerprintOf("not base64!"))
    }

    @Test
    fun `a certificate belongs to a host and a port, not to a folder`() {
        assertTrue(ServerCertificate.sameServer("https://nas.local/dav/", "https://NAS.local:443/other"))
        assertFalse(ServerCertificate.sameServer("https://nas.local/", "https://nas.local:8443/"))
        assertFalse(ServerCertificate.sameServer("https://nas.local/", "https://nas2.local/"))
        assertFalse(ServerCertificate.sameServer("https://nas.local/", "http://nas.local/"))
        assertFalse(ServerCertificate.sameServer("", "https://nas.local/"))
    }

    @Test
    fun `plain http is for the phone itself and a tailnet`() {
        assertTrue(WebDavSink.isPlainAllowed("http://127.0.0.1:8080/dav/"))
        assertTrue(WebDavSink.isPlainAllowed("http://localhost/dav/"))
        assertTrue(WebDavSink.isPlainAllowed("http://100.100.100.100:8080/x/"))
        assertFalse(WebDavSink.isPlainAllowed("http://192.168.1.10/dav/"))
        assertFalse(WebDavSink.isPlainAllowed("http://nas.local/dav/"))
    }

    private companion object {
        const val NOT_BEFORE = 1_797_169_949_000L
        const val NOT_AFTER = 2_112_529_949_000L

        val NAS_A = """
            -----BEGIN CERTIFICATE-----
            MIIBfzCCASSgAwIBAgIUblpYBr2gPJncWupzoAHGyDfaCjowCgYIKoZIzj0EAwIw
            JTENMAsGA1UECgwESG9tZTEUMBIGA1UEAwwLbmFzLWEubG9jYWwwHhcNMjYxMjEz
            MTM1MjI5WhcNMzYxMjEwMTM1MjI5WjAlMQ0wCwYDVQQKDARIb21lMRQwEgYDVQQD
            DAtuYXMtYS5sb2NhbDBZMBMGByqGSM49AgEGCCqGSM49AwEHA0IABPId+gcKntFt
            fdmNYwaGf5dbF8FnWwWtJyXb8ftWFFHW2Rvx095tlO3zD1XVkPRmKmctzO2iLWH7
            7/aDvg82vECjMjAwMB0GA1UdDgQWBBSO55RtLmnb5Ee/D3kV2A9GyRjwCjAPBgNV
            HRMBAf8EBTADAQH/MAoGCCqGSM49BAMCA0kAMEYCIQCSn8JfbI7cgebvZYqeM0v2
            a13TwUzf7qMNgi40shSFYQIhAK9ary81QMupbUZpCIcxOUT+8OpTgv89Kzxvy6n0
            3njA
            -----END CERTIFICATE-----
        """

        val NAS_B = """
            -----BEGIN CERTIFICATE-----
            MIIBfTCCASSgAwIBAgIUb8L1KZru1VgiXSEb4vTpjQzzWPYwCgYIKoZIzj0EAwIw
            JTENMAsGA1UECgwESG9tZTEUMBIGA1UEAwwLbmFzLWIubG9jYWwwHhcNMjYxMjEz
            MTM1MjI5WhcNMzYxMjEwMTM1MjI5WjAlMQ0wCwYDVQQKDARIb21lMRQwEgYDVQQD
            DAtuYXMtYi5sb2NhbDBZMBMGByqGSM49AgEGCCqGSM49AwEHA0IABENGoG2NwYtC
            6fCEy9L41pL47nOnhq0g4fOpPUA2c21XVxCfUBGCPbBXmRI8xTgzoDqtCt9WvIpe
            ++pwDrzblBqjMjAwMB0GA1UdDgQWBBS1d6JfdgO6iL34/ZEy0N62e5b/FTAPBgNV
            HRMBAf8EBTADAQH/MAoGCCqGSM49BAMCA0cAMEQCIEd3MAjXzLvBo1483rR9glPo
            Kttdx6yOLrvGkR5WJ0X4AiA0rF0oCbWXifBOTBPyrzJ7+3IadRkGwuj3B83pfW3a
            0Q==
            -----END CERTIFICATE-----
        """
    }
}
