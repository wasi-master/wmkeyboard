package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.providers.Need
import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The example under a provider's address, and the glyph a kind is drawn with. */
class ProviderHintTest {

    @Test
    fun `only a translation service shows a translation address`() {
        val wrong = ProviderTypes.all
            .filter { it.credential.url == Need.REQUIRED && ProviderTool.TRANSLATE !in it.serves }
            .filter { addressHint(it) == R.string.providers_field_url_hint }
        assertEquals(emptyList<String>(), wrong.map { it.id })
        assertEquals(R.string.providers_field_url_hint, addressHint(ProviderTypes.LIBRETRANSLATE))
    }

    @Test
    fun `an address that is optional says so`() {
        assertEquals(R.string.providers_field_url_optional_hint, addressHint(ProviderTypes.DEEPL))
        assertEquals(R.string.providers_field_url_languagetool_hint, addressHint(ProviderTypes.LANGUAGETOOL))
    }

    @Test
    fun `only pictures are drawn as a picture`() {
        val pictures = setOf(ProviderTool.GIF, ProviderTool.STICKER)
        val picture = providerIcon(ProviderTypes.KLIPY).name
        val wrong = ProviderTypes.all.filter { type ->
            type.serves.none(pictures::contains) && providerIcon(type).name == picture
        }
        assertEquals(emptyList<String>(), wrong.map { it.id })
        assertNotEquals(picture, providerIcon(ProviderTypes.AUDD).name)
    }
}
