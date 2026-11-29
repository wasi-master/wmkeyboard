package com.wasimaster.wmkeyboard.core.tools

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Where a function of one value is zero, every place in an interval, for the
 * equation page's solver (#1574): [MathFormulas.findRoot] looks for the one
 * answer a formula needs, and this looks for them all.
 *
 * The interval is sampled at even steps. A change of sign is narrowed down by
 * bisection. A sample closer to zero than both its neighbours is followed to
 * the bottom of its dip, which finds where the function only touches zero
 * (sin x = 1) and two roots between the same pair of samples. A domain's edge
 * is checked too (√(x − 1) = 0). Poles and jumps change sign without passing
 * through zero, and are left out.
 *
 * It is a search, not a proof: roots closer together than the samples can
 * still be missed, which is why the page says what was searched.
 */
internal object MathRoots {

    /** From [from] to [to] the function is zero all the way, as `|x| − x` is from 0 up. */
    class Stretch(val from: Double, val to: Double)

    /** What [find] came back with: the single [roots], and the [stretches]. */
    class Found(val roots: List<Double>, val stretches: List<Stretch>)

    fun find(from: Double, to: Double, steps: Int, g: (Double) -> Double): Found {
        val xs = DoubleArray(steps + 1) { if (it == steps) to else from + (to - from) * it / steps }
        val ys = DoubleArray(steps + 1) { g(xs[it]) }
        val roots = ArrayList<Double>()
        val stretches = ArrayList<Stretch>()

        var i = 0
        while (i <= steps) {
            if (ys[i] != 0.0) {
                i++
                continue
            }
            var last = i
            // Zero between the samples as well, or they are two roots side by side.
            while (last < steps && ys[last + 1] == 0.0 && g((xs[last] + xs[last + 1]) / 2) == 0.0) last++
            if (last == i) {
                roots += xs[i]
            } else {
                // A function that has faded below the smallest number a
                // double holds (e^x far to the left) is not zero there.
                val beside = max(size(ys.getOrNull(i - 1)), size(ys.getOrNull(last + 1)))
                if (i == 0 && last == steps || beside > FADED) {
                    stretches += Stretch(
                        if (i == 0) from else stretchEnd(xs[i], xs[i - 1], g),
                        if (last == steps) to else stretchEnd(xs[last], xs[last + 1], g),
                    )
                }
            }
            i = last + 1
        }

        var dips = 0
        for (k in 0 until steps) {
            val a = ys[k]
            val b = ys[k + 1]
            if (a == 0.0 || b == 0.0) continue
            if (a.isFinite() && b.isFinite()) {
                if ((a < 0) != (b < 0)) crossing(xs[k], a, xs[k + 1], b, g)?.let(roots::add)
            } else if (a.isFinite() != b.isFinite() && !isHole(ys, if (a.isFinite()) k + 1 else k)) {
                edge(xs[k], xs[k + 1], a.isFinite(), if (a.isFinite()) a else b, g)?.let(roots::add)
            }
            if (k > 0 && dips < MAX_DIPS && dips(ys[k - 1], a, b)) {
                dips++
                roots += dip(xs[k - 1], ys[k - 1], xs[k], xs[k + 1], b, g)
            }
        }
        val sorted = roots.filter { it.isFinite() }.sorted()
        val distinct = ArrayList<Double>()
        for (root in sorted) {
            val before = distinct.lastOrNull()
            if (before == null || root - before > SAME * max(1.0, abs(root))) distinct += if (root == 0.0) 0.0 else root
        }
        return Found(distinct, stretches)
    }

    /** Where the zeros stop, between [zero], which is one, and [other], which is not. */
    private fun stretchEnd(zero: Double, other: Double, g: (Double) -> Double): Double {
        var has = zero
        var not = other
        repeat(EDGE_STEPS) {
            val mid = (has + not) / 2
            if (g(mid) == 0.0) has = mid else not = mid
        }
        return rounded(has) + 0.0
    }

    /**
     * Whether [root] is really next to a point taken out (see [isHole]), where
     * the function only comes near zero. Rounding makes it exactly zero a
     * little way off, so this looks at the round number beside [root].
     */
    fun atHole(root: Double, g: (Double) -> Double): Boolean {
        val hole = rounded(root, HOLE_DIGITS)
        val beside = max(1.0, abs(hole)) * HOLE_SIDE
        return !g(hole).isFinite() && g(hole - beside).isFinite() && g(hole + beside).isFinite()
    }

    /** One sample without a value between two that have one: a point taken out, as 2 is of (x² − 4)/(x − 2). */
    private fun isHole(ys: DoubleArray, i: Int): Boolean =
        ys.getOrNull(i - 1)?.isFinite() == true && ys.getOrNull(i + 1)?.isFinite() == true

    private fun size(y: Double?): Double = if (y == null || !y.isFinite()) 0.0 else abs(y)

    private fun crossing(a: Double, ga: Double, b: Double, gb: Double, g: (Double) -> Double): Double? {
        val root = MathFormulas.bisect(a, ga, b, g)
        val residual = abs(g(root))
        // Huge at a pole, and as far off as the ends at a jump.
        if (!(residual <= max(abs(ga), abs(gb)) * CROSSED)) return null
        return if (atHole(root, g)) null else tidy(root, g)
    }

    /** The last point with a value between [a] and [b], if the function is zero there. */
    private fun edge(a: Double, b: Double, valueAtA: Boolean, inside: Double, g: (Double) -> Double): Double? {
        var has = if (valueAtA) a else b
        var not = if (valueAtA) b else a
        repeat(EDGE_STEPS) {
            val mid = (has + not) / 2
            if (mid == has || mid == not) return@repeat
            if (g(mid).isFinite()) has = mid else not = mid
        }
        return if (abs(g(has)) <= abs(inside) * EDGE) tidy(has, g) else null
    }

    /**
     * Whether the middle of three samples on one side of zero is nearer to it
     * than both the others, and near enough that the curve between them could
     * reach it: the parabola through all three says how far down it goes.
     */
    private fun dips(a: Double, b: Double, c: Double): Boolean {
        if (!a.isFinite() || !b.isFinite() || !c.isFinite() || a == 0.0 || b == 0.0 || c == 0.0) return false
        if ((a < 0) != (b < 0) || (b < 0) != (c < 0)) return false
        val sign = if (b < 0) -1.0 else 1.0
        if (b * sign > a * sign || b * sign > c * sign) return false
        val bend = (a + c - 2 * b) * sign
        if (bend <= 0) return false
        val slope = (c - a) * sign
        return b * sign - slope * slope / (8 * bend) <= max(abs(a), abs(c)) * REACH
    }

    /** The roots at the bottom of the dip between [a] and [c]: none, one that only touches zero, or two. */
    private fun dip(a: Double, ga: Double, b: Double, c: Double, gc: Double, g: (Double) -> Double): List<Double> {
        val sign = if (ga < 0) -1.0 else 1.0
        var lo = a
        var hi = c
        repeat(DIP_STEPS) {
            val left = hi - (hi - lo) * GOLDEN
            val right = lo + (hi - lo) * GOLDEN
            val gLeft = g(left) * sign
            val gRight = g(right) * sign
            if (gLeft < 0) return two(a, ga, left, c, gc, g)
            if (gRight < 0) return two(a, ga, right, c, gc, g)
            if (gLeft <= gRight) hi = right else lo = left
        }
        val bottom = polished((lo + hi) / 2, c - a, g)
        return if (abs(g(bottom)) <= max(max(abs(ga), abs(gc)), abs(g(b))) * TOUCHES) listOf(bottom) else emptyList()
    }

    private fun two(a: Double, ga: Double, under: Double, c: Double, gc: Double, g: (Double) -> Double): List<Double> {
        val gUnder = g(under)
        return listOfNotNull(crossing(a, ga, under, gUnder, g), crossing(under, gUnder, c, gc, g))
    }

    /**
     * The bottom of a dip to more digits: near one the curve is so flat that
     * its values only fix half of them, so this bisects its slope instead.
     */
    private fun polished(bottom: Double, width: Double, g: (Double) -> Double): Double {
        val h = width * 1e-5
        fun slope(x: Double) = g(x + h) - g(x - h)
        val lo = bottom - width * 1e-3
        val hi = bottom + width * 1e-3
        val slopeLo = slope(lo)
        val slopeHi = slope(hi)
        if (!slopeLo.isFinite() || !slopeHi.isFinite() || (slopeLo < 0) == (slopeHi < 0)) return tidy(bottom, g)
        val better = MathFormulas.bisect(lo, slopeLo, hi, ::slope)
        return tidy(if (abs(g(better)) <= abs(g(bottom))) better else bottom, g)
    }

    /** [root] with its last digits dropped where that fits at least as well: 1 rather than 0.9999999999999998. */
    private fun tidy(root: Double, g: (Double) -> Double): Double {
        val short = rounded(root)
        val fit = abs(g(short))
        return if (fit.isFinite() && fit <= abs(g(root))) short else root
    }

    private fun rounded(x: Double, digits: Int = DIGITS): Double =
        String.format(java.util.Locale.US, "%.${digits}e", x).toDouble()

    private const val FADED = 1e-200
    private const val SAME = 1e-8
    private const val DIGITS = 9
    private const val HOLE_DIGITS = 6
    private const val HOLE_SIDE = 1e-4
    private const val CROSSED = 1e-6
    private const val EDGE = 1e-6
    private const val EDGE_STEPS = 100
    /** How near zero the parabola has to come, for a V as well as a bowl. */
    private const val REACH = 0.3
    private const val TOUCHES = 1e-12
    private const val DIP_STEPS = 60
    private const val MAX_DIPS = 200
    private val GOLDEN = (sqrt(5.0) - 1) / 2
}
