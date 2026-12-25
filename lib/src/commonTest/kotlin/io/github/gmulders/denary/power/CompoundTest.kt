package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CompoundTest {

    @Test
    fun compoundWithDefaultArgs() {
        val result = compound(Decimal128.parse("0.1"), 2)
        assertEquals("1.21", result.toString())
    }

    @Test
    fun compoundTinySuperTiny() {
        val result = compound(Decimal128.parse("1E-40"), 2)
        assertEquals("1.000000000000000000000000000000000", result.toString())
    }

    @Test
    fun compoundTinyXPositive() {
        assertEquals("1.000000000000000000000000000000001", compound(Decimal128.parse("1E-34"), 10).toString())
    }

    @Test
    fun compoundTinyXNegativeX() {
        assertEquals("0.9999999999999999999999999999999990", compound(Decimal128.parse("-1E-34"), 10).toString())
    }

    @Test
    fun compoundTinyXNegativeN() {
        assertEquals("0.9999999999999999999999999999999990", compound(Decimal128.parse("1E-34"), -10).toString())
    }

    @Test
    fun compoundTinyXNegativeShift() {
        assertEquals("1.000000000000000000000000000000010", compound(Decimal128.parse("1E-36"), 10000).toString())
    }

    @Test
    fun compoundTinyXDeepestQuantum() {
        // A 34-digit coefficient at exponent -78 with a 10-digit n. Writing 1 at
        // that exponent would need 10^78, which doesn't fit a UInt256.
        val x = Decimal128.parse("1.000000000000000000000000000000001E-45")
        val status = Decimal128Status()
        val result = compound(x, 1_000_000_000, Decimal128Context.DEFAULT, status)
        assertEquals("1.000000000000000000000000000000000", result.toString())
        assertTrue(status.isRaised(Signal.INEXACT), "expected INEXACT, got $status")

        // The true value is just above 1, so rounding up gives the next number.
        val up = compound(x, 1_000_000_000, Decimal128Context(RoundingMode.TOWARD_POSITIVE))
        assertEquals("1.000000000000000000000000000000001", up.toString())

        // A negative x at the same exponent.
        val neg = compound(Decimal128.parse("-1.000000000000000000000000000000001E-45"), 1_000_000_000)
        assertEquals("1.000000000000000000000000000000000", neg.toString())

        // One decade up, where 1 needs 10^77, which still fits.
        val control = compound(Decimal128.parse("1.000000000000000000000000000000001E-44"), 1_000_000_000)
        assertEquals("1.000000000000000000000000000000000", control.toString())
    }

    @Test
    fun compoundWithALargeN() {
        assertEquals("4044537935523532667942.067081153939", compound(Decimal128.parse("0.01"), 5000).toString())
    }

    @Test
    fun compoundOfATinyXForEveryLengthOfN() {
        val cases = listOf(
            1 to "1.000000000000000000000000000000000",
            10 to "1.000000000000000000000000000000001",
            100 to "1.000000000000000000000000000000010",
            1000 to "1.000000000000000000000000000000100",
            10000 to "1.000000000000000000000000000001000",
            100000 to "1.000000000000000000000000000010000",
            1000000 to "1.000000000000000000000000000100000",
            10000000 to "1.000000000000000000000000001000000",
            100000000 to "1.000000000000000000000000010000000",
            1000000000 to "1.000000000000000000000000100000000",
            2147483647 to "1.000000000000000000000000214748365",
        )
        for ((n, expected) in cases) {
            assertEquals(expected, compound(Decimal128.parse("1E-34"), n).toString(), "compound(1E-34, $n)")
        }
    }

    @Test
    fun compoundExact1PlusXPreservesDigits() {
        // The last digit of x changes the last five digits of the result. If
        // 1 + x were rounded to 34 digits first, it would be 1.1 and those
        // digits would be lost.
        val x = Decimal128.parse("0.1000000000000000000000000000000001")
        val result = compound(x, 100000)
        val wrong = compound(Decimal128.parse("0.1"), 100000)
        assertTrue(result != wrong,
            "The 34th digit of x should affect the result, not be rounded away")
        assertEquals("1.855734417546823747428055637322635E+4139", result.toString())
    }

    @Test
    fun compoundShortcutRequiresExactOnePlusX() {
        // 1 + x has 35 digits and rounds to 1.5, and 1.5^10 is exact. compound
        // must not return that power, because the true value lies 4 units of
        // the last digit lower and is inexact. The expected value comes from
        // mpmath at 130 digits.
        val status = Decimal128Status()
        val x = Decimal128.parse("0.4999999999999999999999999999999999")
        val result = compound(x, 10, Decimal128Context.DEFAULT, status)
        assertEquals("57.66503906249999999999999999999996", result.toString())
        assertTrue(status.isRaised(Signal.INEXACT), "result is inexact and must say so")
    }

    @Test
    fun compoundSNaNZeroRaisesInvalid() {
        val status = Decimal128Status()
        val snan = Decimal128.parse("sNaN")
        val result = compound(snan, 0, Decimal128Context.DEFAULT, status)
        assertTrue(result.isNaN, "compound(sNaN, 0) should return NaN, got $result")
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test
    fun compoundQNaNZeroReturnsOne() {
        assertEquals(Decimal128.ONE, compound(Decimal128.NaN, 0))
    }

    @Test
    fun compoundBelowMinusOneZeroRaisesInvalid() {
        // The x^0 = 1 rule only covers x >= -1 or a quiet NaN (section 9.2.1),
        // so x < -1 is invalid even at n = 0.
        val status = Decimal128Status()
        val result = compound(Decimal128.parse("-2"), 0, Decimal128Context.DEFAULT, status)
        assertTrue(result.isNaN, "compound(-2, 0) should return NaN, got $result")
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test
    fun compoundNegativeInfinityZeroRaisesInvalid() {
        val status = Decimal128Status()
        val result = compound(Decimal128.NEGATIVE_INFINITY, 0, Decimal128Context.DEFAULT, status)
        assertTrue(result.isNaN, "compound(-Inf, 0) should return NaN, got $result")
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test
    fun compoundMinusOneZeroReturnsOne() {
        val status = Decimal128Status()
        assertEquals(Decimal128.ONE, compound(Decimal128.parse("-1"), 0, Decimal128Context.DEFAULT, status))
        assertTrue(status.isClean, "compound(-1, 0) is exact, no signals")
    }

    // The zero is exact, so it gets the preferred exponent, min(0, Q(x)) * n,
    // like any other exact result.
    @Test
    fun compoundMinusOneGivesZeroAtThePreferredExponent() {
        val status = Decimal128Status()
        assertEquals("0", compound(Decimal128.parse("-1"), 2, Decimal128Context.DEFAULT, status).toString())
        assertEquals("0.0000", compound(Decimal128.parse("-1.00"), 2, Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isClean, "compound(-1, 2) is exact, no signals")
    }

    @Test
    fun compoundMinusOneClampsAPreferredExponentBelowTheRange() {
        val status = Decimal128Status()
        val result = compound(Decimal128.parse("-1.000"), 3000, Decimal128Context.DEFAULT, status)
        assertEquals("0E-6176", result.toString())
        assertTrue(status.isRaised(Signal.CLAMPED), "-9000 is below the smallest exponent")
    }

    @Test
    fun compoundTinyXIncludesX2Correction() {
        // The x^2 term, n(n-1)/2 * x^2, is only about 4.5E-35, but without it
        // the last digit rounds wrong.
        val result = compound(Decimal128.parse("950000053E-35"), 999999999)
        assertEquals("1.000000000000000009500000520500000", result.toString())
    }

    @Test
    fun compoundTinyXUsesTheRightX2CoefficientForANegativeN() {
        // For a negative n the x^2 coefficient n(n-1)/2 is |n|(|n|+1)/2, so it
        // is 1 for n = -1, not 0. The expected values come from mpmath at 150
        // digits.
        val cases = listOf(
            Triple("-9.999999999999999999999999999999999E-19", -1, listOf(
                "1.000000000000000001000000000000000",
                "1.000000000000000001000000000000001",
                "1.000000000000000001000000000000000")),
            Triple("456971462164781466989706197430639E-51", -3, listOf(
                "0.9999999999999999986290856135056556",
                "0.9999999999999999986290856135056557",
                "0.9999999999999999986290856135056556")),
        )
        val modes = listOf(RoundingMode.TOWARD_ZERO, RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE)
        for ((x, n, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val result = compound(Decimal128.parse(x), n, Decimal128Context(roundingMode = mode))
                assertEquals(want, result.toString(), "compound($x, $n) in $mode")
            }
        }
    }

    // With x at exponent -77, the last digit of n*x falls below 10^-76 and is
    // dropped. For these two the sum then lands exactly halfway between 1 and
    // 1 - 10^-34, and exactly on 1 - 10^-34, while the true value lies just
    // below. The expected values come from mpmath at 220 digits.
    @Test
    fun compoundTinyXRoundsCorrectlyWhenDigitsOfNxAreDropped() {
        val modes = listOf(RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE)
        val below1 = "0.9999999999999999999999999999999999"
        val below2 = "0.9999999999999999999999999999999998"
        val cases = listOf(
            Triple("5668070701437148621985339390028123E-77", -882134374,
                listOf(below1, below1, below1, "1.000000000000000000000000000000000", below1)),
            Triple("9561791354068958206889200487058146E-77", -1045829137,
                listOf(below1, below1, below2, below1, below2)),
        )
        for ((x, n, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val result = compound(Decimal128.parse(x), n, Decimal128Context(roundingMode = mode))
                assertEquals(want, result.toString(), "compound($x, $n) in $mode")
            }
        }
    }

    // For n = 3, (1 + x)^3 is 1 + 3x + 3x^2 + x^3. For these two the first
    // three terms land just below a 34-digit number, and just below a midpoint,
    // and the x^3 term of about 10^-57 lifts the true value past it. The
    // expected values come from mpmath at 220 digits.
    @Test
    fun compoundTinyXRoundsCorrectlyWhenTheX3TermCrossesABoundary() {
        val modes = listOf(RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE)
        val base = "1.0000000000000000002999999998775"
        val cases = listOf(
            "9999999995917499999000000000816500E-53" to listOf("25", "25", "25", "26", "25"),
            "9999999995917449999000000000816510E-53" to listOf("24", "24", "23", "24", "23"),
        )
        for ((x, lastDigits) in cases) {
            for ((mode, last) in modes.zip(lastDigits)) {
                val status = Decimal128Status()
                val result = compound(Decimal128.parse(x), 3, Decimal128Context(roundingMode = mode), status)
                assertEquals(base + last, result.toString(), "compound($x, 3) in $mode")
                assertTrue(status.isRaised(Signal.INEXACT), "compound($x, 3) in $mode is inexact")
            }
        }
    }

    // compound(1E+75, 2) is 1E+150 + 2E+75 + 1, just above 1E+150, so the two
    // directed modes differ. From 1E+76 on the 1 of 1 + x falls below the
    // 76th digit, and the result is rounded as a value just above x^n.
    @Test
    fun compoundKeepsThePlusOneOfAWideWholeBase() {
        val up = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
        val down = Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE)
        val status = Decimal128Status()
        val x75 = Decimal128.parse("1E+75")
        assertEquals("1.000000000000000000000000000000001E+150", compound(x75, 2, up, status).toString())
        assertEquals("1.000000000000000000000000000000000E+150", compound(x75, 2, down, status).toString())
        val x76 = Decimal128.parse("1E+76")
        assertEquals("1.000000000000000000000000000000001E+152", compound(x76, 2, up, status).toString())
        assertEquals("1.000000000000000000000000000000000E+152", compound(x76, 2, down, status).toString())
        assertTrue(status.isRaised(Signal.INEXACT))
    }

    // From 1E+76 on the result is rounded as a value just above x^n, and for
    // a negative n just below it. That also has to work when x^n itself is
    // short, as (4E+77)^2 = 1.6E+155 and (4E+77)^-2 = 6.25E-156 are.
    @Test
    fun compoundOfAHugeXIsNeverExactlyThePowerOfX() {
        val cases = listOf(
            Triple(2, RoundingMode.TOWARD_POSITIVE, "1.600000000000000000000000000000001E+155"),
            Triple(2, RoundingMode.TOWARD_ZERO, "1.600000000000000000000000000000000E+155"),
            Triple(2, RoundingMode.HALF_EVEN, "1.600000000000000000000000000000000E+155"),
            Triple(-2, RoundingMode.TOWARD_POSITIVE, "6.250000000000000000000000000000000E-156"),
            Triple(-2, RoundingMode.TOWARD_ZERO, "6.249999999999999999999999999999999E-156"),
            Triple(-2, RoundingMode.HALF_EVEN, "6.250000000000000000000000000000000E-156"),
        )
        for ((n, mode, expected) in cases) {
            val status = Decimal128Status()
            val result = compound(Decimal128.parse("4E+77"), n, Decimal128Context(roundingMode = mode), status)
            assertEquals(expected, result.toString(), "compound(4E+77, $n) in $mode")
            assertTrue(status.isRaised(Signal.INEXACT), "compound(4E+77, $n) in $mode is inexact")
        }
    }

    // Just below 1E+76, 1 + x fits in 76 digits but its power doesn't. The 76
    // digits that are kept can then look exact, or look like a tie, while the
    // true value lies just beside them.
    @Test
    fun compoundOfAWholeXOf76DigitsIsNeverExact() {
        val cases = listOf(
            Triple("4E+75" to 2, RoundingMode.TOWARD_POSITIVE, "1.600000000000000000000000000000001E+151"),
            Triple("4E+75" to 2, RoundingMode.TOWARD_ZERO, "1.600000000000000000000000000000000E+151"),
            Triple("4E+75" to 2, RoundingMode.HALF_EVEN, "1.600000000000000000000000000000000E+151"),
            Triple("4E+75" to -2, RoundingMode.TOWARD_POSITIVE, "6.250000000000000000000000000000000E-152"),
            Triple("4E+75" to -2, RoundingMode.TOWARD_ZERO, "6.249999999999999999999999999999999E-152"),
            Triple("4E+75" to -2, RoundingMode.HALF_EVEN, "6.250000000000000000000000000000000E-152"),
            Triple("32E+74" to -10, RoundingMode.HALF_AWAY, "8.881784197001252323389053344726562E-756"),
            Triple("32E+74" to -10, RoundingMode.TOWARD_POSITIVE, "8.881784197001252323389053344726563E-756"),
        )
        for ((input, mode, expected) in cases) {
            val (x, n) = input
            val status = Decimal128Status()
            val result = compound(Decimal128.parse(x), n, Decimal128Context(roundingMode = mode), status)
            assertEquals(expected, result.toString(), "compound($x, $n) in $mode")
            assertTrue(status.isRaised(Signal.INEXACT), "compound($x, $n) in $mode is inexact")
        }
    }

    // 1 / (1E+52 + 1E+26 + 1) lies just above 9.9999999999999999999999999E-53,
    // and 1 / (5E+51 - 5E+25 + 1)^3 just below
    // 8.00000000000000000000000024E-156, both closer than 76 digits can show.
    @Test
    fun compoundWithANegativeNNextToAShortNumber() {
        val cases = listOf(
            Triple("1.00000000000000000000000001E+52" to -1, RoundingMode.HALF_EVEN, "9.999999999999999999999999900000000E-53"),
            Triple("1.00000000000000000000000001E+52" to -1, RoundingMode.TOWARD_ZERO, "9.999999999999999999999999900000000E-53"),
            Triple("1.00000000000000000000000001E+52" to -1, RoundingMode.TOWARD_POSITIVE, "9.999999999999999999999999900000001E-53"),
            Triple("4.99999999999999999999999995E+51" to -3, RoundingMode.HALF_EVEN, "8.000000000000000000000000240000000E-156"),
            Triple("4.99999999999999999999999995E+51" to -3, RoundingMode.TOWARD_ZERO, "8.000000000000000000000000239999999E-156"),
            Triple("4.99999999999999999999999995E+51" to -3, RoundingMode.TOWARD_POSITIVE, "8.000000000000000000000000240000000E-156"),
        )
        for ((input, mode, expected) in cases) {
            val (x, n) = input
            val status = Decimal128Status()
            val result = compound(Decimal128.parse(x), n, Decimal128Context(roundingMode = mode), status)
            assertEquals(expected, result.toString(), "compound($x, $n) in $mode")
            assertTrue(status.isRaised(Signal.INEXACT), "compound($x, $n) in $mode is inexact")
        }
    }

    // For an x of 1E+76 or more compound works with x in place of 1 + x, so
    // the true result lies a hair below the digits it computes. In these
    // cases the digits are a tie at the digit of 1E-6176, where a subnormal
    // result is rounded: 1 / (2E+2058)^3 is 12.5 units of 1E-6176. Each case
    // lists the result for HALF_EVEN, HALF_AWAY, TOWARD_ZERO, TOWARD_POSITIVE
    // and TOWARD_NEGATIVE.
    @Test
    fun compoundOfAHugeXJustBelowASubnormalTie() {
        val cases = listOf(
            Triple("2E+2058", -3, listOf("1.2E-6175", "1.2E-6175", "1.2E-6175", "1.3E-6175", "1.2E-6175")),
            Triple("8E+2056", -3, listOf(
                "1.95312E-6171", "1.95312E-6171", "1.95312E-6171", "1.95313E-6171", "1.95312E-6171",
            )),
            Triple("2E+212", -29, listOf(
                "1.8626451492309570312E-6157", "1.8626451492309570312E-6157", "1.8626451492309570312E-6157",
                "1.8626451492309570313E-6157", "1.8626451492309570312E-6157",
            )),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        val tinyAndInexact = setOf(Signal.UNDERFLOW, Signal.SUBNORMAL, Signal.INEXACT, Signal.ROUNDED)
        for ((x, n, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val status = Decimal128Status()
                val result = compound(Decimal128.parse(x), n, Decimal128Context(roundingMode = mode), status)
                assertEquals(want, result.toString(), "compound($x, $n) in $mode")
                assertEquals(tinyAndInexact, status.raised(), "compound($x, $n) in $mode")
            }
        }
    }

    // 1 / (1E+6143 + 1) lies just below 1E-6143, the smallest normal number.
    // So it is tiny and raises UNDERFLOW in every mode, also in the modes
    // that round it up to 1E-6143.
    @Test
    fun compoundJustBelowTheSmallestNormalNumberIsTiny() {
        val smallestNormal = "1.000000000000000000000000000000000E-6143"
        val justBelow = "9.99999999999999999999999999999999E-6144"
        val expected = mapOf(
            RoundingMode.HALF_EVEN to smallestNormal, RoundingMode.HALF_AWAY to smallestNormal,
            RoundingMode.TOWARD_ZERO to justBelow, RoundingMode.TOWARD_POSITIVE to smallestNormal,
            RoundingMode.TOWARD_NEGATIVE to justBelow,
        )
        val tinyAndInexact = setOf(Signal.UNDERFLOW, Signal.SUBNORMAL, Signal.INEXACT, Signal.ROUNDED)
        for (x in listOf("1E+6143", "1.000E+6143")) {
            for ((mode, want) in expected) {
                val status = Decimal128Status()
                val result = compound(Decimal128.parse(x), -1, Decimal128Context(roundingMode = mode), status)
                assertEquals(want, result.toString(), "compound($x, -1) in $mode")
                assertEquals(tinyAndInexact, status.raised(), "compound($x, -1) in $mode")
            }
        }
    }

    // (1 + x)^15 = (2 + 1E-30)^15 is 32768 + 15 * 2^14 * 1E-30, plus terms
    // below 1E-54.
    @Test
    fun compoundKeepsATinyPartOfTheBase() {
        val x = Decimal128.parse("1.000000000000000000000000000001")
        val r = compound(x, 15, Decimal128Context.DEFAULT, Decimal128Status())
        assertEquals("32768.00000000000000000000000024576", r.toString())
    }

    // (1 + 0)^n is exactly 1, whatever exponent the zero has. A zero with a
    // very negative exponent looks like a tiny x, which is why the list has
    // 0E-2523.
    @Test
    fun compoundOfZeroCohortIsExactlyOne() {
        for (zero in listOf("0E-2523", "0E-100", "-0E-2523", "0", "-0", "0E+100", "0E-5", "0E-33")) {
            for (n in listOf(-6, -1, 1, 7)) {
                for (mode in RoundingMode.entries) {
                    val z = Decimal128.parse(zero)
                    val s = Decimal128Status()
                    val r = compound(z, n, Decimal128Context(roundingMode = mode), s)
                    assertTrue(r.compareTo(Decimal128.ONE) == 0, "compound($zero, $n) [$mode] = $r, not 1")
                    assertTrue(!s.isRaised(Signal.INEXACT), "compound($zero, $n) [$mode]: spurious INEXACT")
                    val ideal = minOf(0, z.exponent).toLong() * n
                    val paddedExp = ideal.coerceIn(-(Decimal128.PRECISION - 1).toLong(), 0L).toInt()
                    assertEquals(paddedExp, r.exponent, "compound($zero, $n) [$mode] = $r, wrong quantum")
                }
            }
        }
    }

    // 1 + x = 10^38 - 10^17 + 1 has 38 digits, so compound must not round it
    // to 34 digits first. Its square is 10^76 - 2*10^55 plus a positive tail
    // below the last digit.
    @Test
    fun compoundFormsTheBaseExactly() {
        val x = Decimal128.parse("9.99999999999999999999E+37")
        val down = compound(x, 2, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        val even = compound(x, 2, Decimal128Context(roundingMode = RoundingMode.HALF_EVEN), null)
        val up = compound(x, 2, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        assertEquals("9.999999999999999999980000000000000E+75", down.toString())
        assertEquals("9.999999999999999999980000000000000E+75", even.toString())
        assertEquals("9.999999999999999999980000000000001E+75", up.toString())
    }

    // (1 - 1E-34)^8 is 1 - 8E-34 + 28E-68. Below 1 the last digit is worth
    // 1E-34, so the 8E-34 shows in the result.
    @Test
    fun compoundSeesVisibleStepsJustBelowOne() {
        val x = Decimal128.parse("-1.000000000E-34")
        val r = compound(x, 8, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("0.9999999999999999999999999999999992", r.toString())
    }
}
