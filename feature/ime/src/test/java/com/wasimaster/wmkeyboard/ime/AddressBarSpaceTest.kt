package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where a pick's space waits for the next key (#679): a browser's address bar, and only with the switch on. */
class AddressBarSpaceTest {

    @Test
    fun `only an address bar with the switch on holds the space back`() {
        assertTrue(pickSpaceWaitsInAddressBar(FieldKind.URI, secureField = false, on = true))
        assertFalse(pickSpaceWaitsInAddressBar(FieldKind.URI, secureField = false, on = false))
        for (kind in FieldKind.entries.filter { it != FieldKind.URI }) {
            assertFalse(kind.name, pickSpaceWaitsInAddressBar(kind, secureField = false, on = true))
        }
    }

    @Test
    fun `never in a password box`() {
        assertFalse(pickSpaceWaitsInAddressBar(FieldKind.URI, secureField = true, on = true))
    }

    @Test
    fun `off by default`() {
        assertFalse(KeyboardUiState().copy(fieldKind = FieldKind.URI).pickSpaceWaitsHere())
        assertFalse(KeyboardUiState().copy(fieldKind = FieldKind.TEXT).spaceWaitsHere())
    }

    @Test
    fun `waiting for the next key everywhere covers text fields and address bars only`() {
        // #1682: FUTO's delayed space, for picks and glides alike.
        assertTrue(spaceWaitsForNextKey(FieldKind.TEXT, secureField = false, on = true))
        assertTrue(spaceWaitsForNextKey(FieldKind.URI, secureField = false, on = true))
        assertFalse(spaceWaitsForNextKey(FieldKind.TEXT, secureField = false, on = false))
        assertFalse(spaceWaitsForNextKey(FieldKind.TEXT, secureField = true, on = true))
        for (kind in FieldKind.entries.filter { it != FieldKind.TEXT && it != FieldKind.URI }) {
            assertFalse(kind.name, spaceWaitsForNextKey(kind, secureField = false, on = true))
        }
    }

    @Test
    fun `a full stop joins only a bar of plain spaced words`() {
        assertEquals("chromewebstore", addressWordsJoined("chrome web store"))
        assertEquals("wmkeyboard", addressWordsJoined("wm keyboard "))
        assertEquals("my-site2", addressWordsJoined("my-site 2"))
        assertNull(addressWordsJoined("chrome"))
        assertNull(addressWordsJoined("what is a.b"))
        assertNull(addressWordsJoined("chrome  web"))
        assertNull(addressWordsJoined("is it, now"))
    }
}
