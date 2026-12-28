package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.security.MessageDigest
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The two root certificates the app brings along for Android 7.0, and the
 * platform defaults its network security config has to repeat. A wrong byte
 * in a certificate, or a default left out, builds and installs without a
 * word.
 */
class NetworkSecurityConfigTest {

    private val config: Element by lazy {
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/xml/network_security_config.xml")).documentElement
    }

    private fun elements(tag: String): List<Element> {
        val found = config.getElementsByTagName(tag)
        return (0 until found.length).map { found.item(it) as Element }
    }

    /** SHA-256 of a DER file is the certificate's fingerprint. */
    private fun fingerprint(name: String): String =
        MessageDigest.getInstance("SHA-256").digest(File("src/main/res/raw/$name.der").readBytes())
            .joinToString("") { "%02x".format(it) }

    @Test
    fun `the manifest points at the config`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("""android:networkSecurityConfig="@xml/network_security_config""""))
    }

    @Test
    fun `the bundled roots are the ones Let's Encrypt published`() {
        assertEquals("96bcec06264976f37460779acf28c5a7cfe8a3c0aae11a8ffcee05c0bddf08c6", fingerprint("isrg_root_x1"))
        assertEquals("69729b8e15a86efc177a57afb7171dfc64add28c2fca8cf1507e34453ccb1470", fingerprint("isrg_root_x2"))
    }

    @Test
    fun `it trusts the system's roots and those two, and none the user added`() {
        assertEquals(
            listOf("system", "@raw/isrg_root_x1", "@raw/isrg_root_x2"),
            elements("certificates").map { it.getAttribute("src") },
        )
    }

    @Test
    fun `plain http to a server at home still works`() {
        assertEquals("true", elements("base-config").single().getAttribute("cleartextTrafficPermitted"))
    }

    @Test
    fun `no host has rules of its own`() {
        assertFalse(elements("domain-config").isNotEmpty())
    }
}
