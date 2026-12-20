package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.LayerSpec
import com.wasimaster.wmkeyboard.core.layout.LayoutLayer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Switch by language (Telegram, 2026-12-19): QWERTY and Thumb-Key on for
 * both Arabic and English are two stops for 🌐, and the Next layout tool
 * walks the layouts of one language.
 */
class LanguageStopsTest {

    private fun layout(id: String, lang: String) = LayoutSpec(
        id = id,
        name = id,
        langId = lang,
        layers = mapOf(LayoutLayer.LETTERS.key to LayerSpec(listOf(listOf(Key("a"))))),
    )

    private val arQwerty = layout("custom_ar_qwerty", "ar")
    private val arThumb = layout("custom_ar_thumb", "ar")
    private val enQwerty = layout("custom_en_qwerty", "en")
    private val enThumb = layout("custom_en_thumb", "en")
    private val enabled = listOf(arQwerty.id, enQwerty.id, arThumb.id, enThumb.id)

    private fun settings(byLanguage: Boolean, recent: List<String> = emptyList()) =
        KeyboardSettings().let {
            it.copy(
                customLayouts = listOf(arQwerty, arThumb, enQwerty, enThumb),
                enabledLayoutIds = enabled,
                recentLayoutIds = recent,
                layoutBehavior = it.layoutBehavior.copy(switcherStepsLanguages = byLanguage),
            )
        }

    @Test
    fun `off, every layout is a stop`() {
        assertEquals(enabled, settings(byLanguage = false).languageStopIds(arThumb.id))
    }

    @Test
    fun `on, one stop per language, the current layout standing for its own`() {
        assertEquals(listOf(arThumb.id, enQwerty.id), settings(byLanguage = true).languageStopIds(arThumb.id))
    }

    @Test
    fun `another language comes back on the layout used last in it`() {
        val s = settings(byLanguage = true, recent = listOf(arQwerty.id, enThumb.id, enQwerty.id))
        assertEquals(listOf(arQwerty.id, enThumb.id), s.languageStopIds(arQwerty.id))
    }

    @Test
    fun `the next layout tool walks the current language only`() {
        val s = settings(byLanguage = true)
        assertEquals(listOf(enQwerty.id, enThumb.id), s.sameLanguageLayoutIds(enThumb.id))
    }
}
