package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HypotTest {

    @Test
    fun hypotWithDefaultArgs() {
        val result = hypot(Decimal128.parse("3"), Decimal128.parse("4"))
        assertEquals("5", result.toString())
    }

    @Test
    fun hypotCarryInSquaredSum() {
        // Lined up with y, x squared is just below 2^256, and adding y squared
        // takes the sum just past it, so the sum carries out of the low half.
        val x = Decimal128.parse("3402823667740016695788643959555318E5")
        val y = Decimal128.parse("9999999999999999999999999999999999")
        assertEquals("3.402823669209384634633746074317683E+38", hypot(x, y).toString())
    }

    @Test
    fun hypotMagnitudeOrderDisagreesWithExponentOrder() {
        // x is the larger value but has the smaller exponent: 34 digits at
        // exponent 0 against 1 digit at exponent 30. Lining them up has to scale
        // the operand with the larger exponent, not the larger value.
        val x = Decimal128.parse("9999999999999999999999999999999999E0")
        val y = Decimal128.parse("5E+30")
        val result = hypot(x, y)
        // sqrt((10^34 - 1)^2 + (5*10^30)^2), worked out with mpmath at 150 digits.
        assertEquals(Decimal128.parse("1.000000124999992187500976562347412E+34"), result)
        assertEquals(result, hypot(y, x))
    }

    @Test
    fun hypotExactResultWiderThanPrecision() {
        // 9425^2 + 8400^2 = 12625^2, scaled so both legs have 34 digits.
        // The exact hypotenuse 1.2625E+34 needs 35 digits at exponent 0, so
        // it has to move up to exponent 1. The value is still exact, so we
        // expect ROUNDED but no INEXACT.
        val x = Decimal128.parse("9425000000000000000000000000000000")
        val y = Decimal128.parse("8400000000000000000000000000000000")
        val status = Decimal128Status()
        val result = hypot(x, y, Decimal128Context.DEFAULT, status)
        assertEquals("1.262500000000000000000000000000000E+34", result.toString())
        assertTrue(status.isRaised(Signal.ROUNDED), "expected ROUNDED, got $status")
        assertTrue(!status.isRaised(Signal.INEXACT), "expected no INEXACT, got $status")
    }

    @Test
    fun hypotOfZeroAndYGetsThePreferredExponent() {
        // hypot(0E-5, 3) is exactly 3, and the preferred exponent -5 is in
        // reach, so we get 3.00000 without signals.
        val status = Decimal128Status()
        assertEquals("3.00000", hypot(Decimal128.parse("0E-5"), Decimal128.parse("3"), Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isClean, "expected no signals, got $status")
    }

    @Test
    fun hypotOfZeroAndYAboveThePreferredExponentRaisesRounded() {
        // The largest finite value needs all 34 digits at exponent 6111, so it
        // can't reach the preferred exponent 0 of hypot(0, y). Like any exact
        // result that misses its preferred exponent, it raises ROUNDED.
        val max = Decimal128.parse("9.999999999999999999999999999999999E+6144")
        for ((x, y) in listOf(Decimal128.ZERO to max, max to Decimal128.ZERO)) {
            val status = Decimal128Status()
            val result = hypot(x, y, Decimal128Context.DEFAULT, status)
            assertEquals(max.toString(), result.toString())
            assertTrue(status.isRaised(Signal.ROUNDED), "expected ROUNDED, got $status")
            assertTrue(!status.isRaised(Signal.INEXACT), "expected no INEXACT, got $status")
        }
    }

    @Test
    fun hypotExactRootWiderThanPrecisionRounds() {
        // Like hypotExactResultWiderThanPrecision, but here the hypotenuse is an
        // odd 35-digit integer, so it doesn't fit at any exponent and the result
        // has to round.
        val x = Decimal128.parse("9424999999999999919999999999999999")
        val y = Decimal128.parse("8400000000000000210000000000000000")
        val status = Decimal128Status()
        val result = hypot(x, y, Decimal128Context.DEFAULT, status)
        assertEquals("1.262500000000000008000000000000000E+34", result.toString())
        assertTrue(status.isRaised(Signal.INEXACT), "expected INEXACT, got $status")
        assertTrue(status.isRaised(Signal.ROUNDED), "expected ROUNDED, got $status")
    }

    @Test
    fun hypotExactTripleWithSquaredSumPast256Bits() {
        // 19999999800000000^2 + 199999999^2 = 19999999800000001^2, and the
        // short leg is stored with a 34-digit coefficient at exponent -25.
        // Lining the long leg up with that gives it 42 digits, so the squared sum
        // runs past 2^256 and has to be trimmed before the root. What is trimmed
        // off is zero here, so the result is still exact.
        val x = Decimal128.parse("19999999800000000")
        val y = Decimal128.parse("1999999990000000000000000000000000E-25")
        val expected = "19999999800000001.00000000000000000"
        val status = Decimal128Status()
        val result = hypot(x, y, Decimal128Context.DEFAULT, status)
        assertEquals(expected, result.toString())
        assertTrue(status.isRaised(Signal.ROUNDED), "expected ROUNDED, got $status")
        assertTrue(!status.isRaised(Signal.INEXACT), "expected no INEXACT, got $status")

        val up = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
        assertEquals(expected, hypot(x, y, up).toString())
        assertEquals(expected, hypot(y, x, up).toString())
    }

    @Test
    fun hypotQuantumInsensitive() {
        // 1E+33 and 1.000000000000000000000000000000000E+33 are the same value,
        // but the second has exponent 0, far from the 37 of x. The result must
        // not depend on that.
        val x = Decimal128.parse("1E+37")
        val y34 = Decimal128.parse("1.000000000000000000000000000000000E+33")
        val y1  = Decimal128.parse("1E+33")
        val result34 = hypot(x, y34)
        val result1  = hypot(x, y1)
        assertEquals(result1, result34, "hypot must not depend on quantum: " +
                "hypot(1E+37, 1.0..0E+33) = $result34, hypot(1E+37, 1E+33) = $result1")
    }

    // hypot(0, y) is |y| and exact, but a subnormal result still raises
    // SUBNORMAL, as it does for add(0, y).
    @Test
    fun hypotWithAZeroLegRaisesSubnormalForASubnormalResult() {
        val tiny = Decimal128.parse("-1E-6176")
        for ((x, y) in listOf(Decimal128.ZERO to tiny, tiny to Decimal128.ZERO)) {
            val status = Decimal128Status()
            assertEquals("1E-6176", hypot(x, y, status = status).toString())
            assertTrue(status.isRaised(Signal.SUBNORMAL), "expected SUBNORMAL, got $status")
            assertTrue(!status.isRaised(Signal.INEXACT), "expected no INEXACT, got $status")
        }
    }

    // x is far too small to matter, so rounding up adds one in the 34th digit,
    // and not in the last digit of 1.720E+6114.
    @Test
    fun hypotDominantOperandRoundsAtFullPrecision() {
        val x = Decimal128.parse("8.153001510550676803E-1632")
        val y = Decimal128.parse("-1.720E+6114")
        val s = Decimal128Status()
        val r = hypot(x, y, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), s)
        assertEquals("1.720000000000000000000000000000001E+6114", r.toString())
        assertTrue(s.isRaised(Signal.INEXACT), "hypot($x, $y): INEXACT missing")
    }
}
