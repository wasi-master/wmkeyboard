package com.wasimaster.wmkeyboard.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.settings.VideoGifSharePrefs
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.core.util.VideoGifShareAlias
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Whether other apps' share sheets list "Add to My GIFs" for a video (#1652).
 * On by default. The entry changes as the switch does; the keyboard puts it
 * right again whenever the stored value changes otherwise, by a restore or a
 * sync. Making GIFs from videos picked on the Offline GIF packs screen is not
 * touched.
 */
internal fun SettingsGroupScope.videoGifShareRow(
    context: Context,
    repository: SettingsRepository,
    scope: CoroutineScope,
) {
    item(level = SettingLevel.ADVANCED) {
        val on by repository.videoGifShareEntry.collectAsStateWithLifecycle(VideoGifSharePrefs.DEFAULT)
        ToggleSetting(
            R.string.tooldetail_gif_share_entry_title,
            stringResource(R.string.tooldetail_gif_share_entry_subtitle),
            on,
            info = stringResource(R.string.tooldetail_gif_share_entry_info),
            default = VideoGifSharePrefs.DEFAULT,
        ) { value ->
            VideoGifShareAlias.sync(context, value)
            scope.launch { repository.setVideoGifShareEntry(value) }
        }
    }
}
