package com.wasimaster.wmkeyboard.core.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What a row shows when Android turns a Shizuku or root grant down (#1628). */
class ShellRefusalTest {

    @Test
    fun `the exception's words are kept and its trace is not`() {
        val output = """

            Exception occurred while executing 'grant':
            java.lang.SecurityException: grantRuntimePermission: Neither user 2000 nor current process has android.permission.GRANT_RUNTIME_PERMISSIONS.
            	at android.app.ContextImpl.enforce(ContextImpl.java:2407)
            	at com.android.server.pm.permission.PermissionService.grant(PermissionService.kt:840)
        """.trimIndent()
        assertEquals(
            "grantRuntimePermission: Neither user 2000 nor current process has android.permission.GRANT_RUNTIME_PERMISSIONS.",
            ShellGrants.refusalIn(output),
        )
    }

    @Test
    fun `a plain error is its first line`() {
        assertEquals("Error: package not found", ShellGrants.refusalIn("Error: package not found\nFailure [package not found]\n"))
    }

    @Test
    fun `silence is no reason, and a long one is cut`() {
        assertNull(ShellGrants.refusalIn(" \n\n"))
        assertEquals(200, ShellGrants.refusalIn("x".repeat(900))?.length)
    }
}
