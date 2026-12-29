package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.icons.IconSlots
import com.wasimaster.wmkeyboard.core.layout.BuiltInLayouts
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.LayerSpec
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.compile
import com.wasimaster.wmkeyboard.core.layout.withLettersSwappedFor
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.ime.EnterAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue #1430: the layout editor's preview draws any Enter key, whatever the kind of field. */
class EditorBoardViewTest {

    private val spec = BuiltInLayouts.QWERTY

    private fun board(preview: EditorPreviewAs, settings: KeyboardSettings = KeyboardSettings()) =
        editorBoardView(settings, spec, LayoutLayer.LETTERS, spec.compile(LayoutLayer.LETTERS), preview)

    private fun EditorBoardView.enterKey(): Key = rows.flatten().first { it.action == KeyAction.Enter }

    private fun EditorBoardView.otherKeys(): List<Key> = rows.flatten().filter { it.action != KeyAction.Enter }

    @Test
    fun `an ordinary field draws the return arrow alone`() {
        val view = board(EditorPreviewAs())
        assertEquals(EditorEnterFace.Plain, view.enter)
        assertFalse(view.enterAdds)
    }

    @Test
    fun `a web address field is Go until another enter key is picked`() {
        val web = EditorPreviewAs(EditorPreviewField.WEB_ADDRESS)
        assertEquals(IconSlots.KEY_ENTER_GO, board(web).enter.slot)
        assertEquals(IconSlots.KEY_ENTER_SEARCH, board(web.copy(enter = EnterAction.SEARCH)).enter.slot)
        assertEquals(IconSlots.KEY_ENTER, board(web.copy(enter = EnterAction.DEFAULT)).enter.slot)
    }

    @Test
    fun `every enter key draws a face of its own`() {
        val faces = EnterAction.entries.map { board(EditorPreviewAs(enter = it)).enter }
        assertEquals(EnterAction.entries.size, faces.toSet().size)
        for ((action, face) in EnterAction.entries.zip(faces)) {
            assertEquals(action.name, action == EnterAction.CUSTOM, face.appWord)
        }
    }

    @Test
    fun `an enter key that does something shows the line break in its corner`() {
        val settings = KeyboardSettings().let {
            it.copy(layoutBehavior = it.layoutBehavior.copy(shiftEnterNewline = true, enterAlwaysNewline = false))
        }
        assertEquals(IconSlots.KEY_ENTER, board(EditorPreviewAs(enter = EnterAction.SEND), settings).enter.hint)
        assertNull(board(EditorPreviewAs(enter = EnterAction.DEFAULT), settings).enter.hint)
    }

    @Test
    fun `an enter key set to always type a new line keeps its arrow`() {
        val settings = KeyboardSettings().let {
            it.copy(layoutBehavior = it.layoutBehavior.copy(enterAlwaysNewline = true))
        }
        val face = board(EditorPreviewAs(enter = EnterAction.SEND), settings).enter
        assertEquals(IconSlots.KEY_ENTER, face.slot)
        assertEquals(IconSlots.KEY_ENTER_SEND, face.hint)
    }

    @Test
    fun `picking an enter key changes no other key`() {
        for (field in EditorPreviewField.entries) {
            val plain = board(EditorPreviewAs(field, EnterAction.DEFAULT)).otherKeys()
            for (enter in EnterAction.entries) {
                assertEquals("$field $enter", plain, board(EditorPreviewAs(field, enter)).otherKeys())
            }
        }
    }

    @Test
    fun `a layout with a digit row of its own shows no number row on any tab`() {
        val letters = spec.layers.getValue(LayoutLayer.LETTERS.key)
        val digits = "1234567890".map { Key(it.toString()) }
        val led = LayerSpec(listOf(digits) + letters.rows)
        val own = spec.copy(id = "own", layers = spec.layers + (LayoutLayer.LETTERS.key to led))
        fun tab(of: LayoutLayer, layout: LayoutSpec, page: String? = null) =
            editorBoardView(KeyboardSettings(), layout, of, layout.compile(of), EditorPreviewAs(), page)

        assertTrue(tab(LayoutLayer.LETTERS, spec).numberRowShown)
        assertTrue(tab(LayoutLayer.SYMBOLS, spec).fillRowShown)

        assertFalse(tab(LayoutLayer.LETTERS, own).numberRowShown)
        // Held back, not switched off: the editor still offers to write one.
        assertTrue(tab(LayoutLayer.LETTERS, own).numberRowHeldBack)
        assertFalse(tab(LayoutLayer.LETTERS, spec).numberRowHeldBack)
        val symbols = tab(LayoutLayer.SYMBOLS, own)
        assertFalse(symbols.numberRowShown)
        assertFalse(symbols.fillRowShown)
        assertEquals("1", symbols.rows.first().first().label)

        // A further page is edited in the letters' place, and goes by the letters.
        val paged = own.copy(layers = own.layers + ("page2" to letters))
        assertFalse(tab(LayoutLayer.LETTERS, paged.withLettersSwappedFor("page2"), page = "page2").numberRowShown)
    }

    @Test
    fun `the popup an enter key adds to is only shown`() {
        val plain = board(EditorPreviewAs())
        assertTrue(plain.enterKey().actionAlternates.none { it.action == KeyAction.Newline })
        assertFalse(plain.previewsPopupOf(plain.enterKey()))

        val send = board(EditorPreviewAs(enter = EnterAction.SEND))
        assertTrue(send.enterKey().actionAlternates.any { it.action == KeyAction.Newline })
        assertTrue(send.previewsPopupOf(send.enterKey()))
        // The rest of the layout can still be edited.
        for (key in send.otherKeys()) assertFalse(key.label, send.previewsPopupOf(key))
        assertFalse(null.previewsPopupOf(send.enterKey()))
    }
}
