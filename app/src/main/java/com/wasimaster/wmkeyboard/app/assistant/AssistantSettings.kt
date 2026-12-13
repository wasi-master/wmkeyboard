package com.wasimaster.wmkeyboard.app.assistant

import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.GlideVocabulary
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.ToolKey
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The settings the Settings assistant (#788) may change, and nothing else.
 *
 * Search hands the assistant every row there is, by title and place, so it can
 * explain and open any of them. Changing one is a narrower promise: a setting
 * is on this list only when it has a value the assistant can read, a type it
 * can check a proposal against, and a setter in [SettingsRepository] that the
 * settings screen itself calls. A raw preference write or a backup import
 * would skip the setter's own rules, so neither is a way in.
 *
 * A dozen are written out below. The rest, about a thousand (#1798), are in
 * [AssistantSettingsTable], which `scripts/build_assistant_settings.py` reads
 * out of the settings screens. That script also says what stays out: anything
 * secret or about who may reach the keyboard (no keys, no addresses, no
 * account, no lock, no backup), and any row whose switch does more than write
 * its value, such as asking for a permission or downloading something. Those
 * rows can still be opened; their values never reach the model, because
 * nothing here can read them.
 *
 * [name] is what the model names a setting by. It is stable across languages
 * and builds, unlike the title, which is translated.
 */
internal sealed class AssistantSetting(
    val name: String,
    @StringRes val titleRes: Int,
) {
    /** The current value, written the way the model reads and writes it. */
    abstract fun read(settings: KeyboardSettings): String

    /** [raw] as this setting's value, written canonically, or null when it is not one. */
    abstract fun parse(raw: String): String?

    /** Writes a value [parse] accepted, through the screen's own setter. */
    abstract suspend fun write(repository: SettingsRepository, value: String)

    /** What the model is told the setting accepts. */
    abstract val accepts: String

    /**
     * The field of a theme that stands in for this setting while it is set,
     * as [com.wasimaster.wmkeyboard.app.themePin] says on the setting's own
     * row, or null for a setting no theme replaces.
     */
    internal var pinned: ((ThemeSpec) -> Any?)? = null

    class Switch(
        name: String,
        @StringRes titleRes: Int,
        private val get: (KeyboardSettings) -> Boolean,
        private val set: suspend SettingsRepository.(Boolean) -> Unit,
    ) : AssistantSetting(name, titleRes) {
        override fun read(settings: KeyboardSettings) = get(settings).toString()

        override fun parse(raw: String): String? = when (raw.trim().lowercase()) {
            "true", "on", "yes", "1" -> "true"
            "false", "off", "no", "0" -> "false"
            else -> null
        }

        override suspend fun write(repository: SettingsRepository, value: String) =
            repository.set(value == "true")

        override val accepts = "true or false"
    }

    class Number(
        name: String,
        @StringRes titleRes: Int,
        val range: IntRange,
        private val unit: String,
        private val get: (KeyboardSettings) -> Int,
        private val set: suspend SettingsRepository.(Int) -> Unit,
        /** What 0 is called where 0 is not an amount: the row's word for it, and that word for the model. */
        val zero: Pair<Int, String>? = null,
    ) : AssistantSetting(name, titleRes) {
        override fun read(settings: KeyboardSettings) = get(settings).toString()

        override fun parse(raw: String): String? {
            if (zero != null && raw.trim().equals(zero.second, ignoreCase = true)) return "0"
            return raw.trim().removeSuffix(unit).trim().toIntOrNull()?.takeIf { it in range }?.toString()
        }

        override suspend fun write(repository: SettingsRepository, value: String) =
            repository.set(value.toInt())

        override val accepts = buildString {
            append("a whole number from ").append(withUnit(range.first.toString()))
            append(" to ").append(withUnit(range.last.toString()))
            if (zero != null) append(", 0 for ").append(zero.second)
        }

        /** [value] with its unit, the way a card shows it: `300 ms`. */
        fun withUnit(value: String) = measured(value, unit)
    }

    /** A number with a fraction, such as a ×1.25 size: read and written to two places. */
    class Decimal(
        name: String,
        @StringRes titleRes: Int,
        val range: ClosedFloatingPointRange<Float>,
        private val unit: String,
        private val get: (KeyboardSettings) -> Float,
        private val set: suspend SettingsRepository.(Float) -> Unit,
        val zero: Pair<Int, String>? = null,
    ) : AssistantSetting(name, titleRes) {
        override fun read(settings: KeyboardSettings) = plain(get(settings))

        override fun parse(raw: String): String? {
            if (zero != null && raw.trim().equals(zero.second, ignoreCase = true)) return "0"
            return raw.trim().removePrefix("×").removeSuffix(unit).trim().toFloatOrNull()?.takeIf { it in range }?.let { plain(it) }
        }

        override suspend fun write(repository: SettingsRepository, value: String) =
            repository.set(value.toFloat())

        override val accepts = buildString {
            append("a number from ").append(withUnit(plain(range.start)))
            append(" to ").append(withUnit(plain(range.endInclusive)))
            if (zero != null) append(", 0 for ").append(zero.second)
        }

        fun withUnit(value: String) = measured(value, unit)

        private companion object {
            /** `1.25`, `1.5`, `2`: two places at most, and no zeros that say nothing. */
            fun plain(value: Float): String =
                String.format(Locale.ROOT, "%.2f", value).trimEnd('0').removeSuffix(".").let { if (it == "-0") "0" else it }
        }
    }

    /**
     * One of a fixed set of options, named by the enum constant: the model
     * reads and writes the name, and a card shows the option's label.
     */
    class Choice(
        name: String,
        @StringRes titleRes: Int,
        /** Each option's canonical name with the label it is shown by. */
        val options: List<Pair<String, Int>>,
        private val get: (KeyboardSettings) -> String,
        private val set: suspend SettingsRepository.(String) -> Unit,
    ) : AssistantSetting(name, titleRes) {
        override fun read(settings: KeyboardSettings) = get(settings)

        override fun parse(raw: String): String? =
            options.firstOrNull { it.first.equals(raw.trim(), ignoreCase = true) }?.first

        override suspend fun write(repository: SettingsRepository, value: String) =
            repository.set(value)

        override val accepts = "one of " + options.joinToString { it.first }

        /** The label resource of [value], or 0 for a value that is not an option. */
        @StringRes
        fun labelOf(value: String): Int = options.firstOrNull { it.first == value }?.second ?: 0
    }

    /**
     * The tools pinned to the toolbar, in order, as their names with commas
     * between: "hide most of the toolbar, keep only clipboard and voice"
     * (#1798). A plugin, a custom button or a folder on the bar is written the
     * way it is stored, so a proposal that keeps one can name it.
     */
    class Tools(
        name: String,
        @StringRes titleRes: Int,
        private val get: (KeyboardSettings) -> List<ToolKey>,
        private val set: suspend SettingsRepository.(List<ToolKey>) -> Unit,
    ) : AssistantSetting(name, titleRes) {
        override fun read(settings: KeyboardSettings) = written(get(settings))

        override fun parse(raw: String): String? {
            val keys = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { word ->
                ToolKey.of(word) ?: ToolKey.of(word.uppercase(Locale.ROOT).replace(' ', '_')) ?: return null
            }
            return if (keys.isEmpty()) null else written(keys.distinct())
        }

        override suspend fun write(repository: SettingsRepository, value: String) = repository.set(keysOf(value))

        override val accepts: String
            get() = "tools in order, with commas between, from: " + ToolbarTool.entries.joinToString { it.name }

        /** The tools [value] names, in its order. */
        fun keysOf(value: String): List<ToolKey> = value.split(',').mapNotNull { ToolKey.of(it) }

        private fun written(keys: List<ToolKey>) = keys.joinToString(", ") { it.token }
    }

    companion object {
        /** [GestureSettings.frequencyWeight] as the assistant reads it: a percentage, 0 for the language's own. */
        internal fun frequencyPercent(weight: Float): Int = (weight * 100f).roundToInt()

        /** [value] with [unit] after it: `300 ms`, `50%`, `2` for a plain count. */
        private fun measured(value: String, unit: String): String = when (unit) {
            "" -> value
            "%", "×" -> value + unit
            else -> "$value $unit"
        }

        /** The ones written out here, under names that predate the table. */
        val byHand: List<AssistantSetting> = listOf(
            Switch("autocorrect", R.string.typing_autocorrect_title, { it.correction.enabled }, { setAutocorrect(it) }),
            Switch("suggestions", R.string.typing_suggestions_title, { it.suggestions }, { setSuggestions(it) }),
            Switch(
                "auto_capitalize", R.string.typing_auto_capitalize_title,
                { it.autoText.capitalize }, { setAutoCapitalize(it) },
            ),
            Switch(
                "space_after_punctuation", R.string.typing_auto_space_punctuation_title,
                { it.autoText.spaceAfterPunctuation }, { setAutoSpaceAfterPunctuation(it) },
            ),
            Switch(
                "space_after_suggestion", R.string.typing_space_after_suggestion_title,
                { it.suggestionStrip.autoSpaceAfterSuggestion }, { setAutoSpaceAfterSuggestion(it) },
            ),
            Switch("glide_typing", R.string.typing_glide_typing_title, { it.gestureTyping }, { setGestureTyping(it) }),
            Switch(
                "two_thumb_typing", R.string.typing_two_thumb_title,
                { it.gesture.twoThumbGlide }, { setGestureTwoThumb(it) },
            ),
            Switch("number_row", R.string.layout_number_row_title, { it.numberRow }, { setNumberRow(it) }),
            Switch("key_vibration", R.string.keypress_haptics_title, { it.haptics.enabled }, { setHapticFeedback(it) }),
            Switch("key_sound", R.string.hardware_sound_key_title, { it.sound.enabled }, { setKeySound(it) }),
            Switch(
                "live_wpm_on_spacebar", R.string.typing_spacebar_live_wpm_title,
                { it.spacebarLiveWpm }, { setSpacebarLiveWpm(it) },
            ),
            Number(
                "long_press_delay", R.string.keypress_long_press_delay_title, 100..3000, "ms",
                { it.longPressDelayMs }, { setLongPressDelayMs(it) },
            ),
            // The two the glide check-up fits (issue #966 §5.5). Here so its
            // proposals are AssistantProposals with the same apply and undo
            // rules as the assistant's.
            Choice(
                "glide_vocabulary", R.string.typing_glide_vocabulary_title,
                GlideVocabulary.entries.map { it.name to it.labelRes },
                { it.gesture.vocabulary.name },
                { setGestureVocabulary(GlideVocabulary.valueOf(it)) },
            ),
            Number(
                "glide_frequency_weight", R.string.typing_glide_checkup_frequency_title, 0..100, "%",
                { frequencyPercent(it.gesture.frequencyWeight) },
                { setGestureFrequencyWeight(it / 100f) },
            ),
            Tools(
                "toolbar_tools", R.string.settings_assistant_pinned_tools,
                { it.toolbarTools }, { setToolbarTools(it) },
            ),
        )

        val all: List<AssistantSetting> by lazy { byHand + AssistantSettingsTable.all }

        private val names: Map<String, AssistantSetting> by lazy { all.associateBy { it.name } }

        private val titles: Map<Int, AssistantSetting> by lazy {
            all.filter { it.titleRes != 0 }.associateBy { it.titleRes }
        }

        fun byName(name: String): AssistantSetting? = names[name.trim().lowercase()]

        /** The changeable setting a row titled by [titleRes] is, or null for one that can only be opened. */
        fun byTitle(@StringRes titleRes: Int): AssistantSetting? = titles[titleRes]
    }
}

/**
 * A stretch of [AssistantSettingsTable]: up to fifty settings whose values are
 * read and written by their place in it. One `when` each way rather than two
 * lambdas a setting, which for a thousand settings would be two thousand
 * classes in the app.
 */
internal abstract class AssistantRows {
    abstract fun settings(): List<AssistantSetting>

    /** Setting [row]'s value, in the type its setter takes; a [choice]'s as its option's name. */
    abstract fun read(row: Int, s: KeyboardSettings): Any

    abstract suspend fun write(row: Int, r: SettingsRepository, v: Any)

    /** What [theme] puts in place of setting [row], or null when it leaves it alone. */
    open fun pin(row: Int, theme: ThemeSpec): Any? = null

    protected fun switch(row: Int, name: String, @StringRes titleRes: Int): AssistantSetting =
        AssistantSetting.Switch(name, titleRes, { read(row, it) as Boolean }, { write(row, this, it) }).pinnable(row)

    protected fun number(
        row: Int,
        name: String,
        @StringRes titleRes: Int,
        range: IntRange,
        unit: String,
        zero: Pair<Int, String>? = null,
    ): AssistantSetting =
        AssistantSetting.Number(name, titleRes, range, unit, { read(row, it) as Int }, { write(row, this, it) }, zero)
            .pinnable(row)

    /** A fraction the app shows as a percentage: 0.5 is 50. */
    protected fun percent(
        row: Int,
        name: String,
        @StringRes titleRes: Int,
        range: IntRange,
        zero: Pair<Int, String>? = null,
    ): AssistantSetting = AssistantSetting.Number(
        name, titleRes, range, "%",
        { (read(row, it) as Float).times(PERCENT).roundToInt() },
        { write(row, this, it / PERCENT) },
        zero,
    ).pinnable(row)

    protected fun decimal(
        row: Int,
        name: String,
        @StringRes titleRes: Int,
        range: ClosedFloatingPointRange<Float>,
        unit: String,
        zero: Pair<Int, String>? = null,
    ): AssistantSetting =
        AssistantSetting.Decimal(name, titleRes, range, unit, { read(row, it) as Float }, { write(row, this, it) }, zero)
            .pinnable(row)

    protected fun choice(row: Int, name: String, @StringRes titleRes: Int, options: List<Pair<String, Int>>): AssistantSetting =
        AssistantSetting.Choice(name, titleRes, options, { read(row, it) as String }, { write(row, this, it) }).pinnable(row)

    private fun AssistantSetting.pinnable(row: Int): AssistantSetting = also { it.pinned = { theme -> pin(row, theme) } }

    private companion object {
        const val PERCENT = 100f
    }
}

/**
 * One change the assistant proposed: [from] is what the setting held when it
 * was proposed, [to] what it would become. Applied at most once, and only while
 * the setting still holds [from]; undone only while it still holds [to], so an
 * undo never writes over a change the user made by hand since.
 */
internal data class AssistantProposal(
    val id: Int,
    val setting: AssistantSetting,
    val from: String,
    val to: String,
    val state: State = State.PROPOSED,
) {
    enum class State { PROPOSED, APPLIED, UNDONE, STALE, DISMISSED }
}

/** Why an Apply or an Undo did nothing. [WRITE_FAILED]: the setting could not be saved. */
internal enum class AssistantRefusal { NOT_PROPOSED, CHANGED_SINCE, INVALID, WRITE_FAILED }

/**
 * The rules for acting on a proposal, apart from any screen or coroutine, so
 * the tests can hold them to it. [current] reads the live settings.
 */
internal object AssistantProposals {

    /** What [proposal] may do now: null when Apply is allowed, else why not. */
    fun applyRefusal(proposal: AssistantProposal, current: KeyboardSettings): AssistantRefusal? = when {
        proposal.state != AssistantProposal.State.PROPOSED -> AssistantRefusal.NOT_PROPOSED
        proposal.setting.parse(proposal.to) != proposal.to -> AssistantRefusal.INVALID
        proposal.setting.read(current) != proposal.from -> AssistantRefusal.CHANGED_SINCE
        else -> null
    }

    /** Null when Undo is allowed, else why not. */
    fun undoRefusal(proposal: AssistantProposal, current: KeyboardSettings): AssistantRefusal? = when {
        proposal.state != AssistantProposal.State.APPLIED -> AssistantRefusal.NOT_PROPOSED
        proposal.setting.read(current) != proposal.to -> AssistantRefusal.CHANGED_SINCE
        else -> null
    }
}
