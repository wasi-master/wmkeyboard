package com.wasimaster.wmkeyboard.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.ui.stringResource
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.tools.calendar.Holidays
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The calendar's holidays (#1589): off until switched on, for a country that
 * starts as the phone's own region, so picking one is only needed to change it.
 */
@Composable
internal fun CalendarHolidaysGroup(repository: SettingsRepository, settings: LiveSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val on = settings.watch { it.calendarTool.holidays }
    val picked = settings.watch { it.calendarTool.holidayCountry }
    val region = remember { repository.deviceRegion }
    var choosing by remember { mutableStateOf(false) }

    SettingsGroup(stringResource(R.string.tooldetail_calendar_holidays_group), level = SettingLevel.STANDARD) {
        item {
            ToggleSetting(
                R.string.tooldetail_calendar_holidays_title,
                stringResource(R.string.tooldetail_calendar_holidays_subtitle),
                on,
                info = stringResource(R.string.tooldetail_calendar_holidays_info),
                default = SettingsDefaults.calendarTool.holidays,
            ) { scope.launch { repository.setCalendarHolidays(it) } }
        }
        item(visible = on) {
            val country = Holidays.countryFor(picked, region)
            // The last year the country has dates for: null while it is read, 0 for none at all.
            val until by produceState<Int?>(null, country) {
                value = if (country.isEmpty()) {
                    0
                } else {
                    withContext(Dispatchers.IO) { runCatching { Holidays.load(context, country)?.lastYear }.getOrNull() ?: 0 }
                }
            }
            val name = countryName(country)
            val chosen = if (picked.isBlank()) stringResource(R.string.tooldetail_calendar_holiday_country_phone, name) else name
            val last = until
            NavRow(
                R.string.tooldetail_calendar_holiday_country_title,
                when {
                    country.isEmpty() -> stringResource(R.string.tooldetail_calendar_holiday_country_unset)
                    last == null -> chosen
                    last == 0 -> stringResource(R.string.tooldetail_calendar_holiday_country_none, name)
                    else -> stringResource(R.string.tooldetail_calendar_holiday_country_until, chosen, last)
                },
            ) { choosing = true }
        }
        item(visible = on) {
            ToggleSetting(
                R.string.tooldetail_calendar_other_holidays_title,
                stringResource(R.string.tooldetail_calendar_other_holidays_subtitle),
                settings.watch { it.calendarTool.otherHolidays },
                default = SettingsDefaults.calendarTool.otherHolidays,
            ) { scope.launch { repository.setCalendarOtherHolidays(it) } }
        }
        item(visible = on) {
            ToggleSetting(
                R.string.tooldetail_calendar_month_holidays_title,
                stringResource(R.string.tooldetail_calendar_month_holidays_subtitle),
                settings.watch { it.calendarTool.monthHolidays },
                default = SettingsDefaults.calendarTool.monthHolidays,
            ) { scope.launch { repository.setCalendarMonthHolidays(it) } }
        }
    }
    if (choosing) {
        HolidayCountryDialog(region, onDismiss = { choosing = false }) { code ->
            choosing = false
            scope.launch { repository.setCalendarHolidayCountry(code) }
        }
    }
}

/** A country of the picker: its code, blank for the phone's own region, and what it is called. */
private data class CountryChoice(val code: String, val name: String)

@Composable
private fun HolidayCountryDialog(region: String?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val countries by produceState(emptyList<CountryChoice>()) {
        value = withContext(Dispatchers.IO) {
            runCatching { Holidays.countries(context) }.getOrDefault(emptyList())
                .map { CountryChoice(it, countryName(it)) }
                .sortedWith(compareBy(Collator.getInstance()) { it.name })
        }
    }
    val shown = remember(query, countries) {
        val asked = query.trim()
        if (asked.isEmpty()) {
            countries
        } else {
            countries.filter { it.name.contains(asked, ignoreCase = true) || it.code.equals(asked, ignoreCase = true) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.common_cancel)) } },
        title = { Text(stringResource(R.string.tooldetail_calendar_holiday_country_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.tooldetail_calendar_holiday_country_search)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    if (query.isBlank() && region != null) {
                        item {
                            CountryRow(stringResource(R.string.tooldetail_calendar_holiday_country_region), countryName(region)) { onPick("") }
                        }
                    }
                    items(shown, key = { it.code }) { choice -> CountryRow(choice.name, null) { onPick(choice.code) } }
                }
            }
        },
    )
}

@Composable
private fun CountryRow(title: String, subtitle: String?, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A country's name in the app's language, or its code where it has none. */
private fun countryName(code: String): String =
    runCatching { Locale.Builder().setRegion(code).build().displayCountry }.getOrNull()?.ifBlank { null } ?: code
