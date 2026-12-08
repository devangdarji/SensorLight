package org.sensorlight.app.sensor

import kotlin.math.sqrt

/**
 * Pure JVM double-chop / wave gesture detector inspired by Motorola Chop-Chop.
 *
 * Isolates linear acceleration via a time-constant high-pass gravity filter and
 * detects two sharp acceleration peaks separated by a settling valley or
 * full back-and-forth swing within [maxWindowMs].
 */
class ChopDetector(
    @Volatile var thresholdMs2: Float = 20.0f,
    private val minValleyRatio: Float = 0.50f,
    private val minPeakGapMs: Long = 110L,
    private val maxWindowMs: Long = 750L,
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
    private var peakX = 0f
    private var peakY = 0f
    private var peakZ = 0f
    private var sawOppositeSwing = false
    private var cooldownUntilMs = 0L

    fun reset() {
        initialized = false
        lastSampleTimeMs = 0L
        state = State.IDLE
        firstPeakTimeMs = 0L
        peakX = 0f
        peakY = 0f
        peakZ = 0f
        sawOppositeSwing = false
        cooldownUntilMs = 0L
    }

    /**
     * Feed an accelerometer sample (in m/s^2) and monotonic timestamp in milliseconds.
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

        val wy = 0.85f * ly
        val mag = sqrt(lx * lx + wy * wy + lz * lz)

        if (timestampMs < cooldownUntilMs) {
            state = State.IDLE
            sawOppositeSwing = false
            return false
        }

        val threshold = thresholdMs2
        val valleyLimit = threshold * minValleyRatio

        when (state) {
            State.IDLE -> {
                if (mag >= threshold) {
                    beginFirstPeak(lx, ly, lz, timestampMs)
                }
            }

            State.FIRST_PEAK_WAIT_VALLEY -> {
                if (timestampMs - firstPeakTimeMs > maxWindowMs) {
                    state = State.IDLE
                    sawOppositeSwing = false
                } else {
                    val dot = lx * peakX + ly * peakY + lz * peakZ
                    if (mag <= valleyLimit) {
                        state = State.WAIT_SECOND_PEAK
                    } else if (dot < 0f && mag >= threshold) {
                        // Fast direction reversal without hitting zero: mark opposite swing,
                        // then wait for valley or return swing before counting the 2nd chop.
                        sawOppositeSwing = true
                    } else if (sawOppositeSwing && dot > 0f && mag >= threshold &&
                        (timestampMs - firstPeakTimeMs) >= minPeakGapMs
                    ) {
                        triggerAndCooldown(timestampMs)
                        return true
                    }
                }
            }

            State.WAIT_SECOND_PEAK -> {
                val elapsed = timestampMs - firstPeakTimeMs
                if (elapsed > maxWindowMs) {
                    if (mag >= threshold) {
                        beginFirstPeak(lx, ly, lz, timestampMs)
                    } else {
                        state = State.IDLE
                        sawOppositeSwing = false
                    }
                } else if (mag >= threshold && elapsed >= minPeakGapMs) {
                    triggerAndCooldown(timestampMs)
                    return true
                }
            }
        }

        return false
    }

    private fun beginFirstPeak(lx: Float, ly: Float, lz: Float, timestampMs: Long) {
        firstPeakTimeMs = timestampMs
        peakX = lx
        peakY = ly
        peakZ = lz
        sawOppositeSwing = false
        state = State.FIRST_PEAK_WAIT_VALLEY
    }

    private fun triggerAndCooldown(timestampMs: Long) {
        state = State.IDLE
        sawOppositeSwing = false
        cooldownUntilMs = timestampMs + cooldownMs
    }
}
