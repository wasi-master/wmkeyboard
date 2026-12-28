package com.wasimaster.wmkeyboard.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.core.settings.CalcPage
import com.wasimaster.wmkeyboard.core.settings.SettingsDefaults
import com.wasimaster.wmkeyboard.core.settings.SettingsRepository
import com.wasimaster.wmkeyboard.core.ui.stringResource
import kotlinx.coroutines.launch
import com.wasimaster.wmkeyboard.common.R as CommonR
import com.wasimaster.wmkeyboard.ime.R as ImeR

// The calculator's and the converters' shared options (#1536).

/** One setting shown on the calculator's page and on both converters'. */
@Composable
internal fun CalcGroupDigitsRow(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    ToggleSetting(
        R.string.tooldetail_calc_group_title,
        stringResource(R.string.tooldetail_calc_group_subtitle),
        settings.watch { it.toolbox.calc.groupDigits },
        default = SettingsDefaults.toolbox.calc.groupDigits,
        info = stringResource(R.string.tooldetail_calc_group_info),
    ) { scope.launch { repository.setCalcGroupDigits(it) } }
}

@Composable
internal fun CalcOpenOnRow(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    ChoiceSetting(
        R.string.tooldetail_calc_open_on_title,
        subtitle = stringResource(R.string.tooldetail_calc_open_on_subtitle),
        options = listOf(
            CalcPage.CALCULATOR to stringResource(ImeR.string.ime_math_tab_calculator),
            CalcPage.SCIENTIFIC to stringResource(ImeR.string.ime_math_tab_scientific),
            CalcPage.EQUATIONS to stringResource(ImeR.string.ime_math_tab_equations),
            CalcPage.CONSTANTS to stringResource(ImeR.string.ime_math_tab_constants),
            CalcPage.FORMULAS to stringResource(ImeR.string.ime_math_tab_formulas),
            CalcPage.GRAPH to stringResource(ImeR.string.ime_math_tab_graph),
            CalcPage.CHART to stringResource(ImeR.string.ime_math_tab_chart),
            CalcPage.ELEMENTS to stringResource(ImeR.string.ime_math_tab_elements),
        ),
        selected = settings.watch { it.toolbox.calc.openOn },
        info = stringResource(R.string.tooldetail_calc_open_on_info),
        default = SettingsDefaults.toolbox.calc.openOn,
    ) { scope.launch { repository.setCalcOpenOn(it) } }
}

/** Puts back every key and chip that was moved in the calculator, the unit converter and the currency converter. */
@Composable
internal fun CalcOrderResetRow(repository: SettingsRepository, settings: LiveSettings) {
    val scope = rememberCoroutineScope()
    ActionRow(
        R.string.tooldetail_calc_order_title,
        subtitle = stringResource(R.string.tooldetail_calc_order_subtitle),
        action = stringResource(CommonR.string.common_reset),
        enabled = settings.watch { it.toolbox.calc.order.isNotEmpty() },
    ) { scope.launch { repository.resetCalcOrder() } }
}
