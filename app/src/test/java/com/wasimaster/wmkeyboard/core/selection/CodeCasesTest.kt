package com.wasimaster.wmkeyboard.core.selection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodeCasesTest {

    @Test
    fun `every convention reads the same two words`() {
        for (input in listOf("Hello World", "hello_world", "helloWorld", "HELLO_WORLD", "hello-world")) {
            assertEquals(input, listOf("hello", "world"), CodeCases.words(input))
        }
    }

    @Test
    fun `each case is written from the words`() {
        assertEquals("helloWorld", CodeCases.camel("Hello World"))
        assertEquals("hello_world", CodeCases.snake("Hello World"))
        assertEquals("hello-world", CodeCases.kebab("Hello World"))
        assertEquals("HELLO_WORLD", CodeCases.constant("Hello World"))
        assertEquals("helloWorld", CodeCases.camel("HELLO_WORLD"))
        assertEquals("hello_world", CodeCases.snake("helloWorld"))
    }

    @Test
    fun `capital runs, digits and apostrophes`() {
        assertEquals("xml_http_request", CodeCases.snake("XMLHttpRequest"))
        assertEquals(listOf("version2", "update"), CodeCases.words("version2Update"))
        assertEquals("dontStop", CodeCases.camel("don't stop"))
    }

    @Test
    fun `unchanged input, lines and other scripts`() {
        assertNull(CodeCases.camel("helloWorld"))
        assertEquals("one\ntwoWords", CodeCases.camel("one\ntwo words"))
        assertEquals("বাংলা_text", CodeCases.snake("বাংলা text"))
        assertEquals("padded", CodeCases.camel("  padded  "))
    }

    @Test
    fun `presses step from the whole case to the one keeping marks and back`() {
        assertEquals(
            listOf("some text-like.this", "some_text_like_this", "some_text-like.this"),
            CodeCases.presses("some text-like.this", CodeCases.Case.SNAKE),
        )
        assertEquals(listOf("hello world", "hello_world"), CodeCases.presses("hello world", CodeCases.Case.SNAKE))
        assertEquals(listOf("hello_world", "hello world"), CodeCases.presses("hello_world", CodeCases.Case.SNAKE))
        assertEquals(listOf("someText", "some text"), CodeCases.presses("someText", CodeCases.Case.CAMEL))
        assertEquals(listOf("SOME_TEXT", "some text"), CodeCases.presses("SOME_TEXT", CodeCases.Case.CONSTANT))
    }

    @Test
    fun `spaces come out between words and nowhere else`() {
        assertEquals("sometexthere", CodeCases.withoutSpaces("some text here"))
        assertEquals("ab\ncd", CodeCases.withoutSpaces("a b\nc d"))
        assertEquals("  ab", CodeCases.withoutSpaces("  a b"))
        assertNull(CodeCases.withoutSpaces("word"))
    }
}
