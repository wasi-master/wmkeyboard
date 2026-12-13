package com.wasimaster.wmkeyboard.core.settings

import com.wasimaster.wmkeyboard.core.layout.KhiproSemicolon
import com.wasimaster.wmkeyboard.core.layout.LayoutSpec
import com.wasimaster.wmkeyboard.core.layout.findLayout
import com.wasimaster.wmkeyboard.core.layout.resolveLayout
import com.wasimaster.wmkeyboard.core.layout.withKhiproSemicolon

/**
 * The layout [id] names as it is drawn and typed on: [resolveLayout], with the
 * keys a setting moves where the setting puts them ([KhiproSemicolon]).
 *
 * For anything that shows the grid, types on it or copies it. A caller that
 * wants the layout's name, language or script can go on asking [resolveLayout].
 */
fun KeyboardSettings.shownLayout(id: String): LayoutSpec =
    resolveLayout(customLayouts, id).withKhiproSemicolon(layoutBehavior.khiproSemicolon)

/** [shownLayout] for a layout that may be gone: null rather than the default. */
fun KeyboardSettings.findShownLayout(id: String): LayoutSpec? =
    findLayout(customLayouts, id)?.withKhiproSemicolon(layoutBehavior.khiproSemicolon)
