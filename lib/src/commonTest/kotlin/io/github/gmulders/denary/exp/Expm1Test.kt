package io.github.gmulders.denary.exp

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Expm1Test {

    @Test fun expm1DefaultArgs() {
        assertEquals(Decimal128.ZERO, expm1(Decimal128.ZERO))
    }

    @Test fun expm1WithContext() {
        assertEquals(Decimal128.ZERO, expm1(Decimal128.ZERO, Decimal128Context.DEFAULT))
    }

    @Test fun expm1SubnormalNegative() {
        // -1E-6176 is the smallest subnormal number, and expm1(x) = x + x^2/2 + ...
        // rounds back to x. So the result is subnormal and inexact.
        val x = Decimal128.parse("-1E-6176")
        val status = Decimal128Status()
        val result = expm1(x, Decimal128Context.DEFAULT, status)
        assertEquals("-1E-6176", result.toString())
        assertTrue(status.isRaised(Signal.UNDERFLOW))
        assertTrue(status.isRaised(Signal.SUBNORMAL))
    }

    @Test fun expm1TinyNegativeNotSubnormal() {
        // A tiny x, but far above the subnormal numbers.
        val x = Decimal128.parse("-1E-34")
        val status = Decimal128Status()
        val result = expm1(x, Decimal128Context.DEFAULT, status)
        assertEquals("-1.000000000000000000000000000000000E-34", result.toString())
        assertTrue(status.isRaised(Signal.INEXACT))
    }

    // x^2/2 is 1.49 units in the last digit for the first x, and 0.49 for the
    // second. Both fall below halfway, so they round down to 1 and 0.
    @Test fun expm1OfATinyXJustBelowHalfway() {
        assertEquals("1.727000000000000000000000000000001E-33", expm1(Decimal128.parse("1.727E-33")).toString())
        assertEquals("3.146000000000000000000000000000000E-34", expm1(Decimal128.parse("3.146E-34")).toString())
    }

    @Test fun expm1LargePositiveNoDoubleRounding() {
        // exp(x) is ...3855.34 and rounds up to ...386, but exp(x) - 1 is
        // ...3854.34 and rounds down to ...385. So expm1 can't just return exp(x).
        val result = expm1(Decimal128.parse("79.00000000000000000000000000000006"))
        assertEquals("2.038281066512668766832313753717385E+34", result.toString())
    }

    @Test fun expm1OfOrdinaryArguments() {
        assertEquals("1.718281828459045235360287471352662", expm1(Decimal128.parse("1")).toString())
        assertEquals("11.18249396070347343807017595116797", expm1(Decimal128.parse("2.5")).toString())
        assertEquals("-0.6321205588285576784044762298385391", expm1(Decimal128.parse("-1")).toString())
        assertEquals("-0.9999546000702375151484644084844394", expm1(Decimal128.parse("-10")).toString())
        assertEquals("-0.9999999999999999999998071250152036", expm1(Decimal128.parse("-50")).toString())
        assertEquals("7.225973768125749258177477042189306E+86", expm1(Decimal128.parse("200")).toString())
    }

    // For |x| just below 1E-26, x^2/2 shows up in the last digits of the
    // result, and the digits beyond them decide which way the directed modes
    // round.
    @Test fun expm1TinyDirectedRounding() {
        val up = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
        val down = Decimal128Context(RoundingMode.TOWARD_NEGATIVE)
        val x = Decimal128.parse("9999999999999999999999999999999999E-60")
        assertEquals("1.000000000000000000000000004999999E-26", expm1(x, down).toString())
        assertEquals("1.000000000000000000000000005000000E-26", expm1(x, up).toString())
        // For a negative x, x^2/2 is taken off |x| instead of added.
        val xn = Decimal128.parse("-9999999999999999999999999999999999E-60")
        assertEquals("-9.999999999999999999999999950000000E-27", expm1(xn, down).toString())
        assertEquals("-9.999999999999999999999999949999999E-27", expm1(xn, up).toString())
    }

    // For x = -(a + a^2/6) the terms in a^3 cancel, and
    // expm1(x) = -a + a^2/3 + ... lies less than 1E-64 of a unit from a
    // 34-digit number. The expected results are for HALF_EVEN, HALF_AWAY,
    // TOWARD_ZERO, TOWARD_POSITIVE and TOWARD_NEGATIVE.
    @Test
    fun expm1OfASmallArgumentNextToARoundingBoundary() {
        val cases = listOf(
            "-6.000000000000000000000000000000006E-33" to listOf(
                "-5.999999999999999999999999999999988E-33", "-5.999999999999999999999999999999988E-33",
                "-5.999999999999999999999999999999988E-33", "-5.999999999999999999999999999999988E-33",
                "-5.999999999999999999999999999999989E-33",
            ),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val result = expm1(Decimal128.parse(x), Decimal128Context(roundingMode = mode))
                assertEquals(want, result.toString(), "expm1($x) in $mode")
            }
        }
    }
}
