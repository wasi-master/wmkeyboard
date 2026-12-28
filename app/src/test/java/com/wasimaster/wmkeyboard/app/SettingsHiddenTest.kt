package com.wasimaster.wmkeyboard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The hidden-settings store (prototype #hide, see SettingsHidden.kt): it holds
 * only the rows the user hid, so hiding and showing are add and remove, and a
 * row no entry names is never hidden.
 */
class SettingsHiddenTest {

    private fun link(name: String) = "wmkeyboard://setting/$name"

    @Test
    fun hidingAddsTheRowAndContainsSeesIt() {
        var stored = emptyList<SettingsFavourite>()
        SettingsHiddenState(stored) { stored = it }.also {
            assertFalse(it.contains(link("foo")))
            it.hide(SettingsFavourite(link("foo"), "Foo"))
        }
        val reloaded = SettingsHiddenState(stored) {}
        assertTrue(reloaded.contains(link("foo")))
        assertEquals(1, reloaded.items.size)
    }

    @Test
    fun hidingTheSameRowTwiceKeepsOneCopy() {
        var stored = emptyList<SettingsFavourite>()
        val item = SettingsFavourite(link("foo"), "Foo")
        SettingsHiddenState(stored) { stored = it }.hide(item)
        SettingsHiddenState(stored) { stored = it }.hide(item)
        assertEquals(1, SettingsHiddenState(stored) {}.items.size)
    }

    @Test
    fun showingBringsTheRowBack() {
        var stored = listOf(SettingsFavourite(link("foo"), "Foo"))
        SettingsHiddenState(stored) { stored = it }.show(link("foo"))
        val reloaded = SettingsHiddenState(stored) {}
        assertFalse(reloaded.contains(link("foo")))
        assertTrue(reloaded.items.isEmpty())
    }

    @Test
    fun aRowNeverHiddenIsShown() {
        // The store holds only what the user hid, so a setting a later version
        // adds — one no entry names — is not hidden, which is the whole point.
        val state = SettingsHiddenState(listOf(SettingsFavourite(link("old"), "Old"))) {}
        assertFalse(state.contains(link("brand_new_in_next_version")))
    }

    @Test
    fun theStoredFormRoundTrips() {
        val items = listOf(
            SettingsFavourite("wmkeyboard://screen/typing?setting=foo", "Foo", listOf("Typing", "Corrections")),
            SettingsFavourite(link("bar"), "Bar"),
        )
        assertEquals(items, SettingsFavourites.decode(SettingsFavourites.encode(items)))
    }

    @Test
    fun linksMirrorsItems() {
        val state = SettingsHiddenState(
            listOf(SettingsFavourite(link("a"), "A"), SettingsFavourite(link("b"), "B")),
        ) {}
        assertEquals(setOf(link("a"), link("b")), state.links)
    }
}
