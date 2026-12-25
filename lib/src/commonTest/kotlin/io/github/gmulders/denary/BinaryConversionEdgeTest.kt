package io.github.gmulders.denary

import io.github.gmulders.denary.quantize.toDouble
import io.github.gmulders.denary.quantize.toFloat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Conversion to Float and Double at the edges of their range.
 *
 * Random samples over the whole exponent range of decimal128 almost never
 * land near these edges, so the cases are written out by hand. The expected
 * values were worked out from exact fractions, without the library.
 */
class BinaryConversionEdgeTest {

    private val allModes = RoundingMode.entries

    // On Kotlin/JS a Float is held as a double, so a literal like 1.4e-45f
    // keeps digits that a real float does not have, and comparing the values
    // fails even when both are the same float. Comparing the bits rounds both
    // sides to a real float first, so this works on every platform.
    private fun assertEquals(expected: Float, actual: Float, message: String? = null) {
        assertEquals(expected.toRawBits(), actual.toRawBits(), "${message ?: "float"}: expected $expected, got $actual")
    }

    private fun toF(s: String, mode: RoundingMode): Float =
        Decimal128.parse(s).toFloat(Decimal128Context(roundingMode = mode))

    private fun toD(s: String, mode: RoundingMode): Double =
        Decimal128.parse(s).toDouble(Decimal128Context(roundingMode = mode))

    // Past the top of the range the half modes go to infinity, while the
    // directed modes only go that way when they point away from zero. So
    // rounding toward positive turns a huge negative into -MAX_VALUE rather
    // than -Infinity, which is the case that is easy to get backwards.
    @Test
    fun floatOverflowFollowsTheRoundingMode() {
        for (mode in allModes) {
            val towardZero = mode == RoundingMode.TOWARD_ZERO
            val expectedPos = if (towardZero || mode == RoundingMode.TOWARD_NEGATIVE) {
                Float.MAX_VALUE
            } else {
                Float.POSITIVE_INFINITY
            }
            val expectedNeg = if (towardZero || mode == RoundingMode.TOWARD_POSITIVE) {
                -Float.MAX_VALUE
            } else {
                Float.NEGATIVE_INFINITY
            }
            assertEquals(expectedPos, toF("4E+38", mode), "toFloat(4E+38) [$mode]")
            assertEquals(expectedNeg, toF("-4E+38", mode), "toFloat(-4E+38) [$mode]")
        }
    }

    @Test
    fun doubleOverflowFollowsTheRoundingMode() {
        for (mode in allModes) {
            val towardZero = mode == RoundingMode.TOWARD_ZERO
            val expectedPos = if (towardZero || mode == RoundingMode.TOWARD_NEGATIVE) {
                Double.MAX_VALUE
            } else {
                Double.POSITIVE_INFINITY
            }
            val expectedNeg = if (towardZero || mode == RoundingMode.TOWARD_POSITIVE) {
                -Double.MAX_VALUE
            } else {
                Double.NEGATIVE_INFINITY
            }
            assertEquals(expectedPos, toD("1E+309", mode), "toDouble(1E+309) [$mode]")
            assertEquals(expectedNeg, toD("-1E+309", mode), "toDouble(-1E+309) [$mode]")
        }
    }

    // Well below the smallest subnormal every mode gives zero, except the
    // directed mode that points away from zero, which gives the smallest
    // subnormal. The sign stays either way.
    @Test
    fun floatFlushesBelowTheSmallestSubnormal() {
        for (mode in allModes) {
            val awayPos = mode == RoundingMode.TOWARD_POSITIVE
            val awayNeg = mode == RoundingMode.TOWARD_NEGATIVE
            assertEquals(
                if (awayPos) Float.MIN_VALUE else 0.0f, toF("1E-46", mode),
                "toFloat(1E-46) [$mode]",
            )
            assertEquals(
                if (awayNeg) -Float.MIN_VALUE else -0.0f, toF("-1E-46", mode),
                "toFloat(-1E-46) [$mode]",
            )
        }
    }

    @Test
    fun doubleFlushesBelowTheSmallestSubnormal() {
        for (mode in allModes) {
            val awayPos = mode == RoundingMode.TOWARD_POSITIVE
            val awayNeg = mode == RoundingMode.TOWARD_NEGATIVE
            assertEquals(
                if (awayPos) Double.MIN_VALUE else 0.0, toD("1E-324", mode),
                "toDouble(1E-324) [$mode]",
            )
            assertEquals(
                if (awayNeg) -Double.MIN_VALUE else -0.0, toD("-1E-324", mode),
                "toDouble(-1E-324) [$mode]",
            )
        }
    }

    // A flush has to keep the sign, because -1E-46 is a negative number and
    // the only negative thing left down there is -0.0.
    @Test
    fun flushingToZeroKeepsTheSign() {
        for (mode in allModes) {
            val f = toF("-1E-46", mode)
            if (f == 0.0f) {
                assertTrue(f.toRawBits() < 0, "toFloat(-1E-46) [$mode] lost its sign")
            }
            val d = toD("-1E-324", mode)
            if (d == 0.0) {
                assertTrue(d.toRawBits() < 0, "toDouble(-1E-324) [$mode] lost its sign")
            }
        }
    }

    // The smallest subnormals, 2^-149 and 2^-1074, need far more than 34
    // digits, so a decimal can only come close. Just under them, a mode that
    // points toward zero gives zero and every other mode gives the subnormal.
    @Test
    fun aValueJustUnderTheSmallestSubnormalClimbsToItUnlessRoundedTowardZero() {
        for (mode in allModes) {
            val downPos = mode == RoundingMode.TOWARD_ZERO || mode == RoundingMode.TOWARD_NEGATIVE
            val downNeg = mode == RoundingMode.TOWARD_ZERO || mode == RoundingMode.TOWARD_POSITIVE
            assertEquals(
                if (downPos) 0.0f else Float.MIN_VALUE, toF("1.4E-45", mode),
                "toFloat(1.4E-45) [$mode]",
            )
            assertEquals(
                if (downNeg) -0.0f else -Float.MIN_VALUE, toF("-1.4E-45", mode),
                "toFloat(-1.4E-45) [$mode]",
            )
            assertEquals(
                if (downPos) 0.0 else Double.MIN_VALUE, toD("4.9E-324", mode),
                "toDouble(4.9E-324) [$mode]",
            )
            assertEquals(
                if (downNeg) -0.0 else -Double.MIN_VALUE, toD("-4.9E-324", mode),
                "toDouble(-4.9E-324) [$mode]",
            )
        }
    }

    // Rounding up here carries through the mantissa and bumps the exponent,
    // which is its own branch in the conversion.
    @Test
    fun roundingUpCarriesThroughTheMantissa() {
        assertEquals(2.0f, toF("1.9999999E+0", RoundingMode.TOWARD_POSITIVE))
        assertEquals(1.9999999f, toF("1.9999999E+0", RoundingMode.TOWARD_NEGATIVE))
        assertEquals(-2.0f, toF("-1.9999999E+0", RoundingMode.TOWARD_NEGATIVE))
        assertEquals(-1.9999999f, toF("-1.9999999E+0", RoundingMode.TOWARD_POSITIVE))
    }

    // 2^24 + 1 and 2^53 + 1 are the first integers their formats cannot hold,
    // so they sit exactly halfway between neighbours and ties go to even.
    @Test
    fun theFirstUnrepresentableIntegersTieToEven() {
        assertEquals(1.6777216E7f, toF("1.6777217E+7", RoundingMode.HALF_EVEN))
        assertEquals(1.6777218E7f, toF("1.6777217E+7", RoundingMode.TOWARD_POSITIVE))
        assertEquals(1.6777216E7f, toF("1.6777217E+7", RoundingMode.TOWARD_NEGATIVE))
        assertEquals(9.007199254740992E15, toD("9.007199254740993E+15", RoundingMode.HALF_EVEN))
        assertEquals(9.007199254740994E15, toD("9.007199254740993E+15", RoundingMode.TOWARD_POSITIVE))
        assertEquals(9.007199254740992E15, toD("9.007199254740993E+15", RoundingMode.TOWARD_NEGATIVE))
    }

    // At the far ends of the decimal128 range the value lies far outside the
    // binary range, so the conversion stops before it scales anything. The
    // results all land at an end of the binary range, but which value they
    // land on still follows the mode.
    @Test
    fun extremeExponentsLandAtAnEndOfTheBinaryRange() {
        for (mode in allModes) {
            val awayPos = mode == RoundingMode.TOWARD_POSITIVE
            assertEquals(
                if (awayPos) Float.MIN_VALUE else 0.0f, toF("1E-6176", mode),
                "toFloat(1E-6176) [$mode]",
            )
            assertEquals(
                if (awayPos) Double.MIN_VALUE else 0.0, toD("1E-6176", mode),
                "toDouble(1E-6176) [$mode]",
            )
            val towardZero = mode == RoundingMode.TOWARD_ZERO || mode == RoundingMode.TOWARD_NEGATIVE
            assertEquals(
                if (towardZero) Double.MAX_VALUE else Double.POSITIVE_INFINITY,
                toD("9.999999999999999999999999999999999E+6144", mode),
                "toDouble(max decimal128) [$mode]",
            )
        }
    }

    // Values just past the boundaries of each format, written out to 34
    // digits. Just over the largest double only overflows when the mode
    // points that way. Just under the smallest normal double, rounding down
    // must land on the largest subnormal, not on zero.
    @Test
    fun theFormatBoundariesRoundTheRightWay() {
        assertEquals(
            Double.MAX_VALUE,
            toD("1.797693134862315807937289714053023E+308", RoundingMode.HALF_EVEN),
        )
        assertEquals(
            Double.POSITIVE_INFINITY,
            toD("1.797693134862315807937289714053023E+308", RoundingMode.TOWARD_POSITIVE),
        )
        assertEquals(
            2.2250738585072014E-308,
            toD("2.225073858507201383090232717332404E-308", RoundingMode.HALF_EVEN),
        )
        assertEquals(
            2.225073858507201E-308,
            toD("2.225073858507201383090232717332404E-308", RoundingMode.TOWARD_NEGATIVE),
        )
        assertEquals(1.1754944E-38f, toF("1.175494350822287507968736537222246E-38", RoundingMode.HALF_EVEN))
        assertEquals(1.1754945E-38f, toF("1.175494350822287507968736537222246E-38", RoundingMode.TOWARD_POSITIVE))
    }

    // Deep in Double's subnormals the shift that lines the mantissa up runs
    // past a whole word, which is its own branch, and the spacing there is so
    // coarse that the directed modes visibly disagree.
    @Test
    fun deepDoubleSubnormalsKeepTheirSpacing() {
        assertEquals(1.0E-320, toD("1E-320", RoundingMode.HALF_EVEN))
        assertEquals(1.0005E-320, toD("1E-320", RoundingMode.TOWARD_POSITIVE))
        assertEquals(1.0E-320, toD("1E-320", RoundingMode.TOWARD_NEGATIVE))
        assertEquals(Double.MIN_VALUE, toD("4.940656458412465441765687928682214E-324", RoundingMode.HALF_EVEN))
        assertEquals(9.9E-324, toD("4.940656458412465441765687928682214E-324", RoundingMode.TOWARD_POSITIVE))
    }

    // A double that rounds up to exactly two carries all the way through its
    // mantissa and bumps the exponent, the counterpart of the float case
    // above.
    @Test
    fun aDoubleRoundingUpToTwoCarriesThroughTheMantissa() {
        assertEquals(2.0, toD("1.999999999999999999999999999999999E+0", RoundingMode.TOWARD_POSITIVE))
        assertEquals(1.9999999999999998, toD("1.999999999999999999999999999999999E+0", RoundingMode.TOWARD_NEGATIVE))
        assertEquals(-2.0, toD("-1.999999999999999999999999999999999E+0", RoundingMode.TOWARD_NEGATIVE))
    }

    @Test
    fun edgeConversionsRaiseInexactOnlyWhenTheyShould() {
        for (mode in allModes) {
            val inexactStatus = Decimal128Status()
            Decimal128.parse("4E+38").toFloat(Decimal128Context(roundingMode = mode), inexactStatus)
            assertTrue(inexactStatus.isRaised(Signal.INEXACT), "toFloat(4E+38) [$mode]: INEXACT missing")

            val exactStatus = Decimal128Status()
            assertEquals(0.5f, Decimal128.parse("0.5").toFloat(Decimal128Context(roundingMode = mode), exactStatus))
            assertTrue(!exactStatus.isRaised(Signal.INEXACT), "toFloat(0.5) [$mode]: spurious INEXACT")
        }
    }
}
