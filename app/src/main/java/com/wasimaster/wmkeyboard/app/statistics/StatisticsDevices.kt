package com.wasimaster.wmkeyboard.app.statistics

import android.content.Context
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.app.SectionHeader
import com.wasimaster.wmkeyboard.app.SettingsGroup
import com.wasimaster.wmkeyboard.app.WmRow
import com.wasimaster.wmkeyboard.core.settings.BackupInstall
import com.wasimaster.wmkeyboard.core.settings.sync.SyncStatistics
import com.wasimaster.wmkeyboard.core.tools.StatsPeriod
import com.wasimaster.wmkeyboard.core.tools.TypingStats
import com.wasimaster.wmkeyboard.core.ui.pluralStringResource
import com.wasimaster.wmkeyboard.core.ui.stringResource
import java.io.File
import java.text.NumberFormat

/**
 * What the Statistics screen shows the figures of (#1625): every device's
 * counts added up, this device's alone, or one other device's alone.
 */
internal object StatsView {
    const val ALL = ""

    /** Not an installation id: those are eight hex characters, and [SyncStatistics.LEGACY] is a word. */
    const val THIS_DEVICE = "this device"

    /** One row of the device list. */
    data class Choice(val view: String, val name: String?, val words: Long, val lastDay: Int?)

    /** Everything the screen draws for one view, read off the counts' files. */
    class Read(
        val entries: List<TypingStats.DayEntry>,
        val totals: TypingStats.Totals,
        val heatmaps: List<TypingStats.Heatmap>,
        /** Empty while no other device's counts are here. */
        val choices: List<Choice>,
        /** The view these figures are of; not the one asked for when that device's counts are gone. */
        val view: String,
    )

    /** Reads the figures for [wanted]. Blocking: call it off the main thread. */
    fun read(context: Context, wanted: String): Read =
        read(context.filesDir, wanted, BackupInstall.deviceLabel(context))

    /** Only ever reads. None of these stores is saved, so no view can write another device's counts as this one's. */
    fun read(filesDir: File, wanted: String, deviceName: String): Read {
        val ownFile = File(filesDir, TypingStats.FILE_PATH)
        val othersText = runCatching { File(filesDir, TypingStats.DEVICES_FILE_PATH).readText() }.getOrNull()
        val others = TypingStats.devices(othersText)
        val view = when {
            others.isEmpty() -> ALL
            wanted == ALL || wanted == THIS_DEVICE || others.any { it.id == wanted } -> wanted
            else -> ALL
        }
        val own = TypingStats(ownFile)
        val all = TypingStats(ownFile).also { it.absorbDevices(othersText) }
        val shown = when (view) {
            ALL -> all
            THIS_DEVICE -> own
            else -> TypingStats(null).also { it.absorbDevices(othersText, only = view) }
        }
        val choices = if (others.isEmpty()) {
            emptyList()
        } else {
            listOf(
                Choice(ALL, null, all.lifetime().words, lastDay(all)),
                Choice(THIS_DEVICE, deviceName, own.lifetime().words, lastDay(own)),
            ) + others.map { Choice(it.id, it.name, it.words, it.lastDay) }
        }
        return Read(shown.dayEntries(), shown.lifetime(), shown.heatmaps(), choices, view)
    }

    private fun lastDay(stats: TypingStats): Int? = stats.dayEntries().lastOrNull()?.epochDay
}

/**
 * Every device with counts here, each with its words and the last day it was
 * typed on. Pressing one shows the whole screen for that device alone.
 */
@Composable
internal fun StatsDeviceRows(choices: List<StatsView.Choice>, selected: String, onSelect: (String) -> Unit) {
    SectionHeader(
        stringResource(R.string.statistics_devices_section),
        info = stringResource(R.string.statistics_devices_info),
    )
    val numbers = NumberFormat.getIntegerInstance()
    SettingsGroup {
        for (choice in choices) {
            item {
                val words = pluralStringResource(
                    R.plurals.statistics_word_count,
                    choice.words.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                    numbers.format(choice.words),
                )
                val lastDay = choice.lastDay?.let { bucketLabel(it, StatsPeriod.DAY) }
                WmRow(
                    title = deviceTitle(choice),
                    subtitle = if (lastDay == null) {
                        words
                    } else {
                        stringResource(R.string.statistics_device_subtitle, words, lastDay)
                    },
                    trailing = { RadioButton(selected = choice.view == selected, onClick = null) },
                    onClick = { onSelect(choice.view) },
                )
            }
        }
    }
}

/**
 * A device's name. One that synced or was backed up before its counts said
 * what it is called goes by the start of its id, which tells two apart.
 */
@Composable
private fun deviceTitle(choice: StatsView.Choice): String = when {
    choice.view == StatsView.ALL -> stringResource(R.string.statistics_devices_all)
    choice.view == StatsView.THIS_DEVICE && choice.name.isNullOrBlank() -> stringResource(R.string.statistics_device_this_unnamed)
    choice.view == StatsView.THIS_DEVICE -> stringResource(R.string.statistics_device_this, choice.name.orEmpty())
    choice.view == SyncStatistics.LEGACY -> stringResource(R.string.statistics_device_legacy)
    choice.name.isNullOrBlank() -> stringResource(R.string.statistics_device_unnamed, choice.view.take(ID_SHOWN))
    else -> choice.name
}

private const val ID_SHOWN = 4
