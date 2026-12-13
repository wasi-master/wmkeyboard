package com.wasimaster.wmkeyboard.core.plugins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cookies an open plugin keeps for servers on the local network (#1838). */
class PluginCookieJarTest {

    /** 1 January 2027, in milliseconds. */
    private var time = 1_798_761_600_000L
    private val jar = PluginCookieJar { time }

    private val lamp = "http://192.168.1.20"

    private fun PluginCookieJar.accept(url: String, vararg lines: String) = accept(url, lines.toList())

    /** TP-Link's KLAP: the session set by the first handshake comes back with everything after it. */
    @Test
    fun `a session set by a handshake goes with the requests after it`() {
        jar.accept("$lamp/app/handshake1", "TP_SESSIONID=AB12CD;TIMEOUT=86400")
        assertEquals("TP_SESSIONID=AB12CD", jar.header("$lamp/app/handshake2"))
        assertEquals("TP_SESSIONID=AB12CD", jar.header("$lamp/app/request?seq=-1203"))
        // A new handshake, a new session.
        jar.accept("$lamp/app/handshake1", "TP_SESSIONID=EF34;TIMEOUT=86400")
        assertEquals("TP_SESSIONID=EF34", jar.header("$lamp/app/request?seq=1"))
    }

    @Test
    fun `only a server on the local network has cookies`() {
        for (url in listOf(
            "https://example.com/", "https://8.8.8.8/", "http://localhost/", "http://127.0.0.1/", "http://[::1]/",
            "http://[fd00::1]/", "ftp://192.168.1.20/", "not a url",
        )) {
            jar.accept(url, "a=1")
            assertNull(url, jar.header(url))
            assertFalse(url, jar.hides(url))
        }
        for (url in listOf("http://10.0.0.5/", "https://nas/", "http://lamp.local/", "http://NAS.lan:8080/x")) {
            jar.accept(url, "a=1")
            assertEquals(url, "a=1", jar.header(url))
            assertTrue(url, jar.hides(url))
        }
    }

    @Test
    fun `a cookie stays with the host and the port that set it`() {
        jar.accept("$lamp:8080/", "a=1")
        assertNull(jar.header("$lamp/"))
        assertNull(jar.header("http://192.168.1.21:8080/"))
        assertEquals("a=1", jar.header("$lamp:8080/"))
        // The usual port, written out or not, is one port.
        jar.accept("http://nas/", "b=2")
        assertEquals("b=2", jar.header("http://nas:80/"))
        assertEquals("b=2", jar.header("http://NAS./"))
        assertNull(jar.header("https://nas/"))
    }

    @Test
    fun `a path covers itself and what is under it`() {
        jar.accept("$lamp/login", "a=1; Path=/app")
        assertEquals("a=1", jar.header("$lamp/app"))
        assertEquals("a=1", jar.header("$lamp/app/x?y=/z"))
        assertNull(jar.header("$lamp/application"))
        assertNull(jar.header("$lamp/"))
        assertNull(jar.header(lamp))
    }

    @Test
    fun `with no path given a cookie covers the folder of its request`() {
        jar.accept("$lamp/a/b", "one=1", "two=2; Path=relative", "three=3; Path=")
        assertEquals("one=1; two=2; three=3", jar.header("$lamp/a/c"))
        assertNull(jar.header("$lamp/b"))
        jar.accept(lamp, "root=1")
        assertEquals("root=1", jar.header("$lamp/b"))
    }

    @Test
    fun `the more exact path is sent first`() {
        jar.accept("$lamp/", "a=outer; Path=/")
        jar.accept("$lamp/", "a=inner; Path=/x/y")
        jar.accept("$lamp/", "b=mid; Path=/x")
        assertEquals("a=inner; b=mid; a=outer", jar.header("$lamp/x/y/z"))
    }

    @Test
    fun `Max-Age ends a cookie and beats Expires`() {
        jar.accept("$lamp/", "a=1; Max-Age=60; Expires=Thu, 01 Jan 1970 00:00:00 GMT")
        time += 59_000
        assertEquals("a=1", jar.header("$lamp/"))
        time += 1_000
        assertNull(jar.header("$lamp/"))
        jar.accept("$lamp/", "b=1; Max-Age=99999999999999999999", "c=1; Max-Age=soon")
        time += 60_000
        assertEquals("b=1; c=1", jar.header("$lamp/"))
        jar.accept("$lamp/", "b=; Max-Age=0", "c=; Max-Age=-1")
        assertNull(jar.header("$lamp/"))
    }

    @Test
    fun `every form of Expires is read`() {
        jar.accept(
            "$lamp/",
            "a=1; Expires=Fri, 01 Jan 2027 01:00:00 GMT",
            "b=1; expires=Friday, 01-Jan-27 02:00:00 GMT",
            "c=1; Expires=Fri Jan  1 03:00:00 2027",
            "d=1; Expires=whenever",
        )
        assertEquals("a=1; b=1; c=1; d=1", jar.header("$lamp/"))
        time += HOUR
        assertEquals("b=1; c=1; d=1", jar.header("$lamp/"))
        time += HOUR
        assertEquals("c=1; d=1", jar.header("$lamp/"))
        time += HOUR
        assertEquals("d=1", jar.header("$lamp/"))
        jar.accept("$lamp/", "d=1; Expires=Thu, 01 Jan 1970 00:00:00 GMT")
        assertNull(jar.header("$lamp/"))
    }

    @Test
    fun `a Secure cookie stays on https`() {
        jar.accept("https://nas:8443/", "a=1; Secure")
        assertEquals("a=1", jar.header("https://nas:8443/"))
        assertNull(jar.header("http://nas:8443/"))
        // Nor can one arrive over http.
        jar.accept("$lamp/", "b=1; Secure")
        assertNull(jar.header("$lamp/"))
    }

    @Test
    fun `a Domain never spreads a cookie`() {
        jar.accept("http://tv.home.lan/", "a=1; Domain=home.lan", "b=1; Domain=.tv.home.lan", "c=1; Domain=example.com")
        assertEquals("a=1; b=1", jar.header("http://tv.home.lan/"))
        assertNull(jar.header("http://home.lan/"))
        assertNull(jar.header("http://nas.home.lan/"))
    }

    @Test
    fun `what a header cannot hold is not kept`() {
        jar.accept(
            "$lamp/",
            "no equals sign", "=nameless", "a b=1", "c=é", "d=1\r\nHost: evil", "e=${"x".repeat(PluginCookieJar.MAX_COOKIE)}",
            "ok=\"quoted = fine\"",
        )
        assertEquals("ok=\"quoted = fine\"", jar.header("$lamp/"))
    }

    @Test
    fun `the jar holds so many cookies and so much text, and the oldest go`() {
        repeat(PluginCookieJar.MAX_COOKIES + 2) { jar.accept("$lamp/", "c$it=1") }
        val kept = jar.header("$lamp/").orEmpty().split("; ")
        assertEquals(PluginCookieJar.MAX_COOKIES, kept.size)
        assertEquals("c2=1", kept.first())

        val big = "x".repeat(4000)
        repeat(6) { jar.accept("$lamp/", "big$it=$big") }
        val header = jar.header("$lamp/").orEmpty()
        assertTrue(header.length <= PluginCookieJar.MAX_TOTAL + PluginCookieJar.MAX_COOKIES * 3)
        assertFalse("big0=" in header)
        assertTrue("big5=" in header)
    }

    @Test
    fun `a redirect to another host empties the jar`() {
        jar.accept("$lamp/", "a=1")
        jar.accept("http://nas/", "b=1")
        jar.redirected("$lamp/", "$lamp/home")
        jar.redirected("$lamp/", "$lamp:8080/home")
        assertEquals("a=1", jar.header("$lamp/"))
        jar.redirected("$lamp/", "https://example.com/")
        assertNull(jar.header("$lamp/"))
        assertNull(jar.header("http://nas/"))
    }

    @Test
    fun `a closed jar stays empty`() {
        jar.accept("$lamp/", "a=1")
        jar.close()
        assertNull(jar.header("$lamp/"))
        jar.accept("$lamp/", "a=2")
        assertNull(jar.header("$lamp/"))
    }

    /** One jar for each session, handed to the service with the call and emptied with the session. */
    @Test
    fun `each session has a jar of its own that goes with it`() {
        val jars = HashMap<Long, PluginCookieJar>()
        val plugin = InstalledPlugin(
            id = "com.example.lamp",
            name = "Lamp",
            version = "1",
            apiVersion = 5,
            permissions = listOf("haptic"),
            language = PluginManifestCodec.LANGUAGE_PYTHON,
        )
        val handles = listOf(4301L, 4302L)
        try {
            for (handle in handles) {
                val services = object : PluginServices {
                    override fun call(call: PluginCall): kotlinx.serialization.json.JsonElement {
                        jars[handle] = call.cookies
                        return kotlinx.serialization.json.JsonNull
                    }
                }
                PluginHost.bind(handle, PluginHost.Binding(plugin, null, services, "panel") {})
                PluginHost.call(handle, "test.op", "{}")
            }
            val (first, second) = handles.map { jars.getValue(it) }
            first.accept("$lamp/", "a=1")
            assertNotNull(first.header("$lamp/"))
            assertNull(second.header("$lamp/"))
            PluginHost.unbind(handles.first())
            assertNull(first.header("$lamp/"))
        } finally {
            handles.forEach(PluginHost::unbind)
        }
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}
