package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Check rSqrt against values worked out with Python's decimal module at 90
 * digits.
 */
class RSqrtTest {
    private fun d(s: String) = Decimal128.parse(s)
    private val up = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
    private val halfAway = Decimal128Context(RoundingMode.HALF_AWAY)

    private fun assertExact(expected: String, x: String) {
        val status = Decimal128Status()
        assertEquals(expected, rSqrt(d(x), Decimal128Context.DEFAULT, status).toString(), "rSqrt($x)")
        assertTrue(status.isClean, "rSqrt($x) raised ${status.raised()}")
    }

    @Test fun theSpecialValues() {
        assertTrue(rSqrt(Decimal128.NaN).isNaN)

        val atInfinity = Decimal128Status()
        val zero = rSqrt(Decimal128.POSITIVE_INFINITY, Decimal128Context.DEFAULT, atInfinity)
        assertTrue(zero.isZero && !zero.isNegative)
        assertTrue(atInfinity.isClean)

        for ((x, expected) in listOf(
            "0" to Decimal128.POSITIVE_INFINITY, "-0" to Decimal128.NEGATIVE_INFINITY,
            "0E+10" to Decimal128.POSITIVE_INFINITY, "-0E-10" to Decimal128.NEGATIVE_INFINITY,
        )) {
            val pole = Decimal128Status()
            assertEquals(expected, rSqrt(d(x), Decimal128Context.DEFAULT, pole), "rSqrt($x)")
            assertEquals(setOf(Signal.DIVISION_BY_ZERO), pole.raised(), "rSqrt($x)")
        }

        for (x in listOf("-1", "-1E-6176", "-Infinity")) {
            val invalid = Decimal128Status()
            assertTrue(rSqrt(d(x), Decimal128Context.DEFAULT, invalid).isNaN, "rSqrt($x)")
            assertEquals(setOf(Signal.INVALID_OPERATION), invalid.raised(), "rSqrt($x)")
        }
    }

    @Test fun aResultThatEndsIsExact() {
        assertExact("1", "1")
        assertExact("0.5", "4")
        assertExact("2", "0.25")
        assertExact("0.04", "625")
        assertExact("0.4", "6.25")
        // 2^96 gives 5^48 over a power of ten, which is all 34 digits.
        assertExact("3.552713678800500929355621337890625E-15", "79228162514264337593543950336")
    }

    // An exact result takes the exponent closest to minus half the exponent of
    // x. Trailing zeros are dropped to get there, but a digit that isn't zero
    // stays.
    @Test fun anExactResultTakesItsPreferredExponent() {
        assertExact("0.1", "100")
        assertExact("0.1", "1E+2")
        assertExact("1E+1", "1E-2")
        assertExact("1E+1", "0.01")
        assertExact("1", "1.00")
        assertExact("1E+3", "1E-6")
        assertExact("1E+3088", "1E-6176")
        assertEquals(-1, rSqrt(d("1E+2")).exponent)
        assertEquals(1, rSqrt(d("1E-2")).exponent)
    }

    @Test fun ordinaryArgumentsRoundToTheNearestValue() {
        assertEquals("0.7071067811865475244008443621048490", rSqrt(d("2")).toString())
        assertEquals("0.7071067811865475244008443621048491", rSqrt(d("2"), up).toString())
        assertEquals("0.5773502691896257645091487805019575", rSqrt(d("3")).toString())
        assertEquals("0.3162277660168379331998893544432719", rSqrt(d("10")).toString())
        assertEquals("0.3162277660168379331998893544432719", rSqrt(d("1E+1")).toString())
        assertEquals("11.95228609334393639968817179693125", rSqrt(d("0.007")).toString())
    }

    // 2^98 gives 5^49 over a power of ten. That is 35 digits ending in 5, so
    // it sits exactly between two neighbours, and the tie rule decides.
    @Test fun aResultOneDigitTooLongIsATie() {
        val status = Decimal128Status()
        val x = "316912650057057350374175801344"
        assertEquals("1.776356839400250464677810668945312E-15", rSqrt(d(x), Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isRaised(Signal.INEXACT))
        assertEquals("1.776356839400250464677810668945313E-15", rSqrt(d(x), halfAway).toString())
        assertEquals("1.776356839400250464677810668945313E-15", rSqrt(d(x), up).toString())
    }

    // The result has about minus half the exponent of x, so it stays far from
    // both ends of the range.
    @Test fun theEndsOfTheRangeNeitherOverflowNorUnderflow() {
        for ((x, expected) in listOf(
            "9.999999999999999999999999999999999E+6144" to "3.162277660168379331998893544432719E-3073",
            "1E-6143" to "3.162277660168379331998893544432719E+3071",
        )) {
            val status = Decimal128Status()
            assertEquals(expected, rSqrt(d(x), Decimal128Context.DEFAULT, status).toString())
            assertEquals(setOf(Signal.INEXACT), status.raised() - setOf(Signal.ROUNDED))
        }
    }
}
