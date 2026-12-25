package io.github.gmulders.denary.internal

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RoundingTest {

    @Test
    fun roundToDecimal128DefaultArgs() {
        val result = roundToDecimal128(
            sign = false,
            coefficient = UInt128(0uL, 42uL),
            exponent = 0,
        )
        assertEquals(Decimal128.of(false, 0, 0uL, 42uL).toBits(), result.toBits())
    }

    @Test
    fun overflowPaddingExactNoInexact() {
        // 1E+6112 is above the largest exponent, so the rounder writes it as
        // 10E+6111. That is exact, so only CLAMPED is raised.
        val status = Decimal128Status()
        val result = roundToDecimal128(
            sign = false,
            coefficient = UInt128(0uL, 1uL),
            exponent = 6112,
            mode = RoundingMode.HALF_EVEN,
            status = status,
        )
        assertTrue(result.isFinite)
        assertTrue(status.isRaised(Signal.CLAMPED))
        assertTrue(!status.isRaised(Signal.INEXACT))
        assertTrue(!status.isRaised(Signal.ROUNDED))
    }

    @Test
    fun underflowCoeffBecomesZero() {
        // 1E-6210 is far below the smallest subnormal, so it rounds to zero.
        val status = Decimal128Status()
        val result = roundToDecimal128(
            sign = false,
            coefficient = UInt128(0uL, 1uL),
            exponent = -6210,
            mode = RoundingMode.HALF_EVEN,
            status = status,
        )
        assertTrue(result.isZero)
        assertTrue(status.isRaised(Signal.UNDERFLOW))
        assertTrue(status.isRaised(Signal.CLAMPED))
    }

    @Test
    fun overflowPaddingWithInexact() {
        // The same, but the true value lies just above, so INEXACT and ROUNDED
        // are raised as well.
        val status = Decimal128Status()
        val result = roundToDecimal128(
            sign = false,
            coefficient = UInt128(0uL, 1uL),
            exponent = 6112,
            trueValue = JUST_ABOVE,
            mode = RoundingMode.HALF_EVEN,
            status = status,
        )
        assertTrue(result.isFinite)
        assertTrue(status.isRaised(Signal.CLAMPED))
        assertTrue(status.isRaised(Signal.INEXACT))
        assertTrue(status.isRaised(Signal.ROUNDED))
    }

    @Test
    fun inexactSubnormalWithUnderflow() {
        // Subnormal result that is also inexact, so both SUBNORMAL and
        // UNDERFLOW should fire.
        val status = Decimal128Status()
        val result = roundToDecimal128(
            sign = false,
            coefficient = UInt128(0uL, 1uL),
            exponent = Decimal128.MIN_EXPONENT,
            trueValue = JUST_ABOVE,
            mode = RoundingMode.HALF_EVEN,
            status = status,
        )
        assertTrue(result.isFinite)
        assertTrue(status.isRaised(Signal.SUBNORMAL))
        assertTrue(status.isRaised(Signal.UNDERFLOW))
    }

    @Test
    fun exactSubnormalNoUnderflow() {
        // An exact subnormal raises SUBNORMAL, but not UNDERFLOW.
        val status = Decimal128Status()
        val result = roundToDecimal128(
            sign = false,
            coefficient = UInt128(0uL, 1uL),
            exponent = Decimal128.MIN_EXPONENT,
            mode = RoundingMode.HALF_EVEN,
            status = status,
        )
        assertTrue(result.isFinite)
        assertTrue(status.isRaised(Signal.SUBNORMAL))
        assertTrue(!status.isRaised(Signal.UNDERFLOW))
    }

    @Test
    fun beforeRoundingTininessInNormalBranch() {
        // 32 nines at exponent -6175, with a 5 and more below them. The
        // exponent is in the normal range, but the value lies just below the
        // smallest normal, and rounding up makes it exactly the smallest
        // normal. Tininess is judged before rounding, so SUBNORMAL and
        // UNDERFLOW are still raised.
        val status = Decimal128Status()
        val result = roundToDecimal128(
            sign = false,
            coefficient = UInt128(5421010862427uL, 9632337040368467967uL),
            exponent = -6175,
            preRoundDigit = 5uL,
            trueValue = JUST_ABOVE,
            mode = RoundingMode.HALF_EVEN,
            status = status,
        )
        assertTrue(result.isFinite)
        assertTrue(status.isRaised(Signal.SUBNORMAL),
            "Before-rounding tininess: SUBNORMAL should fire")
        assertTrue(status.isRaised(Signal.UNDERFLOW),
            "Before-rounding tininess: UNDERFLOW should fire")
    }

    @Test
    fun stripAllTrailingZerosOnZeroDoesNotHang() {
        // Zero divides by 10 with no remainder forever, so without a check of
        // its own the loop would never end.
        assertTrue(stripAllTrailingZeros(Decimal128.ZERO).isZero)
        val negZero = stripAllTrailingZeros(Decimal128.NEGATIVE_ZERO)
        assertTrue(negZero.isZero && negZero.isNegative)
    }

}
