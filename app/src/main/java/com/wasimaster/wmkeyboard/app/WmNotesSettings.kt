package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.ime.wmnotes.WmNotesLink

/**
 * The Notes tool's WM Notes group: how much of the notes WM Notes may read and change over the
 * live bridge. Kept on this phone only, as the WM Calendar link is.
 */
@Composable
internal fun WmNotesLinkGroup() {
    val context = LocalContext.current
    val installed = remember { WmNotesLink.installed(context) }
    var share by remember { mutableStateOf(WmNotesLink.share(context)) }
    SettingsGroup(stringResource(R.string.tooldetail_wmnotes_group)) {
        if (!installed) {
            item { StateBanner(stringResource(R.string.tooldetail_wmnotes_missing)) }
        } else {
            item {
                ChoiceSetting(
                    R.string.tooldetail_wmnotes_share_title,
                    subtitle = stringResource(R.string.tooldetail_wmnotes_share_subtitle),
                    info = stringResource(R.string.tooldetail_wmnotes_share_info),
                    options = listOf(
                        WmNotesLink.SHARE_NONE to stringResource(R.string.tooldetail_wmnotes_share_off),
                        WmNotesLink.SHARE_ONCE to stringResource(R.string.tooldetail_wmnotes_share_once),
                        WmNotesLink.SHARE_FOLLOW to stringResource(R.string.tooldetail_wmnotes_share_follow),
                    ),
                    selected = share,
                    default = WmNotesLink.SHARE_NONE,
                ) { next ->
                    WmNotesLink.setShare(context, next)
                    share = next
                }
            }
        }
    }
}
