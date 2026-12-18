package com.universalpos.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ApproximateLocationProviderTest {
    @Test
    fun roundsCoordinatesToApproximatelyKilometreScale() {
        assertEquals(36.82, roundApproximateCoordinate(36.8219), 0.000001)
        assertEquals(-1.29, roundApproximateCoordinate(-1.2921), 0.000001)
        assertEquals(0.0, roundApproximateCoordinate(0.004), 0.000001)
    }
}
