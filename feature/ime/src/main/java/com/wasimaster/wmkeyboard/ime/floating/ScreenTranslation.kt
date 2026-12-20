package com.wasimaster.wmkeyboard.ime.floating

import android.content.Context
import android.os.SystemClock
import com.wasimaster.wmkeyboard.core.accessibility.ScreenBox
import com.wasimaster.wmkeyboard.core.accessibility.ScreenPieces
import com.wasimaster.wmkeyboard.core.accessibility.ScreenReader
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.TranslateEngine
import com.wasimaster.wmkeyboard.core.tools.TranslateClient
import com.wasimaster.wmkeyboard.core.util.runCancellable
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.ime.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The floating button's Translate the screen (#1592): one press reads the
 * text on screen once, translates it through the Translate tool's list
 * ([ScreenTranslator]) and draws each translation over its text
 * ([ScreenTranslateOverlay]).
 *
 * The work belongs to what is on screen: closing the bar or the overlay, in
 * any way, stops the read and cuts off a request still out. Nothing of it is
 * kept, and neither a text nor a translation is ever logged.
 */
internal class ScreenTranslation(
    private val context: Context,
    private val scope: CoroutineScope,
    private val host: Host,
) {

    /** What it asks of the keyboard. */
    interface Host {
        val settings: KeyboardSettings

        /** The Translate tool's engine in force. */
        val engine: TranslateEngine

        /** The languages the user types in, the one in use first. */
        val typedLanguages: List<String>
        val connected: Boolean
        val keyboardUp: Boolean

        /** The docked keyboard's top edge on screen; null while it is down or floating. */
        fun keyboardTop(): Int?

        /** What to say when nothing was translated, and whether the Translate tool's settings can put it right. */
        fun failure(outcome: ScreenTranslator.Outcome): Pair<String, Boolean>

        /** The overlay came up or went, so Back can close it while the keyboard has the key. */
        fun changed(showing: Boolean)

        /** The on-device stand-in answered (true), or the online list did where it might have (false). */
        fun stoodIn(byDevice: Boolean)

        fun copy(text: String)

        fun openTranslateSettings()

        /** A language picked on the bar: the Translate tool's target from now on (Telegram 17733). */
        fun setTarget(code: String)
    }

    private var job: Job? = null

    /** What was read off the screen this time, to translate again into another language. */
    private var lastRead: ScreenPieces? = null

    private val overlay = ScreenTranslateOverlay(
        context = context,
        onClosed = ::closed,
        onCopy = { host.copy(it) },
        onSettings = ::openSettings,
        onPick = ::pick,
        onLanguage = ::retarget,
    )

    val showing: Boolean get() = overlay.showing

    /** Reads the screen through [reader] and translates it. Pressed again while it is up, closes it. */
    fun start(reader: ScreenReader) {
        if (overlay.showing) {
            overlay.close()
            return
        }
        val area = overlay.areaAbove(host.keyboardTop().takeIf { host.keyboardUp })
        if (!overlay.open(host.settings, area)) return
        host.changed(true)
        job = scope.launch { run(reader, area) }
    }

    /** Takes it all down, and stops what it was doing. */
    fun close() = overlay.close()

    /** Back: true when there was something of it to close. */
    fun back(): Boolean = overlay.back()

    private suspend fun run(reader: ScreenReader, area: ScreenBox) {
        val settings = host.settings
        val read = read(reader, area)
        if (read == null || read.pieces.isEmpty()) {
            say(R.string.ime_screen_translate_nothing)
            return
        }
        lastRead = read
        translate(read, settings)
    }

    /** [read]'s texts translated by [settings], over the screen. */
    private suspend fun translate(read: ScreenPieces, settings: KeyboardSettings) {
        // Only now: over the app any sooner, the overlay would be in the read's way.
        if (!overlay.cover(read.pieces, takesFocus = !host.keyboardUp)) return
        val translator = ScreenTranslator(
            context = context,
            settings = settings,
            engine = host.engine,
            hints = host.typedLanguages,
            connected = { host.connected },
        )
        val outcome = translator.translate(read.pieces.map { it.text }) { overlay.state.translations = it }
        outcome.stoodIn?.let(host::stoodIn)
        show(outcome, read, settings)
    }

    /** The screen's text; what there is of it after [READ_LIMIT_MS], for an app slow to answer. */
    private suspend fun read(reader: ScreenReader, area: ScreenBox): ScreenPieces? {
        val until = SystemClock.uptimeMillis() + READ_LIMIT_MS
        return withContext(Dispatchers.IO) {
            runCancellable { reader.readPieces(area) { isActive && SystemClock.uptimeMillis() < until } }.getOrNull()
        }
    }

    private suspend fun show(outcome: ScreenTranslator.Outcome, read: ScreenPieces, settings: KeyboardSettings) {
        overlay.state.translations = outcome.translations
        val translated = outcome.translations.any { it != null }
        when {
            translated && (outcome.missed > 0 || read.cut) ->
                overlay.finish(context.getString(R.string.ime_screen_translate_partly))
            translated -> overlay.finish(null)
            outcome.missed > 0 -> {
                val (message, fixable) = host.failure(outcome)
                overlay.finish(message, fixable)
                closeLater()
            }
            else -> say(R.string.ime_screen_translate_same, TranslateClient.languageName(settings.translateTargetLang))
        }
    }

    /** Puts a message on the bar, which closes by itself after a while. */
    private suspend fun say(message: Int, vararg arguments: Any) {
        overlay.finish(context.safeString(message, *arguments))
        closeLater()
    }

    /** In this job, so closing it first, or starting again, calls this off. */
    private suspend fun closeLater() {
        delay(MESSAGE_MS)
        overlay.close()
    }

    /** The language chip: the message's own closing is called off while a language is picked. */
    private fun pick() {
        job?.cancel()
        job = null
        overlay.pickLanguage(takesFocus = !host.keyboardUp)
    }

    /** The same screen again, into [code], which the Translate tool keeps as its language too. */
    private fun retarget(code: String) {
        val read = lastRead ?: return overlay.close()
        host.setTarget(code)
        val settings = host.settings.copy(translateTargetLang = code)
        overlay.state.settings = settings
        job?.cancel()
        job = scope.launch { translate(read, settings) }
    }

    private fun openSettings() {
        overlay.close()
        host.openTranslateSettings()
    }

    private fun closed() {
        job?.cancel()
        job = null
        lastRead = null
        host.changed(false)
    }

    private companion object {
        /** The longest a read waits on an app that is slow to answer. */
        const val READ_LIMIT_MS = 10_000L

        /** How long a message stays on the bar with nothing else to show. */
        const val MESSAGE_MS = 8_000L
    }
}
