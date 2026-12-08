package org.sensorlight.app.sensor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChopDetectorTest {

    @Test
    fun staticGravityDoesNotTrigger() {
        val detector = ChopDetector(thresholdMs2 = 18.5f)
        var t = 1000L
        repeat(100) {
            assertFalse(detector.onSample(1.5f, 9.6f, 0.8f, t))
            t += 30L
        }
    }

    @Test
    fun singleBumpDoesNotTrigger() {
        val detector = ChopDetector(thresholdMs2 = 18.5f)
        // Baseline gravity
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1000L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1030L))
        // Single sharp bump
        assertFalse(detector.onSample(28f, 9.81f, 0f, 1060L))
        // Settle back
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1120L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1200L))
    }

    @Test
    fun doubleChopTriggersOnceAndEnforcesCooldown() {
        val detector = ChopDetector(thresholdMs2 = 18.5f)
        // Initialize gravity baseline
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1000L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1030L))

        // First chop peak
        assertFalse(detector.onSample(26f, 9.81f, 0f, 1060L))
        // Settling valley between chops
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1130L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1170L))
        // Second chop peak within window and after minPeakGapMs (90ms)
        assertTrue(detector.onSample(-28f, 9.81f, 0f, 1230L))

        // Immediate extra chop inside 1100ms cooldown must NOT trigger again
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1300L))
        assertFalse(detector.onSample(28f, 9.81f, 0f, 1350L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1420L))
        assertFalse(detector.onSample(-28f, 9.81f, 0f, 1500L))
    }

    @Test
    fun highSensitivityRespondsToLighterWave() {
        val lowDetector = ChopDetector(thresholdMs2 = 25.0f)
        val highDetector = ChopDetector(thresholdMs2 = 13.5f)

        val samples = listOf(
            0f to 1000L,
            0f to 1030L,
            17f to 1060L,
            0f to 1130L,
            0f to 1170L,
            -17f to 1240L
        )

        var lowTriggered = false
        var highTriggered = false
        for ((x, t) in samples) {
            if (lowDetector.onSample(x, 9.81f, 0f, t)) lowTriggered = true
            if (highDetector.onSample(x, 9.81f, 0f, t)) highTriggered = true
        }

        assertFalse(lowTriggered)
        assertTrue(highTriggered)
    }
}
