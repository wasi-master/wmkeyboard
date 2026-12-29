package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.icons.IconOverrides
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * A button the user made for the toolbar, the toolbox and the floating button:
 * another app's shortcut (#1213), a switch over one of the keyboard's own
 * settings, a jump to a settings page (#1236), a fixed text it types
 * in one tap (#1739), or a switch to another keyboard app (#993).
 *
 * Fixed tools are [ToolbarTool] values; these cannot be, since there is one
 * per shortcut the user picks, so what a button is lives in a list of its
 * own. Where it is lives in the tool lists, as a [ToolKey.Custom] entry
 * (#1345): pinned to the toolbar, at a cell of the toolbox grid, in a folder,
 * hidden, ranked by use, exactly as a built-in tool is, and dragged between
 * them the same way. The floating button names one by [id] (`custom:<id>`).
 */
data class CustomButton(
    /** Stable for the button's life: `c1`, `c2`, …; see [nextCustomButtonId]. */
    val id: String,
    val kind: CustomButtonKind,
    /**
     * What the button runs. For [CustomButtonKind.SHORTCUT], an `intent:` URI
     * (Android's own `Intent.toUri` form), a launcher shortcut
     * `ls:<profile serial>:<package>/<shortcut id>`, or an app screen only
     * Shizuku or root can open, `am:<package>/<activity class>` (#1405); for
     * [CustomButtonKind.SETTING], a [CustomToggle] name; for
     * [CustomButtonKind.PAGE], a [CustomPage] name; for
     * [CustomButtonKind.PLUGIN] (read only to migrate it), a plugin's id;
     * for [CustomButtonKind.TEXT], the text it types, as it was written;
     * for [CustomButtonKind.AI], an AI action's id (#1890); for
     * [CustomButtonKind.GENERATE], a [GeneratorPreset] as
     * [GeneratorPreset.encode] writes it (#1882); for
     * [CustomButtonKind.KEYBOARD], another keyboard's input-method id, the
     * `package/.ServiceClass` a switch-keyboard key carries too (#993).
     */
    val target: String,
    /** The name it shows. Blank: the catalogue's own name for a switch or a page. */
    val label: String = "",
    /** The app a shortcut belongs to: its icon stands in when the shortcut's own is missing. */
    val packageName: String = "",
    /**
     * Where the button goes when it is first placed: pinned to the toolbar, or
     * (false) into the toolbox. Read only for a button no tool list holds yet
     * ([placedCustomButtons]): a new one, or one made before buttons were
     * tools (#1345). After that the lists decide, and a drag moves it.
     */
    val onToolbar: Boolean = true,
    /**
     * The icon it wears instead of its own (#1375), on the toolbar, in the
     * toolbox and on the floating button alike, named as the Icons screen
     * names one: a bundled glyph (`b:`), one of the user's own pictures
     * (`u:`), or a drawable out of a launcher icon pack installed on the phone
     * (`s:<package>/<drawable>`). Blank wears the shortcut's picture, or the
     * switch's or page's glyph.
     */
    val icon: String = "",
) {
    /** The switch this button flips, or null for another kind (or one this build dropped). */
    val toggle: CustomToggle?
        get() = if (kind == CustomButtonKind.SETTING) CustomToggle.entries.firstOrNull { it.name == target } else null

    /** The page this button opens, or null. */
    val page: CustomPage?
        get() = if (kind == CustomButtonKind.PAGE) CustomPage.entries.firstOrNull { it.name == target } else null

    /** Whether this build can still run the button: a switch or a page it no longer has cannot. */
    val usable: Boolean
        get() = when (kind) {
            CustomButtonKind.SHORTCUT -> target.isNotBlank()
            CustomButtonKind.SETTING -> toggle != null
            CustomButtonKind.PAGE -> page != null
            // A tool of its own now ([ToolKey.Plugin]); the button is only
            // read to be moved there, by SettingsRepository.migratePluginTiles.
            CustomButtonKind.PLUGIN -> false
            CustomButtonKind.TEXT -> target.isNotEmpty()
            CustomButtonKind.AI -> target.isNotBlank()
            CustomButtonKind.GENERATE -> GeneratorPreset.decode(target) != null
            // Still there when that keyboard is turned off: a tap then opens
            // Android's list of keyboards, as the key does.
            CustomButtonKind.KEYBOARD -> target.isNotBlank()
        }

    /** What a generator button makes, or null for another kind. */
    val generator: GeneratorPreset?
        get() = if (kind == CustomButtonKind.GENERATE) GeneratorPreset.decode(target) else null
}

/**
 * [PLUGIN] was a plugin's tile, before plugins became tools of their own
 * ([ToolKey.Plugin]). Kept so a stored one still decodes and can be migrated;
 * nothing makes one any more. [TEXT] types its [CustomButton.target] into
 * the field, like a snippet without a trigger (#1739). [AI] runs one AI
 * action on the selection, else the field, and puts the answer in place the
 * way the AI panel's Replace does (#1890). [GENERATE] types a new password,
 * PIN or passphrase made to options of its own (#1882). [KEYBOARD] hands the
 * field to another keyboard app (#993), so a tool's hold can open a voice
 * keyboard.
 */
enum class CustomButtonKind { SHORTCUT, SETTING, PAGE, PLUGIN, TEXT, AI, GENERATE, KEYBOARD }

/**
 * What a [CustomButtonKind.GENERATE] button types (#1882): a password, a PIN
 * or a passphrase, made to options of its own that leave the Password
 * generator tool's untouched. A button for a site that takes five characters
 * and no symbols sits beside the tool set up for everything else.
 *
 * Stored as the button's target, `password;len=5;upper=1;digits=1;symbols=0`,
 * `pin;len=6` or `phrase;words=4;sep=-;caps=0;digit=0`: one line, so the
 * button list's JSON stays as it was. A field it does not know is skipped and
 * a missing one takes its default, so a newer build's preset still reads.
 */
data class GeneratorPreset(
    val mode: Mode = Mode.PASSWORD,
    /** Characters of a password, or digits of a PIN. */
    val length: Int = 16,
    val upper: Boolean = true,
    val digits: Boolean = true,
    val symbols: Boolean = true,
    /** Words of a passphrase. */
    val words: Int = 4,
    /** Between a passphrase's words: one of [SEPARATORS]. */
    val separator: String = "-",
    /** A passphrase's words with capitals. */
    val capitalize: Boolean = false,
    /** A digit on the end of a passphrase. */
    val wordDigit: Boolean = false,
) {
    enum class Mode(val token: String) { PASSWORD("password"), PIN("pin"), PASSPHRASE("phrase") }

    /** The same preset with every number in its range and a separator the list knows. */
    fun clamped(): GeneratorPreset = copy(
        length = length.coerceIn(if (mode == Mode.PIN) PIN_LENGTHS else PASSWORD_LENGTHS),
        words = words.coerceIn(WORD_COUNTS),
        separator = separator.takeIf { it in SEPARATORS } ?: "-",
    )

    fun encode(): String {
        val p = clamped()
        fun flag(on: Boolean) = if (on) "1" else "0"
        return when (p.mode) {
            Mode.PASSWORD ->
                "${p.mode.token};len=${p.length};upper=${flag(p.upper)};digits=${flag(p.digits)};symbols=${flag(p.symbols)}"
            Mode.PIN -> "${p.mode.token};len=${p.length}"
            Mode.PASSPHRASE ->
                "${p.mode.token};words=${p.words};sep=${p.separator};caps=${flag(p.capitalize)};digit=${flag(p.wordDigit)}"
        }
    }

    companion object {
        /** What the Password generator tool allows too: PasswordGen clamps to the same. */
        val PASSWORD_LENGTHS = 4..128
        val PIN_LENGTHS = 4..12
        val WORD_COUNTS = 2..12

        /** The separators the tool cycles through, in its order; empty is none. */
        val SEPARATORS = listOf("-", ".", "_", " ", "")

        /** The preset [target] names, or null when it names no mode this build has. */
        fun decode(target: String): GeneratorPreset? {
            val parts = target.split(';')
            val mode = Mode.entries.firstOrNull { it.token == parts.first() } ?: return null
            val fields = parts.drop(1).associate { it.substringBefore('=') to it.substringAfter('=', "") }
            val base = GeneratorPreset(mode = mode, length = if (mode == Mode.PIN) 6 else 16)
            fun int(key: String, default: Int) = fields[key]?.toIntOrNull() ?: default
            fun flag(key: String, default: Boolean) = fields[key]?.let { it == "1" } ?: default
            return base.copy(
                length = int("len", base.length),
                upper = flag("upper", base.upper),
                digits = flag("digits", base.digits),
                symbols = flag("symbols", base.symbols),
                words = int("words", base.words),
                separator = fields["sep"] ?: base.separator,
                capitalize = flag("caps", base.capitalize),
                wordDigit = flag("digit", base.wordDigit),
            ).clamped()
        }
    }
}

/**
 * The settings a custom button can flip (#1236): on/off ones the keyboard
 * reads live, so a tap shows at once. The button is lit while [isOn].
 * Each entry is one getter and one setter, so the list is a chosen one.
 *
 * A hold on the button opens the switch's own row in Settings (#1356):
 * [settingRow] is that row's title resource name, which the settings app
 * finds, scrolls to and flashes; [route] is the screen to open when there is
 * no single row to point at.
 */
enum class CustomToggle(val settingRow: String?, val route: String) {
    NUMBER_ROW("layout_number_row_title", "layout/size"),
    KEY_HINTS("keypress_long_press_hints_title", "keypress/shortcuts"),
    SYMBOL_ROW("rows_symbol_row_title", "rows"),
    SUGGESTIONS("typing_suggestions_title", "typing/suggestions"),
    GLIDE_TYPING("typing_glide_typing_title", "typing/gestures"),
    AUTO_CAPITALIZE("typing_auto_capitalize_title", "typing/writing"),
    KEY_SOUND("hardware_sound_key_title", "keypress/haptics"),
    VIBRATION("keypress_haptics_title", "keypress/haptics"),
    KEY_POPUP("keypress_popup_title", "keypress/popup"),
    TOOLBAR_LABELS("appearance_toolbar_labels_title", "appearance/toolbar"),
    REDUCE_MOTION("accessibility_reduce_motion_title", "accessibility"),
    SECOND_TOOLBAR("appearance_second_toolbar_title", "appearance/toolbar"),
    // #1356.
    AUTOCORRECT("typing_autocorrect_title", "typing/corrections"),
    DOUBLE_SPACE_PERIOD("typing_double_space_title", "typing/writing"),
    SPACE_AFTER_PUNCTUATION("typing_auto_space_punctuation_title", "typing/writing"),
    ARROW_ROW("layout_arrow_row_title", "layout/arrowrow"),
    SPLIT_KEYBOARD("layout_split_title", "layout/onehanded"),
    INCOGNITO("privacy_incognito_title", "privacy"),
    /**
     * Dark keys rather than light: on for Dark or AMOLED. Off turns the mode
     * to Light, on to Dark, so a press always changes what the board looks
     * like, even from Follow the system. An automatic day and night theme
     * pair still decides over it.
     */
    DARK_THEME(null, "themes/modes"),
    // #612: off for the one copy whose letters should stay as they are.
    PLAIN_LETTERS("clipboard_plain_letters_title", "cliprules"),
    /**
     * The dedicated emoji row (#1772): lit while it is its own row. Off puts
     * back Button if that is what it was before, else Off.
     */
    EMOJI_ROW("langemoji_emoji_row_title", "emoji"),
    ;

    fun isOn(s: KeyboardSettings): Boolean = when (this) {
        NUMBER_ROW -> s.numberRow
        KEY_HINTS -> s.longPressHints
        SYMBOL_ROW -> s.symbolRowEnabled
        SUGGESTIONS -> s.suggestions
        GLIDE_TYPING -> s.gestureTyping
        AUTO_CAPITALIZE -> s.autoText.capitalize
        KEY_SOUND -> s.sound.enabled
        VIBRATION -> s.haptics.enabled
        KEY_POPUP -> s.popup.enabled
        TOOLBAR_LABELS -> s.toolbarLabels
        REDUCE_MOTION -> s.reduceMotion
        SECOND_TOOLBAR -> s.toolbarBehavior.secondRow
        AUTOCORRECT -> s.correction.enabled
        DOUBLE_SPACE_PERIOD -> s.autoText.doubleSpacePeriod
        SPACE_AFTER_PUNCTUATION -> s.autoText.spaceAfterPunctuation
        ARROW_ROW -> s.layoutBehavior.arrowRow
        SPLIT_KEYBOARD -> s.splitKeyboard
        INCOGNITO -> s.incognito
        DARK_THEME -> s.themeMode == ThemeMode.DARK || s.themeMode == ThemeMode.AMOLED
        PLAIN_LETTERS -> s.clipboard.plainLetters
        EMOJI_ROW -> s.emojiBarMode == EmojiBarMode.ALWAYS
    }
}

/** Writes [toggle] as [on], through the same setter its settings row uses. */
suspend fun SettingsRepository.setCustomToggle(toggle: CustomToggle, on: Boolean) {
    when (toggle) {
        CustomToggle.NUMBER_ROW -> setNumberRow(on)
        CustomToggle.KEY_HINTS -> setLongPressHints(on)
        CustomToggle.SYMBOL_ROW -> setSymbolRowEnabled(on)
        CustomToggle.SUGGESTIONS -> setSuggestions(on)
        CustomToggle.GLIDE_TYPING -> setGestureTyping(on)
        CustomToggle.AUTO_CAPITALIZE -> setAutoCapitalize(on)
        CustomToggle.KEY_SOUND -> setKeySound(on)
        CustomToggle.VIBRATION -> setHapticFeedback(on)
        CustomToggle.KEY_POPUP -> setKeyPopup(on)
        CustomToggle.TOOLBAR_LABELS -> setToolbarLabels(on)
        CustomToggle.REDUCE_MOTION -> setReduceMotion(on)
        CustomToggle.SECOND_TOOLBAR -> setSecondToolbar(on)
        CustomToggle.AUTOCORRECT -> setAutocorrect(on)
        CustomToggle.DOUBLE_SPACE_PERIOD -> setDoubleSpacePeriod(on)
        CustomToggle.SPACE_AFTER_PUNCTUATION -> setAutoSpaceAfterPunctuation(on)
        CustomToggle.ARROW_ROW -> setArrowRow(on)
        CustomToggle.SPLIT_KEYBOARD -> setSplitKeyboard(on)
        CustomToggle.INCOGNITO -> setIncognito(on)
        CustomToggle.DARK_THEME -> setThemeMode(if (on) ThemeMode.DARK else ThemeMode.LIGHT)
        CustomToggle.PLAIN_LETTERS -> setClipboardPlainLetters(on)
        CustomToggle.EMOJI_ROW -> setEmojiRowSwitch(on)
    }
}

/**
 * The settings pages a custom button can open (#1236). [route] is a settings
 * route from the app's allowlist; [FAVOURITES] has none, being the favourites
 * list (#898) that opens over whichever screen is showing.
 */
enum class CustomPage(val route: String?) {
    FAVOURITES(null),
    HOME("home"),
    SEARCH("search"),
    THEMES("themes"),
    LANGUAGES("languages"),
    TYPING("typing"),
    DICTIONARY("dictionary"),
    CLIPBOARD("clipboard"),
    TOOLS("tools"),
    TOOLBAR("appearance/toolbar"),
    KEYPRESS("keypress"),
    CUSTOM_BUTTONS("custom_buttons"),
    // #1356.
    APPEARANCE("appearance"),
    LAYOUT("layout"),
    LAYOUT_SIZE("layout/size"),
    CORRECTIONS("typing/corrections"),
    SUGGESTIONS("typing/suggestions"),
    GESTURES("typing/gestures"),
    HAPTICS("keypress/haptics"),
    EMOJI("emoji"),
    VOICE("voice"),
    AI("ai"),
    PRIVACY("privacy"),
    BACKUP("backup"),
    ACCESSIBILITY("accessibility"),
    STATISTICS("statistics"),
    RESOURCES("resources"),
}

/** The most buttons the list keeps: past this the toolbar has no room left for its tools. */
const val MAX_CUSTOM_BUTTONS = 24

/** The longest name a button keeps. */
const val CUSTOM_BUTTON_LABEL_MAX = 40

/** The longest text a [CustomButtonKind.TEXT] button types; a longer one is a snippet's job. */
const val CUSTOM_BUTTON_TEXT_MAX = 2000

/**
 * The icon sources a [CustomButton.icon] can name. The other two,
 * [IconOverrides.PACK_PREFIX] and [IconOverrides.VARIANT_PREFIX], follow a
 * built-in tool's slot, and a button has none.
 */
private val CUSTOM_ICON_PREFIXES =
    listOf(IconOverrides.BUILTIN_PREFIX, IconOverrides.LIBRARY_PREFIX, IconOverrides.SYSTEM_PACK_PREFIX)

/** Where launcher-shortcut targets start; see [CustomButton.target]. */
const val CUSTOM_LAUNCHER_SHORTCUT_PREFIX = "ls:"

/**
 * Where an app screen opened through the shell starts (#1405): one another
 * app may not start itself, because it asks for a permission or is not
 * exported. See [shellActivityOf].
 */
const val CUSTOM_SHELL_ACTIVITY_PREFIX = "am:"

private val shellPackagePattern = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")
private val shellClassPattern = Regex("[A-Za-z_][A-Za-z0-9_$]*(\\.[A-Za-z_][A-Za-z0-9_$]*)*")

/**
 * The package and full class name an `am:` target names, or null when it is
 * not one or names anything but a plain component. A target can come from a
 * restored backup and ends up on a shell's command line, so nothing outside
 * Java's identifier characters gets through: no space, quote, semicolon or
 * dollar sign at the start.
 */
fun shellActivityOf(target: String): Pair<String, String>? {
    if (!target.startsWith(CUSTOM_SHELL_ACTIVITY_PREFIX)) return null
    val rest = target.removePrefix(CUSTOM_SHELL_ACTIVITY_PREFIX)
    val pkg = rest.substringBefore('/', "")
    var cls = rest.substringAfter('/', "")
    if (cls.startsWith('.')) cls = pkg + cls
    if (!shellPackagePattern.matches(pkg) || !shellClassPattern.matches(cls)) return null
    return pkg to cls
}

/** The `am:` target for [pkg]'s screen [cls]. */
fun shellActivityTarget(pkg: String, cls: String): String = "$CUSTOM_SHELL_ACTIVITY_PREFIX$pkg/$cls"

/** An id no button in this list uses yet. */
fun List<CustomButton>.nextCustomButtonId(): String {
    val taken = mapTo(HashSet()) { it.id }
    var n = 1
    while ("c$n" in taken) n++
    return "c$n"
}

fun List<CustomButton>.customButtonById(id: String?): CustomButton? =
    if (id == null) null else firstOrNull { it.id == id }

/** The ids of the buttons that can be drawn as tools: those this build can still run. */
fun List<CustomButton>.liveCustomToolIds(): Set<String> = mapNotNullTo(HashSet()) { button -> button.id.takeIf { button.usable } }

private fun cleanLabel(label: String): String =
    label.replace('\n', ' ').replace('\t', ' ').trim().take(CUSTOM_BUTTON_LABEL_MAX)

/**
 * One id each, at most [MAX_CUSTOM_BUTTONS], names cleaned. A text button's
 * text is kept as written, spaces and line breaks included, only cut to
 * [CUSTOM_BUTTON_TEXT_MAX]; an empty one is dropped.
 */
fun List<CustomButton>.normalizedCustomButtons(): List<CustomButton> {
    val ids = HashSet<String>()
    return mapNotNull { button ->
        val text = button.kind == CustomButtonKind.TEXT
        val empty = if (text) button.target.isEmpty() else button.target.isBlank()
        if (button.id.isBlank() || !ids.add(button.id) || empty) {
            null
        } else {
            button.copy(
                label = cleanLabel(button.label),
                target = if (text) button.target.take(CUSTOM_BUTTON_TEXT_MAX) else button.target,
            )
        }
    }.take(MAX_CUSTOM_BUTTONS)
}

/**
 * The stored form: a JSON array of `{"id", "kind", "target", "label", "pkg", "bar", "icon"}`.
 * Empty encodes as null, so the preference is removed rather than kept empty.
 */
fun encodeCustomButtons(buttons: List<CustomButton>): String? {
    if (buttons.isEmpty()) return null
    return buildJsonArray {
        for (button in buttons) {
            add(
                buildJsonObject {
                    put("id", JsonPrimitive(button.id))
                    put("kind", JsonPrimitive(button.kind.name))
                    put("target", JsonPrimitive(button.target))
                    if (button.label.isNotEmpty()) put("label", JsonPrimitive(button.label))
                    if (button.packageName.isNotEmpty()) put("pkg", JsonPrimitive(button.packageName))
                    if (!button.onToolbar) put("bar", JsonPrimitive(false))
                    if (button.icon.isNotEmpty()) put("icon", JsonPrimitive(button.icon))
                },
            )
        }
    }.toString()
}

/** The inverse of [encodeCustomButtons]; malformed entries and unknown kinds are dropped. */
fun decodeCustomButtons(raw: String?): List<CustomButton> {
    if (raw.isNullOrBlank()) return emptyList()
    val array = runCatching { Json.parseToJsonElement(raw).jsonArray }.getOrNull() ?: return emptyList()
    return array.mapNotNull { element ->
        runCatching {
            val obj = element.jsonObject
            val kindName = obj["kind"]?.jsonPrimitive?.contentOrNull
            CustomButton(
                id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null,
                kind = CustomButtonKind.entries.firstOrNull { it.name == kindName } ?: return@runCatching null,
                target = obj["target"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null,
                label = obj["label"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                packageName = obj["pkg"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                onToolbar = obj["bar"]?.jsonPrimitive?.booleanOrNull ?: true,
                icon = obj["icon"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { icon -> CUSTOM_ICON_PREFIXES.any { icon.startsWith(it) } }
                    .orEmpty(),
            )
        }.getOrNull()
    }.normalizedCustomButtons()
}
