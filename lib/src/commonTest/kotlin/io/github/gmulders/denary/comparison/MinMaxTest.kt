package io.github.gmulders.denary.comparison

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MinMaxTest {

    @Test fun maximumMagnitudeDefaultArgs() {
        val result = maximumMagnitude(Decimal128.ONE, Decimal128.parse("-2"))
        assertEquals(Decimal128.parse("-2"), result)
    }

    @Test fun minimumMagnitudeDefaultArgs() {
        val result = minimumMagnitude(Decimal128.ONE, Decimal128.parse("-2"))
        assertEquals(Decimal128.ONE, result)
    }

    @Test fun maximumPropagatesNaN() {
        val result = maximum(Decimal128.NaN, Decimal128.ONE)
        assertTrue(result.isNaN, "maximum(NaN, 1) should propagate NaN")
    }

    @Test fun maximumNumberDropsNaN() {
        val result = maximumNumber(Decimal128.NaN, Decimal128.ONE)
        assertEquals(Decimal128.ONE, result, "maximumNumber(NaN, 1) should drop NaN")
    }

    @Test fun minimumPropagatesNaN() {
        val result = minimum(Decimal128.ONE, Decimal128.NaN)
        assertTrue(result.isNaN, "minimum(1, NaN) should propagate NaN")
    }

    @Test fun minimumNumberDropsNaN() {
        val result = minimumNumber(Decimal128.ONE, Decimal128.NaN)
        assertEquals(Decimal128.ONE, result, "minimumNumber(1, NaN) should drop NaN")
    }

    // In maximumNumber, minimumNumber and their magnitude versions, a lone
    // signaling NaN raises INVALID_OPERATION but is otherwise ignored, so the
    // number comes back (section 9.6).
    private val sNaN get() = Decimal128.SIGNALING_NAN

    @Test fun maximumNumberSignalingNaNReturnsNumber() {
        val status = Decimal128Status()
        val result = maximumNumber(sNaN, Decimal128.ONE, Decimal128Context.DEFAULT, status)
        assertEquals(Decimal128.ONE, result, "maximumNumber(sNaN, 1) returns 1")
        assertTrue(status.isRaised(Signal.INVALID_OPERATION), "and raises INVALID")
    }

    @Test fun minimumNumberSignalingNaNReturnsNumber() {
        val status = Decimal128Status()
        val result = minimumNumber(Decimal128.ONE, sNaN, Decimal128Context.DEFAULT, status)
        assertEquals(Decimal128.ONE, result, "minimumNumber(1, sNaN) returns 1")
        assertTrue(status.isRaised(Signal.INVALID_OPERATION), "and raises INVALID")
    }

    @Test fun maximumMagnitudeNumberSignalingNaNReturnsNumber() {
        val status = Decimal128Status()
        val result = maximumMagnitudeNumber(sNaN, Decimal128.ONE, Decimal128Context.DEFAULT, status)
        assertEquals(Decimal128.ONE, result)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun minimumMagnitudeNumberSignalingNaNReturnsNumber() {
        val status = Decimal128Status()
        val result = minimumMagnitudeNumber(sNaN, Decimal128.ONE, Decimal128Context.DEFAULT, status)
        assertEquals(Decimal128.ONE, result)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun maximumNumberBothNaNStaysNaN() {
        val status = Decimal128Status()
        val result = maximumNumber(sNaN, Decimal128.NaN, Decimal128Context.DEFAULT, status)
        assertTrue(result.isNaN, "maximumNumber(sNaN, qNaN) stays NaN")
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun maximumNumberQuietNaNNoInvalid() {
        val status = Decimal128Status()
        val result = maximumNumber(Decimal128.NaN, Decimal128.ONE, Decimal128Context.DEFAULT, status)
        assertEquals(Decimal128.ONE, result)
        assertTrue(!status.isRaised(Signal.INVALID_OPERATION), "quiet NaN must not raise INVALID")
    }

    @Test fun maximumFarApartMagnitudes() {
        val big = Decimal128.parse("2773666100086014887835109887465149E11")
        val small = Decimal128.parse("4739744111838519879576931387855891E-9")
        assertEquals(big, maximum(big, small), "maximum must return the ~2.77E+44 operand")
        assertEquals(small, minimum(big, small), "minimum must return the ~4.74E+24 operand")
    }

    @Test fun compareTotalFarApartMagnitudes() {
        val big = Decimal128.parse("2773666100086014887835109887465149E11")
        val small = Decimal128.parse("4739744111838519879576931387855891E-9")
        assertTrue(compareTotal(big, small) > 0, "compareTotal(big, small) must be positive")
        assertTrue(compareTotal(small, big) < 0, "compareTotal(small, big) must be negative")
        assertTrue(compareTotalMag(big, small) > 0, "compareTotalMag(big, small) must be positive")
    }

    @Test fun magnitudeComparesWithInfinity() {
        assertEquals(Decimal128.NEGATIVE_INFINITY, maximumMagnitude(Decimal128.NEGATIVE_INFINITY, Decimal128.parse("5")))
        assertEquals(Decimal128.parse("5"), minimumMagnitude(Decimal128.POSITIVE_INFINITY, Decimal128.parse("5")))
    }

    @Test fun equalMagnitudesTieBreakByValue() {
        // 1 and -1 have equal magnitude, so the tie-break picks the larger value
        // for max and the smaller for min.
        assertEquals(Decimal128.ONE, maximumMagnitude(Decimal128.ONE, Decimal128.parse("-1")))
        assertEquals(Decimal128.parse("-1"), minimumMagnitude(Decimal128.ONE, Decimal128.parse("-1")))
    }

    @Test fun compareTotalMagIgnoresSign() {
        assertTrue(compareTotalMag(Decimal128.parse("-2"), Decimal128.ONE) > 0)
        assertTrue(compareTotalMag(Decimal128.parse("-1"), Decimal128.parse("-2")) < 0)
        assertEquals(0, compareTotalMag(Decimal128.parse("-1.5"), Decimal128.parse("1.5")))
    }

    @Test fun magnitudeNumberWithDefaults() {
        val a = Decimal128.parse("0.7")
        val b = Decimal128.parse("-1.3")
        assertEquals(b, maximumMagnitudeNumber(a, b))
        assertEquals(a, minimumMagnitudeNumber(a, b))
        assertEquals(a, maximumMagnitudeNumber(Decimal128.NaN, a))
    }
}
