package io.github.gmulders.denary.exp

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Covers [exp2m1] and [exp10m1]. The expected digits come from mpmath at 60
 * digits.
 */
class Expbm1Test {
    private fun d(s: String) = Decimal128.parse(s)
    private val up = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
    private val down = Decimal128Context(RoundingMode.TOWARD_NEGATIVE)
    private val towardZero = Decimal128Context(RoundingMode.TOWARD_ZERO)

    private fun assertExact(expected: String, f: (Decimal128, Decimal128Context, Decimal128Status?) -> Decimal128, x: String) {
        val status = Decimal128Status()
        assertEquals(expected, f(d(x), Decimal128Context.DEFAULT, status).toString(), "f($x)")
        assertTrue(status.isClean, "f($x) raised ${status.raised()}")
    }

    @Test fun theSpecialValuesFollowExpm1() {
        for (f in listOf(::exp2m1, ::exp10m1)) {
            assertTrue(f(Decimal128.NaN, Decimal128Context.DEFAULT, null).isNaN)
            assertEquals(Decimal128.POSITIVE_INFINITY, f(Decimal128.POSITIVE_INFINITY, Decimal128Context.DEFAULT, null))

            val atMinusInfinity = Decimal128Status()
            assertEquals(Decimal128.NEGATIVE_ONE, f(Decimal128.NEGATIVE_INFINITY, Decimal128Context.DEFAULT, atMinusInfinity))
            assertTrue(atMinusInfinity.isClean)

            val zero = f(Decimal128.NEGATIVE_ZERO, Decimal128Context.DEFAULT, null)
            assertTrue(zero.isZero && zero.isNegative)
            assertFalse(f(Decimal128.ZERO, Decimal128Context.DEFAULT, null).isNegative)
        }
    }

    @Test fun exp2m1IsExactAtAWholeNumberWhileTheResultFits() {
        assertExact("1", ::exp2m1, "1")
        assertExact("7", ::exp2m1, "3")
        assertExact("7", ::exp2m1, "3.00")
        assertExact("5192296858534827628530496329220095", ::exp2m1, "112")
        assertExact("-0.5", ::exp2m1, "-1")
        assertExact("-0.875", ::exp2m1, "-3")
        assertExact("-0.9999999999417923390865325927734375", ::exp2m1, "-34")
    }

    @Test fun exp10m1IsExactAtAWholeNumberWhileTheResultFits() {
        assertExact("9", ::exp10m1, "1")
        assertExact("99", ::exp10m1, "2")
        assertExact("99", ::exp10m1, "2.0")
        assertExact("9999999999999999999999999999999999", ::exp10m1, "34")
        assertExact("-0.9", ::exp10m1, "-1")
        assertExact("-0.99", ::exp10m1, "-2")
        assertExact("-0.9999999999999999999999999999999999", ::exp10m1, "-34")
    }

    // 2^113 - 1 has 35 digits, so this is the first whole number that rounds.
    @Test fun exp2m1RoundsOnceTheResultHasTooManyDigits() {
        val status = Decimal128Status()
        assertEquals("1.038459371706965525706099265844019E+34", exp2m1(d("113"), Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isRaised(Signal.INEXACT))
        assertEquals("1.038459371706965525706099265844020E+34", exp2m1(d("113"), up).toString())
    }

    // 10^n - 1 is a row of n nines. Past 34 of them it rounds up to 10^n,
    // unless the rounding goes toward zero, and then it stays all nines.
    @Test fun exp10m1PastThe34thNineSitsJustUnderAPowerOfTen() {
        for (x in listOf("35", "36", "37", "76", "77", "100", "6144")) {
            val n = x.toInt()
            val status = Decimal128Status()
            val nearest = exp10m1(d(x), Decimal128Context.DEFAULT, status)
            assertEquals(d("1E+$n"), nearest, "exp10m1($x)")
            assertTrue(status.isRaised(Signal.INEXACT), "exp10m1($x) must be inexact")
            assertEquals(d("9.999999999999999999999999999999999E+${n - 1}"), exp10m1(d(x), towardZero), "exp10m1($x) toward zero")
        }
        assertEquals(d("-1.000000000000000000000000000000000"), exp10m1(d("-35")))
        assertEquals("-0.9999999999999999999999999999999999", exp10m1(d("-35"), towardZero).toString())
        assertEquals("-0.9999999999999999999999999999999999", exp10m1(d("-1000"), up).toString())
    }

    @Test fun ordinaryArgumentsRoundToTheNearestValue() {
        assertEquals("0.4142135623730950488016887242096981", exp2m1(d("0.5")).toString())
        assertEquals("-0.2928932188134524755991556378951510", exp2m1(d("-0.5")).toString())
        assertEquals("1.828427124746190097603377448419396", exp2m1(d("1.5")).toString())
        assertEquals("-0.1877476036437644773902906172247183", exp2m1(d("-0.3")).toString())
        assertEquals("1669608681642596123179.745191200321", exp2m1(d("70.5")).toString())

        assertEquals("2.162277660168379331998893544432719", exp10m1(d("0.5")).toString())
        assertEquals("-0.6837722339831620668001106455567281", exp10m1(d("-0.5")).toString())
        assertEquals("30.62277660168379331998893544432719", exp10m1(d("1.5")).toString())
        assertEquals("-0.4988127663727277149984458131150542", exp10m1(d("-0.3")).toString())
        assertEquals("3.162277660168379331998893544432719E+70", exp10m1(d("70.5")).toString())
    }

    // For a tiny x the result comes from the series of b^x - 1. Its second term
    // still reaches the last digits here, so x * ln(b) alone would be wrong.
    @Test fun tinyArgumentsKeepTheSecondTermOfTheSeries() {
        assertEquals("6.931471805599453094196343865277676E-21", exp2m1(d("1E-20")).toString())
        assertEquals("-6.931471805599453094148298563885856E-21", exp2m1(d("-1E-20")).toString())
        assertEquals("2.302585092994045684044500945236756E-20", exp10m1(d("1E-20")).toString())
        assertEquals("-2.302585092994045683991481964131972E-20", exp10m1(d("-1E-20")).toString())
    }

    // exp2m1(x) is about 0.69 x and exp10m1(x) about 2.3 x, so at the bottom
    // of the range one shrinks into the subnormals and the other grows.
    @Test fun theSmallestArgumentsRoundIntoTheSubnormals() {
        val status = Decimal128Status()
        assertEquals("1E-6176", exp2m1(d("1E-6176"), Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isRaised(Signal.UNDERFLOW) && status.isRaised(Signal.INEXACT))
        assertTrue(exp2m1(d("1E-6176"), down).isZero)

        assertEquals("2E-6176", exp10m1(d("1E-6176")).toString())
        assertEquals("3E-6176", exp10m1(d("1E-6176"), up).toString())

        val shrunk = Decimal128Status()
        val result = exp2m1(d("1E-6143"), Decimal128Context.DEFAULT, shrunk)
        assertTrue(result.isSubnormal)
        assertEquals("6.93147180559945309417232121458177E-6144", result.toString())
        assertTrue(shrunk.isRaised(Signal.UNDERFLOW))
    }

    @Test fun aLargeArgumentOverflowsAndALargeNegativeOneStopsJustAboveMinusOne() {
        for (f in listOf(::exp2m1, ::exp10m1)) {
            val status = Decimal128Status()
            assertEquals(Decimal128.POSITIVE_INFINITY, f(d("1E+10"), Decimal128Context.DEFAULT, status))
            assertTrue(status.isRaised(Signal.OVERFLOW))
            assertEquals(Decimal128.MAX_VALUE, f(d("1E+10"), down, null))

            assertEquals(d("-1.000000000000000000000000000000000"), f(d("-1E+10"), Decimal128Context.DEFAULT, null))
            assertEquals("-0.9999999999999999999999999999999999", f(d("-1E+10"), up, null).toString())
        }
        // 2^20413.2 still fits, 10^6144.5 does too, and a little more does not.
        assertEquals("9.671804023534424660002922053856614E+6144", exp2m1(d("20413.2")).toString())
        assertEquals("3.162277660168379331998893544432719E+6144", exp10m1(d("6144.5")).toString())
        assertTrue(exp2m1(d("20413.5")).isInfinite)
        assertTrue(exp10m1(d("6145.5")).isInfinite)
    }
}
