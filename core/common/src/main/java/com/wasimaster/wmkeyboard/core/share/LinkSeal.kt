package com.wasimaster.wmkeyboard.core.share

import java.util.zip.CRC32

/**
 * The two characters in front of what a [LinkCoder] wrote: one bit for a later
 * format, and eleven that say whether the rest arrived whole. A letter lost or
 * changed on the way gets past them once in two thousand times, and then still
 * has to come out as something.
 */
object LinkSeal {

    const val LENGTH = 2

    /** Set in the first character by a format this one is not. */
    private const val LATER = 32
    private const val CHECK = 0x7FF

    sealed interface Opened {
        data class Whole(val body: String) : Opened

        /** Made by a later version. */
        data object Newer : Opened
        data object Damaged : Opened
    }

    fun seal(body: String): String {
        val check = check(body)
        return "${LinkCoder.ALPHABET[check shr 6]}${LinkCoder.ALPHABET[check and 63]}$body"
    }

    /** What is in [text], which may have a full stop or a bracket of the message around it at either end. */
    fun open(text: String): Opened {
        val clean = text.trim { it !in LinkCoder.ALPHABET }
        if (clean.length <= LENGTH || clean.any { it !in LinkCoder.ALPHABET }) return Opened.Damaged
        if (LinkCoder.digit(clean[0]) >= LATER) return Opened.Newer
        val body = clean.substring(LENGTH)
        return if (seal(body) == clean) Opened.Whole(body) else Opened.Damaged
    }

    private fun check(body: String): Int =
        (CRC32().apply { update(body.toByteArray(Charsets.US_ASCII)) }.value and CHECK.toLong()).toInt()
}
