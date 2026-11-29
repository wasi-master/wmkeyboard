package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** What a tap on About's version row copies (#1600). */
class VersionDetailsTest {

    private fun details(channel: String = "", commit: String = "", date: String = "") = versionDetails(
        version = "0.6.8rc1",
        code = 46,
        edition = "Standard",
        buildType = "release",
        channel = channel,
        commit = commit,
        commitDate = date,
    )

    @Test
    fun `everything the row shows is copied`() {
        assertEquals(
            "WM Keyboard 0.6.8rc1\nStandard build (release · F-Droid), code 46\nCommit ca9cd11053 · 2026-11-14",
            details(channel = " · F-Droid", commit = "ca9cd11053", date = "2026-11-14"),
        )
    }

    @Test
    fun `a build made without git has no commit line`() {
        assertEquals("WM Keyboard 0.6.8rc1\nStandard build (release), code 46", details(date = "2026-11-14"))
    }

    @Test
    fun `a commit without a date stands alone`() {
        assertEquals(
            "WM Keyboard 0.6.8rc1\nStandard build (release), code 46\nCommit ca9cd11053",
            details(commit = "ca9cd11053"),
        )
    }
}
