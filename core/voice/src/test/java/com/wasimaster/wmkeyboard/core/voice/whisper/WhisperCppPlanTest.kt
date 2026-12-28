package com.wasimaster.wmkeyboard.core.voice.whisper

import com.wasimaster.wmkeyboard.core.voice.whisper.WhisperCompute.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperCppPlanTest {

    private fun model(size: WhisperSize, english: Boolean = false) = WhisperModel(
        id = "test",
        displayName = "Whisper test",
        size = size,
        repo = "repo",
        modelFile = "ggml-test.bin",
        vocabFile = "",
        modelBytes = 1,
        vocabBytes = 0,
        langCodes = if (english) setOf("en") else emptySet(),
        selectableLang = !english,
        tier = WhisperTier.STANDARD,
        descriptionRes = 0,
        format = WhisperFormat.GGML,
    )

    @Test
    fun `beam search on the sizes where it is cheap, greedy on the big ones`() {
        assertEquals(5, WhisperCppPlan.beamSize(model(WhisperSize.TINY)))
        assertEquals(5, WhisperCppPlan.beamSize(model(WhisperSize.SMALL)))
        assertEquals(5, WhisperCppPlan.beamSize(model(WhisperSize.TURBO)))
        assertEquals(1, WhisperCppPlan.beamSize(model(WhisperSize.MEDIUM)))
        assertEquals(1, WhisperCppPlan.beamSize(model(WhisperSize.LARGE)))
    }

    private fun place(model: WhisperModel, compute: String, adreno: Boolean = true) =
        WhisperCppPlan.placeFor(model, compute, adreno)

    @Test
    fun `auto splits models from Base up on an Adreno, the explicit choices always win`() {
        assertEquals(Place.CPU, place(model(WhisperSize.TINY), WhisperCompute.AUTO))
        assertEquals(Place.GPU_CPU, place(model(WhisperSize.BASE), WhisperCompute.AUTO))
        assertEquals(Place.GPU_CPU, place(model(WhisperSize.TURBO), WhisperCompute.AUTO))
        assertEquals(Place.GPU, place(model(WhisperSize.TINY), WhisperCompute.GPU))
        assertEquals(Place.GPU_CPU, place(model(WhisperSize.TINY), WhisperCompute.GPU_CPU))
        assertEquals(Place.CPU, place(model(WhisperSize.LARGE), WhisperCompute.CPU))
        // An unknown stored value reads as Auto.
        assertEquals(Place.GPU_CPU, place(model(WhisperSize.SMALL), "npu"))
    }

    @Test
    fun `other GPUs run a model only when GPU is picked`() {
        assertEquals(Place.CPU, place(model(WhisperSize.BASE), WhisperCompute.AUTO, adreno = false))
        assertEquals(Place.GPU, place(model(WhisperSize.BASE), WhisperCompute.GPU, adreno = false))
        // GPU + CPU, brought over from a Snapdragon phone, reads as Auto.
        assertEquals(Place.CPU, place(model(WhisperSize.BASE), WhisperCompute.GPU_CPU, adreno = false))
    }

    @Test
    fun `auto keeps 5-bit models off an Adreno, which hands their encoder back`() {
        val turbo = model(WhisperSize.TURBO).copy(fiveBit = true)
        assertEquals(Place.CPU, place(turbo, WhisperCompute.AUTO))
        assertEquals(Place.GPU, place(turbo, WhisperCompute.GPU))
        assertEquals(Place.GPU_CPU, place(turbo, WhisperCompute.GPU_CPU))
    }

    @Test
    fun `automatic takes up to four cores, a count what the phone has of it`() {
        assertEquals(4, WhisperCppPlan.threads(WhisperCppPlan.CORES_AUTO, available = 8))
        assertEquals(2, WhisperCppPlan.threads(WhisperCppPlan.CORES_AUTO, available = 1))
        assertEquals(2, WhisperCppPlan.threads(2, available = 8))
        assertEquals(8, WhisperCppPlan.threads(8, available = 8))
        assertEquals(6, WhisperCppPlan.threads(8, available = 6))
    }

    @Test
    fun `every dictation language is named, in order, in Whisper's spelling`() {
        assertEquals(listOf("bn", "en"), WhisperCppPlan.languages(model(WhisperSize.SMALL), listOf("bn", "en")))
        // Bokmål is Whisper's "no"; a language Whisper lacks is left out.
        assertEquals(listOf("no"), WhisperCppPlan.languages(model(WhisperSize.SMALL), listOf("nb", "zz")))
        assertEquals(listOf("de"), WhisperCppPlan.languages(model(WhisperSize.SMALL), listOf("de", "de")))
    }

    @Test
    fun `an English-only model is told no language`() {
        assertTrue(WhisperCppPlan.languages(model(WhisperSize.BASE, english = true), listOf("en")).isEmpty())
    }

    @Test
    fun `the prompt lists the user's words once each, up to the cap`() {
        assertNull(WhisperCppPlan.prompt(emptyList()))
        assertNull(WhisperCppPlan.prompt(listOf(" ", "")))
        assertEquals("Glossary: Arian, WM Keyboard.", WhisperCppPlan.prompt(listOf(" Arian ", "WM Keyboard", "Arian")))
        val many = (1..100).map { "word$it" }
        val prompt = WhisperCppPlan.prompt(many)!!
        assertTrue(prompt.endsWith("word${WhisperCppPlan.PROMPT_WORDS}."))
        assertTrue(!prompt.contains("word${WhisperCppPlan.PROMPT_WORDS + 1}"))
    }

    @Test
    fun `a word with a control character is not prompted`() {
        assertEquals("Glossary: ok.", WhisperCppPlan.prompt(listOf("bad\u0000word", "ok")))
    }

    @Test
    fun `a model held to one language is told that one, whatever is dictated`() {
        val hinglish = model(WhisperSize.BASE).copy(langCodes = setOf("hi"), decodeAs = "en")
        assertEquals(listOf("en"), WhisperCppPlan.languages(hinglish, listOf("hi", "en")))
        val swedish = model(WhisperSize.SMALL).copy(langCodes = setOf("sv"), decodeAs = "sv")
        assertEquals(listOf("sv"), WhisperCppPlan.languages(swedish, listOf("en")))
    }

    @Test
    fun `a model that takes no prompt gets none`() {
        val words = listOf("Arian")
        assertEquals("Glossary: Arian.", WhisperCppPlan.prompt(model(WhisperSize.BASE), words))
        assertNull(WhisperCppPlan.prompt(model(WhisperSize.BASE).copy(takesPrompt = false), words))
    }
}
