package io.github.gmulders.denary.log

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Covers [log2p1] and [log10p1]. The expected digits come from mpmath at 60
 * digits.
 */
class Logbp1Test {
    private fun d(s: String) = Decimal128.parse(s)
    private val up = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
    private val down = Decimal128Context(RoundingMode.TOWARD_NEGATIVE)

    private fun assertExact(expected: String, f: (Decimal128, Decimal128Context, Decimal128Status?) -> Decimal128, x: String) {
        val status = Decimal128Status()
        assertEquals(expected, f(d(x), Decimal128Context.DEFAULT, status).toString(), "f($x)")
        assertTrue(status.isClean, "f($x) raised ${status.raised()}")
    }

    @Test fun theSpecialValuesFollowLogp1() {
        for (f in listOf(::log2p1, ::log10p1)) {
            assertTrue(f(Decimal128.NaN, Decimal128Context.DEFAULT, null).isNaN)
            assertEquals(Decimal128.POSITIVE_INFINITY, f(Decimal128.POSITIVE_INFINITY, Decimal128Context.DEFAULT, null))

            val zero = f(Decimal128.NEGATIVE_ZERO, Decimal128Context.DEFAULT, null)
            assertTrue(zero.isZero && zero.isNegative)
            assertFalse(f(Decimal128.ZERO, Decimal128Context.DEFAULT, null).isNegative)

            val pole = Decimal128Status()
            assertEquals(Decimal128.NEGATIVE_INFINITY, f(Decimal128.NEGATIVE_ONE, Decimal128Context.DEFAULT, pole))
            assertEquals(setOf(Signal.DIVISION_BY_ZERO), pole.raised())

            for (x in listOf("-1.000000000000000000000000000000001", "-2", "-Infinity")) {
                val invalid = Decimal128Status()
                assertTrue(f(d(x), Decimal128Context.DEFAULT, invalid).isNaN, "f($x)")
                assertEquals(setOf(Signal.INVALID_OPERATION), invalid.raised(), "f($x)")
            }
        }
    }

    @Test fun log2p1IsExactWhenOnePlusXIsAPowerOfTwo() {
        assertExact("1", ::log2p1, "1")
        assertExact("2", ::log2p1, "3")
        assertExact("2", ::log2p1, "3.000")
        assertExact("10", ::log2p1, "1023")
        assertExact("112", ::log2p1, "5192296858534827628530496329220095")
        assertExact("-1", ::log2p1, "-0.5")
        assertExact("-3", ::log2p1, "-0.875")
        // Here 1 + x = 2^-34. That is the smallest power of two 1 + x can be,
        // because 2^-34 - 1 already takes all 34 digits.
        assertExact("-34", ::log2p1, "-0.9999999999417923390865325927734375")
    }

    @Test fun log10p1IsExactWhenOnePlusXIsAPowerOfTen() {
        assertExact("1", ::log10p1, "9")
        assertExact("1", ::log10p1, "9.00")
        assertExact("3", ::log10p1, "999")
        assertExact("34", ::log10p1, "9999999999999999999999999999999999")
        assertExact("-1", ::log10p1, "-0.9")
        assertExact("-3", ::log10p1, "-0.999")
        assertExact("-34", ::log10p1, "-0.9999999999999999999999999999999999")
    }

    @Test fun ordinaryArgumentsRoundToTheNearestValue() {
        assertEquals("0.5849625007211561814537389439478165", log2p1(d("0.5")).toString())
        assertEquals("1.584962500721156181453738943947817", log2p1(d("2")).toString())
        assertEquals("-0.5145731728297582404283501122575594", log2p1(d("-0.3")).toString())
        assertEquals("13.59183530171393924128160392339888", log2p1(d("12345.678")).toString())

        assertEquals("0.1760912590556812420812890085306223", log10p1(d("0.5")).toString())
        assertEquals("0.4771212547196624372950279032551153", log10p1(d("2")).toString())
        assertEquals("-0.1549019599857431692877837414073638", log10p1(d("-0.3")).toString())
        assertEquals("4.091550121940493670013615802901983", log10p1(d("12345.678")).toString())
    }

    // For a tiny x the result comes from the series of ln(1 + x). Its second
    // term still reaches the last digits here, so x / ln(b) alone would be
    // wrong.
    @Test fun tinyArgumentsKeepTheSecondTermOfTheSeries() {
        assertEquals("1.442695040888963407352711205797447E-20", log2p1(d("1E-20")).toString())
        assertEquals("-1.442695040888963407367138156206337E-20", log2p1(d("-1E-20")).toString())
        assertEquals("4.342944819032518276489574465070888E-21", log10p1(d("1E-20")).toString())
        assertEquals("-4.342944819032518276533003913261213E-21", log10p1(d("-1E-20")).toString())
    }

    // log2p1(x) is about 1.44 x and log10p1(x) about 0.43 x, so at the bottom
    // of the range one grows and the other shrinks into the subnormals.
    @Test fun theSmallestArgumentsRoundIntoTheSubnormals() {
        val status = Decimal128Status()
        assertEquals("1E-6176", log2p1(d("1E-6176"), Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isRaised(Signal.UNDERFLOW) && status.isRaised(Signal.INEXACT))
        assertEquals("2E-6176", log2p1(d("1E-6176"), up).toString())

        assertTrue(log10p1(d("1E-6176")).isZero)
        assertEquals("1E-6176", log10p1(d("1E-6176"), up).toString())
        assertEquals("-1E-6176", log10p1(d("-1E-6176"), down).toString())

        val shrunk = Decimal128Status()
        val result = log10p1(d("1E-6143"), Decimal128Context.DEFAULT, shrunk)
        assertTrue(result.isSubnormal)
        assertEquals("4.34294481903251827651128918916605E-6144", result.toString())
        assertTrue(shrunk.isRaised(Signal.UNDERFLOW))
    }

    // log10(1 + 10^n) lies just above n. The difference is far below the last
    // digit, but it still makes the result inexact and decides a directed
    // rounding.
    @Test fun log10p1OfALargePowerOfTenIsJustAboveAWholeNumber() {
        for (x in listOf("1E+34", "1E+35", "1E+40", "1E+75", "1E+76", "1E+100", "1E+6144")) {
            val n = d(x).adjustedExponent
            val status = Decimal128Status()
            val nearest = log10p1(d(x), Decimal128Context.DEFAULT, status)
            assertEquals(Decimal128.fromInt(n), nearest, "log10p1($x)")
            assertTrue(status.isRaised(Signal.INEXACT), "log10p1($x) must be inexact")
            assertEquals(nearest, log10p1(d(x), down), "log10p1($x) toward negative")
            assertTrue(log10p1(d(x), up) > nearest, "log10p1($x) toward positive")
        }
        assertEquals("100.0000000000000000000000000000001", log10p1(d("1E+100"), up).toString())
    }

    @Test fun aHugeArgumentThatIsNoPowerOfTenGoesThroughTheLogarithm() {
        assertEquals(log10(d("2E+100")), log10p1(d("2E+100")))
        assertEquals(log2(d("2E+100")), log2p1(d("2E+100")))
    }
}
