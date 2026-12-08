package org.sensorlight.app.sensor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChopDetectorTest {

    @Test
    fun staticGravityDoesNotTrigger() {
        val detector = ChopDetector(thresholdMs2 = 20.0f)
        var t = 1000L
        repeat(100) {
            assertFalse(detector.onSample(1.5f, 9.6f, 0.8f, t))
            t += 20L
        }
    }

    @Test
    fun casualHandlingDoesNotTriggerMediumSensitivity() {
        val detector = ChopDetector(thresholdMs2 = 20.0f)
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1000L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1020L))

        assertFalse(detector.onSample(14f, 9.81f, 0f, 1040L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1110L))
        assertFalse(detector.onSample(-14f, 9.81f, 0f, 1190L))
    }

    @Test
    fun singleBumpDoesNotTrigger() {
        val detector = ChopDetector(thresholdMs2 = 20.0f)
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1000L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1020L))
        assertFalse(detector.onSample(28f, 9.81f, 0f, 1040L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1100L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1200L))
    }

    @Test
    fun singleFlickWithSnapBackDoesNotTrigger() {
        val detector = ChopDetector(thresholdMs2 = 20.0f)
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1000L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1020L))
        assertFalse(detector.onSample(24f, 9.81f, 0f, 1040L))
        assertFalse(detector.onSample(-24f, 9.81f, 0f, 1080L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1140L))
    }

    @Test
    fun doubleChopTriggersOnceAndEnforcesCooldown() {
        val detector = ChopDetector(thresholdMs2 = 20.0f)
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1000L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1020L))

        assertFalse(detector.onSample(25f, 9.81f, 0f, 1040L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1100L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1140L))
        assertTrue(detector.onSample(-25f, 9.81f, 0f, 1180L))

        // Immediate extra chop inside 1100ms cooldown must NOT trigger again
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1250L))
        assertFalse(detector.onSample(26f, 9.81f, 0f, 1300L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1360L))
        assertFalse(detector.onSample(-26f, 9.81f, 0f, 1420L))
    }

    @Test
    fun rapidBackAndForthChopTriggersOnSecondChop() {
        val detector = ChopDetector(thresholdMs2 = 20.0f)
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1000L))
        assertFalse(detector.onSample(0f, 9.81f, 0f, 1020L))

        // Chop 1 forward + snap back without zero sample
        assertFalse(detector.onSample(24f, 9.81f, 0f, 1040L))
        assertFalse(detector.onSample(-24f, 9.81f, 0f, 1090L))
        // Chop 2 forward (>= 110ms after first peak)
        assertTrue(detector.onSample(25f, 9.81f, 0f, 1180L))
    }

    @Test
    fun highSensitivityRespondsToLighterWave() {
        val lowDetector = ChopDetector(thresholdMs2 = 27.0f)
        val highDetector = ChopDetector(thresholdMs2 = 14.5f)

        val samples = listOf(
            0f to 1000L,
            0f to 1020L,
            18f to 1040L,
            0f to 1100L,
            0f to 1140L,
            -18f to 1200L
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
