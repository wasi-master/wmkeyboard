package com.wasimaster.wmkeyboard.core.layout

import androidx.compose.runtime.Immutable
import com.wasimaster.wmkeyboard.core.settings.TextEditAction
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.repeats
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.json.JsonPrimitive

/**
 * What a key does when it is tapped.
 *
 * A sealed interface rather than the flat enum this started as, because the
 * actions a custom layout needs carry a payload — a modifier key names which
 * modifier it latches, a raw-key-event key names the Android key code it
 * injects. Keeping the enum and hanging nullable `modifier`/`keyCode` fields
 * off [Key] was the alternative and was rejected: it makes
 * `action = Shift, keyCode = 61` representable, and every reader would then
 * have to re-derive which fields its own branch is allowed to trust.
 *
 * The original values stay `data object`s so that `key.action ==
 * KeyAction.Text` and the three dozen other equality comparisons scattered
 * through the keyboard view keep working verbatim. Only `when (key.action)`
 * subjects have to grow branches, and only one of those — the dispatch in
 * `WMKeyboardService.onKey` — is exhaustive, which is exactly the site that
 * *should* fail to compile when an action is added.
 *
 * [Immutable] is load-bearing, not decoration: [Key] is a Compose parameter,
 * the Compose compiler infers a sealed interface as unstable, and an unstable
 * [Key] under strong skipping falls back to reference comparison — which
 * `currentLayout`'s rewrite pass defeats by allocating fresh keys on every
 * recomposition. Without this annotation every key recomposes on every
 * keystroke, and nothing about the app looks wrong while it happens.
 */
@Immutable
@Serializable
sealed interface KeyAction {

    /** Commits [Key.output], falling back to [Key.label]. The default. */
    @Serializable @SerialName("text") data object Text : KeyAction

    @Serializable @SerialName("shift") data object Shift : KeyAction

    /**
     * ⇪ — toggles caps lock outright, with no armed-for-one-letter middle step.
     *
     * Separate from [Shift] rather than a flag on it because a wide grid has room
     * for both keys at once, and they are then two different promises: the shift
     * key next to `z` still latches for one letter, while this one is the sticky
     * one you press before typing a word in capitals. Reusing [Shift] here would
     * also draw a second identical shift icon and single-tap to ON, which is not
     * what a key labelled ⇪ says it does.
     */
    @Serializable @SerialName("caps_lock") data object CapsLock : KeyAction

    /**
     * Puts Shift down, the lock included, whatever state it is in (issue #1409).
     *
     * Thumb-Key's swipe down on `e`: [Shift] steps up through its states and
     * back round to off, so a board with an arm for "shift on" needs an arm
     * that only ever means "shift off", or a swipe meant to cancel would turn
     * shift on when it was already off. Does nothing when Shift is off.
     */
    @Serializable @SerialName("shift_off") data object ShiftOff : KeyAction

    @Serializable @SerialName("delete") data object Delete : KeyAction

    /**
     * ⌦ — deletes the character *after* the cursor, repeating while held.
     *
     * Its own action rather than a [SendKey] of `KEYCODE_FORWARD_DEL`: a raw
     * key event only lands in editors that handle the keycode themselves, and
     * it would skip the grapheme-cluster rules an IME is expected to apply, so
     * one press would peel a single code point off an emoji. Going through the
     * InputConnection works in every field and matches what backspace does.
     */
    @Serializable @SerialName("forward_delete") data object ForwardDelete : KeyAction

    @Serializable @SerialName("space") data object Space : KeyAction

    @Serializable @SerialName("enter") data object Enter : KeyAction

    /**
     * Types a line break and nothing else — never the field's Send/Go/Search
     * action, whatever the field declares.
     *
     * Its own action rather than a flag on [Enter] because the two are different
     * promises, and because the popup that offers it sits *on* the enter key: a
     * chat box declares Send, so Enter sends and this is how a line break gets
     * into the message. Also not `SendKey(KEYCODE_ENTER)`, which is the obvious
     * spelling and is exactly the thing that does not work: a raw ENTER lands in
     * the app's own key handling, and a single-line `TextView` — which is what a
     * field declaring an action almost always is — answers it by firing the
     * editor action, so the message sends anyway. Going through `commitText`
     * puts the character in the buffer with nothing left to intercept it.
     */
    @Serializable @SerialName("newline") data object Newline : KeyAction

    /**
     * Fires the field's own action — Send, Search, Go, Done — whatever the shift
     * key says: the mirror of [Newline].
     *
     * The enter key's hold offers it while a shift the user put up has turned
     * the key into a line break (`LayoutBehaviorSettings.shiftEnterNewline`).
     * The key's corner already shows the action it traded away, and a hold
     * that typed yet another line break left no way to send short of dropping
     * the shift first. Not [Enter]: that one reads the shift, which is the
     * whole reason it breaks the line.
     *
     * In a field that declares no action it does what an unshifted Enter does.
     */
    @Serializable @SerialName("editor_action") data object EditorAction : KeyAction

    /** Steps LETTERS → SYMBOLS → SYMBOLS_SHIFTED → SYMBOLS. */
    @Serializable @SerialName("symbols") data object Symbols : KeyAction

    /** Jumps straight back to the letter layer from wherever you are. */
    @Serializable @SerialName("letters") data object Letters : KeyAction

    @Serializable @SerialName("language_switch") data object LanguageSwitch : KeyAction

    /**
     * Opens the system's keyboard picker — the "Choose input method" list that
     * holds every keyboard the device has turned on — so the field can be
     * handed to a different keyboard app.
     *
     * A separate action from [LanguageSwitch], not a long-press on it: that one
     * cycles *our* enabled layouts and never leaves this keyboard, and the two
     * answer different questions ("type in my other language" against "let me
     * use my other keyboard"). Keeping them apart is also what lets a layout
     * bind either one to whichever key it likes.
     *
     * The list itself is drawn by the framework and cannot be styled or
     * filtered: switching the active keyboard is a move only the platform is
     * allowed to make.
     */
    @Serializable @SerialName("input_method_picker") data object InputMethodPicker : KeyAction

    /**
     * Hands the field straight to one named keyboard app, with no list in
     * between — the one-tap version of [InputMethodPicker] for someone who
     * always goes back and forth between the same two keyboards (issue #354).
     *
     * [id] is the other keyboard's input-method id, the
     * `package/.ServiceClass` string the platform files it under. Carrying the
     * id rather than a position in the enabled list is what keeps the key
     * pointing at the same app when another keyboard is installed or turned
     * off. A blank [id] is the editor's placeholder while its picker is open,
     * and what a file with the field missing coerces to; a key naming a
     * keyboard that is no longer enabled falls back to the system picker
     * rather than doing nothing, so the user is never stranded on a dead key.
     */
    @Serializable @SerialName("switch_input_method") data class SwitchInputMethod(
        val id: String = "",
    ) : KeyAction

    @Serializable @SerialName("emoji") data object Emoji : KeyAction

    /**
     * Opens the toolbox, as the launcher at the head of the toolbar does
     * (#970): the whole grid of tools one key away, for a layout that keeps
     * the toolbar out of sight or wants it in reach of the thumb.
     */
    @Serializable @SerialName("toolbox") data object Toolbox : KeyAction

    /**
     * Opens the numeric keypad panel over the current field. Produced at
     * runtime by a long-press on the ?123 / symbols key or the popup entry it
     * adds to one with alternates
     * (`LayoutBehaviorSettings.symbolsLongPressNumpad`), and by the symbols
     * pages' 1234 key (`LayoutBehaviorSettings.symbolsNumpadKey`, issue #423).
     * Imported FlorisBoard and FUTO layouts also bind it to their own keys.
     */
    @Serializable @SerialName("numpad") data object Numpad : KeyAction

    /**
     * Opens one of the keyboard's tools — voice typing, the text-editing pad,
     * the clipboard, a scanner — exactly as tapping it on the toolbar does.
     *
     * The toolbar is a fixed strip with room for a handful of tools, and the
     * toolbox behind it costs two taps; a key (or a long-press alternate, see
     * [KeyAlternate]) is how a layout puts the one tool its author reaches for
     * every day where their thumb already is. Issue #21 asked for exactly this:
     * voice and the edit pad, on a press and hold.
     *
     * The tool is fired whether or not it is one of the tools shown on the
     * toolbar — a key bound by hand is its own reason for the tool to run — but
     * a tool this build does not ship (an ML Kit scanner on F-Droid) or one
     * that is not usable yet (a search tool with no key configured) does
     * nothing, the same as it would on the toolbar.
     *
     * [tool] carries a default so a tool added by a *newer* build coerces to it
     * rather than throwing: the layout format's enums all take that route (see
     * `coerceInputValues` in `LayoutSpec`), and the emoji panel is the harmless
     * end of it — every build has one and a tap closes it.
     */
    @Serializable @SerialName("tool") data class Tool(
        val tool: ToolbarTool = ToolbarTool.EMOJI,
        /**
         * One of the user's custom buttons (#1300), by its id, run in place of
         * [tool]: an app shortcut, a setting's switch or a settings page, from
         * a key, a flick or a long-press alternate. [tool] then only names the
         * key for a build that has never heard of custom buttons.
         */
        val custom: String? = null,
        /**
         * What the Timestamp tool types from this key (#1852): one of the
         * clock's formats by its id (`date_long`, `hijri`, …) or a template of
         * the author's own, such as `{time12}`. Kept on the key, so a layout
         * can have a key for each and takes them along when it is shared.
         * Null types the clock's default format; no other tool reads it.
         */
        val format: String? = null,
    ) : KeyAction

    /**
     * Shows one of the user's secondary layouts — a grid of their own that is
     * not a language (see `LayoutSpec.secondary`) — in place of the letters,
     * the way [Symbols] shows the symbol page. A second press of the same key
     * goes back to the letters, and so does any [Letters] key; a [Symbols] key
     * leaves for the symbol page (issue #62).
     *
     * [id] is the layout's id. A key naming a layout that has since been
     * deleted, or that is not secondary, does nothing — the same dead-key
     * outcome a [Tool] bound to a tool this build lacks gets — rather than
     * switching to something arbitrary. Carrying the id rather than an index
     * into "the secondary layouts" is what lets a layout be exported with its
     * keys intact and re-imported next to a different set of them.
     *
     * A blank [id] is the editor's placeholder while the picker is open, and
     * is what a file from a newer build with a missing field coerces to.
     */
    @Serializable @SerialName("layout") data class Layout(val id: String = "") : KeyAction

    /**
     * Shows one of this layout's *own* further grids, named by its key in
     * [LayoutSpec.layers] — the page key of a paginated keyboard.
     *
     * The shipped layers are a fixed set ([LayoutLayer]) because the keyboard
     * reaches them for its own reasons: ?123 cycles the symbol pages, a numeric
     * field picks a keypad. A grid that is simply "page 3 of this alphabet" has
     * no such reason and no slot, and a Devanagari keyboard needs four of them:
     * the script has more letters, matras and conjunct ligatures than fit on
     * fifty keys, and the native layout answers that the way Gboard does, with a
     * `1/4` key in the corner (issue #498).
     *
     * [layer] is the layer's key, which is any string that is not one of
     * [LayoutLayer]'s — the same place a converted Keyman layout's extra pages
     * live, and drawn by the same `LayoutMode.NAMED` path. The two symbols
     * pages are the exception: [LayoutLayer.SYMBOLS] and
     * [LayoutLayer.SYMBOLS_SHIFTED] by their keys open that page straight
     * away, which [Symbols], a step through them, cannot. Naming the letters
     * layer, or a layer this layout does not define, goes back to the letters
     * rather than leaving the user on a page with no way off; a blank [layer]
     * — the editor's placeholder, and what a file from a newer build with the
     * field missing coerces to — does the same.
     *
     * Not a toggle, unlike [Layout]: the key that says `2/4` means "go to page
     * three", and a second press of it on page three would have to mean
     * something else. A page goes back the way it came, by naming the layer it
     * wants.
     */
    @Serializable @SerialName("layer") data class LayerSwitch(val layer: String = "") : KeyAction

    /**
     * Switches the keyboard into one of the user's keyboard modes, the same as
     * picking it on the Modes panel, and a second press goes back to automatic.
     *
     * The point is a mode that is one press away rather than two: a "peck" mode
     * with glide and two-thumb typing off, for a URL or a password, reached from
     * a key or a flick instead of the panel.
     *
     * [id] is the mode's id. A key naming a mode that has since been deleted
     * does nothing, the dead-key outcome a [Layout] naming a deleted layout
     * gets. A blank [id] is the editor's placeholder while the picker is open.
     *
     * The press is a toggle against the mode that is on (#834): its own mode
     * on, however it got there, goes back to automatic; anything else picks it.
     * A mode that is on because a rule chose it for this app or field has no
     * "off" to go to, so the key leaves it on, and pins nothing by hand.
     */
    @Serializable @SerialName("mode") data class Mode(val id: String = "") : KeyAction

    /**
     * Opens one of the user's plugins, by its manifest [id], in the Plugins
     * panel (plugin API 5), the way its tile on the toolbar does. A key naming
     * a plugin that has since been removed or switched off opens the plugin
     * list, which says why. A blank [id] is the editor's placeholder while the
     * picker is open, and what an older build's file coerces to.
     */
    @Serializable @SerialName("plugin") data class Plugin(val id: String = "") : KeyAction

    /**
     * Latches a modifier for the next key, the way [Shift] latches case: tap to
     * arm, tap again to lock, a third tap to clear.
     *
     * Locking matters more here than it does for shift — Ctrl+Shift+arrow to
     * grow a selection is a sequence, not a single chord.
     *
     * Named [Mod] rather than Modifier because `androidx.compose.ui.Modifier` is
     * on nearly every line of the keyboard view, and every `is KeyAction.Modifier`
     * branch would have sat next to one and needed qualifying.
     */
    @Serializable @SerialName("mod") data class Mod(val key: ModifierKey) : KeyAction

    /**
     * Injects a raw key event instead of committing text: Tab, the arrow
     * cluster, Escape, or a fixed combo like Ctrl+Z.
     *
     * [meta] is a mask of `KeyEvent.META_*` flags, so a key can carry its own
     * modifiers without a latch first. A mask rather than the runtime latch type
     * because a spec must not depend on the IME package, and because a stored
     * shortcut can only ever mean "held" — there is no armed-versus-locked
     * distinction to preserve on disk.
     */
    @Serializable @SerialName("send_key") data class SendKey(
        val keyCode: Int,
        val meta: Int = 0,
    ) : KeyAction

    /**
     * Switches to the layout's Fn layer for one key, springing back after it; a
     * quick second tap sticks. Springing back is what makes a one-off Esc or F5
     * cheap — the common case is a single function key, not a run of them.
     *
     * A layer rather than a modifier because Android's `META_FUNCTION_ON` exists
     * but nothing in the framework or in any app reads it, so an Fn flag would
     * be inert everywhere. A layer is also what Fn physically is on a real
     * keyboard: a shift into a different key map.
     */
    @Serializable @SerialName("fn") data object Fn : KeyAction

    /**
     * Cycles the last kana in the composing buffer through its dakuten /
     * handakuten / small-kana variants (か→が, は→ば→ぱ, つ→っ→づ). The 小゛゜ key
     * on the Japanese flick pad; a no-op when nothing is composing.
     */
    @Serializable @SerialName("kana_variant") data object KanaVariant : KeyAction

    /**
     * 획추가: one more stroke on the last jamo in the composing buffer, cycling
     * back to the plain letter (ㄱ→ㅋ, ㄴ→ㄷ→ㅌ, ㅏ→ㅑ). With [DoubleConsonant],
     * the key that makes the 나랏글 (Naratgeul) pad's twelve keys enough for
     * every jamo (issue #599). A syllable already built changes with it: 롬 →
     * 롭 → 롶. A no-op when nothing is composing or the letter takes no stroke.
     */
    @Serializable @SerialName("add_stroke") data object AddStroke : KeyAction

    /**
     * 쌍자음: the last consonant in the composing buffer to its tense twin and
     * back (ㄱ↔ㄲ, ㄷ↔ㄸ, ㅂ↔ㅃ, ㅅ↔ㅆ, ㅈ↔ㅉ), so 각 becomes 갂 and 밥 becomes
     * 바ㅃ. The 나랏글 pad's other letter key; see [AddStroke].
     */
    @Serializable @SerialName("double_consonant") data object DoubleConsonant : KeyAction

    /**
     * A column of choices in place of a key face, the way a 九宫格 pinyin pad's
     * left column works (issue #635). While a conversion reading is composing it
     * lists what the next undecided syllable could be (`Composer.readings`), and
     * a tap settles it; the rest of the time it lists the key's own
     * [Key.longPress] entries — punctuation, on the shipped pad — and a tap types
     * one. Usually given a [Key.rowSpan] so the list has room to scroll.
     *
     * The keyboard dispatches a pick as this action with the reading in
     * [Key.output]; a key of it never fires as a whole.
     */
    @Serializable @SerialName("reading_column") data object ReadingColumn : KeyAction

    /**
     * Flips Chinese candidates between Simplified and Traditional characters,
     * the same setting as the Chinese screen's Traditional characters row
     * (#962). The shipped Pinyin layout puts it on the hold of its '词 key,
     * where the Chinese keyboards its users come from keep the switch; any
     * layout can bind it. A word being typed takes the new script at once.
     */
    @Serializable @SerialName("han_script") data object HanScript : KeyAction

    /**
     * Fires an Android broadcast with [action] as its intent action, so a key
     * can trigger an automation app (Tasker et al.) or any app with a matching
     * receiver — the keyboard equivalent of a physical macro key. Types no text
     * and moves no cursor.
     *
     * A receiver keys off the action string. [extras] ride along as intent
     * extras (#1911), each typed by its JSON value: a string, a boolean, a
     * whole number (an Int when it fits, else a Long) or a decimal (a Double);
     * see [broadcastExtraValue]. [target], stored as `package`, makes the
     * intent explicit to that one app, for a receiver that only takes those;
     * blank leaves it implicit, as it always was. Both are left out of the
     * JSON while empty, so a layout written before them reads and writes the
     * same. Nothing is broadcast for a blank action. Purely user-authored — no
     * built-in layout binds it — so an app must register a receiver for the
     * exact string to observe anything, and a stray key on an imported layout
     * does nothing on a device with no such receiver.
     */
    @OptIn(ExperimentalSerializationApi::class)
    @Serializable @SerialName("broadcast") data class Broadcast(
        val action: String,
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        val extras: Map<String, JsonPrimitive> = emptyMap(),
        @EncodeDefault(EncodeDefault.Mode.NEVER)
        @SerialName("package") val target: String = "",
    ) : KeyAction

    /**
     * One dot key of the six-key chorded braille layout. [dot] is the braille
     * dot number, 1..6. Unlike every other action, these keys fire on *press*,
     * not on release: the pointer handler reports the down and the up
     * separately (the up as a copy with [release] set), and the service's
     * chord engine commits the decoded cell when the last held dot lifts.
     *
     * [release] is runtime-only — the pointer handler synthesizes it; a layout
     * always writes `release = false` (the field's default) and the repair
     * pass never sees a true. It rides on the action rather than a separate
     * callback so the chord events flow through the exact same [Key] dispatch
     * as every other press, with no new plumbing through the view.
     */
    @Serializable @SerialName("braille_dot") data class BrailleDot(
        val dot: Int,
        val release: Boolean = false,
    ) : KeyAction

    /**
     * The dot (dit) key of the morse layout. Appends a short signal to the
     * service's pending morse sequence; the decoded character commits after a
     * pause, Gboard-style. Types nothing by itself.
     */
    @Serializable @SerialName("morse_dot") data object MorseDot : KeyAction

    /** The dash (dah) key of the morse layout; see [MorseDot]. */
    @Serializable @SerialName("morse_dash") data object MorseDash : KeyAction

    /** A deliberate gap in the grid: drawn as empty space, swallows its taps. */
    /**
     * A key of a converted Keyman layout. The key names a Keyman key and the
     * keyboard's rule engine decides what it types.
     *
     * [Key.label] and [Key.output] are the cap and the fallback, not the answer:
     * the character a rule matches on comes from Keyman's own US virtual-key
     * table, so a Khmer key cap does not make the matched character Khmer. When
     * no engine is loaded — an exported layout on a device without the rules,
     * or a keyboard whose rules failed to parse — the key types its output or
     * its label, and the grid stays an ordinary usable keyboard.
     *
     * The key is identified the way Keyman identifies it: a US virtual key in
     * [vkey] for a `K_` key, or the author's own name in [id] for a `T_` or `U_`
     * key, which the engine resolves against the keyboard's virtual-key
     * dictionary (and a `U_` key not in it types its code points). [modifiers]
     * is the Keyman modifier mask the rules match as held: the key's `layer`
     * attribute, else the layer it sits on, read the way KeymanWeb reads a layer
     * name — so a key on `rightalt-shift` matches `[RALT SHIFT K_x]`.
     *
     * [nextLayer] is the layer to show afterwards, as a key of
     * [LayoutSpec.layers]. A rule's own `layer()` wins over it, as it does in
     * KeymanWeb, where the rule's store write lands after the key's switch.
     *
     * [longPress] and [flick] are the Keyman keys behind the key's gestures,
     * parallel to [Key.longPress] and [Key.flick]: a Keyman gesture is a key in
     * its own right, with its own id and layer, and has to reach the rules as
     * one rather than as the text on its cap. Each carries its own fallback in
     * [text].
     *
     * [multitap] is the same for the key's repeated-tap cycle, parallel to
     * [Key.multitap]: each later tap is a Keyman key of its own, which the
     * service runs through the rules after taking the previous tap's output
     * back, the way KeymanWeb rewinds to the text before the first tap.
     *
     * Carried on the action rather than as a field on [Key] because [Key] is
     * serialised with `encodeDefaults`, so a new field there writes into every
     * key of every stored layout, and because [Key] is a Compose parameter under
     * strong skipping that should not grow. An older build decodes this as
     * [Unknown] and `repair` drops the key with a note, which is the format's
     * designed way of degrading.
     */
    @Serializable @SerialName("keyman_key") data class KeymanKey(
        val vkey: Int,
        val modifiers: Int = 0,
        val nextLayer: String? = null,
        val id: String? = null,
        val text: String? = null,
        val longPress: List<KeymanTarget> = emptyList(),
        val flick: Map<FlickDirection, KeymanTarget> = emptyMap(),
        val multitap: List<KeymanTarget> = emptyList(),
    ) : KeyAction {
        /** A key that only switches layers: no virtual key and no name to type. */
        val isLayerSwitch: Boolean get() = vkey == 0 && id == null && nextLayer != null
    }

    @Serializable @SerialName("none") data object None : KeyAction

    /**
     * A cell of a panel layout that hosts a live component instead of a key:
     * the emoji grid, the clipboard history, a search pill, the trackpad
     * surface. Which component is [kind]; the cell's size is the key's own
     * [Key.width] and [Key.rowSpan], exactly as for any other key.
     *
     * This is what makes the tool panels editable in the layout editor (issue
     * #63): a panel is a grid of ordinary keys with one or more of these in it,
     * and the user places the component where they like, next to whatever
     * keys they like, rather than the panel being a fixed structure with an
     * editable bottom row. Only meaningful in a [PanelLayoutSpec]; a typing
     * layout carrying one is rejected by `validateLayout` and the key dropped
     * by repair.
     *
     * [kind] defaults to [PanelFieldKind.UNKNOWN] so a kind added by a newer
     * build coerces there and the panel repair drops the cell, rather than
     * masquerading as a real component. An older build that lacks this action
     * entirely decodes it as [Unknown] and drops it the same way.
     */
    @Serializable @SerialName("field") data class Field(
        val kind: PanelFieldKind = PanelFieldKind.UNKNOWN,
    ) : KeyAction

    /**
     * One text-editing operation — a caret move, a selection change, copy,
     * paste — as a key. The text-editing panel is a grid of these; a typing
     * layout may carry them too (an arrow cluster on a wide grid).
     *
     * Its own action rather than a [SendKey] because half the operations have
     * no key code (select word, select line, copy through the clipboard tool)
     * and the other half must honour the selection mode the toolbar keeps,
     * which a raw key event bypasses. The service runs them through the same
     * handler the toolbar's cursor tools use.
     *
     * [op] carries no default on purpose: an operation added by a newer build
     * failing this one key's decode is better than it silently becoming a
     * left-arrow.
     */
    @Serializable @SerialName("edit") data class Edit(val op: TextEditAction) : KeyAction

    /**
     * Several text-editing operations run in turn by one press, flick or hold
     * (#985): start of the line then page up, or up then right for a move no
     * single arrow makes. Each runs as its own [Edit] would.
     */
    @Serializable @SerialName("edit_sequence") data class EditSequence(val ops: List<TextEditAction>) : KeyAction

    /**
     * An action written by a build newer than this one. Decoding keeps the tag
     * so the failure is reportable ("2 keys use an action this version does
     * not know"), and [LayoutSpec.repair] drops the key so the row re-flows
     * around it rather than rendering a button that silently does nothing.
     *
     * The foreign payload is deliberately *not* retained. Keeping it would
     * mean a hand-written serializer that re-emits an arbitrary JSON object
     * inline, and a layout that survives a round trip down to an old build and
     * back is not worth that much machinery. Re-saving on an old build loses
     * the key, which is what the import report warns about.
     */
    @Serializable @SerialName("unknown") data class Unknown(val tag: String) : KeyAction
}

/**
 * Whether a shift or caps-lock key draws its [label] instead of the arrow
 * (issue #559).
 *
 * Those keys draw from an icon slot, and every label used to be thrown away
 * for it: a key the author worded "A" or "ABC", or a syllabics board's
 * "ᐃ ᐊ", still came out as the arrow. A blank label and the arrow glyphs the
 * shipped layouts and importers write ("⇧", "⇪") keep the slot, so an icon
 * pack still redresses them; anything else is the author's own face for the
 * key, the same rule a tool key follows.
 */
fun shiftLabelReplacesIcon(label: String): Boolean =
    label.isNotBlank() && label.trim() !in ShiftArrowGlyphs

/** The labels that only spell a shift key's arrow; see [shiftLabelReplacesIcon]. */
private val ShiftArrowGlyphs = setOf("⇧", "⇪", "⬆", "⇑", "↑", "⇮", "⇯")

/**
 * What to draw on a key of this action that carries no label of its own.
 *
 * Both the keyboard and the layout editor's preview grid resolve a blank label
 * through here, because they used to disagree and the disagreement hid a hole:
 * the editor drew a placeholder dot for anything it had no glyph for, while the
 * keyboard drew the label and nothing else — so a Tab, Escape, Ctrl or Fn key
 * built from the action picker, which does not ask for a label and has no reason
 * to, came out of the editor looking fine and reached the keyboard **invisible**.
 * An unlabelled key is not a small cosmetic problem: it is a button the user
 * cannot find.
 *
 * Glyphs and key names rather than words, and deliberately untranslated: these
 * are the names printed on physical keyboards, the shipped layouts already spell
 * `?123` and `ABC` this way, and a layout file is a document people hand-edit
 * and swap between devices with different languages.
 *
 * Actions the keyboard draws from an icon slot — shift, caps lock, delete,
 * forward delete, enter, the globe, emoji — never reach here; their branches run
 * first. The entries below are the ones that fall through to a text label.
 */
fun KeyAction.fallbackLabel(): String = when (this) {
    KeyAction.Space -> " "
    KeyAction.Symbols -> "?123"
    KeyAction.Letters -> "ABC"
    KeyAction.Numpad -> "123"
    KeyAction.Fn -> "Fn"
    KeyAction.KanaVariant -> "小"
    KeyAction.AddStroke -> "획추가"
    KeyAction.DoubleConsonant -> "쌍자음"
    // The board draws its list, never a label; this is what the editor's
    // preview shows for one left unlabelled.
    KeyAction.ReadingColumn -> "≡"
    KeyAction.HanScript -> "简/繁"
    KeyAction.MorseDot -> "·"
    KeyAction.MorseDash -> "–"
    KeyAction.ShiftOff -> "⇩"
    // Drawn from the enter icon slot on the board, so the key itself never
    // reaches here. The alternates popup does: the entry the enter key offers
    // carries the icon, but one an author wrote by hand may not.
    KeyAction.Newline -> "⏎"
    // Drawn from the field's action slot when the enter key offers it.
    KeyAction.EditorAction -> "↵"
    KeyAction.None -> ""
    is KeyAction.Mod -> when (key) {
        ModifierKey.CTRL -> "Ctrl"
        ModifierKey.ALT -> "Alt"
        ModifierKey.META -> "Meta"
    }
    // The six the action picker offers by name. Any other code is something a
    // hand-written layout chose, and a bare arrow says "this key sends a key
    // press" without pretending to name it.
    is KeyAction.SendKey -> when (keyCode) {
        KEYCODE_TAB -> "⇥"
        KEYCODE_ESCAPE -> "esc"
        KEYCODE_DPAD_UP -> "↑"
        KEYCODE_DPAD_DOWN -> "↓"
        KEYCODE_DPAD_LEFT -> "←"
        KEYCODE_DPAD_RIGHT -> "→"
        else -> "⌨"
    }
    // The dot number is the whole identity of a braille key, and a chord is
    // typed by position, so the digit is what the user needs to see.
    is KeyAction.BrailleDot -> dot.toString()
    is KeyAction.Broadcast -> "⚡"
    // A Keyman key always carries its own cap from the touch layout, so this is
    // reached only by a hand-edited layout that left the label blank.
    is KeyAction.KeymanKey -> ""
    // A tool key draws the tool's own icon — the one it wears on the toolbar —
    // at both draw sites, so it never falls through to a text label. Naming the
    // tool here instead would put an untranslated enum name on the key.
    is KeyAction.Tool -> ""
    // The editor writes the layout's name onto the key when it is picked; this
    // is the grid glyph a hand-written layout that left the label blank gets.
    is KeyAction.Layout -> "▦"
    // A page key is normally labelled by hand ("1/4"); this is what an
    // unlabelled one falls back to, and it is deliberately not the layer's key,
    // which is an identifier and can be any length.
    is KeyAction.LayerSwitch -> "▤"
    // The board draws the mode's current name over this (#821, see
    // modeBindingLabel); the glyph is for a face drawn without the modes to hand.
    is KeyAction.Mode -> "◐"
    // The editor writes the plugin's name onto the key when it is picked.
    is KeyAction.Plugin -> "⧉"
    is KeyAction.SwitchInputMethod -> "⌨"
    // A field is not a key: the cell draws its component, and the editor draws
    // the component's name from a string resource.
    is KeyAction.Field -> ""
    // The board and the editor both draw an edit key from its operation's icon
    // (see the ime layer's text-edit key faces); the glyph here is what a
    // hand-written alternate or an unlabelled JSON key falls back to.
    is KeyAction.Edit -> op.fallbackGlyph()
    is KeyAction.EditSequence -> ops.firstOrNull()?.fallbackGlyph() ?: "?"
    // Reached only by a layout that repair has not been through yet.
    is KeyAction.Unknown -> "?"
    // Text keys have nothing to fall back to: a blank one is a blank key, which
    // `repair` deletes rather than draws. The icon-slot actions are listed so
    // this stays exhaustive and a new action cannot be added without deciding.
    KeyAction.Text, KeyAction.Shift, KeyAction.CapsLock, KeyAction.Delete,
    KeyAction.ForwardDelete, KeyAction.Enter, KeyAction.LanguageSwitch,
    KeyAction.InputMethodPicker, KeyAction.Emoji, KeyAction.Toolbox,
    -> ""
}

// Written as numbers rather than KeyEvent.KEYCODE_* so this module, which is
// pure layout data, needs no android.view import.
private const val KEYCODE_TAB = 61
private const val KEYCODE_ESCAPE = 111
private const val KEYCODE_DPAD_UP = 19
private const val KEYCODE_DPAD_DOWN = 20
private const val KEYCODE_DPAD_LEFT = 21
private const val KEYCODE_DPAD_RIGHT = 22

/**
 * One entry of a key's long-press popup that *does* something instead of typing:
 * Tab, the voice tool, the text-editing pad, a layer switch.
 *
 * Its own type rather than more entries in [Key.longPress], which is a list of
 * strings and can only ever mean "commit this text". The two lists sit side by
 * side on [Key] instead of being merged into one list of this type, because the
 * string list is what every shipped layout, every import format and the editor's
 * one-line alternates field are written in, and changing its element type would
 * rewrite all three to buy nothing a second field does not already give.
 *
 * [label] is what the popup draws; blank falls back to [KeyAction.fallbackLabel]
 * — which is blank in turn for the actions that wear an icon, and those draw the
 * icon. [icon] overrides both with a named icon from the ime layer's registry,
 * the same lookup [Key.icon] goes through.
 */
@Immutable


/**
 * The Keyman key behind one of a [KeyAction.KeymanKey]'s gestures: the same
 * identity as a key of its own, flat so a gesture cannot carry gestures.
 * [text] is what it types with no rules loaded, since a popup entry has no
 * [Key.output] of its own.
 */
@Serializable
data class KeymanTarget(
    val vkey: Int = 0,
    val modifiers: Int = 0,
    val nextLayer: String? = null,
    val id: String? = null,
    val text: String? = null,
) {
    /** This target as a key press. */
    fun toAction(): KeyAction.KeymanKey =
        KeyAction.KeymanKey(vkey = vkey, modifiers = modifiers, nextLayer = nextLayer, id = id, text = text)
}
@Serializable
data class KeyAlternate(
    val action: KeyAction,
    val label: String = "",
    val icon: String? = null,
)

/** What a popup draws for this alternate when it has no icon; see [KeyAlternate]. */
fun KeyAlternate.drawnLabel(): String = label.ifBlank { action.fallbackLabel() }

/**
 * Whether this key deletes behind the cursor: the backspace key, and the
 * text-editing pad's own backspace, which is the same key wearing a different
 * action (issue #226).
 *
 * The pad's `Edit` keys grew up beside the delete key rather than out of it, so
 * for a while a ⌫ placed on a panel could only tap and repeat: the swipe, the
 * word-clearing hold and the "stop at the start of the text" test all asked for
 * [KeyAction.Delete] by name and a pad key is not that. Asking this instead is
 * what makes a delete key a delete key wherever the author put it.
 */
fun KeyAction.deletesBackward(): Boolean =
    this == KeyAction.Delete || (this as? KeyAction.Edit)?.op == TextEditAction.BACKSPACE

/** The mirror of [deletesBackward]: ⌦, on the typing grid or on a pad. */
fun KeyAction.deletesForward(): Boolean =
    this == KeyAction.ForwardDelete || (this as? KeyAction.Edit)?.op == TextEditAction.FORWARD_DELETE

/**
 * Whether this action moves the caret a step that a second run moves again:
 * a text editing move that repeats, a cursor tool the toolbar repeats on a
 * hold ([com.wasimaster.wmkeyboard.core.settings.HoldRepeatCursorTools]), or a
 * raw arrow or page key, with or without Ctrl (#865). A flick arm can be any
 * of the three, and the toolbar's word left kept going under a held finger
 * while the same move on an arm ran once, on the lift.
 */
fun KeyAction.repeatsAsCaretMove(): Boolean = when (this) {
    is KeyAction.Edit -> op.repeats && !deletesBackward() && !deletesForward()
    is KeyAction.Tool -> tool in com.wasimaster.wmkeyboard.core.settings.HoldRepeatCursorTools
    is KeyAction.SendKey -> keyCode in RepeatingCaretKeyCodes
    else -> false
}

/** DPAD up, down, left and right, page up and page down: `android.view.KeyEvent`'s codes. */
private val RepeatingCaretKeyCodes = setOf(19, 20, 21, 22, 92, 93)

/**
 * Whether a press and hold on this key is already spoken for by something other
 * than the alternates popup, so alternates on it would never be reachable.
 *
 * The two delete keys and the braille dots. Backspace repeats and swipes away
 * words, forward delete repeats, and a braille dot fires on the way down as part
 * of a chord and has no long press at all. Every other action — enter, the layer
 * switches, a modifier, a keycode sender — does nothing under a held finger,
 * which is the room issue #22 asked for.
 *
 * The spacebar is deliberately absent, though its hold does have two default
 * jobs (the language picker, and repeating spaces). Both are defaults rather
 * than parts of the key: alternates authored onto the spacebar take the hold
 * over, which is the whole of issue #57. Nothing ships alternates on a space
 * key, so the hold keeps both jobs until someone asks for them to go.
 *
 * Lives here because three places have to agree about it: the pointer handler
 * that opens the popup, the key that draws (or does not draw) a corner hint, and
 * the layout editor, which must not offer an author a field that will silently
 * do nothing.
 *
 * Ask [com.wasimaster.wmkeyboard.core.layout.holdIsSpokenFor] rather than this
 * wherever a whole key is in hand: a key can also have been *told* to repeat,
 * and only the key knows that.
 */
fun KeyAction.holdIsSpokenFor(): Boolean = when (this) {
    KeyAction.Delete, KeyAction.ForwardDelete -> true
    is KeyAction.BrailleDot -> true
    // The component owns every gesture inside its cell.
    is KeyAction.Field -> true
    // The moves and backspace repeat while held, as they did on the old
    // text-editing panel; Home, End and the selection commands do not, so their
    // hold is free for an alternate (the shipped grid puts Page Up on Home).
    is KeyAction.Edit -> op.repeats
    else -> false
}

/**
 * Whether `Key.repeatOnHold` is worth offering for a key running this action
 * (issue #231).
 *
 * The rule is one question: does a second press do something the first did not?
 * Typing, a raw key event, a text-editing operation, a broadcast and a Keyman
 * key all say yes — the arrow cluster somebody builds a row of is a
 * `SendKey(DPAD_LEFT)`, and holding it should walk the caret. A layer switch, a
 * modifier latch, the language cycle, the system keyboard picker, a tool and the
 * emoji panel all say no: the second press either undoes the first or reopens
 * something that is already open, twenty times a second.
 *
 * The keys that already repeat or chord are left out through
 * [holdIsSpokenFor] — a backspace has nothing to turn on — and so is the
 * spacebar, whose hold is a repeat by default and whose one way of giving that
 * up is the alternates (issue #57).
 *
 * The editor asks this before drawing the switch, and the repair pass asks it of
 * a stored value, so a hand-written layout cannot hang a repeat somewhere the
 * editor would never have put one.
 */
fun KeyAction.canRepeatOnHold(): Boolean = when (this) {
    KeyAction.Space, KeyAction.None -> false
    KeyAction.MorseDot, KeyAction.MorseDash -> false
    KeyAction.Shift, KeyAction.CapsLock, KeyAction.ShiftOff, KeyAction.Fn -> false
    KeyAction.Symbols, KeyAction.Letters, KeyAction.Numpad, KeyAction.Emoji, KeyAction.Toolbox -> false
    KeyAction.LanguageSwitch, KeyAction.InputMethodPicker -> false
    is KeyAction.SwitchInputMethod -> false
    is KeyAction.Mod, is KeyAction.Layout, is KeyAction.Tool -> false
    is KeyAction.LayerSwitch, is KeyAction.Mode -> false
    is KeyAction.Plugin -> false
    is KeyAction.Unknown -> false
    // A list, not a key: nothing presses it as a whole.
    KeyAction.ReadingColumn -> false
    // A switch: every second repeat would undo the one before.
    KeyAction.HanScript -> false
    else -> !holdIsSpokenFor()
}

/**
 * Whether pressing this key only changes what the keyboard draws and leaves the
 * text exactly as it was.
 *
 * The keyboard holds a few one-shot facts about the character right behind the
 * caret — chiefly "that space is one we typed, so a mark may take it back". A
 * key that types nothing must not spend one, and the `?123` key is why this
 * exists: a colon and a slash live on the symbols page, so reaching either one
 * meant a layer switch, and that switch used to count as typing on past the
 * space. `hello ` then `:` gave `hello :` while the same colon reached by press
 * and hold gave `hello:` (issue #34).
 *
 * The panel keys are deliberately absent. Emoji, a tool and the system keyboard
 * picker all lead somewhere that can commit text of its own, so the safe
 * reading of one of those is that the word is finished.
 */
fun KeyAction.commitsNoText(): Boolean = when (this) {
    KeyAction.Symbols, KeyAction.Letters, KeyAction.Numpad, KeyAction.Fn,
    KeyAction.Shift, KeyAction.CapsLock, KeyAction.ShiftOff, KeyAction.LanguageSwitch, KeyAction.None,
    -> true
    is KeyAction.Layout -> true
    is KeyAction.LayerSwitch -> true
    // Switching into a URL or email mode to reach `:` or `@` is the same
    // trip the ?123 key makes, and must leave the typed space as spendable.
    is KeyAction.Mode -> true
    // Flips the script the next candidates come out in; the text stays put.
    KeyAction.HanScript -> true
    else -> false
}

/**
 * The glyph an edit key falls back to when nothing draws its icon.
 *
 * Untranslated for the reason [fallbackLabel] gives; the four selection
 * commands have no glyph and take a short English word, which is what the old
 * panel drew for Select too.
 */
private fun TextEditAction.fallbackGlyph(): String = when (this) {
    TextEditAction.UP -> "↑"
    TextEditAction.DOWN -> "↓"
    TextEditAction.LEFT -> "←"
    TextEditAction.RIGHT -> "→"
    TextEditAction.HOME -> "⇤"
    TextEditAction.END -> "⇥"
    TextEditAction.PAGE_UP -> "⇞"
    TextEditAction.PAGE_DOWN -> "⇟"
    TextEditAction.WORD_LEFT -> "⇠"
    TextEditAction.WORD_RIGHT -> "⇢"
    TextEditAction.SELECT_WORD -> "Word"
    TextEditAction.SELECT_LINE -> "Line"
    TextEditAction.SELECT -> "Sel"
    TextEditAction.SELECT_ALL -> "All"
    TextEditAction.COPY -> "⎘"
    TextEditAction.PASTE -> "⎗"
    TextEditAction.BACKSPACE -> "⌫"
    TextEditAction.FORWARD_DELETE -> "⌦"
    TextEditAction.DOC_START -> "⇱"
    TextEditAction.DOC_END -> "⇲"
    TextEditAction.CUT -> "✂"
    TextEditAction.SWAP_SELECTION_END -> "⇄"
    TextEditAction.RETYPE_WORD -> "↺"
    TextEditAction.NO_SPACE -> "⁀"
    TextEditAction.NO_SPACE_NEXT -> "⁀›"
    TextEditAction.DELETE_WORD -> "^⌫"
    TextEditAction.DELETE_WORD_FORWARD -> "^⌦"
    TextEditAction.DELETE_LINE -> "↑⌫"
    TextEditAction.DELETE_LINE_FORWARD -> "↓⌦"
    TextEditAction.CLEAR_FIELD -> "⌫⌫"
    TextEditAction.DELETE_TO_START -> "⇱⌫"
    TextEditAction.DELETE_TO_END -> "⇲⌦"
    TextEditAction.TYPE_CLIPBOARD -> "⌨📋"
    TextEditAction.CASE_UP -> "Aa↑"
    TextEditAction.CASE_DOWN -> "Aa↓"
    TextEditAction.DELETE_WHOLE_LINE -> "↕⌫"
}

/**
 * The component a [KeyAction.Field] cell hosts. Each belongs to one panel
 * ([panel]); a panel layout may hold each of its kinds at most once.
 *
 * Decomposed rather than one field per panel on purpose: the emoji panel's
 * tabs, search pill and grid are three cells, so a layout can put the tabs at
 * the bottom, drop the search pill, or give the grid the whole height.
 *
 * Serialized by the lowercase names so a layout file reads `"emoji_grid"`.
 * [UNKNOWN] is where a kind from a newer build lands under `coerceInputValues`;
 * the panel repair drops such a cell and the editor never offers it.
 */
@Serializable
enum class PanelFieldKind(val panel: PanelKind) {
    @SerialName("emoji_tabs") EMOJI_TABS(PanelKind.EMOJI),
    @SerialName("emoji_search") EMOJI_SEARCH(PanelKind.EMOJI),
    @SerialName("emoji_grid") EMOJI_GRID(PanelKind.EMOJI),
    /**
     * The emoji / GIF / sticker switch (issue #366). Filed under the emoji
     * panel, but each of the three may carry it ([isOn]): the GIF and sticker
     * panels borrow the emoji panel's row it sits in until the user lays them
     * out (#538), so the switch is in the same place in all three.
     */
    @SerialName("media_tabs") MEDIA_TABS(PanelKind.EMOJI),
    @SerialName("clipboard_search") CLIPBOARD_SEARCH(PanelKind.CLIPBOARD),
    @SerialName("clipboard_entities") CLIPBOARD_ENTITIES(PanelKind.CLIPBOARD),
    @SerialName("clipboard_list") CLIPBOARD_LIST(PanelKind.CLIPBOARD),
    /** The grid / list switch for the clipboard history. */
    @SerialName("clipboard_view") CLIPBOARD_VIEW(PanelKind.CLIPBOARD),
    @SerialName("trackpad") TRACKPAD(PanelKind.TRACKPAD),
    /**
     * The GIF panel's body (#538): its search box, source and category chips
     * and the results, as one cell. The panel lays out the keys around it.
     */
    @SerialName("gif_browser") GIF_BROWSER(PanelKind.GIF),
    /** The sticker panel's body, as [GIF_BROWSER] is the GIF panel's. */
    @SerialName("sticker_browser") STICKER_BROWSER(PanelKind.STICKER),
    /**
     * The handwriting panel's writing area (#568), with what sits on the ink:
     * the language chip, undo and the full-screen button, and the download
     * offer while the model is missing.
     */
    @SerialName("handwriting_canvas") HANDWRITING_CANVAS(PanelKind.HANDWRITING),
    /** The emoji mixes panel's body: the two emoji, their mix, every mix of the first, and the emoji to pick from. */
    @SerialName("emoji_mix_browser") EMOJI_MIX_BROWSER(PanelKind.EMOJI_MIX),
    @SerialName("unknown") UNKNOWN(PanelKind.EMOJI),
    ;

    /**
     * Whether a layout of [kind] may carry this component: its own panel's,
     * plus the emoji / GIF / sticker switch on any of those three panels.
     */
    fun isOn(kind: PanelKind): Boolean =
        panel == kind ||
            (this == MEDIA_TABS && (kind == PanelKind.GIF || kind == PanelKind.STICKER || kind == PanelKind.EMOJI_MIX))

    /** Whether the editor may offer this kind; [UNKNOWN] is a decode artefact. */
    val isReal: Boolean get() = this != UNKNOWN

    /**
     * Whether this component is the panel's body — the grid, the history, the
     * pointing surface — and so takes the height the key rows leave. The strips
     * (tabs, search, the fragment chips) are a row tall, like a row of keys.
     */
    val fills: Boolean
        get() = this == EMOJI_GRID || this == CLIPBOARD_LIST || this == TRACKPAD ||
            this == GIF_BROWSER || this == STICKER_BROWSER || this == HANDWRITING_CANVAS ||
            this == EMOJI_MIX_BROWSER
}

/**
 * A modifier a [KeyAction.Mod] key latches.
 *
 * Shift is deliberately absent: it has its own action, its own three-state latch
 * and its own glyph, and folding it in here would leave two ways to spell the
 * same key. Fn is absent too — it is a layer rather than a modifier, because
 * `META_FUNCTION_ON` exists but nothing in the framework or in apps consumes it,
 * so an Fn flag would be an inert no-op everywhere.
 */
enum class ModifierKey { CTRL, ALT, META }

/** Clipboard/undo/redo shortcut a letter key can perform on long press (A/C/V/X/Z/Y). */
enum class ClipboardKeyAction { SELECT_ALL, COPY, PASTE, CUT, UNDO, REDO }

/**
 * The alternates-popup entry one of those shortcuts becomes.
 *
 * The settings-bound shortcuts are entries in the letter's popup rather than a
 * replacement for it: holding `c` still offers ç, and copy sits after it. Only a
 * [Key.clipboardAction] written into a layout by hand still takes the hold
 * outright.
 *
 * Four of the six already exist as text-editing operations, so they arrive as a
 * [KeyAction.Edit] and the popup draws each operation's own icon and speaks its
 * own name with nothing further to write. Undo and redo are not
 * [TextEditAction]s — the editing panel never had them — and travel as their
 * toolbar tools instead, which is the route a key bound to one by hand takes.
 */
fun clipboardAlternate(action: ClipboardKeyAction): KeyAlternate = when (action) {
    ClipboardKeyAction.SELECT_ALL -> KeyAlternate(KeyAction.Edit(TextEditAction.SELECT_ALL))
    ClipboardKeyAction.COPY -> KeyAlternate(KeyAction.Edit(TextEditAction.COPY))
    ClipboardKeyAction.PASTE -> KeyAlternate(KeyAction.Edit(TextEditAction.PASTE))
    ClipboardKeyAction.CUT -> KeyAlternate(KeyAction.Edit(TextEditAction.CUT))
    ClipboardKeyAction.UNDO -> KeyAlternate(KeyAction.Tool(ToolbarTool.UNDO))
    ClipboardKeyAction.REDO -> KeyAlternate(KeyAction.Tool(ToolbarTool.REDO))
}

/**
 * What a key means to the runtime beyond the character it types.
 *
 * Field adaptation used to find these slots by matching `label == ","` on the
 * last row, which silently skipped any custom layout whose bottom row is
 * arranged differently: an email box in such a layout would keep its comma and
 * never get its @ key, with nothing to tell the user why.
 */
enum class KeyRole {
    /** The sentence-punctuation slot; gains domain suffixes in EMAIL/URI fields. */
    Period,

    /** The secondary-punctuation slot; becomes @ in EMAIL, / in URI, or the emoji key. */
    Comma,

    /**
     * Neither slot, and no rewrite of any kind: this key types exactly what its
     * author put on it (issue #529).
     *
     * A null [Key.role] cannot say this, because null is also what every layout
     * written before roles existed carries, and the fallback below reads a
     * bottom-row `.` or `,` as a slot so those layouts keep their field
     * adaptation. That inference is right far more often than not, but it has no
     * off switch: on a script whose sentence mark is not `.` — Japanese `。`,
     * Devanagari `।` — a `.` key put somewhere deliberately was swapped to the
     * mark and there was no way to say "I meant the full stop". This is that way.
     */
    Plain,
}

/**
 * What a key means to field adaptation: its explicit tag, or the old label match
 * as a fallback.
 *
 * The fallback stays rather than being dropped so layouts written before roles
 * existed — and anything imported from a build that predates them — keep their
 * email and URI adaptation instead of silently losing it. It remains scoped to
 * the bottom row for the reason it always was: Dvorak's *top* row has real "."
 * and "," letter keys, which must not be rewritten into an @ key.
 *
 * Lives here rather than beside the rendering code that reads it because it is a
 * property of the layout model, and because the tablet expansion in this module
 * has to locate the same two slots before it moves them.
 *
 * Both branches want a key that types text, the tag included: a role says which
 * punctuation slot this key fills, and a key that shifts or deletes fills
 * neither. The editor only offers the tag on text keys, but the tag outlives a
 * change of action, so a key retyped as shift kept a stamp it no longer had any
 * way to show — and turned into the URI field's "/" (issue #25).
 */
fun Key.roleIn(rowIndex: Int, lastRow: Int): KeyRole? = when {
    action != KeyAction.Text -> null
    role != null -> role
    rowIndex != lastRow -> null
    label == "," -> KeyRole.Comma
    label == "." -> KeyRole.Period
    else -> null
}

/**
 * Decodes an unregistered action tag into [KeyAction.Unknown], keeping the tag
 * and discarding whatever fields came with it.
 *
 * This is the only non-obvious serialization code in the layout model, which
 * is why `LayoutCodecTest` exercises it first: a layout whose second key has
 * `{"type":"teleport","destination":"mars"}` must decode to a three-key layout
 * with `Unknown("teleport")` in the middle, not throw and cost the user the
 * other two.
 */
internal class UnknownKeyActionSerializer(
    private val tag: String,
) : KSerializer<KeyAction.Unknown> {

    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("wm.unknownKeyAction")

    override fun deserialize(decoder: Decoder): KeyAction.Unknown {
        // The descriptor has no elements, so with ignoreUnknownKeys on, the
        // decoder steps over the foreign payload and reports DECODE_DONE.
        decoder.decodeStructure(descriptor) {}
        return KeyAction.Unknown(tag)
    }

    override fun serialize(encoder: Encoder, value: KeyAction.Unknown): Nothing =
        throw UnsupportedOperationException(
            "unknown actions are dropped by repair and never written back",
        )
}
