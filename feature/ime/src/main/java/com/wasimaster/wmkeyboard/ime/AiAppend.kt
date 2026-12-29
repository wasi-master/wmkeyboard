package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.voice.VoiceSpacing

/**
 * [answer] as it goes in behind [before], the last characters in front of the
 * caret (two are enough): with a space in front when the two would otherwise
 * run together ("I baked bread." then "It was good."). The rules are the
 * dictated phrase's ([VoiceSpacing]): none behind a space, a line break or an
 * opening bracket, none in front of a mark that closes, and none in the
 * scripts that are written without spaces.
 *
 * A straight quote says nothing about which way it faces, so the one the text
 * ends in is read by what stands in front of it: a quote just opened is
 * followed directly.
 *
 * What opens a phrase can be a mark here, which a dictated one never does: a
 * dash that stands apart ("— and") and Markdown's emphasis ("**Then") take the
 * space too, the latter by the word inside it. A list, a heading or any other
 * block of its own starts on a new line.
 */
internal fun aiAppended(before: CharSequence, answer: String): String {
    if (before.isNotEmpty() && before.last() != '\n' && startsBlock(answer)) return "\n$answer"
    val opensQuote = before.endsWith('"') &&
        (before.length == 1 || before[before.length - 2].let { it.isWhitespace() || it in "([{" })
    val spaced = !opensQuote && VoiceSpacing.needsLeadingSpace(before.lastOrNull())
    val words = answer.trimStart('*', '_')
    val apart = VoiceSpacing.format(words, needsLeading = spaced, needsTrailing = false) != words
    return if (apart || (spaced && startsWithDash(answer))) " $answer" else answer
}

/** A dash with a space behind it, which has one in front as well. */
private fun startsWithDash(answer: String): Boolean =
    answer.length > 1 && answer[0] in "–—" && answer[1].isWhitespace()

/**
 * Whether [answer] opens with a list, a heading, a quote, a table or a code
 * block, in Markdown or with the bullet AiMarkdown.strip leaves in its place.
 */
private fun startsBlock(answer: String): Boolean =
    BLOCK_STARTS.any { answer.startsWith(it) } ||
        (answer.startsWith('#') && answer.trimStart('#').startsWith(' ')) ||
        (answer.startsWith("1. ") && "\n2. " in answer)

private val BLOCK_STARTS = listOf("• ", "- ", "* ", "> ", "| ", "```")
