package com.wasimaster.wmkeyboard.core.tools

import android.content.Context
import android.text.format.DateUtils
import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.core.util.safeQuantityString
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.tools.R
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** The words for pasted rates (#1590), shared by the converter and its settings page. */
object RatesText {

    /** What to tell the user about a paste that was turned down. */
    fun problem(context: Context, refused: RatesImport.Result.Refused): String {
        val res = messageOf(refused.problem)
        return if (refused.problem == RatesImport.Problem.OTHER_BASE) {
            context.safeString(res, refused.base.orEmpty())
        } else {
            context.getString(res)
        }
    }

    /** "Pasted rates from 27 Nov 2026 (2 days old)". */
    fun pasted(context: Context, rates: PastedRates, now: Long = System.currentTimeMillis()): String {
        val day = CalendarSystems.jdnToGregorian(rates.day())
        val date = Calendar.getInstance().apply {
            clear()
            set(day.year, day.month - 1, day.day)
        }.time
        val written = DateFormat.getDateInstance(DateFormat.MEDIUM).format(date)
        val line = context.safeString(
            if (rates.dated) R.string.core_tools_rates_pasted_dated else R.string.core_tools_rates_pasted_undated,
            written,
        )
        val days = RatesImport.ageInDays(rates, now)
        val age = if (days == 0) {
            context.getString(R.string.core_tools_rates_age_today)
        } else {
            context.resources.safeQuantityString(R.plurals.core_tools_rates_age_days, days, days)
        }
        return context.safeString(R.string.core_tools_rates_with_age, line, age)
    }

    /** "Rates downloaded 5 minutes ago". */
    fun fetched(context: Context, fetchedAt: Long, now: Long = System.currentTimeMillis()): String {
        val ago = if (now - fetchedAt < DateUtils.DAY_IN_MILLIS) {
            DateUtils.getRelativeTimeSpanString(fetchedAt, now, DateUtils.MINUTE_IN_MILLIS).toString()
        } else {
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(fetchedAt))
        }
        return context.safeString(R.string.core_tools_rates_fetched, ago)
    }

    /** The name of a page's source, the one its provider row has. */
    @StringRes
    fun sourceName(provider: CurrencyClient.Provider): Int = when (provider) {
        CurrencyClient.Provider.ER_API -> R.string.core_tools_provider_er_api
        CurrencyClient.Provider.FRANKFURTER -> R.string.core_tools_provider_frankfurter
        CurrencyClient.Provider.ALLRATESTODAY -> R.string.core_tools_provider_allratestoday
        CurrencyClient.Provider.COINBASE -> R.string.core_tools_provider_coinbase
        CurrencyClient.Provider.CURRENCY_API -> R.string.core_tools_provider_currency_api
        CurrencyClient.Provider.COINGECKO -> R.string.core_tools_provider_coingecko
    }

    @StringRes
    private fun messageOf(problem: RatesImport.Problem): Int = when (problem) {
        RatesImport.Problem.EMPTY -> R.string.core_tools_rates_problem_empty
        RatesImport.Problem.TOO_LONG -> R.string.core_tools_rates_problem_too_long
        RatesImport.Problem.WEB_PAGE -> R.string.core_tools_rates_problem_web_page
        RatesImport.Problem.LINK -> R.string.core_tools_rates_problem_link
        RatesImport.Problem.CUT_OFF -> R.string.core_tools_rates_problem_cut_off
        RatesImport.Problem.UNKNOWN -> R.string.core_tools_rates_problem_unknown
        RatesImport.Problem.SOURCE_ERROR -> R.string.core_tools_rates_problem_source_error
        RatesImport.Problem.OTHER_BASE -> R.string.core_tools_rates_problem_other_base
        RatesImport.Problem.COINS_ONLY -> R.string.core_tools_rates_problem_coins_only
        RatesImport.Problem.TOO_FEW -> R.string.core_tools_rates_problem_too_few
    }
}
