package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.resolvedComposer
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.language
import com.wasimaster.wmkeyboard.core.layout.script
import com.wasimaster.wmkeyboard.core.script.FancyStyles
import com.wasimaster.wmkeyboard.core.script.LanguageDef
import com.wasimaster.wmkeyboard.core.script.ScriptId

/*
 * Which keys a typing test is typed on (#1763). The language of the prompt and
 * the layout under it are two separate choices: Hinglish, Spanish or English
 * can all be practised on Dvorak. The test only moves the keyboard when the
 * layout on screen has no way to write the prompt.
 */

/**
 * Whether a prompt in [language] can be typed on [layout].
 *
 * A layout always types its own language, and otherwise any language written
 * in its script. Three kinds of layout are tied to their own language all the
 * same: one that converts what is typed (pinyin, kana), one that folds Latin
 * letters into others (Telex turns "has" into "há"), and Fancy Text, whose
 * letters are not the plain ones. [own] is the layout the user enabled for
 * [language]; when that is one of the folding kind, the language needs letters
 * a plain Latin layout does not draw, so only it will do.
 */
internal fun canTypeTestLanguage(layout: LayoutSpec, language: LanguageDef, own: LayoutSpec?): Boolean {
    if (layout.language().id == language.id) return true
    if (layout.script().id != language.script || layout.langId == FancyStyles.LANG_ID) return false
    val composer = layout.resolvedComposer()
    return when {
        composer.isConversion -> false
        language.script == ScriptId.LATIN ->
            !composer.isTransliterating && own?.resolvedComposer()?.isTransliterating != true
        else -> true
    }
}

/**
 * The layout a test in [language] is typed on: [home], the one the test was
 * opened on, whenever it can type the language, then [current], and only when
 * neither can, [own], the layout the user enabled for the language.
 */
internal fun typingTestLayout(
    language: LanguageDef,
    home: LayoutSpec,
    current: LayoutSpec,
    own: LayoutSpec,
): LayoutSpec = when {
    canTypeTestLanguage(home, language, own) -> home
    canTypeTestLanguage(current, language, own) -> current
    else -> own
}

/**
 * The language an open typing test was dealt in, when the keyboard is on a
 * layout of another one, or null. The suggestions and the swipes of the test
 * are read in it, since those are the words being typed.
 */
internal val KeyboardUiState.typingTestWordsLanguage: String?
    get() = typingTest.dealtLanguageId?.takeIf { panel == PanelMode.TYPING_TEST && it != language.id }
