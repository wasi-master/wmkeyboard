package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomButtonsTest {

    private val shortcut = CustomButton(
        id = "c1",
        kind = CustomButtonKind.SHORTCUT,
        target = "intent:#Intent;component=org.example/.Incognito;end",
        label = "Incognito",
        packageName = "org.example",
    )
    private val numberRow = CustomButton("c2", CustomButtonKind.SETTING, CustomToggle.NUMBER_ROW.name, onToolbar = false)
    private val favourites = CustomButton("c3", CustomButtonKind.PAGE, CustomPage.FAVOURITES.name)
    private val weather = CustomButton("c5", CustomButtonKind.PLUGIN, "com.example.weather")
    private val address = CustomButton("c6", CustomButtonKind.TEXT, "  12 Long Lane\nDhaka 1205 ", label = "Home")

    @Test
    fun `round trips through the stored form`() {
        val list = listOf(shortcut, numberRow, favourites, weather, address)
        assertEquals(list, decodeCustomButtons(encodeCustomButtons(list)))
        // A text button's spaces and line break are part of what it types.
        assertEquals("  12 Long Lane\nDhaka 1205 ", decodeCustomButtons(encodeCustomButtons(list)).last().target)
        // A plugin tile still decodes, to be migrated; it no longer draws.
        assertEquals(false, weather.usable)
    }

    @Test
    fun `a picked icon is a glyph, an own picture or a pack's, and nothing else`() {
        val kept = listOf("b:Star", "u:0123456789abcdef", "s:com.donnnno.arcticons/mail")
        for (icon in kept) {
            assertEquals(icon, decodeCustomButtons(encodeCustomButtons(listOf(shortcut.copy(icon = icon)))).single().icon)
        }
        // A pack's slot and a tool's second look mean nothing on a button.
        for (icon in listOf("p:pack", "v:text", "https://example.org/a.png")) {
            assertEquals("", decodeCustomButtons(encodeCustomButtons(listOf(shortcut.copy(icon = icon)))).single().icon)
        }
    }

    @Test
    fun `empty encodes as nothing and garbage decodes as nothing`() {
        assertNull(encodeCustomButtons(emptyList()))
        assertEquals(emptyList<CustomButton>(), decodeCustomButtons("not json"))
        assertEquals(emptyList<CustomButton>(), decodeCustomButtons("""[{"id":"c1","kind":"WHAT","target":"x"}]"""))
    }

    @Test
    fun `duplicate ids and blank targets are dropped`() {
        val list = listOf(shortcut, shortcut.copy(label = "again"), numberRow.copy(id = "c9", target = ""))
        assertEquals(listOf(shortcut), list.normalizedCustomButtons())
    }

    @Test
    fun `a text button keeps a text of spaces and cuts a long one`() {
        val spaces = address.copy(target = "   ")
        val long = address.copy(id = "c7", target = "x".repeat(CUSTOM_BUTTON_TEXT_MAX + 5))
        val empty = address.copy(id = "c8", target = "")
        val kept = listOf(spaces, long, empty).normalizedCustomButtons()
        assertEquals(listOf("c6", "c7"), kept.map { it.id })
        assertEquals("   ", kept[0].target)
        assertEquals(CUSTOM_BUTTON_TEXT_MAX, kept[1].target.length)
    }

    @Test
    fun `only buttons this build can run are live tools`() {
        val gone = CustomButton("c4", CustomButtonKind.SETTING, "NO_SUCH_SETTING")
        val list = listOf(shortcut, numberRow, favourites, gone, weather)
        assertEquals(setOf("c1", "c2", "c3"), list.liveCustomToolIds())
    }

    @Test
    fun `a button for another keyboard keeps its id and is a live tool`() {
        val voice = CustomButton("c9", CustomButtonKind.KEYBOARD, "com.example.voice/.VoiceService", label = "Voice keyboard")
        assertEquals(listOf(voice), decodeCustomButtons(encodeCustomButtons(listOf(voice))))
        assertEquals(setOf("c9"), listOf(voice).liveCustomToolIds())
        assertEquals(emptyList<CustomButton>(), listOf(voice.copy(target = " ")).normalizedCustomButtons())
    }

    @Test
    fun `next id fills the first gap`() {
        assertEquals("c4", listOf(shortcut, numberRow, favourites).nextCustomButtonId())
        assertEquals("c1", listOf(numberRow).nextCustomButtonId())
    }

    @Test
    fun `the floating button names a custom button by its id`() {
        val action = FloatingAction.Custom("c2")
        assertEquals("custom:c2", action.token)
        assertEquals(action, FloatingAction.parse(action.token))
        assertNull(FloatingAction.parse("custom:"))
        assertNull(FloatingAction.parse("custom:a,b"))
        assertTrue(action in FloatingAction.parseMenu("keyboard,custom:c2"))
    }

    @Test
    fun `a switch reads its setting`() {
        val on = KeyboardSettings(numberRow = true)
        assertTrue(CustomToggle.NUMBER_ROW.isOn(on))
        assertEquals(false, CustomToggle.NUMBER_ROW.isOn(on.copy(numberRow = false)))
    }

    @Test
    fun `Plain letters is a switch, off by default`() {
        val off = KeyboardSettings()
        assertEquals(false, CustomToggle.PLAIN_LETTERS.isOn(off))
        assertTrue(CustomToggle.PLAIN_LETTERS.isOn(off.copy(clipboard = off.clipboard.copy(plainLetters = true))))
        assertEquals(emptySet<Any>(), off.clipboard.copyTidy)
    }

    @Test
    fun `a shell screen target names only a plain component`() {
        assertEquals("com.example.app" to "com.example.app.Hidden\$Inner", shellActivityOf("am:com.example.app/com.example.app.Hidden\$Inner"))
        assertEquals("com.example.app" to "com.example.app.Main", shellActivityOf("am:com.example.app/.Main"))
        assertEquals("am:a.b/a.b.C", shellActivityTarget("a.b", "a.b.C"))
        assertNull(shellActivityOf("intent:#Intent;end"))
        assertNull(shellActivityOf("am:com.example.app"))
        assertNull(shellActivityOf("am:com.example.app/a.B; reboot"))
        assertNull(shellActivityOf("am:com.example.app/a.B' -e"))
        assertNull(shellActivityOf("am:com.example.app/\$x"))
        assertNull(shellActivityOf("am:nodots/a.B"))
    }
}
