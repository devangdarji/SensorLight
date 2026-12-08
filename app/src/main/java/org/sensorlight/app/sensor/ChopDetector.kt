package org.sensorlight.app.sensor

import kotlin.math.sqrt

/**
 * Pure JVM double-chop / wave gesture detector inspired by Motorola Chop-Chop.
 *
 * Isolates linear acceleration via a time-constant high-pass gravity filter and
 * detects two sharp acceleration peaks separated by a brief settling valley
 * within [maxWindowMs].
 */
class ChopDetector(
    @Volatile var thresholdMs2: Float = 18.5f,
    private val minValleyRatio: Float = 0.45f,
    private val minPeakGapMs: Long = 90L,
    private val maxWindowMs: Long = 800L,
    private val cooldownMs: Long = 1100L
) {
    private enum class State {
        IDLE,
        FIRST_PEAK_WAIT_VALLEY,
        WAIT_SECOND_PEAK
    }

    private val gravity = FloatArray(3)
    private var initialized = false
    private var lastSampleTimeMs = 0L

    private var state = State.IDLE
    private var firstPeakTimeMs = 0L
    private var cooldownUntilMs = 0L

    fun reset() {
        initialized = false
        lastSampleTimeMs = 0L
        state = State.IDLE
        firstPeakTimeMs = 0L
        cooldownUntilMs = 0L
    }

    /**
     * Feed an accelerometer sample (in m/s^2) and timestamp in milliseconds.
     * Returns true once when a complete double-chop/wave gesture is detected.
     */
    fun onSample(x: Float, y: Float, z: Float, timestampMs: Long): Boolean {
        if (!initialized) {
            gravity[0] = x
            gravity[1] = y
            gravity[2] = z
            lastSampleTimeMs = timestampMs
            initialized = true
            return false
        }

        val dtSec = ((timestampMs - lastSampleTimeMs).coerceIn(5L, 200L)) / 1000f
        lastSampleTimeMs = timestampMs

        // High-pass filter with 450ms time constant to strip static gravity without eating chop peaks.
        val tau = 0.45f
        val alpha = tau / (tau + dtSec)
        gravity[0] = alpha * gravity[0] + (1f - alpha) * x
        gravity[1] = alpha * gravity[1] + (1f - alpha) * y
        gravity[2] = alpha * gravity[2] + (1f - alpha) * z

        val lx = x - gravity[0]
        val ly = y - gravity[1]
        val lz = z - gravity[2]

        // Weight lateral (X) and perpendicular (Z) chop axes higher than vertical (Y) walking bounce.
        val wy = 0.65f * ly
        val wz = 0.90f * lz
        val mag = sqrt(lx * lx + wy * wy + wz * wz)

        if (timestampMs < cooldownUntilMs) {
            state = State.IDLE
            return false
        }

        val threshold = thresholdMs2
        val valleyLimit = threshold * minValleyRatio

        when (state) {
            State.IDLE -> {
                if (mag >= threshold) {
                    firstPeakTimeMs = timestampMs
                    state = State.FIRST_PEAK_WAIT_VALLEY
                }
            }

            State.FIRST_PEAK_WAIT_VALLEY -> {
                if (timestampMs - firstPeakTimeMs > maxWindowMs) {
                    state = State.IDLE
                } else if (mag <= valleyLimit) {
                    state = State.WAIT_SECOND_PEAK
                }
            }

            State.WAIT_SECOND_PEAK -> {
                val elapsed = timestampMs - firstPeakTimeMs
                if (elapsed > maxWindowMs) {
                    state = if (mag >= threshold) {
                        firstPeakTimeMs = timestampMs
                        State.FIRST_PEAK_WAIT_VALLEY
                    } else {
                        State.IDLE
                    }
                } else if (mag >= threshold && elapsed >= minPeakGapMs) {
                    state = State.IDLE
                    cooldownUntilMs = timestampMs + cooldownMs
                    return true
                }
            }
        }

        return false
    }
}
