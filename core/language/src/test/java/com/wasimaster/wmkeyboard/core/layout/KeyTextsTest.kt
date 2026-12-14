package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** A key's texts that carry a label of their own (#1609): read, written and followed. */
class KeyTextsTest {

    private fun layout(key: String) = LayoutCodec.decode(
        """{"id":"x","name":"X","langId":"ur","layers":{"letters":{"rows":[[$key]]}}}""",
    )

    private fun key(json: String): Key = layout(json)!!.layer(LayoutLayer.LETTERS)!!.rows[0][0]

    private fun reencoded(key: Key): Key {
        val spec = LayoutSpec(id = "x", name = "X", langId = "ur", layers = mapOf("letters" to LayerSpec(listOf(listOf(key)))))
        val edited = LayoutCodec.decode(LayoutCodec.encodeForEditing(spec))!!
        val stored = LayoutCodec.decode(LayoutCodec.encode(spec))!!
        assertEquals(edited, stored)
        return edited.layer(LayoutLayer.LETTERS)!!.rows[0][0]
    }

    @Test
    fun `strings and labelled entries mix in longPress`() {
        val key = key("""{"label":"ه","longPress":[{"label":"‍ہ","text":"ہ"},{"label":"LRI","text":"⁦"},"ە"]}""")
        assertEquals(listOf("ہ", "⁦", "ە"), key.longPress)
        assertEquals("‍ہ", key.labelOf("ہ"))
        assertEquals("LRI", key.labelOf("⁦"))
        assertNull(key.labelOf("ە"))
        assertEquals(key, reencoded(key))
    }

    @Test
    fun `flick arms and their shift forms carry labels too`() {
        val key = key(
            """{"label":"a","flick":{"up":{"label":"PDI","text":"⁩"},"left":"x"},"flickShift":{"left":{"label":"ex","text":"X"}}}""",
        )
        assertEquals(mapOf(FlickDirection.UP to "⁩", FlickDirection.LEFT to "x"), key.flick)
        assertEquals(mapOf(FlickDirection.LEFT to "X"), key.flickShift)
        assertEquals("PDI", key.labelOf("⁩"))
        assertEquals("ex", key.labelOf("X"))
        assertEquals(key, reencoded(key))
    }

    @Test
    fun `the popup for Shift takes labels as the other one does`() {
        val key = key("""{"label":"a","longPress":["b"],"shiftLongPress":["c",{"label":"sea","text":"d"}]}""")
        assertEquals(listOf("b"), key.longPress)
        assertEquals(listOf("c", "d"), key.shiftLongPress)
        assertEquals("sea", key.labelOf("d"))
        assertEquals(key, reencoded(key))
    }

    @Test
    fun `half an object stands for both halves`() {
        val key = key("""{"label":"a","longPress":[{"label":"b"},{"text":"c"},{"label":null,"text":"d"}]}""")
        assertEquals(listOf("b", "c", "d"), key.longPress)
        assertEquals(emptyMap<String, String>(), key.textLabels)
    }

    @Test
    fun `plain strings are written as plain strings`() {
        val plain = Key("a", longPress = listOf("b"), flick = mapOf(FlickDirection.UP to "c"))
        val spec = LayoutSpec(id = "x", name = "X", layers = mapOf("letters" to LayerSpec(listOf(listOf(plain)))))
        val text = LayoutCodec.encode(spec)
        assertEquals(true, """"longPress":["b"]""" in text && """"flick":{"up":"c"}""" in text)
        assertEquals(false, "textLabels" in text)
    }

    @Test
    fun `only the texts with a label are written as objects`() {
        val key = Key("a", longPress = listOf("b", "c")).withTextLabel("c", "sea")
        val spec = LayoutSpec(id = "x", name = "X", layers = mapOf("letters" to LayerSpec(listOf(listOf(key)))))
        assertEquals(true, """"longPress":["b",{"label":"sea","text":"c"}]""" in LayoutCodec.encode(spec))
    }

    @Test
    fun `a value that is neither still fails the file`() {
        assertNull(layout("""{"label":"a","longPress":[1]}"""))
        assertNull(layout("""{"label":"a","longPress":[null]}"""))
        assertNull(layout("""{"label":"a","longPress":[{"label":1}]}"""))
        assertNotNull(layout("""{"label":"a","longPress":null}"""))
    }

    @Test
    fun `labels survive a key on the clipboard`() {
        val key = Key("a", longPress = listOf("b")).withTextLabel("b", "bee")
        assertEquals(listOf(key), KeyFile.decode(KeyFile.encode(listOf(key), 1)))
    }

    @Test
    fun `a label that says nothing new is no label`() {
        val key = Key("a", longPress = listOf("b"))
        assertSame(key, key.withTextLabel("b", "b"))
        assertSame(key, key.withTextLabel("b", " "))
        assertEquals(key, key.withTextLabel("b", "bee").withTextLabel("b", null))
    }

    @Test
    fun `shift types shiftText and draws shiftLabel`() {
        val both = key("""{"label":"ة","shiftLabel":"‍ۃ","shiftText":"ۃ"}""")
        assertEquals("ۃ", both.shiftTyped)
        assertEquals("‍ۃ", both.shiftDrawn)
        val label = Key("a", shiftLabel = "b")
        assertEquals("b" to "b", label.shiftTyped to label.shiftDrawn)
        val text = Key("a", shiftText = "b")
        assertEquals("b" to "b", text.shiftTyped to text.shiftDrawn)
    }

    @Test
    fun `a flick does not type the tap's shift text`() {
        val key = Key("a", shiftLabel = "A", shiftText = "Ä", flick = mapOf(FlickDirection.UP to "b"))
        assertNull(key.flickKey(FlickDirection.UP)!!.shiftTyped)
        assertNull(key.copy(multitap = listOf("c")).multitapKey(1).shiftTyped)
    }

    @Test
    fun `invisible characters have names`() {
        assertEquals(
            listOf("LRI", "RLI", "FSI", "PDI", "ZWJ", "ZWNJ", "LRM", "RLM", "VS16", "VS17"),
            listOf("⁦", "⁧", "⁨", "⁩", "‍", "‌", "‎", "‏", "️", "󠄀")
                .map(::invisibleCharacterName),
        )
        assertNull(invisibleCharacterName("a"))
        assertNull(invisibleCharacterName(""))
        assertNull(invisibleCharacterName("⁦a"))
        assertNull(invisibleCharacterName(" "))
        assertEquals("␣", blankCharacterName(" "))
        assertEquals("NBSP", blankCharacterName(" "))
    }
}
