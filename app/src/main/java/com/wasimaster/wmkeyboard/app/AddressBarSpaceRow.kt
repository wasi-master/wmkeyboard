package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * "Wait for the next key in address bars" (#679), under Space after a
 * suggestion: in a browser's address bar a picked word's space goes in only
 * when a letter, a digit or another pick follows, so a full stop can still
 * turn the words into a web address. Shown while Space after a suggestion is
 * on, which is what gives a pick a space at all.
 */
@Composable
internal fun AddressBarSpaceRow(repository: SettingsRepository, settings: LiveSettings, scope: CoroutineScope) {
    ToggleSetting(
        R.string.typing_address_bar_space_title,
        stringResource(R.string.typing_address_bar_space_subtitle),
        settings.watch { it.suggestionStrip.addressBarSpaceWaits },
        info = stringResource(R.string.typing_address_bar_space_info),
        default = SettingsDefaults.suggestionStrip.addressBarSpaceWaits,
    ) { scope.launch { repository.setAddressBarSpaceWaits(it) } }
}

/**
 * "Join words before a full stop in address bars" (#679): a full stop typed
 * after words with spaces between them, and nothing else, in a browser's
 * address bar takes the spaces out, so glided words can become an address.
 */
@Composable
internal fun AddressBarDotJoinsRow(repository: SettingsRepository, settings: LiveSettings, scope: CoroutineScope) {
    ToggleSetting(
        R.string.typing_address_bar_dot_joins_title,
        stringResource(R.string.typing_address_bar_dot_joins_subtitle),
        settings.watch { it.suggestionStrip.addressBarDotJoins },
        info = stringResource(R.string.typing_address_bar_dot_joins_info),
        default = SettingsDefaults.suggestionStrip.addressBarDotJoins,
    ) { scope.launch { repository.setAddressBarDotJoins(it) } }
}

/**
 * "Wait for the next key before a space" (#1682): the address bar's rule in
 * every field, for a picked word and a glided one. The space goes in when a
 * letter, a digit or another word follows, so nothing is left trailing.
 */
@Composable
internal fun NextKeySpaceRow(repository: SettingsRepository, settings: LiveSettings, scope: CoroutineScope) {
    ToggleSetting(
        R.string.typing_next_key_space_title,
        stringResource(R.string.typing_next_key_space_subtitle),
        settings.watch { it.suggestionStrip.spaceWaitsForNextKey },
        info = stringResource(R.string.typing_next_key_space_info),
        default = SettingsDefaults.suggestionStrip.spaceWaitsForNextKey,
    ) { scope.launch { repository.setSpaceWaitsForNextKey(it) } }
}

/**
 * "Space before a paste" (#1682): a paste that lands straight after a word
 * gets a space in front of it, so "Text" and a pasted "Paste" do not run
 * together. Off by default.
 */
@Composable
internal fun PasteSpaceRow(repository: SettingsRepository, settings: LiveSettings, scope: CoroutineScope) {
    ToggleSetting(
        R.string.typing_space_before_paste_title,
        stringResource(R.string.typing_space_before_paste_subtitle),
        settings.watch { it.clipboard.spaceBeforePaste },
        info = stringResource(R.string.typing_space_before_paste_info),
        default = SettingsDefaults.clipboard.spaceBeforePaste,
    ) { scope.launch { repository.setSpaceBeforePaste(it) } }
}
