package com.wasimaster.wmkeyboard.core.tools

import androidx.annotation.StringRes
import com.wasimaster.wmkeyboard.tools.R
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * The calculator's periodic table (#1574). The values are in [ELEMENT_LIST],
 * which a script makes from PubChem and Wikidata. They stay text, with the
 * digits their source gives, and one it does not give is null: nothing here
 * is filled in or worked out.
 */
object PeriodicTable {

    enum class Category(@StringRes val nameRes: Int) {
        NONMETAL(R.string.core_tools_element_category_nonmetal),
        NOBLE_GAS(R.string.core_tools_element_category_noble_gas),
        ALKALI_METAL(R.string.core_tools_element_category_alkali_metal),
        ALKALINE_EARTH_METAL(R.string.core_tools_element_category_alkaline_earth_metal),
        METALLOID(R.string.core_tools_element_category_metalloid),
        HALOGEN(R.string.core_tools_element_category_halogen),
        POST_TRANSITION_METAL(R.string.core_tools_element_category_post_transition_metal),
        TRANSITION_METAL(R.string.core_tools_element_category_transition_metal),
        LANTHANIDE(R.string.core_tools_element_category_lanthanide),
        ACTINIDE(R.string.core_tools_element_category_actinide),
    }

    class Element(
        /** The atomic number. */
        val number: Int,
        val symbol: String,
        @StringRes val nameRes: Int,
        @StringRes val aboutRes: Int,
        val category: Category,
        /** The standard atomic weight. */
        val weight: String? = null,
        /** One isotope's mass number, for an element that has no standard weight. */
        val massNumber: Int? = null,
        /** `[Ar] 3d6 4s2`, its shells in order. [predicted] when nobody has measured it. */
        val configuration: String? = null,
        val predicted: Boolean = false,
        /** On the Pauling scale. */
        val electronegativity: String? = null,
        /** In kelvin, and so is [boiling]. */
        val melting: String? = null,
        val boiling: String? = null,
        /** In g/cm³. */
        val density: String? = null,
        /** A gas at room temperature. */
        val gas: Boolean = false,
    ) {
        /** At ordinary pressure it turns straight into a gas, and melts only under more. */
        val sublimes: Boolean
            get() = melting != null && boiling != null && melting.toDouble() > boiling.toDouble()
    }

    /** Columns in the table: the groups. */
    const val COLUMNS = 18

    /** The seven periods, and under them a row each for the lanthanides and the actinides. */
    const val ROWS = 9

    /** The first of those last two rows. */
    const val FIRST_F_ROW = 7

    /** Where the last two rows start, and what stands in for them in the table above. */
    const val F_COLUMN = 2

    val all: List<Element> get() = ELEMENT_LIST

    fun byNumber(number: Int): Element? = ELEMENT_LIST.getOrNull(number - 1)

    /** The element's column, from 0. */
    fun column(number: Int): Int = place(number).first

    /** The element's row, from 0. */
    fun row(number: Int): Int = place(number).second

    private fun place(number: Int): Pair<Int, Int> {
        val period = PERIOD_STARTS.indexOfLast { it <= number }
        val at = number - PERIOD_STARTS[period]
        // What is left of the period after this element.
        val left = PERIOD_STARTS[period + 1] - 1 - number
        return when {
            at < F_COLUMN && period > 0 || at == 0 -> at to period
            left < COLUMNS - F_COLUMN - 1 -> COLUMNS - 1 - left to period
            period < FIRST_LONG_PERIOD -> at to period
            else -> at to period - FIRST_LONG_PERIOD + FIRST_F_ROW
        }
    }

    /** [configuration] with its counts raised: `[Ar] 3d⁶ 4s²`. */
    fun raised(configuration: String): String = SHELL.replace(configuration) { shell ->
        shell.groupValues[1] + shell.groupValues[2].map { RAISED[it - '0'] }.joinToString("")
    }

    /** A temperature in both units, to as many decimals as it was given: `1811 K (1538 °C)`. */
    fun temperature(kelvin: String): String {
        val value = BigDecimal(kelvin)
        val celsius = (value - ZERO_CELSIUS).setScale(value.scale().coerceAtLeast(0), RoundingMode.HALF_UP)
        return "$kelvin K (${celsius.toPlainString().replace('-', '−')} °C)"
    }

    /** The density, in g/L for a gas. */
    fun density(element: Element): String? {
        val value = element.density ?: return null
        if (!element.gas) return "$value g/cm³"
        return "${BigDecimal(value).movePointRight(3).toPlainString()} g/L"
    }

    /** The first element of each period, and one past the last of them. */
    private val PERIOD_STARTS = intArrayOf(1, 3, 11, 19, 37, 55, 87, 119)

    /** The first period (from 0) with elements for the rows below the table. */
    private const val FIRST_LONG_PERIOD = 5

    private val ZERO_CELSIUS = BigDecimal("273.15")
    private val SHELL = Regex("([0-9][spdf])([0-9]+)")
    private const val RAISED = "⁰¹²³⁴⁵⁶⁷⁸⁹"
}
