package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.Add
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardArrowDown
import com.wasimaster.wmkeyboard.core.icons.symbols.outlined.KeyboardArrowUp
import com.wasimaster.wmkeyboard.core.input.DeadKeys
import com.wasimaster.wmkeyboard.core.layout.AlternateEntry
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.alternateEntries
import com.wasimaster.wmkeyboard.core.layout.alternatesFromText
import com.wasimaster.wmkeyboard.core.layout.alternatesText
import com.wasimaster.wmkeyboard.core.layout.blankCharacterName
import com.wasimaster.wmkeyboard.core.layout.canEditHold
import com.wasimaster.wmkeyboard.core.layout.canHoldAlternates
import com.wasimaster.wmkeyboard.core.layout.holdAdditions
import com.wasimaster.wmkeyboard.core.layout.labelOf
import com.wasimaster.wmkeyboard.core.layout.opensAlternatesPopup
import com.wasimaster.wmkeyboard.core.layout.withHoldMoved
import com.wasimaster.wmkeyboard.core.layout.withHoldOrder
import com.wasimaster.wmkeyboard.core.layout.withHoldText
import com.wasimaster.wmkeyboard.core.layout.withHoldTextChanged
import com.wasimaster.wmkeyboard.core.layout.withoutHoldEntry
import com.wasimaster.wmkeyboard.core.settings.KeyboardMode
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.settings.applyLayoutTheme
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.ui.EditorAlternates
import com.wasimaster.wmkeyboard.ime.ui.EditorAlternatesActions
import com.wasimaster.wmkeyboard.ime.ui.EditorAlternatesLabels
import com.wasimaster.wmkeyboard.ime.ui.EditorAlternatesPopup
import com.wasimaster.wmkeyboard.ime.ui.KeyboardThemeProvider

/*
 * The layout editor's press and hold popup (issue #1612). One popup, edited in
 * three places that agree because each makes its change through the same
 * functions (HoldEdits.kt): in place over the grid in the Popups view, in the
 * key's own section, and as a list. The text field stays beside them, for a
 * list that is pasted or typed faster than it is tapped together.
 */

/** [target]'s popup, open over its key in the grid where the keyboard opens it. */
@Composable
internal fun KeyPopupInPlace(
    target: PopupTarget,
    settings: LiveSettings,
    showShift: Boolean,
    editable: Boolean,
    /** Called ahead of each change, which then starts an undo step of its own. */
    onStep: () -> Unit,
    onAdd: () -> Unit,
) {
    val edits = editable && target.key.canEditHold()
    EditorAlternatesPopup(
        key = target.shown,
        popup = settings.watch { it.popup },
        added = remember(target.key, target.shown) { target.key.holdAdditions(target.shown) },
        labels = popupLabels(),
        shifted = showShift,
        actions = if (edits) {
            popupActions(target.shown, onAdd) { change ->
                onStep()
                target.change(change)
            }
        } else {
            null
        },
    )
}

@Composable
private fun popupLabels() = EditorAlternatesLabels(
    add = stringResource(R.string.layout_editor_popup_add),
    remove = stringResource(R.string.layout_editor_popup_remove),
    makeDefault = stringResource(R.string.layout_editor_popup_make_default),
    moveEarlier = stringResource(R.string.layout_editor_popup_move_earlier),
    moveLater = stringResource(R.string.layout_editor_popup_move_later),
)

/** What a popup drawn as [shown] does to the key stored for it, through [onChange]. */
private fun popupActions(shown: Key, onAdd: () -> Unit, onChange: ((Key) -> Key) -> Unit) = EditorAlternatesActions(
    onDefault = { index -> onChange { it.withHoldMoved(shown, from = index, to = 0) } },
    onMove = { from, to -> onChange { it.withHoldMoved(shown, from, to) } },
    onRemove = { index -> onChange { it.withoutHoldEntry(shown, index) } },
    onAdd = onAdd,
)

/**
 * What there is to know about a popup shown as [shown] for the key stored as
 * [key], or, with [address], for what the layout hangs on it in an address field.
 */
@Composable
private fun popupCaption(key: Key, shown: Key, editable: Boolean, address: Boolean): String {
    val edits = editable && key.canEditHold()
    val how = when {
        !editable && key.action == KeyAction.Enter -> stringResource(R.string.layout_editor_popup_caption_enter)
        !editable -> stringResource(R.string.layout_editor_popup_caption_field)
        !edits -> stringResource(R.string.layout_editor_popup_caption_fixed)
        !shown.opensAlternatesPopup() -> stringResource(R.string.layout_editor_popup_caption_empty)
        else -> stringResource(R.string.layout_editor_popup_caption)
    }
    val added = remember(key, shown) { key.holdAdditions(shown).any { it } }
    val why = when {
        !edits -> null
        address -> stringResource(R.string.layout_editor_popup_caption_address)
        added -> stringResource(R.string.layout_editor_popup_caption_added)
        else -> null
    }
    return if (why == null) how else how + "\n\n" + why
}

/**
 * A key's section in the Popups view: what its popup needs said, and the rows
 * that edit it. Its popup is open over the grid.
 */
@Composable
internal fun KeyPopupSheet(
    key: Key,
    ref: KeyRef,
    shown: Key,
    title: String?,
    settings: LiveSettings,
    themeId: String?,
    editsPopup: Boolean,
    /** The popup is the one this key has in an address field; see [PopupTarget.address]. */
    address: PopupTarget? = null,
    addAlternateFocus: FocusRequester?,
    secondaryLayouts: List<LayoutSpec>,
    keyboardModes: List<KeyboardMode>,
    onDismiss: () -> Unit,
    /** The rows for the popup this key has with Shift on; see [shiftHoldRows]. */
    shiftHold: SettingsGroupScope.() -> Unit = {},
    onChange: ((Key) -> Key) -> Unit,
) {
    KeyEditTitle(title ?: stringResource(R.string.layout_editor_key_position_title, ref.row + 1, ref.col + 1), onDismiss)
    if (!key.canHoldAlternates()) {
        CaptionText(stringResource(R.string.layout_editor_popups_none_caption))
        return
    }
    CaptionText(popupCaption(key, shown, editsPopup, address != null))
    SettingsGroup(stringResource(R.string.layout_editor_key_section_hold)) {
        holdEntryRows(
            key = key,
            ref = ref,
            shown = shown,
            settings = settings,
            themeId = themeId,
            popupOpen = true,
            editsPopup = editsPopup,
            address = address,
            addAlternateFocus = addAlternateFocus,
            secondaryLayouts = secondaryLayouts,
            keyboardModes = keyboardModes,
            onChange = onChange,
        )
        shiftHold()
    }
}

/** Which letter an accent key accents; see [DeadKeys.marksForLetterBefore]. Only on a key that types one accent. */
internal fun SettingsGroupScope.accentPlacementRow(key: Key, onChange: ((Key) -> Key) -> Unit) {
    if (key.action != KeyAction.Text) return
    val typed = key.output ?: key.label
    val before = DeadKeys.marksForLetterBefore(typed)
    val mark = DeadKeys.markOf(before ?: typed) ?: return
    item {
        ToggleSetting(
            R.string.layout_editor_accent_before_title,
            stringResource(R.string.layout_editor_accent_before_subtitle),
            before != null,
        ) { on -> onChange { it.copy(output = if (on) DeadKeys.onLetterBefore(mark) else mark.toString()) } }
    }
}

/**
 * The popup [key] has with Shift on, as a list to type (the Hindi board: signs
 * with Shift off, whole vowels with it on). Blank is the same popup either way.
 *
 * With [target] the popup above is already that one, since the preview shows
 * the shift plane, so this says so. Nothing in an address field, where the
 * popup above is the field's.
 */
internal fun SettingsGroupScope.shiftHoldRows(
    key: Key,
    ref: KeyRef,
    target: PopupTarget?,
    onChange: ((Key) -> Key) -> Unit,
) {
    if (target?.address == true || !key.canEditHold() || key.action != KeyAction.Text) return
    if (target != null) item { CaptionText(stringResource(R.string.layout_editor_shift_hold_caption)) }
    item(level = SettingLevel.STANDARD) {
        AlternatesTextField(
            stored = key.shiftLongPress,
            ref = ref,
            label = stringResource(R.string.layout_editor_shift_hold_label),
            hint = stringResource(R.string.layout_editor_shift_hold_hint),
        ) { parsed -> onChange { it.copy(shiftLongPress = parsed) } }
    }
}

/**
 * The rows for what [key] holds under a press and hold, for a key that
 * [canHoldAlternates]. [shown] is the key as the keyboard draws it, with
 * whatever it adds to the popup.
 */
internal fun SettingsGroupScope.holdEntryRows(
    key: Key,
    ref: KeyRef,
    shown: Key,
    settings: LiveSettings,
    themeId: String?,
    /** The popup is open over the grid, so it is not drawn here as well. */
    popupOpen: Boolean,
    editsPopup: Boolean,
    /** [key] is what the layout hangs on this key in an address field; see [PopupTarget.address]. */
    address: PopupTarget? = null,
    addAlternateFocus: FocusRequester?,
    secondaryLayouts: List<LayoutSpec>,
    keyboardModes: List<KeyboardMode>,
    onChange: ((Key) -> Key) -> Unit,
) {
    val edits = editsPopup && key.canEditHold()
    // Issue #41: a Select key's hold already means something, selection mode
    // for as long as the finger is down. Alternates win over it, so say so
    // before the first one is added.
    if ((key.action as? KeyAction.Edit)?.op == TextEditAction.SELECT) {
        item { CaptionText(stringResource(R.string.layout_editor_select_hold_notice)) }
    }
    if (!popupOpen && shown.opensAlternatesPopup()) item {
        KeyPopupInPage(key, shown, settings, themeId, editsPopup, address != null, addAlternateFocus, onChange)
    }
    if (edits && shown.opensAlternatesPopup()) item {
        HoldEntryList(key, shown, ref, startOpen = popupOpen, address != null, secondaryLayouts, keyboardModes, onChange)
    }
    address?.reset?.let { reset ->
        item {
            WmRow(
                title = stringResource(R.string.layout_editor_address_reset_title),
                icon = SettingsRowIcons[R.string.layout_editor_address_reset_title],
                subtitle = stringResource(R.string.layout_editor_address_reset_subtitle),
                onClick = reset,
            )
        }
    }
    if (key.canEditHold()) item {
        AddAlternateField(addAlternateFocus) { text -> onChange { it.withHoldText(text) } }
    }
    item {
        AlternatesTextField(
            stored = key.longPress,
            ref = ref,
            label = stringResource(R.string.layout_editor_alternates_field_label),
            hint = stringResource(R.string.layout_editor_alternates_text_hint),
        ) { parsed -> onChange { it.copy(longPress = parsed) } }
    }
    item(level = SettingLevel.STANDARD) {
        ActionAlternatesRows(
            alternates = key.actionAlternates,
            secondaryLayouts = secondaryLayouts,
            keyboardModes = keyboardModes,
            title = R.string.layout_editor_action_alternates_label,
            subtitle = stringResource(R.string.layout_editor_action_alternates_hint),
            addLabel = R.string.layout_editor_action_alternate_add_action,
        ) { alternates -> onChange { it.copy(actionAlternates = alternates) } }
    }
    // Issue #570: where the actions sit among the characters. Only where
    // there are both, since that is all it orders.
    if (key.longPress.isNotEmpty() && key.actionAlternates.isNotEmpty()) {
        item(level = SettingLevel.ADVANCED) { ActionPositionRow(key) { at -> onChange { it.copy(actionAlternatesAt = at) } } }
    }
    // The one switch over everything the keyboard adds. Moving or removing an
    // added entry turns it on, and this is the way back.
    if (key.canEditHold()) item(level = SettingLevel.STANDARD) {
        ToggleSetting(
            R.string.layout_editor_hold_as_laid_out_title,
            stringResource(
                if (address == null) {
                    R.string.layout_editor_hold_as_laid_out_subtitle
                } else {
                    R.string.layout_editor_hold_as_laid_out_address_subtitle
                },
            ),
            key.holdAsLaidOut,
            info = stringResource(R.string.layout_editor_hold_as_laid_out_info),
        ) { on -> onChange { it.copy(holdAsLaidOut = on) } }
    }
    if (key.opensAlternatesPopup()) item(level = SettingLevel.ADVANCED) {
        AlternateColumnsRow(key.alternateColumns) { columns -> onChange { it.copy(alternateColumns = columns) } }
    }
}

/** The popup on the page, for a key's own section: the one the Popups view opens over the grid. */
@Composable
private fun KeyPopupInPage(
    key: Key,
    shown: Key,
    settings: LiveSettings,
    themeId: String?,
    editsPopup: Boolean,
    address: Boolean,
    addAlternateFocus: FocusRequester?,
    onChange: ((Key) -> Key) -> Unit,
) {
    ControlSetting(
        R.string.layout_editor_popup_preview_title,
        subtitle = popupCaption(key, shown, editsPopup, address),
    ) {
        KeyboardThemeProvider(settings.watch { it.applyLayoutTheme(themeId) }) {
            // The keyboard lays a popup out left to right in every language.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                EditorAlternates(
                    key = shown,
                    popup = settings.watch { it.popup },
                    added = remember(key, shown) { key.holdAdditions(shown) },
                    labels = popupLabels(),
                    modifier = Modifier.padding(top = 8.dp),
                    actions = if (editsPopup && key.canEditHold()) {
                        popupActions(shown, onAdd = { addAlternateFocus.ask() }, onChange)
                    } else {
                        null
                    },
                )
            }
        }
    }
}

/** Takes the focus, where the field this belongs to is on the page. */
internal fun FocusRequester?.ask() {
    runCatching { this?.requestFocus() }
}

/**
 * Every entry of the popup as a numbered row, dragged into order by its
 * handle: the actions too, and the ones the keyboard adds, which are faded and
 * say so. Pressing a character opens what it shows and what it types.
 */
@Composable
private fun HoldEntryList(
    key: Key,
    shown: Key,
    ref: KeyRef,
    startOpen: Boolean,
    address: Boolean,
    secondaryLayouts: List<LayoutSpec>,
    keyboardModes: List<KeyboardMode>,
    onChange: ((Key) -> Key) -> Unit,
) {
    var open by rememberSaveable(startOpen) { mutableStateOf(startOpen) }
    Column {
        WmRow(
            title = stringResource(R.string.layout_editor_entries_title),
            icon = SettingsRowIcons[R.string.layout_editor_entries_title],
            subtitle = stringResource(R.string.layout_editor_entries_subtitle),
            trailing = {
                Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, contentDescription = null)
            },
            onClick = { open = !open },
        )
        if (open) HoldEntryListRows(key, shown, ref, address, secondaryLayouts, keyboardModes, onChange)
    }
}

/** The rows of [HoldEntryList], once it is open. */
@Composable
private fun HoldEntryListRows(
    key: Key,
    shown: Key,
    ref: KeyRef,
    address: Boolean,
    secondaryLayouts: List<LayoutSpec>,
    keyboardModes: List<KeyboardMode>,
    onChange: ((Key) -> Key) -> Unit,
) {
    var picked by remember(ref) { mutableIntStateOf(-1) }
    val entries = remember(shown) { shown.alternateEntries() }
    val added = remember(key, shown) { key.holdAdditions(shown) }
    Column {
        val names = entries.map { entry ->
            when (entry) {
                is AlternateEntry.Character ->
                    shown.labelOf(entry.text) ?: blankCharacterName(entry.text) ?: entry.text
                is AlternateEntry.Action -> actionAlternateName(entry.alternate, secondaryLayouts, keyboardModes)
            }
        }
        // The entries themselves and not their places: the rows keep the order
        // a drop leaves them in, which has to be the list that comes back.
        ReorderableColumn(
            items = entries,
            label = { entry -> names.getOrElse(entries.indexOf(entry)) { "" } },
            onReorder = { order ->
                picked = -1
                onChange { it.withHoldOrder(shown, order.map { entry -> entries.indexOf(entry) }) }
            },
            onDelete = { entry ->
                picked = -1
                onChange { it.withoutHoldEntry(shown, entries.indexOf(entry)) }
            },
            keepLast = false,
        ) { entry ->
            val index = entries.indexOf(entry)
            val isAdded = added.getOrElse(index) { false }
            val pick = if (entry is AlternateEntry.Character) {
                Modifier.clickable { picked = if (picked == index) -1 else index }
            } else {
                Modifier
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(pick)
                    .alpha(if (isAdded) AddedEntryAlpha else 1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    names.getOrElse(index) { "" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (index == picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isAdded) {
                    Text(
                        stringResource(if (address) R.string.layout_editor_entry_usual else R.string.layout_editor_entry_added),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        (entries.getOrNull(picked) as? AlternateEntry.Character)?.let { entry ->
            HoldEntryFields(entry.text, shown, resetKey = ref to picked, onChange)
        }
    }
}

/** How strongly a row for an entry the keyboard added is drawn. */
private const val AddedEntryAlpha = 0.6f

/** What the entry typing [text] types and shows. */
@Composable
private fun HoldEntryFields(text: String, shown: Key, resetKey: Any, onChange: ((Key) -> Key) -> Unit) {
    // What this entry has been told to type, oldest first. The next letter can
    // be typed before the key comes back with the last one in it, so the entry
    // to change is the latest of these the key has when the change is made.
    val sent = remember(resetKey) { arrayListOf(text) }
    fun change(edit: (Key, String) -> Key) {
        val known = sent.toList()
        onChange { key -> edit(key, known.lastOrNull { it in key.longPress } ?: text) }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        SheetField(
            label = stringResource(R.string.layout_editor_entry_text_label),
            value = text,
            supporting = stringResource(R.string.layout_editor_entry_text_hint),
            resetKey = resetKey,
        ) { typed ->
            change { key, old -> key.withHoldTextChanged(shown, old, typed, key.labelOf(old) ?: shown.labelOf(old)) }
            // One another entry types is refused, and is not this entry.
            if (typed.isNotEmpty() && (typed == text || typed !in shown.longPress)) sent += typed
        }
        SheetField(
            label = stringResource(R.string.layout_editor_entry_label_label),
            value = shown.labelOf(text).orEmpty(),
            supporting = stringResource(R.string.layout_editor_entry_label_hint),
            resetKey = resetKey,
        ) { typed -> change { key, old -> key.withHoldTextChanged(shown, old, old, typed) } }
    }
}

/**
 * One alternate, added whole: the way to add one with a space in it, and where
 * the popup's own Add leads. Not a dialog, which would cover the grid.
 */
@Composable
private fun AddAlternateField(focus: FocusRequester?, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun add() {
        if (text.isEmpty()) return
        onAdd(text)
        text = ""
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(stringResource(R.string.layout_editor_add_alternate_label)) },
        supportingText = { Text(stringResource(R.string.layout_editor_add_alternate_hint)) },
        trailingIcon = {
            IconButton(enabled = text.isNotEmpty(), onClick = { add() }) {
                Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.layout_editor_popup_add))
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
    )
}

/**
 * The characters as text, with a space or a line break between them: a line
 * each for a right-to-left script, whose characters change places as a line of
 * them is typed.
 *
 * What is typed stays as it is typed, gaps and all. Only a list that changed
 * from somewhere else, such as a drag in the popup or an undo, is written out
 * again. [pending] is the last list this field sent: until it comes back,
 * every list that arrives is an older one, as in [SheetField].
 */
@Composable
private fun AlternatesTextField(
    stored: List<String>,
    ref: KeyRef,
    label: String,
    hint: String,
    onChange: (List<String>) -> Unit,
) {
    var text by remember(ref) { mutableStateOf(alternatesText(stored)) }
    var pending by remember(ref) { mutableStateOf<List<String>?>(null) }
    when (pending) {
        null -> if (alternatesFromText(text, stored) != stored) text = alternatesText(stored)
        stored -> pending = null
    }
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            text = typed
            val parsed = alternatesFromText(typed, stored)
            pending = parsed
            onChange(parsed)
        },
        label = { Text(label) },
        supportingText = { Text(hint) },
        maxLines = AlternatesMaxLines,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

/** How tall the alternates' text grows before it scrolls. */
private const val AlternatesMaxLines = 8
