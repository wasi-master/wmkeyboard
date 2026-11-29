package com.wasimaster.wmkeyboard.core.notes

import com.wasimaster.wmkeyboard.core.clipboard.ClipEntityKind
import org.junit.Assert.assertEquals
import org.junit.Test

class NoteLinksTest {

    private fun links(text: String): List<String> =
        NoteLinks.parts(text).filter { it.kind == ClipEntityKind.URL }.map { it.value }

    @Test fun aWrittenLinkIsItsAddress() {
        assertEquals(listOf("https://website.com"), links("see [this](https://website.com), then"))
        assertEquals(listOf("website.com"), links("[this](website.com)"))
        assertEquals(listOf("https://a.com/x"), links("[a](https://a.com/x \"A title\")"))
        assertEquals(listOf("https://a.com/x"), links("[a](<https://a.com/x>)"))
    }

    @Test fun bracketsInTheAddressStay() {
        assertEquals(listOf("https://en.wikipedia.org/wiki/Foo_(bar)"), links("[Foo](https://en.wikipedia.org/wiki/Foo_(bar))"))
        assertEquals(listOf("https://a.com/(x"), links("[a](https://a.com/\\(x)"))
    }

    @Test fun wordsThatAreALinkAreNotASecondOne() {
        assertEquals(listOf("https://a.com"), links("[https://a.com](https://a.com)"))
        assertEquals(listOf("https://b.com", "https://c.com"), links("[b](https://b.com)[c](https://c.com)"))
    }

    @Test fun plainAndWrittenLinksListInTheOrderTheyAreWritten() {
        assertEquals(listOf("first.com", "second.com", "third.com"), links("- first.com\n- [2](second.com)\n- third.com"))
    }

    @Test fun eachLinkWrittenCounts() {
        assertEquals(listOf("website.com", "website.com"), links("- website.com\n- non-link item\n- [again](website.com)"))
    }

    @Test fun anAddressThatIsNotAWebOneIsNotALink() {
        assertEquals(emptyList<String>(), links("[up](#top) ![](attachments/abc.png) [x]() [y] (z)"))
        assertEquals(listOf("me@site.com"), NoteLinks.parts("[mail](mailto:me@site.com)").map { it.value })
    }
}
