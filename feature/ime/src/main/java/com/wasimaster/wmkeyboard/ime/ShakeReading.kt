package com.wasimaster.wmkeyboard.ime

import android.hardware.SensorManager
import com.wasimaster.wmkeyboard.core.settings.ShakeSensitivity
import kotlin.math.sqrt

/**
 * Reads a shake out of the accelerometer, for the keyboard's shake action
 * (#1429) and for the settings app's shake to send feedback (#1242). Pure, so
 * a shake and a bump are told apart in a test, without a phone.
 *
 * A shake is a movement there and back again, so what is counted is jolts that
 * go against the one before them. It used to be any two readings over the limit
 * within 0.7 s, and putting the phone down on a desk is several of those: the
 * knock lasts more than one reading, and the phone bounces (#2024). All of that
 * pushes the same way, up from the desk, so it is one jolt here however hard it
 * is. The ringing after a knock does change direction, but in a few
 * milliseconds, which is quicker than a hand can turn ([TURN_MIN_MS]).
 *
 * Gravity is taken out first, as a slow average of the readings, so a shake
 * needs as much force up and down as it does sideways.
 *
 * @param cooldownMs after a shake, how long the next is ignored for, while the
 *        phone settles in the hand
 */
class ShakeReading(private val cooldownMs: Long) {
    /** How hard the shake has to be; may change between readings. */
    var sensitivity: ShakeSensitivity = ShakeSensitivity.MEDIUM

    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f

    /** When the last reading came, or null before the first one. */
    private var lastAt: Long? = null

    /** The jolts of the shake so far, each against the one before it. */
    private var jolts = 0

    /** Which way the last of them pushed. */
    private var joltX = 0f
    private var joltY = 0f
    private var joltZ = 0f

    /** When it began, and when it was last still going. */
    private var joltAt = 0L
    private var joltEnd = 0L

    private var quietUntil = Long.MIN_VALUE

    /** Forgets the movement so far, for when the sensor stops. A cooldown runs on. */
    fun reset() {
        lastAt = null
        jolts = 0
    }

    /**
     * One reading, in m/s² with gravity in it, at [atMs] on any clock that only
     * goes forward. True when it completes a shake.
     */
    fun add(x: Float, y: Float, z: Float, atMs: Long): Boolean {
        val since = lastAt?.let { atMs - it }
        lastAt = atMs
        if (since == null || since !in 0..STALE_MS) {
            // The first reading, or one after a gap: it is the best guess at
            // gravity there is.
            gravityX = x
            gravityY = y
            gravityZ = z
            jolts = 0
            return false
        }
        // A hard knock pulls the average no more than a turn of the phone does.
        // Left to pull with all it has, it would leave gravity so far out that
        // the phone lying still after it read as a push the other way.
        val off = length(x - gravityX, y - gravityY, z - gravityZ)
        val share = since.toFloat() / (GRAVITY_MS + since) * minOf(1f, SensorManager.GRAVITY_EARTH / maxOf(off, 1f))
        gravityX += (x - gravityX) * share
        gravityY += (y - gravityY) * share
        gravityZ += (z - gravityZ) * share
        val dx = x - gravityX
        val dy = y - gravityY
        val dz = z - gravityZ
        val g = length(dx, dy, dz) / SensorManager.GRAVITY_EARTH
        if (g < sensitivity.joltG || atMs < quietUntil) return false

        if (jolts > 0 && atMs - joltEnd > TURN_MAX_MS) jolts = 0
        if (jolts > 0) {
            if (dx * joltX + dy * joltY + dz * joltZ >= 0f) {
                // Still the same way: the same jolt, or the bounce after it.
                if (atMs - joltEnd > TURN_MIN_MS) joltAt = atMs
                joltEnd = atMs
                return false
            }
            if (atMs - joltAt < TURN_MIN_MS) return false
        }
        jolts++
        joltX = dx
        joltY = dy
        joltZ = dz
        joltAt = atMs
        joltEnd = atMs
        if (jolts < sensitivity.jolts) return false
        jolts = 0
        quietUntil = atMs + cooldownMs
        return true
    }

    private fun length(x: Float, y: Float, z: Float): Float = sqrt(x * x + y * y + z * z)

    private companion object {
        /** How many ms of readings the gravity average leans on. */
        const val GRAVITY_MS = 400f

        /** Readings further apart than this are not one movement. */
        const val STALE_MS = 500L

        /** The quickest a hand turns the phone around: a shake of 10 a second. */
        const val TURN_MIN_MS = 50L

        /** The slowest that is still one shake rather than two movements. */
        const val TURN_MAX_MS = 400L
    }
}

/** How hard a jolt has to push, in g and with gravity taken out, to count. */
private val ShakeSensitivity.joltG: Float
    get() = when (this) {
        ShakeSensitivity.LOW -> 3.2f
        ShakeSensitivity.MEDIUM -> 2.2f
        ShakeSensitivity.HIGH -> 1.5f
    }

/** How many jolts make a shake. Three are one quick there and back: it starts, turns and stops. */
private val ShakeSensitivity.jolts: Int
    get() = when (this) {
        ShakeSensitivity.LOW -> 4
        ShakeSensitivity.MEDIUM, ShakeSensitivity.HIGH -> 3
    }
