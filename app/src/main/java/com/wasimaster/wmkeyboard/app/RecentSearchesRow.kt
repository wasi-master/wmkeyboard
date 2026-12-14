package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.RecentMediaSearches
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The GIF and sticker panels' recent searches (#1659), on the page of both. */
internal fun SettingsGroupScope.recentMediaSearchesRow() {
    item(level = SettingLevel.ADVANCED) { RecentSearchesRow() }
}

/** The switch is kept with the searches, not in the settings; see [RecentMediaSearches]. */
@Composable
private fun RecentSearchesRow() {
    val context = LocalContext.current
    val searches = remember(context) { RecentMediaSearches.get(context) }
    val kept by searches.state.collectAsState()
    LaunchedEffect(searches) { withContext(Dispatchers.IO) { searches.load() } }
    ToggleSetting(
        R.string.tooldetail_media_recent_searches_title,
        stringResource(R.string.tooldetail_media_recent_searches_subtitle),
        kept.on,
        info = stringResource(R.string.tooldetail_media_recent_searches_info),
        default = false,
        // Right here rather than in a coroutine: leaving the page must not stop the searches being deleted.
        onChange = searches::setOn,
    )
}
