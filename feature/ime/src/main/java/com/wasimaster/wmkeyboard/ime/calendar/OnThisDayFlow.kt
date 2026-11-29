package com.wasimaster.wmkeyboard.ime.calendar

import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.tools.calendar.EventDate
import com.wasimaster.wmkeyboard.core.tools.calendar.OnThisDay
import com.wasimaster.wmkeyboard.core.tools.calendar.OnThisDayCache
import com.wasimaster.wmkeyboard.core.tools.calendar.OnThisDayClient
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The calendar's "On this day" face (#1589): the day it is for, and what is known of it. */
data class OnThisDayUi(
    val date: EventDate,
    /** The day's events; null while there are none to show yet. */
    val found: OnThisDay? = null,
    /** Why nothing is being fetched, with no kept list to show instead. */
    val held: OnThisDayHeld? = null,
    /** What went wrong with a fetch that was made, in words for the user. */
    val error: String? = null,
)

/** What is holding a fetch back. */
enum class OnThisDayHeld { OFFLINE, DATA_SAVING, INCOGNITO }

/** What the network allows "On this day" right now, read from the service at each fetch. */
internal data class OnThisDayNet(
    val online: Boolean = true,
    val dataSaving: Boolean = false,
    val incognito: Boolean = false,
)

/**
 * The calendar's "On this day" (#1589). Nothing is asked of Wikimedia until
 * the user opens it on a day, or steps to the day beside it there. A day
 * already fetched comes from [OnThisDayCache]. Any other is fetched only
 * while online and out of incognito, where nothing is fetched or kept; while
 * data saving is on, the face asks once before it uses the network.
 */
internal class OnThisDayFlow(
    private val state: MutableStateFlow<CalendarUi>,
    private val scope: CoroutineScope,
    private val cache: () -> OnThisDayCache,
    /** The Wikipedia to read, as [OnThisDayClient.languageFor] picks it. */
    private val language: () -> String,
    private val net: () -> OnThisDayNet,
    /** A failed request in words. */
    private val describe: (IOException?) -> String,
) {

    private var job: Job? = null

    /** Data saving was answered with "go ahead", until the calendar is closed. */
    private var dataAllowed = false

    /** Opens the face on [date]. */
    fun open(date: EventDate) {
        state.update { it.copy(view = CalendarView.ON_THIS_DAY) }
        load(date)
    }

    /** Moves the open face to [date]. Stepping past a day too fast to read it does not fetch it. */
    fun step(date: EventDate) = load(date, wait = STEP_WAIT_MS)

    fun retry() {
        state.value.onThisDay?.let { load(it.date) }
    }

    /** The keyboard is back: another language may be picked, or what held a fetch back may be over. */
    fun refresh() {
        val shown = state.value.onThisDay ?: return
        val found = shown.found
        if (shown.held != null || (found != null && found.language != language())) load(shown.date)
    }

    fun allowData() {
        dataAllowed = true
        retry()
    }

    /** Back to the calendar. */
    fun close() {
        job?.cancel()
        state.update {
            if (it.view == CalendarView.ON_THIS_DAY) it.copy(view = CalendarView.MONTH, onThisDay = null) else it.copy(onThisDay = null)
        }
    }

    /** The calendar was closed: a "go ahead" was for that visit. */
    fun end() {
        dataAllowed = false
        close()
    }

    private fun load(date: EventDate, wait: Long = 0) {
        job?.cancel()
        val wiki = language()
        state.update { it.copy(onThisDay = OnThisDayUi(date)) }
        job = scope.launch {
            val files = cache()
            val kept = withContext(Dispatchers.IO) { files.read(wiki, date.month, date.day) }
            if (kept != null) {
                // An old list still beats none while its replacement is on its way.
                show(date) { it.copy(found = kept) }
                if (OnThisDayCache.isFresh(kept, System.currentTimeMillis())) return@launch
            }
            delay(wait)
            val held = held()
            if (held != null) {
                if (kept == null) show(date) { it.copy(held = held) }
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                runCatching { OnThisDayClient.fetch(wiki, date.month, date.day).also { files.write(it) } }
            }
            result
                .onSuccess { got -> show(date) { it.copy(found = got) } }
                .onFailure { e -> if (kept == null) show(date) { it.copy(error = describe(e as? IOException)) } }
        }
    }

    private fun held(): OnThisDayHeld? {
        val now = net()
        return when {
            now.incognito -> OnThisDayHeld.INCOGNITO
            // With the network permission switched off the request itself says so, and how to undo it.
            !now.online && !OfflineBuild.active -> OnThisDayHeld.OFFLINE
            now.dataSaving && !dataAllowed -> OnThisDayHeld.DATA_SAVING
            else -> null
        }
    }

    private fun show(date: EventDate, change: (OnThisDayUi) -> OnThisDayUi) {
        state.update { s -> s.onThisDay?.takeIf { it.date == date }?.let { s.copy(onThisDay = change(it)) } ?: s }
    }

    private companion object {
        const val STEP_WAIT_MS = 600L
    }
}
