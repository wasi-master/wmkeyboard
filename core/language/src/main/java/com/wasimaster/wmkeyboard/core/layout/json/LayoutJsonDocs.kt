package com.wasimaster.wmkeyboard.core.layout.json

/**
 * One short paragraph for each property and each action a layout document can
 * hold, shown in the JSON editor's doc strip for the name under the caret.
 *
 * Kept in Kotlin rather than in string resources, for the reason the plugin API docs
 * give: this documents a file format whose property names are never translated,
 * and a hundred paragraphs in the translation pipeline would cost more than they
 * give. Filed by [PropertyShape.docKey]; an action is `action:<tag>` and its
 * fields `action:<tag>.<field>`. `LayoutJsonSchemaDriftTest` checks that every
 * property and every action has a paragraph, and that nothing here names one the
 * model lacks.
 */
object LayoutJsonDocs {

    fun of(docKey: String): String? = docs[docKey]

    val keys: Set<String> get() = docs.keys

    /** The discriminator of an action object. */
    const val ACTION_TYPE = "action.type"

    private val docs: Map<String, String> = mapOf(
        "LayerSpec.keymanFrames" to "A converted Keyman layer's space, backspace and enter: the modifiers they press with and the layer they switch to.",
        "KeymanTarget.vkey" to "The Keyman virtual key behind a long press or flick, or 0 for a named key.",
        "KeymanTarget.modifiers" to "The Keyman modifier mask that the rules match as held.",
        "KeymanTarget.nextLayer" to "The layer to show after it, unless a rule picks one.",
        "KeymanTarget.id" to "A T_ or U_ key's own name, looked up in the Keyman keyboard's key list.",
        "KeymanTarget.text" to "What it types when no rules are loaded.",
        "LayoutFile.format" to "Always \"wmkeyboard-layout\". It marks the file as a layout, so an import can tell it from any other JSON.",
        "LayoutFile.version" to "The revision of the file format. Leave it as the app wrote it.",
        "LayoutFile.appVersion" to "The version code of the app that exported the file. Only for information.",
        "LayoutFile.appVersionName" to "The version name of the app that exported the file. Only for information.",
        "LayoutFile.layout" to "The layout itself. Apply reads this and ignores the rest of the file.",

        "LayoutSpec.id" to
            "The layout's identity. Apply keeps the id of the layout you are editing, whatever is written here, so a pasted id cannot " +
            "overwrite another layout.",
        "LayoutSpec.name" to "The name the layout has in the list and in the language switcher.",
        "LayoutSpec.langId" to
            "The language this grid types, such as \"en\" or \"bn\". It picks the dictionary, autocorrect, the script rules, voice " +
            "typing and how Shift behaves.",
        "LayoutSpec.composer" to
            "How keystrokes compose, in place of the language's default. Leave it out unless one language has two methods, like Avro " +
            "and Probhat for Bangla.",
        "LayoutSpec.baseMode" to
            "Written by old versions before languages existed. The app turns it into langId when it reads the layout. Do not write it.",
        "LayoutSpec.layers" to
            "The grids this layout draws, by layer name. A layer you leave out uses the built-in grid, so a layout that only changes " +
            "the letters still has symbols and numbers.",
        "LayoutSpec.proximityRows" to
            "One string of characters per physical row, for typo correction on a staggered or split grid. Leave it out and the rows " +
            "come from the letters layer.",
        "LayoutSpec.tabletExpand" to
            "Whether a big screen may widen this grid with Tab, caps lock, arrows and the rest. Turn it off for a grid you already laid " +
            "out wide by hand.",
        "LayoutSpec.keyman" to "The Keyman keyboard whose rules decide what the keys type. Only a converted Keyman layout has one.",
        "LayoutSpec.inputMethod" to
            "The imported input method (a .cin table, a Rime schema or an m17n file) whose files decide what the keys " +
            "type. Only a layout made by importing one has it.",
        "LayoutSpec.appearance" to "This layout's own label font and size, over the theme and the settings.",
        "LayoutSpec.landscapeLayoutId" to
            "The id of the layout drawn instead while the screen is sideways. Only its keys are used, so what they type stays this layout's. " +
            "Leave it out, or name a layout that is gone, to draw this one.",
        "LayoutSpec.script" to
            "The script the keys write, when it is not the language's, such as PIQAD for Klingon pIqaD. It decides the font the keys use.",
        "LayoutSpec.secondary" to
            "A grid that a key or the Secondary layout tool opens, not a language: a symbols page of your own, or a macro pad. Only its " +
            "letters layer is used.",
        "LayoutSpec.handwriting" to
            "A writing area in place of the letter keys, recognised in this layout's language. The letters layer is then only " +
            "the bottom row under it.",
        "LayoutSpec.strip" to
            "A one-row strip of letters, Minuum style: the letters row keeps one key's height, so the keyboard is short, and " +
            "its letters are drawn without key faces, at one size. The other layers keep their own height.",
        "LayoutSpec.grid" to
            "\"hex\" lays this layout's own layers out as a honeycomb: every other row half a cell over, keys drawn as hexagons " +
            "whatever the theme's key shape, a touch going to the nearest cell. Leave it out for plain rows.",
        "LayoutSpec.themeId" to "A theme of this layout's own, used while the layout is on screen. A layer's themeId beats it.",
        "LayoutSpec.version" to "The revision of the layout format. The app brings an older one up to date when it reads it.",
        "LayoutSpec.basedOn" to "The repository addon this layout was installed from, so a copy edited from it still credits the original when shared. Set by the app.",
        "LayoutSpec.characterGroups" to
            "Named lists of characters for the typing rules, such as \"tones\": [\"\u0E48\", \"\u0E49\"]. A rule writes {tones} to " +
            "match any one of them. An item may be one character or a short cluster.",
        "LayoutSpec.sequenceRules" to
            "Typing rules, tried in order on every key: when the text before the cursor, with the key just typed, ends in a " +
            "rule's pattern, that ending becomes its replace. The first rule that matches wins, once per key.",
        "LayoutSpec.shiftCornerHintMode" to
            "What a corner hint does while Shift shows the same character on the key: \"hide\" it, \"next_or_hide\" for the next " +
            "alternate, or \"keep\" it there twice. Leave it out to follow the keyboard's setting.",
        "LayoutSpec.cornerHints" to
            "Whether this layout's keys draw their corner hints, whatever the Press and hold hints setting says. Leave it out to " +
            "follow the setting.",
        "LayoutSpec.cornerHintSource" to
            "Where the corner hints come from: \"long_press\" for the first press and hold character, or \"shift\" for the " +
            "character Shift draws. A key whose Shift only makes a capital keeps its press and hold hint. Leave it out to " +
            "follow the setting.",
        "LayoutSpec.ruleSets" to
            "Shared rule sets that ship with the app, by id, such as \"thai\" or \"arabic_hamza\". They run after this " +
            "layout's own rules.",
        "LayoutSpec.addressHolds" to
            "What the comma and full stop hold in email and web address fields, in place of the keyboard's own .com, / and the " +
            "rest. Leave it out, or leave out one of its keys, for the keyboard's own.",
        "AddressHolds.emailComma" to
            "The press and hold of the @ key in an email address field, as a key. Only its popup is read: longPress, " +
            "actionAlternates, alternateColumns and holdAsLaidOut.",
        "AddressHolds.emailPeriod" to
            "The press and hold of the full stop in an email address field, as a key such as {\"label\": \".\", \"longPress\": " +
            "[\".com\", \".org\"]}. Only its popup is read. The key's usual entries follow, unless holdAsLaidOut is true.",
        "AddressHolds.webComma" to
            "The press and hold of the comma in a web address field, as a key. Only its popup is read. The key's usual " +
            "entries follow, unless holdAsLaidOut is true.",
        "AddressHolds.webPeriod" to
            "The press and hold of the full stop in a web address field, as a key. Only its popup is read. The key's usual " +
            "entries follow, unless holdAsLaidOut is true.",
        "SequenceRule.pattern" to
            "What the text before the cursor has to end in, the key just typed included. Characters as they are, {group} for " +
            "any one item of a character group, {{ and }} for a brace.",
        "SequenceRule.replace" to
            "What the matched ending becomes. {group} writes back what that group matched, $1 to $9 the groups by place, and " +
            "{to:from} the item of to at the place from matched. $$ is a dollar sign.",
        "SequenceRule.undo" to
            "Whether the Backspace right after this rule puts back what was typed, so a then 1 that became ā goes back to a1.",

        "LayerSpec.rows" to "The rows of keys, top to bottom. Each row is a list of keys, left to right.",
        "LayerSpec.numberRow" to
            "The number row above this grid, when that setting is on. Leave it out for the digits the layer always shows.",
        "LayerSpec.fillRow" to
            "On the symbols layer, the row shown in place of the digit row while the number row is on. Leave it out for = \\ < > [ ] { } | ~.",
        "LayerSpec.arrowRow" to
            "The arrow keys row under this grid, when that setting is on. Leave it out for the four arrows in the setting's order.",
        "LayerSpec.rowHeights" to "A height for each row, in the order of rows. 1 is the standard height, and a row with no entry is 1.",
        "LayerSpec.fontScale" to
            "This layer's own label size, in place of the layout's. Useful for a symbols page that stays small while the letters grow.",
        "LayerSpec.persistent" to
            "Keeps this layer on screen when the keyboard closes and opens again, instead of going back to the letters.",
        "LayerSpec.bottomRowAsLaidOut" to
            "Keeps every bottom-row key where it is here. The Bottom row settings that move keys leave it alone; the emoji " +
                "settings and a hidden 🌐 key still change a key in its own place.",
        "LayerSpec.themeId" to "A theme for while this layer is on screen, over the layout's theme and the settings.",
        "LayerSpec.flickHints" to
            "Whether this layer's flick keys draw their arms on the key face. Leave it out to follow the keyboard's setting.",
        "LayerSpec.shiftCornerHintMode" to "This layer's own shiftCornerHintMode, over the layout's.",
        "LayerSpec.cornerHints" to "This layer's own cornerHints, over the layout's.",
        "LayerSpec.cornerHintSource" to "This layer's own cornerHintSource, over the layout's.",
        "LayerSpec.afterConsonant" to
            "On the letters layer of an Indic layout, the page of vowel signs to show after a consonant. Its keys show the " +
            "consonant with each sign, and a tap replaces the vowel sign already there.",
        "LayerSpec.grid" to
            "This layer's own grid, over the layout's: \"hex\" for a honeycomb, \"rect\" for plain rows on a honeycomb layout. " +
            "Leave it out to follow the layout.",
        "LayerSpec.rowPages" to
            "More pages for some rows. Swipe across such a row and the next page slides in where it was; swipe back to return. " +
            "With glide typing on, the swipe has to be fast, straight and cross most of the row.",
        "RowPages.row" to "Which row the pages are for, counting the top row of rows as 0.",
        "RowPages.pages" to "The row's extra pages, in the order a swipe to the left brings them in.",
        "RowPage.keys" to "The keys of this page, like a row of rows. Ignored when fill is set.",
        "RowPage.fill" to
            "Fills the page by itself: \"emoji\" for the emoji you use most, \"symbols\" for a symbol row set, \"digits\" for 1 to 0.",
        "RowPage.symbolSet" to
            "For a symbols fill, the id of the set, such as builtin_math or builtin_coding. Leave it out for Math.",
        "LayerSpec.direct" to
            "Keys on this layer type exactly what they say, past the layout's composer: an ABC page on a Japanese kana pad " +
            "types a, not あ. A reading still being typed is committed first.",

        "LayoutAppearance.fontId" to
            "The label font: \"default\", \"google:<Name>\", \"installed:<name>\" or \"custom\". A font this device does not have falls " +
            "back to the usual one.",
        "LayoutAppearance.fontScale" to "Multiplies the label size the settings chose. 0.8 draws the labels a fifth smaller.",
        "LayoutAppearance.keyHeightDp" to "This layout's own key height in dp. Leave it out to follow the theme and the Layout & size settings.",
        "LayoutAppearance.keyGapScale" to "Multiplies the spacing between keys, for this layout only. Leave it out to follow the setting.",
        "LayoutAppearance.sidePadLeftScale" to "Multiplies the padding on the left of the board, for this layout only. Leave it out to follow the setting.",
        "LayoutAppearance.sidePadRightScale" to "Multiplies the padding on the right of the board, for this layout only. Leave it out to follow the setting.",
        "LayoutAppearance.fillRows" to
            "Whether a row with fewer keys is widened to reach both edges, for this layout only. Leave it out to follow Stretch short rows.",

        "Key.label" to "What the key shows, and what it types unless output says something else.",
        "Key.output" to "What the key types, when that is not the label.",
        "Key.shiftLabel" to
            "What the key shows while Shift is on, and what it types unless shiftText says something else. Leave it out and Shift " +
            "makes the label a capital letter.",
        "Key.shiftText" to "What the key types while Shift is on, when that is not the shiftLabel.",
        "Key.action" to "What a tap does. Leave it out for a key that types its text.",
        "Key.width" to "How wide the key is, in standard keys. A space bar is often 4 and Shift 1.5.",
        "Key.rowSpan" to "How many rows the key covers, its own included. 2 makes a tall key, and the row below fits around it.",
        "Key.showOn" to "Which way up the screen has to be for this key to exist: ALWAYS, PORTRAIT or LANDSCAPE. A row left with no keys goes, with its height.",
        "Key.longPress" to
            "The characters a press and hold offers, in order. The first one is also the small hint in the corner of the key. " +
            "An entry can be {\"label\": \"ZWJ\", \"text\": \"\\u200D\"} to show one thing and type another.",
        "Key.shiftLongPress" to
            "What a press and hold offers instead of longPress while Shift is on, written the same way. Leave it out for the same " +
            "characters either way. The keyboard adds nothing to this list.",
        "Key.actionAlternates" to
            "Press and hold entries that run an action instead of typing, such as Tab or a tool. They come after the longPress " +
            "characters.",
        "Key.actionAlternatesFirst" to
            "An older way to write actionAlternatesAt 0. Use actionAlternatesAt instead.",
        "Key.actionAlternatesAt" to
            "Where the actionAlternates go among the longPress characters: 0 puts them first, 1 after the first " +
            "character, and so on. Leave it out to put them after all the characters.",
        "Key.holdAsLaidOut" to
            "Keeps the hold popup to this key's own longPress and actionAlternates, in this order. The keyboard adds no " +
            "shortcuts, accents, letters of other languages or marks to it, and does not sort it.",
        "Key.alternateColumns" to "How many columns this key's hold popup uses. 0 follows the setting.",
        "Key.clipboardAction" to "A clipboard shortcut that a press and hold runs instead of opening the popup.",
        "Key.holdAction" to
            "An action that a press and hold runs at once, with no popup. A delete or a cursor move repeats while you " +
            "hold. It spends the press and hold, so the key's alternates stop opening.",
        "Key.role" to "Which punctuation slot this key fills, so an email or web address field can change it to @ or /.",
        "Key.icon" to "The name of an icon to draw in place of the label. The label still names the key for a screen reader.",
        "Key.iconHint" to "The name of an icon to draw as the corner hint, in place of the first alternate.",
        "Key.hint" to
            "Text to draw as the corner hint, in place of the first alternate, such as ,?! on a full stop. It changes " +
            "only what the corner shows, not what a hold types. iconHint wins when both are set.",
        "Key.hintSource" to
            "Where this key's corner hint comes from when it has no hint: \"long_press\" or \"shift\". Leave it out to follow " +
            "the layout's cornerHintSource.",
        "Key.iconBesideLabel" to "On the space bar, draws the icon before the language name instead of in its place.",
        "Key.hideHint" to "Draws no corner hint on this key, even when it has alternates.",
        "Key.forceHint" to "Draws this key's corner hint even when hints are off in the settings. hideHint wins when both are on.",
        "Key.flick" to
            "What a short swipe in each of the eight directions (left, up, right, down, up_left, up_right, " +
            "down_left, down_right) types instead of the tap, for a kana pad or a MessagEase-style board. A direction can " +
            "be an object with a label and a text, like a longPress entry.",
        "Key.bendsVowels" to
            "A Moakey consonant: bending a flick partway turns its vowel into the next one, and the key's own letter starts the syllable.",
        "Key.flickShift" to
            "What a flick in each direction types while Shift is on. Leave a direction out and Shift makes its flick a " +
            "capital letter.",
        "Key.flickActions" to
            "Flicks that run an action instead of typing, by direction, such as moving the cursor. They win over flick " +
            "text in the same direction, and work on action keys too.",
        "Key.flickReturn" to
            "What swiping out to an arm and back again more than halfway runs, by direction, such as one case up " +
            "for the word on an arm that turns Shift on. It wins over the capital the return would otherwise type.",
        "Key.spaceCycle" to
            "On a space key, what each further tap turns the space into, in order, such as \", \" then \". \" then " +
            "\"? \". A tap after the last entry types a plain space again. Only in plain text fields.",
        "Key.multitap" to "What tapping the key again types in place of the last tap, in order. After the last entry the cycle goes back to the key itself.",
        "Key.labelScale" to "This key's label size, as a multiple of a letter's. Leave it out and the keyboard decides.",
        "Key.hintScale" to "This key's corner hint size, as a multiple of every hint's size, from 0.5 to 3. Leave it out to follow the setting.",
        "Key.flickScale" to "The size of the flick arms drawn on this key, as a multiple of their usual size, from 0.5 to 3. Leave it out to follow the setting.",
        "Key.flickInsetDp" to "How much further in from the key's edges its flick arms sit, in dp. Negative moves them out.",
        "Key.hintShiftXDp" to "How far this key's corner hint moves in from the corner, in dp. Negative moves it out.",
        "Key.hintShiftYDp" to "How far this key's corner hint moves down, in dp. Negative moves it up.",
        "Key.labelShiftY" to "How far this key's label moves down from the middle, as a fraction of the key height. Negative moves it up.",
        "Key.letters" to "Every letter this key stands for, such as \"abc\" on a T9 key. The prediction works out which one you meant.",
        "Key.repeatOnHold" to
            "Holding the key does its action over and over, the way holding delete does. It spends the press and hold, so " +
            "the key's alternates stop opening.",
        "Key.kanaVariantWhileComposing" to
            "While the kana you are typing has a small, ゛ or ゜ form, the key shows 小゛゜ and a tap changes that kana. " +
            "The rest of the time the key does its own action.",

        "LabelledText.label" to
            "What the key shows for this entry: in the popup, in the corner, or on the arm of a flick. It never changes with Shift. " +
            "The same text has the same label everywhere on a key.",
        "LabelledText.text" to "What choosing this entry types. Leave it out and it types the label.",

        "KeyAlternate.action" to "What choosing this entry does.",
        "KeyAlternate.label" to "What the popup draws for this entry. Blank draws the action's own glyph or icon.",
        "KeyAlternate.icon" to "The name of an icon to draw in place of the label.",

        "KeymanBinding.keyboardId" to "The id of the Keyman keyboard.",
        "RemixCredit.key" to "The original's repository id and addon id, joined by a slash.",
        "RemixCredit.name" to "The original's name.",
        "RemixCredit.author" to "Who made the original.",
        "KeymanBinding.version" to "The version of the Keyman keyboard the layout came from.",

        "InputMethodBinding.id" to "The folder the imported input method's files are kept in.",
        "InputMethodBinding.kind" to
            "How the method types: table offers the entries a code starts, reading converts syllables like pinyin, " +
            "rules writes the text in place.",

        "PanelLayoutSpec.panel" to "Which panel this layout is for. Apply keeps the panel you are editing.",
        "PanelLayoutSpec.grid" to "The panel's grid: rows of keys and of component cells.",
        "PanelLayoutSpec.appearance" to "This panel's own label font and size.",
        "PanelLayoutSpec.version" to "The revision of the panel format.",

        ACTION_TYPE to "Which action the key runs. The other fields of this object depend on it.",
        "action:text" to "Types the key's output, or its label. It is the default, so it is usually left out.",
        "action:han_script" to "Switches Chinese conversion between Simplified and Traditional.",
        "action:edit_sequence" to "Runs a list of text edits in order, from one press of the key.",
        "action:edit_sequence.ops" to "The edits to run, first to last.",
        "action:shift" to "Shift. One tap gives one capital letter, a double tap gives caps lock.",
        "action:caps_lock" to "Turns caps lock on or off in one tap, with no one-letter step.",
        "action:shift_off" to "Puts Shift and caps lock down. Does nothing when they are already off.",
        "action:delete" to "Deletes the character before the caret. It repeats while held, and a swipe deletes words.",
        "action:forward_delete" to "Deletes the character after the caret. It repeats while held.",
        "action:space" to "Types a space. Holding it opens the language picker, unless the key has alternates.",
        "action:enter" to "Enter, or the field's own action, such as Send or Search.",
        "action:newline" to "Types a line break, and never the field's Send or Search action.",
        "action:editor_action" to
            "Fires the field's own action, Send or Search or Go, whatever Shift is doing. The enter key's hold uses it while a " +
            "shift has turned the key itself into a line break.",
        "action:symbols" to "Goes from the letters to the symbols, and between the two symbol pages.",
        "action:letters" to "Goes straight back to the letters.",
        "action:language_switch" to "Goes to the next layout that is on.",
        "action:input_method_picker" to "Opens the system list of keyboards, to change to another keyboard app.",
        "action:switch_input_method" to
            "Hands the field straight to one keyboard app you name, with no list in between. A keyboard that is no longer on " +
            "opens the system list instead, so the key is never dead.",
        "action:switch_input_method.id" to
            "The other keyboard's input method id, the package/.ServiceClass text the system files it under. Leave it blank and " +
            "the key opens the system list.",
        "action:emoji" to "Opens the emoji panel.",
        "action:toolbox" to "Opens the toolbox, the grid of every tool, as the button at the start of the toolbar does.",
        "action:numpad" to "Opens the number pad. The keyboard makes this key by itself, and a layout does not use it.",
        "action:tool" to "Opens one of the keyboard's tools, the same as its toolbar button.",
        "action:tool.tool" to "Which tool the key opens.",
        "action:tool.custom" to
            "The id of one of your custom buttons to run instead of the tool, such as an app shortcut or a settings " +
            "switch. The tool then only names the key for a build without custom buttons.",
        "action:tool.format" to
            "What the TIMESTAMP tool types from this key: time, date_time, date_long, hijri, time_place, iso, discord or unix, " +
            "or a format of your own such as \"{weekday}, {time12}\". Leave it out for the clock's default format.",
        "action:plugin" to "Opens one of your plugins in the Plugins panel, the way its toolbar tile does.",
        "action:plugin.id" to "The plugin's id, from its manifest. A key naming a removed plugin opens the plugin list.",
        "action:layout" to "Shows one of your secondary layouts in place of the letters. A second press goes back.",
        "action:layout.id" to "The id of the secondary layout.",
        "action:layer" to
            "Shows another of this layout's own grids: the page key of a layout spread over several pages. " +
                "Naming the letters layer, or a layer this layout does not have, goes back to the letters.",
        "action:layer.layer" to "The layer's name, as it is spelled under \"layers\".",
        "action:mode" to
            "Switches to one of your keyboard modes, the same as picking it on the Modes panel. A second press goes back to " +
                "automatic.",
        "action:mode.id" to "The id of the keyboard mode.",
        "action:mod" to "Ctrl, Alt or Meta for the next key. Tap to arm it, and tap again to lock it.",
        "action:mod.key" to "Which modifier.",
        "action:send_key" to "Sends a key press to the app, such as Tab, Escape or an arrow.",
        "action:send_key.keyCode" to "The Android key code, such as 61 for Tab or 111 for Escape.",
        "action:send_key.meta" to "The modifiers held with the key, as Android meta flags. 4096 is Ctrl, 2 is Alt and 1 is Shift.",
        "action:fn" to "Shows the Fn layer for one key, then goes back. A quick second tap keeps it.",
        "action:kana_variant" to "Changes the last kana to its dakuten, handakuten and small forms, one after another.",
        "action:add_stroke" to "Adds a stroke to the last Korean letter typed: ㄱ to ㅋ, ㄴ to ㄷ to ㅌ, ㅏ to ㅑ, and back.",
        "action:double_consonant" to "Changes the last Korean consonant typed to its double form and back: ㄱ to ㄲ, ㅂ to ㅃ.",
        "action:reading_column" to
            "A scrolling list in place of the key. It lists the key's longPress entries, to type one, so a key " +
            "with a rowSpan of 3 can hold a column of math symbols. While a T9 pinyin reading is typed it lists " +
            "the syllables the next keys could spell instead. Allowed on panels such as the Numpad too.",
        "action:broadcast" to "Sends an Android broadcast, for an automation app like Tasker. It types nothing.",
        "action:broadcast.action" to "The intent action of the broadcast. An app must listen for this exact text.",
        "action:broadcast.extras" to
            "Intent extras sent with it, by name: a string, a number or true and false, each going in as what it is. A whole " +
            "number goes as an int, or a long when it is too big for one, and a number with a point as a double.",
        "action:broadcast.package" to
            "The package of the one app to send it to, such as \"com.arlosoft.macrodroid\", for an app that takes only broadcasts " +
            "addressed to it. Blank sends it to any app listening for the action.",
        "action:braille_dot" to
            "One dot key of the six-key braille layout. It fires when pressed, and the cell types when the last dot lifts.",
        "action:braille_dot.dot" to "The braille dot number, from 1 to 6.",
        "action:braille_dot.release" to "The keyboard sets this while the key is held. A layout never writes it.",
        "action:morse_dot" to "The dot key of the morse layout.",
        "action:morse_dash" to "The dash key of the morse layout.",
        "action:keyman_key" to "A key of a converted Keyman layout. The Keyman rules decide what it types.",
        "action:keyman_key.vkey" to "The Keyman virtual key.",
        "action:keyman_key.modifiers" to "The Keyman modifier mask that the rules match as held.",
        "action:keyman_key.nextLayer" to "The layer to show after the key, unless a rule picks one.",
        "action:keyman_key.id" to "A T_ or U_ key's own name, looked up in the Keyman keyboard's key list.",
        "action:keyman_key.text" to "What a long-press or flick key types when no rules are loaded.",
        "action:keyman_key.longPress" to "The Keyman keys behind the key's long-press entries, in the same order.",
        "action:keyman_key.flick" to "The Keyman keys behind the key's flicks, by direction.",
        "action:keyman_key.multitap" to "The Keyman keys that later taps of the key press, in the same order as the key's multitap list.",
        "action:none" to "A gap in the grid. It draws as empty space and does nothing.",
        "action:field" to "A panel cell that holds a live component, such as the emoji grid. Only a panel layout can hold one.",
        "action:field.kind" to "Which component the cell holds.",
        "action:edit" to "One text editing operation: an arrow, a selection, copy or paste.",
        "action:edit.op" to "Which operation.",
        "action:unknown" to "An action from a newer version of the app. Apply deletes the key.",
        "action:unknown.tag" to "The action type that this version does not know.",
    )
}
