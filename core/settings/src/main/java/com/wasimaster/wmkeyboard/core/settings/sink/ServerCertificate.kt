package com.wasimaster.wmkeyboard.core.settings.sink

import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import kotlin.io.encoding.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/**
 * The certificate a WebDAV server answered with when the phone would not
 * accept it: what the user is shown before they trust it for that one place
 * (#1834). Most servers people run at home made their own certificate, so no
 * authority vouches for it and Android refuses it, rightly: nothing tells it
 * apart from one made by somebody in the middle. Its fingerprint does, and
 * only the owner of the server can compare that.
 */
class ServerCertificate(
    /** The address it was shown for, with the port where that is not 443. */
    val host: String,
    /** [CertPin.of], as [com.wasimaster.wmkeyboard.core.settings.BackupLocation.webDavCertPin] keeps it. */
    val pin: String,
    /** The name the certificate gives itself. */
    val subject: String,
    /** Who signed it. The same as [subject] for one the server made itself. */
    val issuer: String,
    val notBeforeMs: Long,
    val notAfterMs: Long,
) {

    /** [pin] as servers and browsers print it, for comparing the two. */
    val fingerprint: String get() = fingerprintOf(pin)

    /** Whether [nowMs] is outside the dates on the certificate. */
    fun outOfDate(nowMs: Long): Boolean = nowMs !in notBeforeMs..notAfterMs

    companion object {

        fun of(host: String, certificate: X509Certificate): ServerCertificate = ServerCertificate(
            host = host,
            pin = CertPin.of(certificate),
            subject = commonName(certificate.subjectX500Principal.name),
            issuer = commonName(certificate.issuerX500Principal.name),
            notBeforeMs = certificate.notBefore.time,
            notAfterMs = certificate.notAfter.time,
        )

        /** A stored pin as `AB:CD:…`, the SHA-256 fingerprint. Empty for something that is not a pin. */
        fun fingerprintOf(pin: String): String =
            runCatching { Base64.decode(pin) }.getOrDefault(ByteArray(0))
                .joinToString(":") { "%02X".format(java.util.Locale.ROOT, it.toInt() and BYTE) }

        /** The `CN=` of a distinguished name, or the whole of one that has none. */
        internal fun commonName(name: String): String =
            COMMON_NAME.find(name)?.groupValues?.get(1)?.replace("\\", "")?.ifBlank { null } ?: name

        /**
         * Whether two addresses are the same server: what a trusted
         * certificate belongs to. A different folder on it is, a different
         * host or port is not.
         */
        fun sameServer(one: String, other: String): Boolean {
            val a = one.trim().toHttpUrlOrNull() ?: return false
            val b = other.trim().toHttpUrlOrNull() ?: return false
            return a.scheme == b.scheme && a.host == b.host && a.port == b.port
        }

        /**
         * Asks the server at [url] for its certificate and nothing else. The
         * connection is dropped as soon as the certificate is in, before any
         * request, so no address, user name or password is sent to a server
         * nobody has vouched for yet. Null when nothing answered over TLS.
         */
        suspend fun ask(url: String): ServerCertificate? = withContext(Dispatchers.IO) {
            val address = url.trim().toHttpUrlOrNull()?.takeIf { it.isHttps } ?: return@withContext null
            val look = LookingTrustManager()
            val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(look), null) }
            val client = BackupHttp.client(followRedirects = false).newBuilder()
                .sslSocketFactory(tls.socketFactory, look)
                .build()
            val root = HttpUrl.Builder().scheme("https").host(address.host).port(address.port).build()
            runCatching { client.newCall(Request.Builder().url(root).head().build()).execute().close() }
            val host = if (address.port == HTTPS_PORT) address.host else "${address.host}:${address.port}"
            look.seen?.let { of(host, it) }
        }

        private const val BYTE = 0xFF
        private const val HTTPS_PORT = 443
        private val COMMON_NAME = Regex("""(?:^|,)CN=((?:\\.|[^,\\])*)""", RegexOption.IGNORE_CASE)
    }
}

/** Remembers the certificate it is shown and refuses every one, so no connection ever opens through it. */
private class LookingTrustManager : X509TrustManager {

    @Volatile
    var seen: X509Certificate? = null
        private set

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        seen = chain?.firstOrNull()
        throw CertificateException("only looking")
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) =
        throw CertificateException("not a server")

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
