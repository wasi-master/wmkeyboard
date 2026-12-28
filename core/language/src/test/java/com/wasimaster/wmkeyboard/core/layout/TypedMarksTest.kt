package com.wasimaster.wmkeyboard.core.layout

import com.wasimaster.wmkeyboard.core.script.ScriptId
import com.wasimaster.wmkeyboard.core.script.ScriptRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A mark typed into the layout editor is the mark the key keeps (issue #1934). */
class TypedMarksTest {

    private val devanagari = ScriptRegistry[ScriptId.DEVANAGARI]
    private val latin = ScriptRegistry[ScriptId.LATIN]

    private fun typed(key: Key, label: String, lettersPage: Boolean = true) =
        key.copy(label = label).asTypedOver(key, devanagari, lettersPage)

    @Test
    fun `a full stop typed on a danda layout is kept`() {
        val slot = Key(".", role = KeyRole.Period)
        val cleared = typed(slot, "")
        assertEquals(KeyRole.Period, cleared.role)
        assertEquals(KeyRole.Plain, typed(cleared, ".").role)
    }

    @Test
    fun `another character over it takes the tag off`() {
        val kept = Key(".", role = KeyRole.Plain)
        assertNull(typed(kept, "क").role)
        // Not a tag the mark asked for.
        assertEquals(KeyRole.Plain, typed(Key("x", role = KeyRole.Plain), "y").role)
    }

    @Test
    fun `nothing is tagged where nothing is replaced`() {
        assertNull(typed(Key(""), ".", lettersPage = false).role)
        assertNull(Key(".").asTypedOver(Key(""), latin, lettersPage = true).role)
        // The same text typed again changes nothing.
        assertEquals(KeyRole.Period, typed(Key(".", role = KeyRole.Period), ".").role)
    }
}
