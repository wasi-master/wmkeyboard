package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A generator button's options (#1882), as its target stores them. */
class GeneratorPresetTest {

    @Test
    fun `a short password without symbols reads back as it was`() {
        val preset = GeneratorPreset(length = 5, symbols = false)
        assertEquals("password;len=5;upper=1;digits=1;symbols=0", preset.encode())
        assertEquals(preset, GeneratorPreset.decode(preset.encode()))
    }

    @Test
    fun `a pin and a passphrase keep their own fields`() {
        val pin = GeneratorPreset(mode = GeneratorPreset.Mode.PIN, length = 6)
        assertEquals("pin;len=6", pin.encode())
        assertEquals(6, GeneratorPreset.decode("pin;len=6")?.length)
        val phrase = GeneratorPreset(mode = GeneratorPreset.Mode.PASSPHRASE, words = 5, separator = " ", capitalize = true)
        val read = GeneratorPreset.decode(phrase.encode())
        assertEquals(5, read?.words)
        assertEquals(" ", read?.separator)
        assertTrue(read?.capitalize == true)
        assertFalse(read?.wordDigit == true)
    }

    @Test
    fun `numbers out of range are brought in and unknown modes are refused`() {
        assertEquals(4, GeneratorPreset.decode("password;len=1")?.length)
        assertEquals(12, GeneratorPreset.decode("pin;len=40")?.length)
        assertEquals("-", GeneratorPreset.decode("phrase;sep=x")?.separator)
        assertEquals("", GeneratorPreset.decode("phrase;sep=")?.separator)
        assertNull(GeneratorPreset.decode("wifi;len=8"))
        assertNull(GeneratorPreset.decode(""))
    }

    @Test
    fun `a generator button is usable only with a preset it can read`() {
        assertTrue(CustomButton("c1", CustomButtonKind.GENERATE, "password;len=5").usable)
        assertFalse(CustomButton("c2", CustomButtonKind.GENERATE, "nonsense").usable)
        assertTrue(CustomButton("c3", CustomButtonKind.AI, "builtin_formal").usable)
    }
}
