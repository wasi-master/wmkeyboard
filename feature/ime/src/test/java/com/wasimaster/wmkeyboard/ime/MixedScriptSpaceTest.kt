package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The space between CJK and Latin letters: where one belongs, and where it was turned down. */
class MixedScriptSpaceTest {

    private fun spaced(before: String, text: String) =
        assertTrue("\"$before\" + \"$text\"", needsMixedScriptSpace(before, text))

    private fun joined(before: String, text: String) =
        assertFalse("\"$before\" + \"$text\"", needsMixedScriptSpace(before, text))

    @Test
    fun `a Latin letter after Han, kana or Hangul takes a space`() {
        spaced("我用", "iPhone")
        spaced("我用", "i")
        spaced("私は", "Apple")
        spaced("カタカナ", "a")
        spaced("ｶﾀｶﾅ", "a")
        spaced("저는", "Apple")
        spaced("你好，世界", "É")
        spaced("時々", "a")
        spaced("二〇", "a")
        // Past the basic plane on the left.
        spaced("𠀋", "a")
    }

    @Test
    fun `Han or kana after a Latin letter takes a space`() {
        spaced("iPhone", "很好")
        spaced("Apple", "の")
        spaced("App", "ア")
        spaced("café", "很")
        // é spelled as a letter and its accent.
        spaced("café", "很")
        spaced("App", "𠀋")
    }

    @Test
    fun `Hangul joins the Latin word before it`() {
        joined("PC", "를")
        joined("Apple", "은")
        joined("app", "ᄒ")
        joined("app", "ㅋㅋ")
    }

    @Test
    fun `a kana mark counts as the kana it stands on`() {
        spaced("データー", "a")
        spaced("ﾃﾞｰﾀｰ", "a")
        spaced("ｶﾞ", "a")
        spaced("が", "a")
        // A Han character with a variation selector.
        spaced("葛󠄀", "a")
        spaced("App", "ー")
    }

    @Test
    fun `digits stay against their neighbour`() {
        joined("第", "2")
        joined("3", "月")
        joined("5", "개")
        joined("iPhone 15", "很好")
        joined("第2", "a")
        joined("iPhone", "15")
        joined("Ⅳ", "章")
    }

    @Test
    fun `spaces, marks, emoji and fullwidth letters are left alone`() {
        joined("我用 ", "iPhone")
        joined("我用　", "iPhone")
        joined("我用 ", "iPhone")
        joined("我用\n", "iPhone")
        joined("iPhone ", "很好")
        joined("你好，", "iPhone")
        joined("「", "iPhone")
        joined("iPhone,", "很好")
        joined("iPhone", "，很好")
        joined("我用", "(iPhone)")
        joined("我用", "'n'")
        joined("我用", " iPhone")
        joined("😀", "iPhone")
        joined("iPhone", "😀")
        joined("我用", "Ａ")
        joined("Ａ", "我")
        joined("ª", "我")
        joined("我", "ⁿ")
        joined("㊗", "a")
        joined("⼀", "a")
    }

    @Test
    fun `one script on its own is left alone`() {
        joined("我", "们")
        joined("ひら", "カナ")
        joined("漢字", "かな")
        joined("한", "글")
        joined("中", "한")
        joined("한", "中")
        joined("abc", "d")
        joined("привет", "中")
        joined("中", "привет")
        joined("ไทย", "a")
        joined("ㄅ", "a")
    }

    @Test
    fun `nothing on either side, nothing to part`() {
        joined("", "iPhone")
        joined("", "我")
        joined("我", "")
        joined("", "")
        // Half a character at the edge of what was read.
        joined("\uDC0B", "a")
        joined("́", "a")
    }

    @Test
    fun `hashtags, mentions and addresses are not split`() {
        joined("#我的", "iPhone")
        joined("看 #我的", "iPhone")
        joined("＃我的", "iPhone")
        joined("@wasi", "你好")
        joined("@用户_1a", "你好")
        joined("example.com", "很好")
        joined("https://例え", "a")
        joined("me@example.com", "吧")
        // The tag is over.
        spaced("#标签 我的", "iPhone")
        spaced("#标签，我的", "iPhone")
        spaced("main.py", "文件")
    }

    @Test
    fun `the first check reads no field`() {
        assertTrue(startsLatinWord("a"))
        assertTrue(startsLatinWord("Éa"))
        for (text in listOf("", " ", "1", "'", "我", "ㅎ", "я", "Ａ", ":")) assertFalse(text, startsLatinWord(text))
    }

    @Test
    fun `a space the user deleted is not typed there again`() {
        val spaces = MixedScriptSpaces()
        assertTrue(spaces.adds("你好", "a"))
        // The letter, then the space, then another letter.
        spaces.wordEmptied()
        spaces.deleted("你好 ", "你好")
        // Nor by a glide or a strip pick, which space their words anyway.
        assertTrue(spaces.declines("你好", "hello"))
        assertFalse(spaces.declines("你好", "привет"))
        assertFalse(spaces.declines("再见", "hello"))
        assertFalse(spaces.adds("你好", "b"))
        // Still no, however often the letter is retyped.
        spaces.wordEmptied()
        assertFalse(spaces.adds("你好", "c"))
        // Elsewhere it is, and that ends it.
        assertTrue(spaces.adds("你好b再", "c"))
        assertTrue(spaces.adds("你好", "c"))
    }

    @Test
    fun `it also holds for a space the user typed, and for a conversion`() {
        val spaces = MixedScriptSpaces()
        spaces.deleted("App ", "App")
        assertFalse(spaces.adds("App", "很好"))
        // A space between two Latin words is none of this rule's business.
        assertFalse(spaces.declines("App", "Store"))
        spaces.clear()
        assertTrue(spaces.adds("App", "很好"))
    }

    @Test
    fun `deleting anything but one space says nothing about spaces`() {
        val spaces = MixedScriptSpaces()
        spaces.deleted("你好a", "你好")
        assertTrue(spaces.adds("你好", "a"))
        spaces.deleted("你好 ab", "你好")
        assertTrue(spaces.adds("你好", "a"))
    }

    @Test
    fun `a space left bare by Backspace goes when Chinese follows`() {
        val spaces = MixedScriptSpaces()
        assertTrue(spaces.adds("你好", "a"))
        assertFalse("the word is still there", spaces.mayTakeBack)
        spaces.wordEmptied()
        assertTrue(spaces.mayTakeBack)
        assertTrue(spaces.takesBack("你好 "))
        assertFalse("once", spaces.takesBack("你好 "))
        // It was never turned down, so the next Latin word has one again.
        assertTrue(spaces.adds("你好", "a"))
    }

    @Test
    fun `only its own space, where it was typed, and not after Hangul`() {
        val spaces = MixedScriptSpaces()
        spaces.wordEmptied()
        assertFalse("none was typed", spaces.takesBack("你好 "))
        assertTrue(spaces.adds("你好", "a"))
        spaces.wordEmptied()
        assertFalse("elsewhere", spaces.takesBack("再见 "))
        assertTrue(spaces.adds("你好", "a"))
        spaces.wordEmptied()
        assertFalse("already gone", spaces.takesBack("你好"))
        assertTrue(spaces.adds("저는", "a"))
        spaces.wordEmptied()
        assertFalse(spaces.takesBack("저는 "))
        assertTrue(spaces.adds("App", "好"))
        spaces.wordEmptied()
        assertFalse(spaces.takesBack("App "))
        // Deleting the space as well leaves nothing to take back.
        assertTrue(spaces.adds("你好", "a"))
        spaces.wordEmptied()
        spaces.deleted("你好 ", "你好")
        assertFalse(spaces.mayTakeBack)
    }

    @Test
    fun `a space the user typed in the same place later stays`() {
        val spaces = MixedScriptSpaces()
        // 你好 ok, sent. The next message opens with 你好 and a space of the
        // user's own, then a Chinese reading typed and deleted again.
        assertTrue(spaces.adds("你好", "o"))
        spaces.readingStarts(joins = false)
        spaces.wordEmptied()
        assertFalse(spaces.mayTakeBack)
        // Or a Latin word of its own.
        assertTrue(spaces.adds("你好", "o"))
        spaces.wordStarts()
        assertFalse("the space is already there", spaces.adds("你好 ", "x"))
        spaces.wordEmptied()
        assertFalse(spaces.mayTakeBack)
    }

    @Test
    fun `retyping the word keeps the space its own`() {
        val spaces = MixedScriptSpaces()
        spaces.wordStarts()
        assertTrue(spaces.adds("你好", "a"))
        spaces.wordEmptied()
        spaces.wordStarts()
        assertFalse(spaces.adds("你好 ", "b"))
        spaces.wordEmptied()
        assertTrue(spaces.takesBack("你好 "))
    }

    @Test
    fun `a place is known by the end of the text in front of it`() {
        val spaces = MixedScriptSpaces()
        val long = "字".repeat(300)
        spaces.deleted("$long ", long)
        // However much of it the next read brings.
        assertFalse(spaces.adds(long.takeLast(64), "a"))
        assertTrue(spaces.adds("另外" + long.take(3), "a"))
    }

    @Test
    fun `No space joins one conversion`() {
        val spaces = MixedScriptSpaces()
        spaces.readingStarts(joins = true)
        assertTrue(spaces.takeJoinReading())
        assertFalse(spaces.takeJoinReading())
        spaces.readingStarts(joins = true)
        spaces.readingStarts(joins = false)
        assertFalse(spaces.takeJoinReading())
        assertEquals(false, spaces.mayTakeBack)
    }
}
