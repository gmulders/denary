package io.github.gmulders.denary.exp

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExpTest {

    @Test fun expOfATinyXJustBelowHalfway() {
        // exp(4.9E-34) lies 0.49 of a unit above 1, below halfway, so it rounds
        // down to 1.
        val result = exp(Decimal128.parse("4.9E-34"))
        assertEquals("1.000000000000000000000000000000000", result.toString())
    }

    @Test fun expSmallPositiveTowardZero() {
        // exp(9.9E-34) lies 0.99 of a unit above 1, and rounding toward zero
        // drops all of it.
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
        val result = exp(Decimal128.parse("9.9E-34"), ctx)
        assertEquals("1.000000000000000000000000000000000", result.toString())
    }

    @Test fun expSmallNegativeSignPreserved() {
        // exp(-1E-36) lies just below 1, so rounding down gives 0.999...9.
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE)
        val result = exp(Decimal128.parse("-1E-36"), ctx)
        assertEquals("0.9999999999999999999999999999999999", result.toString())
    }

    // For |x| just below 1E-15, x^2/2 shows up in the last digits of the
    // result, and the terms below the last digit decide which way the directed
    // modes round.
    @Test fun expTinyDirectedRounding() {
        val up = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
        val down = Decimal128Context(RoundingMode.TOWARD_NEGATIVE)
        val x = Decimal128.parse("9999999999999999999999999999999999E-49")
        assertEquals("1.000000000000001000000000000000500", exp(x, down).toString())
        assertEquals("1.000000000000001000000000000000501", exp(x, up).toString())
        val xn = Decimal128.parse("-9999999999999999999999999999999999E-49")
        assertEquals("0.9999999999999990000000000000004999", exp(xn, down).toString())
        assertEquals("0.9999999999999990000000000000005000", exp(xn, up).toString())
    }

    @Test fun expGeneralPathIsAlwaysInexact() {
        // exp of a nonzero rational number is irrational, so the result is
        // inexact even when every digit that gets dropped is zero.
        for (x in listOf("1", "-2.5", "0.123456789", "700", "-123.456")) {
            val status = Decimal128Status()
            exp(Decimal128.parse(x), Decimal128Context.DEFAULT, status)
            assertTrue(status.isRaised(Signal.INEXACT), "exp($x) should be inexact")
        }
    }

    // For x = -(a + a^2/2) the terms in a^2 cancel, and
    // exp(x) = 1 - a + a^3/3 - ... lies far closer to a 34-digit number than
    // 76 digits can show. The expected results are for HALF_EVEN, HALF_AWAY,
    // TOWARD_ZERO, TOWARD_POSITIVE and TOWARD_NEGATIVE.
    @Test
    fun expOfASmallArgumentNextToARoundingBoundary() {
        val cases = listOf(
            "-1.00000000000000000000000005E-25" to listOf(
                "0.9999999999999999999999999000000000", "0.9999999999999999999999999000000000",
                "0.9999999999999999999999999000000000", "0.9999999999999999999999999000000001",
                "0.9999999999999999999999999000000000",
            ),
            "-1.200000000000000000000000000072E-28" to listOf(
                "0.9999999999999999999999999998800000", "0.9999999999999999999999999998800000",
                "0.9999999999999999999999999998800000", "0.9999999999999999999999999998800001",
                "0.9999999999999999999999999998800000",
            ),
            "-1.00000000000000000000000000000005E-31" to listOf(
                "0.9999999999999999999999999999999000", "0.9999999999999999999999999999999000",
                "0.9999999999999999999999999999999000", "0.9999999999999999999999999999999001",
                "0.9999999999999999999999999999999000",
            ),
            "-2.000000000000000000000000000000002E-33" to listOf(
                "0.9999999999999999999999999999999980", "0.9999999999999999999999999999999980",
                "0.9999999999999999999999999999999980", "0.9999999999999999999999999999999981",
                "0.9999999999999999999999999999999980",
            ),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val result = exp(Decimal128.parse(x), Decimal128Context(roundingMode = mode))
                assertEquals(want, result.toString(), "exp($x) in $mode")
            }
        }
    }
}
