package org.sensorlight.app.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun newerVersionsDetectedCorrectly() {
        assertTrue(VersionComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(VersionComparator.isNewer("1.1.0", "1.0.9"))
        assertTrue(VersionComparator.isNewer("2.0.0", "1.99.99"))
        assertTrue(VersionComparator.isNewer("v1.10.0", "1.2.0"))
    }

    @Test
    fun sameOrOlderVersionsReturnFalse() {
        assertFalse(VersionComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewer("1.0.0", "1.0.1"))
        assertFalse(VersionComparator.isNewer("v1.2.0", "1.2.1"))
    }
}
