package io.github.gmulders.denary.comparison

import io.github.gmulders.denary.Decimal128
import kotlin.test.Test
import kotlin.test.assertTrue

class AdjacentTest {

    @Test
    fun adjacencyEndpoints() {
        val aboveNegMin = nextUp(Decimal128.MIN_VALUE.negate())
        assertTrue(aboveNegMin.isZero && aboveNegMin.isNegative, "nextUp(-MIN_VALUE) = $aboveNegMin, not -0")
        assertTrue(nextUp(Decimal128.MAX_VALUE).isPositiveInfinity, "nextUp(MAX_VALUE) is not +Inf")
    }
}
