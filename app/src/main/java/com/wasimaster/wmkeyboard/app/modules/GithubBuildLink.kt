package com.wasimaster.wmkeyboard.app.modules

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.wasimaster.wmkeyboard.BuildConfig
import com.wasimaster.wmkeyboard.core.modules.ModuleFailure
import com.wasimaster.wmkeyboard.core.modules.ModuleState

/**
 * Whether a banner about [state]'s part offers the GitHub build in place of
 * a retry: Play refused the part for good on this phone (#1455), and asking
 * again only repeats the refusal. The Play build only; on every other build
 * no gate carries Play's error code, and this answers false anyway.
 */
internal fun offersGithubBuild(state: ModuleState): Boolean =
    BuildConfig.ENABLE_PLAY_STORE && ModuleFailure.playRefusedHere(state)

/** Opens the GitHub releases page; nothing happens on a phone with no app to open it. */
internal fun openGithubReleases(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(ModuleFailure.GITHUB_RELEASES_URL))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
