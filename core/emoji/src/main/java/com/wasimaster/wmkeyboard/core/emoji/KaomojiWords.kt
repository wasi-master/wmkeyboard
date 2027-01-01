package com.wasimaster.wmkeyboard.core.emoji

import java.util.Locale

/**
 * The everyday words a face is looked for by, beside its tags. The library
 * files a shrug under Confused and a smile under Happy; "shrug" and "smile"
 * are what gets typed.
 *
 * Nothing here is stored or shown: the tags stay the user's own, and a face
 * the user added or imported is found the same way as one that ships.
 */
internal object KaomojiWords {

    /**
     * A shape a face is drawn with, and what it is called. [marks] are looked
     * for anywhere in the face. [whole] are emoticons too short for that:
     * `;)` also ends a kaomoji with a drop of sweat.
     */
    private class Shape(val marks: List<String>, val words: List<String>, val whole: List<String> = emptyList())

    private val shapes = listOf(
        Shape(listOf("_/¯", ")/¯", "┐(", "╮(", "乁", "ヽ(ー_ー"), listOf("shrug", "idk", "dunno", "whatever")),
        Shape(listOf("͜ʖ", "͜ ʖ", "͟ʖ"), listOf("lenny", "smirk")),
        Shape(listOf("┻━┻", "┻┻", "┻ ┣"), listOf("tableflip", "flip table", "rage")),
        Shape(listOf("┬─", "┳━"), listOf("unflip", "put back", "calm down")),
        Shape(
            listOf("⌐", "▨_▨"),
            listOf("glasses", "sunglasses", "deal with it"),
            whole = listOf("B)", "B-)", "8)", "8-)"),
        ),
        Shape(listOf("ᴥ", "(ｴ)", "(エ)", "㉨"), listOf("bear")),
        Shape(
            listOf("^･ω･^", "•ﻌ•", "ꞈ", "ᓚᘏᗢ", "=^", "(=｀ω´=)", "＾• ω •＾"),
            listOf("cat", "kitty", "meow"),
        ),
        Shape(listOf("ಠ_ಠ", "ಠ_ʖಠ", "ಠ益ಠ"), listOf("disapproval", "stare", "judging")),
        Shape(listOf("凸", "╭∩╮"), listOf("middle finger", "flip off")),
        Shape(listOf("づ", "つ ◕", "⊂(", "(つ", "(⊃", "(>^_^)>", "<(^_^<)"), listOf("hug", "cuddle")),
        Shape(
            listOf("³￣", "³)", "³˘", "³¯", "ε｀", "з˘", "˘з"),
            listOf("kiss", "mwah"),
            whole = listOf(":*", ":-*", ":x", ":-x"),
        ),
        Shape(listOf("╥", "T_T", "ಥ", ";ω;", "Q_Q", ";_;", ":'(", "个_个", "༎ຶ"), listOf("cry", "tears", "sob")),
        Shape(listOf("ᕙ", "ᕦ"), listOf("flex", "strong", "muscle")),
        Shape(listOf("♪", "♫", "♬", "~(", "~‾"), listOf("dance", "music", "sing")),
        Shape(listOf("♡", "♥", "<3"), listOf("heart")),
        Shape(listOf("☞", "→", "➜", "➝", "←", "⟵"), listOf("point", "look")),
        Shape(listOf("(ง"), listOf("fight", "punch")),
        Shape(listOf("͡~"), listOf("wink"), whole = listOf(";)", ";-)", ";D", "^_-")),
        Shape(emptyList(), listOf("tongue"), whole = listOf(":P", ":-P", ":p", ";P", "xP", ":b", ":-b")),
        Shape(emptyList(), listOf("laugh", "lol", "haha", "grin"), whole = listOf("xD", "XD", ":D", ":-D", "=D")),
        Shape(emptyList(), listOf("thumbs up", "yes"), whole = listOf("(y)")),
        Shape(emptyList(), listOf("thumbs down", "no"), whole = listOf("(n)")),
        Shape(listOf("@}->--"), listOf("rose", "flower")),
    )

    /** Other names for the moods of the built-in tags, by tag in lowercase. */
    private val moods = mapOf(
        "happy" to listOf("smile", "joy", "glad", "yay", "cheerful", "laugh"),
        "love" to listOf("heart", "affection", "adore", "crush"),
        "sad" to listOf("unhappy", "upset", "down", "cry", "tears"),
        "angry" to listOf("mad", "rage", "annoyed", "furious"),
        "table flip" to listOf("tableflip"),
        "confused" to listOf("huh", "what", "puzzled", "unsure"),
        "surprised" to listOf("shock", "wow", "omg", "gasp", "amazed"),
        "cool" to listOf("awesome", "smug"),
        "cute" to listOf("adorable", "kawaii", "sweet", "shy"),
        "animals" to listOf("pet"),
        "sleepy" to listOf("tired", "sleep", "bored", "good night"),
        "greetings" to listOf("hello", "hi", "hey", "bye", "wave"),
        "party" to listOf("celebrate", "dance", "congratulations", "music"),
        "apologies" to listOf("sorry", "apology", "bow", "please"),
        "playful" to listOf("joking", "teasing", "silly"),
        "neutral" to listOf("meh", "whatever", "blank"),
    )

    /** What the drawing itself shows: true of the face whatever it is filed under. */
    fun ofShape(text: String): List<String> =
        shapes.filter { shape -> text in shape.whole || shape.marks.any { it in text } }.flatMap { it.words }

    /** What the moods [item] is filed under are also called. */
    fun ofMood(item: Kaomoji): List<String> =
        item.tags.flatMap { moods[it.lowercase(Locale.ROOT)].orEmpty() }

    /** All of it on one line, for a search that compares stems. */
    fun line(item: Kaomoji): String = (item.tags + ofShape(item.text) + ofMood(item)).joinToString(" ")

    /**
     * Whether a typed [needle] (lowercase) is one of [words], or the start of
     * one or of a later word in it. Two letters have to be the whole word:
     * half the library starts with them.
     */
    fun matches(needle: String, words: List<String>): Boolean =
        if (needle.length < MIN_PREFIX) {
            needle in words
        } else {
            words.any { it.startsWith(needle) || " $needle" in it }
        }

    private const val MIN_PREFIX = 3
}
