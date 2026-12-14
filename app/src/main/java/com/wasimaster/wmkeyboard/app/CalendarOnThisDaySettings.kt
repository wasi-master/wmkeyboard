package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoint
import com.wasimaster.wmkeyboard.core.netlog.OfflineBuild
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.tools.calendar.OnThisDayClient
import com.wasimaster.wmkeyboard.core.ui.stringResource
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * The calendar's "On this day" (#1589): off until switched on, in the phone's
 * language where Wikimedia's feed has it. The events are fetched, so the
 * offline build leaves the group out.
 */
@Composable
internal fun CalendarOnThisDayGroup(repository: SettingsRepository, settings: LiveSettings) {
    if (OfflineBuild.isThisBuild) return
    val scope = rememberCoroutineScope()
    val on = settings.watch { it.calendarTool.onThisDay }
    SettingsGroup(stringResource(R.string.tooldetail_calendar_otd_title), level = SettingLevel.STANDARD) {
        item {
            ToggleSetting(
                R.string.tooldetail_calendar_otd_title,
                stringResource(R.string.tooldetail_calendar_otd_subtitle),
                on,
                info = stringResource(R.string.tooldetail_calendar_otd_info),
                default = SettingsDefaults.calendarTool.onThisDay,
            ) { scope.launch { repository.setCalendarOnThisDay(it) } }
        }
        item(visible = on) {
            val phone = languageName(OnThisDayClient.languageFor("", Locale.getDefault().language))
            val byPhone = stringResource(R.string.tooldetail_calendar_otd_language_phone, phone)
            val languages = remember {
                OnThisDayClient.LANGUAGES
                    .map { it to languageName(it) }
                    .sortedWith(compareBy(Collator.getInstance()) { it.second })
            }
            ChoiceSetting(
                R.string.tooldetail_calendar_otd_language_title,
                subtitle = stringResource(R.string.tooldetail_calendar_otd_language_subtitle),
                options = listOf("" to byPhone) + languages,
                selected = settings.watch { it.calendarTool.onThisDayLanguage }.takeIf { it in OnThisDayClient.LANGUAGES }.orEmpty(),
                default = SettingsDefaults.calendarTool.onThisDayLanguage,
            ) { scope.launch { repository.setCalendarOnThisDayLanguage(it) } }
        }
        serverItems(repository, settings, endpoints = listOf(ServiceEndpoint.WIKIPEDIA_FEED), level = SettingLevel.ADVANCED)
    }
}

/** A language's name in the app's language, or its code where it has none. */
private fun languageName(code: String): String = Locale(code).displayLanguage.ifBlank { code }
