package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DivideTest {

    @Test fun divideAtMaxExpNaturalTrailingZeroNoClamped() {
        // 2.0E+6112 has exponent 6111, so the preferred exponent of the quotient
        // is 6111 - 0 = 6111, the largest there is. The trailing zero of 1.0E+6112
        // comes from that exponent, not from clamping.
        val status = Decimal128Status()
        val result = divide(
            Decimal128.parse("2.0E+6112"), Decimal128.parse("2"),
            Decimal128Context.DEFAULT, status)
        assertEquals("1.0E+6112", result.toString())
        assertFalse(status.isRaised(Signal.CLAMPED),
            "CLAMPED should not be raised when preferred exponent == MAX_EXPONENT")
    }

    @Test fun dividePreClampedOperandNoClamped() {
        // Parsing clamps 9E+6144 to exponent 6111 and raises CLAMPED there. The
        // preferred exponent of the quotient is then 6111 - 0 = 6111, so divide
        // itself has nothing to clamp.
        val status = Decimal128Status()
        val result = divide(
            Decimal128.parse("9E+6144"), Decimal128.parse("1"),
            Decimal128Context.DEFAULT, status)
        assertEquals("9.000000000000000000000000000000000E+6144", result.toString())
        assertFalse(status.isRaised(Signal.CLAMPED),
            "CLAMPED should not be raised by the operation (it was raised at parse)")
    }

    @Test fun divideClampedWhenStoredPreferredExceedsMax() {
        // The preferred exponent is 40 - (-6104) = 6144, above the largest one,
        // 6111. Neither operand was clamped when parsed, so this CLAMPED comes from
        // divide.
        val status = Decimal128Status()
        val result = divide(
            Decimal128.parse("1E+40"), Decimal128.parse("1E-6104"),
            Decimal128Context.DEFAULT, status)
        assertEquals("1.000000000000000000000000000000000E+6144", result.toString())
        assertTrue(status.isRaised(Signal.CLAMPED),
            "CLAMPED should fire when stored-exponent preferred > MAX_EXPONENT")
    }

    // Reaching the format's top exponent is only clamping when a trailing
    // zero was left in place to get there. 9.99...9E+6144 over 1.000...0 is
    // exact with all 34 digits in use, so nothing was constrained, and a
    // quotient that overflows is an overflow, not a clamp.
    @Test
    fun divideClampedOnlyWhenAZeroWasLeftPadded() {
        val top = Decimal128.parse("9.999999999999999999999999999999999E+6144")
        val one = Decimal128.parse("1.000000000000000000000000000000000")
        val status = Decimal128Status()
        assertEquals(top.toString(), divide(top, one, Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isClean, "exact quotient at the top exponent raised ${'$'}status")
        val down = Decimal128Status()
        val r = divide(Decimal128.parse("1E-30"), Decimal128.parse("1E-6176"),
            Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), down)
        assertEquals(top.toString(), r.toString())
        assertTrue(down.isRaised(Signal.OVERFLOW))
        assertFalse(down.isRaised(Signal.CLAMPED), "an overflow is not a clamp")
        val padded = Decimal128Status()
        assertEquals("1.000000000000000000000000000000000E+6144",
            divide(Decimal128.parse("1E+6111"), Decimal128.parse("1E-33"), Decimal128Context.DEFAULT, padded).toString())
        assertTrue(padded.isRaised(Signal.CLAMPED))
    }
}
