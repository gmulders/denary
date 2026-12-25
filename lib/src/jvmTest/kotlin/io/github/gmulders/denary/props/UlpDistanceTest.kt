package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.comparison.nextUp
import io.github.gmulders.denary.props.support.ulpDistance
import kotlin.test.Test
import kotlin.test.assertEquals

/** Tests for ulpDistance, which the tolerances of the property tests rely on. */
class UlpDistanceTest {

    @Test
    fun cohortsAreZeroApart() {
        assertEquals(0, ulpDistance(Decimal128.parse("1"), Decimal128.parse("1.000")))
        assertEquals(0, ulpDistance(Decimal128.parse("-0"), Decimal128.parse("0")))
    }

    @Test
    fun countsAdjacentSteps() {
        val one = Decimal128.parse("1")
        assertEquals(1, ulpDistance(one, nextUp(one)))
        assertEquals(1, ulpDistance(nextUp(one), one))
        assertEquals(3, ulpDistance(one, nextUp(nextUp(nextUp(one)))))
    }

    @Test
    fun countsAcrossADecadeBoundary() {
        val below = Decimal128.parse("9.999999999999999999999999999999999")
        val above = Decimal128.parse("10.00000000000000000000000000000000")
        assertEquals(1, ulpDistance(below, above))
        assertEquals(2, ulpDistance(below, nextUp(above)))
    }

    @Test
    fun countsThroughZeroAndIntoInfinity() {
        assertEquals(2, ulpDistance(Decimal128.MIN_VALUE, Decimal128.MIN_VALUE.negate()))
        assertEquals(1, ulpDistance(Decimal128.MAX_VALUE, Decimal128.POSITIVE_INFINITY))
    }

    @Test
    fun capsAndNaNs() {
        assertEquals(5, ulpDistance(Decimal128.parse("1"), Decimal128.parse("2"), maxUlps = 4))
        assertEquals(0, ulpDistance(Decimal128.NaN, Decimal128.NaN))
        assertEquals(5, ulpDistance(Decimal128.NaN, Decimal128.ONE, maxUlps = 4))
    }
}
