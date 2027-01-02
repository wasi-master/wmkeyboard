package com.wasimaster.wmkeyboard.core.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoicePunctuationTest {

    private fun en(text: String) = VoicePunctuation.apply(text, "en-US")

    private fun bn(text: String) = VoicePunctuation.apply(text, "bn-BD")

    @Test
    fun `sentence marks close up to the word before them`() {
        assertEquals("hello, world.", en("hello comma world period"))
        assertEquals("really?", en("really question mark"))
        assertEquals("wait…", en("wait dot dot dot"))
    }

    @Test
    fun `a line break takes no space on either side`() {
        assertEquals("one\ntwo\n\nthree", en("one new line two new paragraph three"))
    }

    @Test
    fun `an opening mark closes up to the word after it`() {
        assertEquals("see (page two) now", en("see open parenthesis page two close parenthesis now"))
        assertEquals("she said \"hi\" twice", en("she said open quote hi close quote twice"))
        assertEquals("so #blessed", en("so hashtag blessed"))
        assertEquals("about \$5", en("about dollar sign 5"))
    }

    @Test
    fun `a joining mark closes up on both sides`() {
        assertEquals("well-known", en("well hyphen known"))
        assertEquals("and/or", en("and slash or"))
        assertEquals("me@example", en("me at sign example"))
        assertEquals("snake_case", en("snake underscore case"))
    }

    @Test
    fun `an operator stands apart from both neighbours`() {
        assertEquals("salt & pepper", en("salt ampersand pepper"))
        assertEquals("two + two = four", en("two plus sign two equals sign four"))
    }

    @Test
    fun `an everyday word is not a symbol without its sign`() {
        assertEquals("fifty percent is greater than ten plus one", en("fifty percent is greater than ten plus one"))
        assertEquals("50%", en("50 percent sign"))
    }

    @Test
    fun `matching ignores case`() {
        assertEquals("Hello, world", en("Hello Comma world"))
    }

    @Test
    fun `a name the recognizer punctuated still types its mark`() {
        // A recognizer that punctuates on its own writes "Period." and "line,".
        assertEquals("done. And then", en("done Period. And then"))
        assertEquals("one\ntwo", en("one new line, two"))
        assertEquals("see (this) now", en("see open parenthesis, this close parenthesis. now"))
    }

    @Test
    fun `a spoken mark replaces the recognizer's guess before it`() {
        assertEquals("hello, world", en("hello, comma world"))
        assertEquals("really?", en("really. question mark"))
        // Not a line break, which keeps the full stop in front of it.
        assertEquals("done.\nnext", en("done. new line next"))
    }

    @Test
    fun `pairs answer to the names people use for them`() {
        assertEquals("she said \"hi\" twice", en("she said begin quote hi end quote twice"))
        assertEquals("he said \"no\"", en("he said open quotes no unquote"))
        assertEquals("see (page two)", en("see left paren page two right paren"))
        assertEquals("see (page two)", en("see open parentheses page two end parentheses"))
        assertEquals("[x]", en("open square bracket x close square bracket"))
        assertEquals("{x}", en("left curly brace x end curly brace"))
        // A bare "quote" or "brackets" is a word.
        assertEquals("a quote in brackets", en("a quote in brackets"))
    }

    @Test
    fun `Bangla keeps its own table`() {
        assertEquals("আমি ভালো।", VoicePunctuation.apply("আমি ভালো দাঁড়ি", "bn-BD"))
        // English names mean nothing in a Bangla dictation.
        assertEquals("আমি comma", VoicePunctuation.apply("আমি comma", "bn-BD"))
    }

    @Test
    fun `the Bangla exclamation mark goes by its full name too`() {
        assertEquals("কী সুন্দর!", bn("কী সুন্দর বিস্ম\u09AF\u09BCবোধক চিহ্ন"))
    }

    @Test
    fun `a Bangla name matches with its nukta letter as one code point`() {
        assertEquals("আমি ভালো।", bn("আমি ভালো দাঁ\u09DCি"))
        assertEquals("কী সুন্দর!", bn("কী সুন্দর বিস্ম\u09DFবোধক"))
        assertEquals("কী সুন্দর!", bn("কী সুন্দর বিস্ম\u09DFসূচক চিহ্ন"))
    }

    @Test
    fun `a Bangla name matches with its nukta letter as letter and nukta`() {
        assertEquals("আমি ভালো।", bn("আমি ভালো দাঁ\u09A1\u09BCি"))
        assertEquals("কী সুন্দর!", bn("কী সুন্দর বিস্ম\u09AF\u09BCবোধক"))
        assertEquals("কী সুন্দর!", bn("কী সুন্দর বিস্ম\u09AF\u09BCসূচক চিহ্ন"))
    }

    @Test
    fun `Bangla answers to the English names in Bangla letters`() {
        assertEquals("আমি ভালো।", bn("আমি ভালো ফুল স্টপ"))
        assertEquals("আমি ভালো।", bn("আমি ভালো ফুলস্টপ"))
        assertEquals("কেমন আছো?", bn("কেমন আছো কো\u09AF\u09BCেশ্চেন মার্ক"))
        assertEquals("কেমন আছো?", bn("কেমন আছো কো\u09DFেশ্চেন মার্ক"))
        assertEquals("কেমন আছো?", bn("কেমন আছো কোশ্চেন মার্ক"))
        assertEquals("কী সুন্দর!", bn("কী সুন্দর এক্সক্লেমেশন মার্ক"))
        assertEquals("এক; দুই", bn("এক সেমি কোলন দুই"))
        assertEquals("মা-বাবা", bn("মা হাইফেন বাবা"))
        assertEquals("ঢাকা (রাজধানী) শহর", bn("ঢাকা ওপেন ব্র্যাকেট রাজধানী ক্লোজ ব্র্যাকেট শহর"))
        assertEquals("সে বলল \"না\" আবার", bn("সে বলল ওপেন কোট না ক্লোজ কোট আবার"))
    }

    @Test
    fun `a Bangla name works in mid-sentence and with the recognizer's own full stop`() {
        assertEquals("আমি ভালো। তুমি কেমন আছো?", bn("আমি ভালো ফুল স্টপ তুমি কেমন আছো কোশ্চেন মার্ক"))
        assertEquals("কী সুন্দর! চলো", bn("কী সুন্দর বিস্ম\u09DFবোধক চিহ্ন চলো"))
        assertEquals("আমি ভালো।", bn("আমি ভালো দাঁ\u09DCি।"))
        assertEquals("আমি ভালো।", bn("আমি ভালো। ফুল স্টপ."))
        assertEquals("কী সুন্দর!", bn("কী সুন্দর বিস্ম\u09DFবোধক চিহ্ন।"))
    }

    @Test
    fun `ordinary Bangla stays exactly as heard`() {
        for (text in listOf(
            "বাগানে লাল ফুল ফুটেছে",
            "বাস স্টপ কোথায়",
            "সে কালো কোট পরেছে",
            "একশো মিটার ড্যাশ",
            "ডট বল",
            "পরীক্ষায় ভালো মার্ক পেয়েছে",
            "এই চিহ্ন কিসের",
            "ব্র্যাকেট শেষ",
        )) {
            assertEquals(text, bn(text))
        }
        // The user's own words keep the code points they came with, next to a name too.
        assertEquals("বা\u09DCি যা\u09DF।", bn("বা\u09DCি যা\u09DF দাঁ\u09DCি"))
        assertEquals("বা\u09A1\u09BCি যা\u09AF\u09BC।", bn("বা\u09A1\u09BCি যা\u09AF\u09BC দাঁ\u09DCি"))
    }

    @Test
    fun `Portuguese and Spanish have their own names`() {
        assertEquals("Oi, tudo bem?", VoicePunctuation.apply("Oi vírgula tudo bem ponto de interrogação", "pt-BR"))
        assertEquals("sim; não.", VoicePunctuation.apply("sim ponto e vírgula não ponto final", "pt-BR"))
        // A bare "ponto" is a word.
        assertEquals("ponto de ônibus", VoicePunctuation.apply("ponto de ônibus", "pt-BR"))
        assertEquals("Hola, amigo!", VoicePunctuation.apply("Hola coma amigo signo de exclamación", "es-ES"))
    }

    @Test
    fun `hindi names its marks in hindi, in english written in devanagari, and in english`() {
        assertEquals("मैं ठीक हूँ।", VoicePunctuation.apply("मैं ठीक हूँ पूर्ण विराम", "hi-IN"))
        assertEquals("तुम कैसे हो?", VoicePunctuation.apply("तुम कैसे हो क्वेश्चन मार्क", "hi-IN"))
        assertEquals("हाँ, ठीक है", VoicePunctuation.apply("हाँ कॉमा ठीक है", "hi-IN"))
        // Hinglish words the recognizer wrote in Latin letters.
        assertEquals("kal milte hain.", VoicePunctuation.apply("kal milte hain full stop", "hi-IN"))
        // A danda the recognizer guessed gives way to the mark said after it.
        assertEquals("ठीक है,", VoicePunctuation.apply("ठीक है। कॉमा", "hi-IN"))
    }

    @Test
    fun `a language without a table is left exactly as heard`() {
        assertEquals("hallo comma  welt", VoicePunctuation.apply("hallo comma  welt", "de-DE"))
    }
}
