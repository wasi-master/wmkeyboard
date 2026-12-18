package com.wasimaster.wmkeyboard.core.selection

/**
 * The programmer's cases: camelCase, snake_case, kebab-case, CONSTANT_CASE.
 *
 * Each reads its input in any of the conventions, so `Hello World`,
 * `hello_world`, `helloWorld` and `HELLO_WORLD` all mean the same two words.
 * A run of capitals followed by a lower-case letter splits before that letter
 * (`XMLParser` is `xml`, `parser`), digits stay with the word before them
 * (`version2Update` is `version2`, `update`), an all-capitals token is one
 * word, apostrophes vanish (`don't` is `dont`) and letters without a case pass
 * through as they are. Several lines are converted one at a time, and every
 * function answers null when the result equals the input.
 */
object CodeCases {

    fun camel(text: String): String? = convert(text) { words ->
        words.mapIndexed { index, word ->
            if (index == 0) word else word.replaceFirstChar { it.uppercaseChar() }
        }.joinToString("")
    }

    fun snake(text: String): String? = convert(text) { it.joinToString("_") }

    fun kebab(text: String): String? = convert(text) { it.joinToString("-") }

    fun constant(text: String): String? = convert(text) { words -> words.joinToString("_") { it.uppercase() } }

    /** The four cases, for the helpers that take any of them. [separator] is what stands between words. */
    enum class Case(val separator: Char?) { CAMEL(null), SNAKE('_'), KEBAB('-'), CONSTANT('_') }

    /** [text] in [case]; see [camel], [snake], [kebab] and [constant]. */
    fun of(text: String, case: Case): String? = when (case) {
        Case.CAMEL -> camel(text)
        Case.SNAKE -> snake(text)
        Case.KEBAB -> kebab(text)
        Case.CONSTANT -> constant(text)
    }

    /**
     * [text] in [case] with only the spaces between its words turned, every
     * other mark kept (#679): "some text-like.this" in snake_case is
     * "some_text-like.this", where [snake] gives "some_text_like_this". A
     * stretch of letters and digits is still read for its words, so
     * "myVar name" is "my_var_name". Null when that is the input.
     */
    fun keepingMarks(text: String, case: Case): String? {
        val result = text.split("\n").joinToString("\n") { line ->
            val words = line.split(WHITESPACE).filter { it.isNotEmpty() }.flatMap { token ->
                if (token.all(::plain)) words(token) else listOf(token.lowercase())
            }
            if (words.isEmpty()) line else join(words, case)
        }
        return result.takeIf { it != text }
    }

    /**
     * [text] taken back out of [case]: its words with spaces between them, in
     * lower case, and any other mark left where it is (#679).
     * "some_text_like_this" is "some text like this", "someText" is "some
     * text". Null when that is the input.
     */
    fun spaced(text: String, case: Case): String? {
        val separator = case.separator
        val result = text.split("\n").joinToString("\n") { line ->
            line.split(' ').joinToString(" ") { token ->
                when {
                    token.isEmpty() -> token
                    token.all { plain(it) || it == separator } -> words(token).joinToString(" ").ifEmpty { token }
                    separator == null -> token
                    case == Case.CONSTANT -> token.replace(separator, ' ').lowercase()
                    else -> token.replace(separator, ' ')
                }
            }
        }
        return result.takeIf { it != text }
    }

    /**
     * What presses of one case's chip on the same selection go through, [text]
     * first (#679), the way Shift steps through its states: the case, then the
     * case with every other mark kept ([keepingMarks]), then [text] again. Text
     * already in the case is taken out of it instead ([spaced]). A step that
     * would change nothing is left out, so plain words have two.
     */
    fun presses(text: String, case: Case): List<String> {
        val whole = of(text, case)
        val steps = if (whole == null) {
            listOfNotNull(text, spaced(text, case))
        } else {
            listOfNotNull(text, whole, keepingMarks(text, case))
        }
        return steps.distinct()
    }

    /**
     * [text] with the spaces between its words taken out, line by line, and
     * nothing else changed: "some text here" is "sometexthere" (#679). Line
     * breaks stay. Null when there is no such space.
     */
    fun withoutSpaces(text: String): String? {
        val result = text.split("\n").joinToString("\n") { line ->
            val start = line.indexOfFirst { !it.isWhitespace() }
            if (start < 0) return@joinToString line
            val end = line.indexOfLast { !it.isWhitespace() } + 1
            line.substring(0, start) + line.substring(start, end).filterNot { it == ' ' || it == '\t' || it == '\u00A0' } +
                line.substring(end)
        }
        return result.takeIf { it != text }
    }

    private fun join(words: List<String>, case: Case): String = when (case) {
        Case.CAMEL -> words.mapIndexed { index, word ->
            if (index == 0) word else word.replaceFirstChar { it.uppercaseChar() }
        }.joinToString("")
        Case.SNAKE -> words.joinToString("_")
        Case.KEBAB -> words.joinToString("-")
        Case.CONSTANT -> words.joinToString("_") { it.uppercase() }
    }

    /** A character [words] reads as part of a word rather than a break between words. */
    private fun plain(c: Char): Boolean = c.isLetterOrDigit() || isMark(c) || c == '\'' || c == '’'

    private val WHITESPACE = Regex("\\s+")

    /** The lower-cased words of [text], read from whichever convention it is in. */
    fun words(text: String): List<String> {
        val out = ArrayList<String>()
        val token = StringBuilder()
        fun flush() {
            if (token.isNotEmpty()) {
                out += token.toString().lowercase()
                token.setLength(0)
            }
        }
        val chars = text.filterNot { it == '\'' || it == '’' }
        for (i in chars.indices) {
            val c = chars[i]
            if (!c.isLetterOrDigit() && !isMark(c)) {
                flush()
                continue
            }
            if (token.isNotEmpty()) {
                val prev = chars[i - 1]
                val next = chars.getOrNull(i + 1)
                val lowerToUpper = c.isUpperCase() && (prev.isLowerCase() || prev.isDigit())
                val capitalsThenWord = c.isUpperCase() && prev.isUpperCase() && next?.isLowerCase() == true
                if (lowerToUpper || capitalsThenWord) flush()
            }
            token.append(c)
        }
        flush()
        return out
    }

    /** A vowel sign or other combining mark: part of the letter before it, not a boundary. */
    private fun isMark(c: Char): Boolean {
        val type = Character.getType(c)
        return type == Character.NON_SPACING_MARK.toInt() || type == Character.COMBINING_SPACING_MARK.toInt()
    }

    private fun convert(text: String, join: (List<String>) -> String): String? {
        val result = text.split("\n").joinToString("\n") { line ->
            val words = words(line)
            if (words.isEmpty()) line else join(words)
        }
        return result.takeIf { it != text }
    }
}
