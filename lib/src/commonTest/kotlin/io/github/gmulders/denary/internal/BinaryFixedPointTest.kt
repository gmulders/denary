package io.github.gmulders.denary.internal

import io.github.gmulders.denary.*
import io.github.gmulders.denary.arithmetic.*

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BinaryFixedPointTest {

    private fun assertRoundTrip(label: String, value: Decimal128) {
        val binary = decimalToBinaryFixed(value.internalCoefficient, value.exponent)
        assertTrue(binary != UInt256.ZERO || value.isZero, "$label: binary should be non-zero")

        val (decCoeff, decExp) = binaryFixedToDecimal(binary)
        val result = roundToDecimal128From256(false, decCoeff, decExp, status = null)
        assertEquals(value, result, label)
    }

    @Test
    fun roundTripSmallValue() = assertRoundTrip("0.5", Decimal128.parse("0.5"))

    @Test
    fun roundTripOne() = assertRoundTrip("1", Decimal128.ONE)

    @Test
    fun roundTripPi() = assertRoundTrip("pi", Decimal128.parse("3.141592653589793238462643383279503"))

    @Test
    fun roundTripSmallFraction() = assertRoundTrip("0.1", Decimal128.parse("0.1"))

    @Test
    fun deepNegativeExponentDoesNotOverflowDivisor() {
        // 10^78 and 10^95 don't fit a UInt256, so the conversion can't divide by
        // them in one step. The result must still be the exact floor, which was
        // worked out with exact integer arithmetic.
        assertEquals(
            UInt256(0uL, 0uL, 0uL, 2051045734816426816uL),
            decimalToBinaryFixed(UInt128(15uL, 6709665775671993172uL), -78),
            "coeff=283410826881315267412 exp=-78",
        )
        assertEquals(
            UInt256(0uL, 0uL, 0uL, 1299999999999999999uL),
            decimalToBinaryFixed(UInt128(973788681775977252uL, 893130069488991875uL), -95),
            "coeff=17963230594596444820803611874624831107 exp=-95",
        )
    }

    private fun assertBinaryHorner(label: String, expected: String, x: Decimal128, coeffs: Array<UInt256>) {
        val xFixed = decimalToBinaryFixed(x.internalCoefficient, x.exponent)
        val result = binaryHornerPoly(xFixed, coeffs)
        val (decCoeff, decExp) = binaryFixedToDecimal(result)
        val d128 = roundToDecimal128From256(false, decCoeff, decExp, status = null)
        val exp = Decimal128.parse(expected)
        assertEquals(exp, d128, label)
    }

    @Test
    fun hornerPolyConstant() {
        val oneFixed = decimalToBinaryFixed(UInt128(0uL, 1uL), 0)
        assertBinaryHorner("P(x) = 1", "1", Decimal128.parse("0.5"), arrayOf(oneFixed))
    }

    @Test
    fun hornerPolyLinear() {
        // P(x) = x. The coefficients go from the highest power down, so the
        // array is [1, 0].
        val oneFixed = decimalToBinaryFixed(UInt128(0uL, 1uL), 0)
        assertBinaryHorner("P(x) = x", "0.3", Decimal128.parse("0.3"),
            arrayOf(oneFixed, UInt256.ZERO))
    }

    @Test
    fun hornerPolyQuadratic() {
        // P(x) = x^2 + 2x + 1, so the array is [1, 2, 1].
        val oneFixed = decimalToBinaryFixed(UInt128(0uL, 1uL), 0)
        val twoFixed = decimalToBinaryFixed(UInt128(0uL, 2uL), 0)
        assertBinaryHorner("x^2+2x+1 at 0.25", "1.5625", Decimal128.parse("0.25"),
            arrayOf(oneFixed, twoFixed, oneFixed))
    }

    private fun assertSqrt(label: String, input: String, expected: String) {
        val x = Decimal128.parse(input)
        val xFixed = decimalToBinaryFixed(x.internalCoefficient, x.exponent)
        val sqrtFixed = binaryFixedSqrt(xFixed)
        val (decCoeff, decExp) = binaryFixedToDecimal(sqrtFixed)
        val result = roundToDecimal128From256(false, decCoeff, decExp, status = null)
        val exp = Decimal128.parse(expected)
        assertEquals(exp, result, label)
    }

    @Test
    fun sqrtHalf() = assertSqrt("sqrt(0.5)", "0.5", "0.7071067811865475244008443621048490")

    @Test
    fun sqrtTwo() = assertSqrt("sqrt(2)", "2", "1.414213562373095048801688724209698")

    @Test
    fun sqrtQuarter() = assertSqrt("sqrt(0.25)", "0.25", "0.5")

    @Test
    fun sqrtOne() = assertSqrt("sqrt(1)", "1", "1")

    @Test
    fun sqrtSmall() = assertSqrt("sqrt(0.01)", "0.01", "0.1")

    // binaryFixedSqrt rounds the root of s * 2^252 down to a whole number r,
    // so r^2 <= s * 2^252 < (r + 1)^2.
    private fun assertIsFloorOfRoot(label: String, s: UInt256) {
        val r = binaryFixedSqrt(s)
        val (nHi, nLo) = shl512(s, BINARY_SCALE_BITS)
        val (lowHi, lowLo) = mul256x256Full(r, r)
        val (highHi, highLo) = mul256x256Full(r + UInt256.ONE, r + UInt256.ONE)
        assertTrue(compare512(lowHi, lowLo, nHi, nLo) <= 0, "$label: r^2 is above s * 2^252")
        assertTrue(compare512(highHi, highLo, nHi, nLo) > 0, "$label: (r + 1)^2 is not above s * 2^252")
    }

    @Test
    fun sqrtVariousInputs() {
        for (input in listOf("0.001", "0.03", "0.07", "0.15", "0.3", "0.75",
                             "1.5", "3", "5", "7", "9", "11", "13", "15")) {
            val x = Decimal128.parse(input)
            assertIsFloorOfRoot("sqrt($input)", decimalToBinaryFixed(x.internalCoefficient, x.exponent))
        }
    }

    @Test
    fun sqrtOfOneLessThanAPerfectSquare() {
        // For these s, s * 2^252 = m^2 - 1, with m = k * 2^251 + 1
        // (s = k^2 * 2^250 + k) or m = k * 2^251 - 1 (s = k^2 * 2^250 - k).
        // The root is then m - 1. Newton steps near it go back and forth
        // between m - 1 and m, so the loop has to stop at the lower one.
        for (k in 1..7) {
            val kShifted = shlUInt256(UInt256(0uL, 0uL, 0uL, k.toULong()), 251)
            val kSquaredShifted = shlUInt256(UInt256(0uL, 0uL, 0uL, (k * k).toULong()), 250)
            val kSmall = UInt256(0uL, 0uL, 0uL, k.toULong())
            assertEquals(kShifted, binaryFixedSqrt(kSquaredShifted + kSmall), "k=$k, m = k*2^251 + 1")
            assertEquals(kShifted - UInt256.ONE - UInt256.ONE, binaryFixedSqrt(kSquaredShifted - kSmall), "k=$k, m = k*2^251 - 1")
        }
    }

    @Test
    fun sqrtOfZeroIsZero() {
        assertEquals(UInt256.ZERO, binaryFixedSqrt(UInt256.ZERO))
    }

    // With at most 64 bits, the starting guess takes the whole input instead
    // of its top 64 bits.
    @Test
    fun sqrtTinyInputOfAtMost64Bits() {
        for (w0 in listOf(1uL, 2uL, 42uL, ULong.MAX_VALUE)) {
            assertIsFloorOfRoot("sqrt of $w0 * 2^-252", UInt256(0uL, 0uL, 0uL, w0))
        }
    }

    // The Taylor polynomial of exp(x) up to x^5, at x = 0.5. Its exact value is
    // 6331/3840.
    @Test
    fun hornerExpTaylorDeg5() {
        fun makeCoeff(num: Long, den: Long): UInt256 {
            val d = Decimal128.parse("$num").let { n ->
                divide(n, Decimal128.parse("$den"))
            }
            return decimalToBinaryFixed(d.internalCoefficient, d.exponent)
        }

        val coeffs = arrayOf(
            makeCoeff(1, 120),
            makeCoeff(1, 24),
            makeCoeff(1, 6),
            makeCoeff(1, 2),
            makeCoeff(1, 1),
            makeCoeff(1, 1),
        )
        assertBinaryHorner("Taylor of exp at 0.5", "1.648697916666666666666666666666667",
            Decimal128.parse("0.5"), coeffs)
    }
}
