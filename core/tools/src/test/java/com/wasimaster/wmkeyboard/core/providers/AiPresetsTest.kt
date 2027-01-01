package com.wasimaster.wmkeyboard.core.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPresetsTest {

    @Test
    fun `no two presets share an id`() {
        val ids = AiPresets.all.map { it.id }
        assertEquals(ids.distinct(), ids)
    }

    @Test
    fun `a preset fills in the name and address and leaves the key empty`() {
        for (preset in AiPresets.all) {
            val credential = AiPresets.credential(preset)
            assertEquals(ProviderTypes.OPENAI_COMPATIBLE.id, credential.typeId)
            assertEquals(preset.label, credential.name)
            assertEquals(preset.url, credential.url)
            assertEquals(preset.id, "", credential.apiKey)
            assertTrue(preset.id, credential.extra.isEmpty())
        }
    }

    @Test
    fun `picking AI API twice makes two rows at its address`() {
        val preset = AiPresets.all.single { it.id == "aiapi_network" }
        val first = AiPresets.credential(preset)
        assertEquals("AI API (aiapi.network)", first.name)
        assertEquals("https://api.aiapi.network/v1", first.url)
        assertEquals("", first.model)
        assertNotEquals(first.id, AiPresets.credential(preset).id)
    }
}
