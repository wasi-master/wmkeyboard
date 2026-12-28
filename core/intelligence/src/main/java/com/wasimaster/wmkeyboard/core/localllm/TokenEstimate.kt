package com.wasimaster.wmkeyboard.core.localllm

/** How long a text is to a language model, without the model's own tokenizer. */
object TokenEstimate {

    /**
     * About how many tokens [text] is. A Latin letter is a quarter of one or
     * so, an accented or a Cyrillic one half, and a script written without an
     * alphabet's few letters takes one or more a character. Counted a little
     * high: too short is an answer, too long is an error.
     */
    fun of(text: String): Int {
        var tenths = 0L
        for (c in text) {
            tenths += when {
                c.code < 0x80 -> if (c.isLetterOrDigit() || c == ' ') 3 else 6
                c.code < 0x0700 -> 6
                c in '\u3000'..'\u9FFF' || c in '\uAC00'..'\uD7AF' -> 10
                else -> 14
            }
        }
        return ((tenths + 9) / 10).toInt()
    }
}
