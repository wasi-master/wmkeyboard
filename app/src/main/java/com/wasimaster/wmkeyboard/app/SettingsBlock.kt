package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * A [SettingsGroup] item that isn't one of the settings rows: a text field
 * with a note under it, a few controls that belong together, a paragraph.
 *
 * A group's card has no padding of its own, since every row brings its own. An
 * item put together by hand that only remembered the sides had its text
 * against the card's top and bottom edges (#1656). This gives it the space
 * [ControlSetting] gives its own, which is the one to use where there is a
 * title.
 */
@Composable
internal fun SettingsBlock(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        content = content,
    )
}
