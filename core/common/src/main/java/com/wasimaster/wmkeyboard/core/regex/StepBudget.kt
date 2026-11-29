package com.wasimaster.wmkeyboard.core.regex

/**
 * The steps a match may still take. One budget can be shared by several
 * matches, to bound all of them together.
 */
open class StepBudget(steps: Int) {

    /** Steps not yet taken; below zero once a match has run out. */
    var left: Int = steps
        private set

    /** Takes [count] steps, or throws [GuardedRegex.Runaway] when there are not that many left. */
    fun spend(count: Int) {
        left -= count
        while (left < 0) {
            val extra = more()
            if (extra <= 0) throw GuardedRegex.Runaway()
            left += extra
        }
    }

    /** Asked when the steps run out: how many more there are. */
    protected open fun more(): Int = 0
}

/**
 * Steps until [deadline], by [clock], or until [isActive] turns false. Both
 * are asked every [SLICE] steps, a fraction of a millisecond's work. Nothing
 * has to be interrupted: the matcher takes every step itself, so it stops.
 */
class TimeBudget(
    private val deadline: Long,
    private val clock: () -> Long = System::nanoTime,
    private val isActive: () -> Boolean = { true },
) : StepBudget(0) {

    override fun more(): Int = if (clock() - deadline > 0 || !isActive()) 0 else SLICE

    companion object {
        const val SLICE = 2_000
    }
}
