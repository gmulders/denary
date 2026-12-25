package io.github.gmulders.denary

import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.log.lnScaled
import io.github.gmulders.denary.log.lnScaledUInt256
import io.github.gmulders.denary.trig.extractTwoOverPiWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RequireTest {

    @Test fun packBiasedExpTooHigh() {
        assertFailsWith<IllegalArgumentException> {
            Decimal128.pack(false, 99999, UInt128.ONE)
        }
    }

    @Test fun packCoefficientTooLarge() {
        assertFailsWith<IllegalArgumentException> {
            Decimal128.pack(false, 6176, UInt128.TEN_POW_34)
        }
    }

    @Test fun quietNaNOnFinite() {
        assertFailsWith<IllegalArgumentException> {
            Decimal128.ONE.quietNaN()
        }
    }

    @Test fun uint128FromDecimalStringInvalidDigit() {
        assertFailsWith<IllegalArgumentException> {
            UInt128.fromDecimalString("12x4")
        }
    }

    @Test fun uint128DivRemScalarZero() {
        assertFailsWith<IllegalArgumentException> {
            UInt128.ONE.divRem(0uL)
        }
    }

    @Test fun uint128DivRemZero() {
        assertFailsWith<IllegalArgumentException> {
            UInt128.ONE.divRem(UInt128.ZERO)
        }
    }

    @Test fun uint256DivRemZero() {
        assertFailsWith<IllegalArgumentException> {
            UInt256.ONE.divRem(UInt256.ZERO)
        }
    }

    @Test fun uint256DivRem128Zero() {
        assertFailsWith<IllegalArgumentException> {
            UInt256.ONE.divRem(UInt128.ZERO)
        }
    }

    @Test fun lnScaledZero() {
        assertFailsWith<IllegalArgumentException> {
            lnScaled(Decimal128.ZERO)
        }
    }

    @Test fun lnScaledNegative() {
        assertFailsWith<IllegalArgumentException> {
            lnScaled(Decimal128.NEGATIVE_ONE)
        }
    }

    @Test fun lnScaledNaN() {
        assertFailsWith<IllegalArgumentException> {
            lnScaled(Decimal128.NaN)
        }
    }

    @Test fun lnScaledInfinity() {
        assertFailsWith<IllegalArgumentException> {
            lnScaled(Decimal128.POSITIVE_INFINITY)
        }
    }

    @Test fun lnScaledUInt256Zero() {
        assertFailsWith<IllegalArgumentException> {
            lnScaledUInt256(UInt256.ZERO, 0)
        }
    }

    // The ln helper works with 76 decimals. A number below 1 with 77 digits,
    // or any number with 78, does not fit in them.
    @Test fun lnScaledUInt256CoefficientTooWide() {
        assertFailsWith<IllegalArgumentException> { lnScaledUInt256(pow10UInt256(76), -77) }
        assertFailsWith<IllegalArgumentException> { lnScaledUInt256(pow10UInt256(77), -77) }
        assertFailsWith<IllegalArgumentException> { lnScaledUInt256(pow10UInt256(77), 0) }
    }

    @Test fun powerOfTenWithANegativeCount() {
        assertFailsWith<IllegalArgumentException> { multiplyUInt256ByPow10(UInt256.ONE, -1) }
        assertFailsWith<IllegalArgumentException> { pow10UInt256(-1) }
        assertFailsWith<IllegalArgumentException> { pow10UInt256(76).divPow10(-1) }
    }

    @Test fun twoOverPiCountZero() {
        assertFailsWith<IllegalArgumentException> {
            extractTwoOverPiWindow(0, 0)
        }
    }

    @Test fun twoOverPiCountTooLarge() {
        assertFailsWith<IllegalArgumentException> {
            extractTwoOverPiWindow(0, 78)
        }
    }

    // 2/π is below 1, so the digits before position 0 are all zero. A window
    // that starts there only adds leading zeros, so it has the same value as the
    // window that starts at 0.
    @Test fun twoOverPiNegativeStartLeadingZeros() {
        assertEquals(extractTwoOverPiWindow(0, 2), extractTwoOverPiWindow(-2, 4))
        assertEquals(extractTwoOverPiWindow(0, 5), extractTwoOverPiWindow(-3, 8))
    }

    @Test fun packBiasedExpTooLow() {
        assertFailsWith<IllegalArgumentException> { Decimal128.pack(false, -1, UInt128.ONE) }
    }

    @Test fun ofExponentTooLow() {
        assertFailsWith<IllegalArgumentException> { Decimal128.of(false, Decimal128.MIN_EXPONENT - 1, 0uL, 1uL) }
    }

    @Test fun uint128FromDecimalStringCharBelowZero() {
        assertFailsWith<IllegalArgumentException> { UInt128.fromDecimalString("12-4") }
    }

    @Test fun knuthDivide2by1Guards() {
        assertFailsWith<IllegalArgumentException> { knuthDivide2by1(0uL, 5uL, 0uL) }
        assertFailsWith<IllegalArgumentException> { knuthDivide2by1(7uL, 5uL, 7uL) }
        assertFailsWith<IllegalArgumentException> { knuthDivide2by1(8uL, 5uL, 7uL) }
    }

    @Test fun knuthDivideTopWordZero() {
        val u = UInt256(1uL, 2uL, 3uL, 4uL)
        assertFailsWith<IllegalArgumentException> { knuthDivide4by2(u, 5uL, 0uL) }
        assertFailsWith<IllegalArgumentException> { knuthDivide4by3(u, 5uL, 6uL, 0uL) }
        assertFailsWith<IllegalArgumentException> { knuthDivide4by4(u, UInt256(0uL, 1uL, 2uL, 3uL)) }
        assertFailsWith<IllegalArgumentException> { knuthDivide8by4(UInt256.ZERO, UInt256.ONE, UInt256(0uL, 1uL, 0uL, 0uL)) }
    }

    // The quotient of these wide divisions only fits in 256 bits when the high
    // half is below the divisor. Each case breaks that in another word.
    @Test fun knuthDivide8by2QuotientTooWide() {
        val lo = UInt256.ZERO
        for (hi in listOf(
            UInt256(1uL, 0uL, 0uL, 0uL),
            UInt256(0uL, 1uL, 0uL, 0uL),
            UInt256(0uL, 0uL, 6uL, 0uL),
            UInt256(0uL, 0uL, 5uL, 9uL),
        )) {
            assertFailsWith<IllegalArgumentException>("hi = $hi") { knuthDivide8by2(lo, hi, 9uL, 5uL) }
        }
    }

    @Test fun knuthDivide8by3QuotientTooWide() {
        val lo = UInt256.ZERO
        for (hi in listOf(
            UInt256(1uL, 0uL, 0uL, 0uL),
            UInt256(0uL, 6uL, 0uL, 0uL),
            UInt256(0uL, 5uL, 8uL, 0uL),
            UInt256(0uL, 5uL, 7uL, 9uL),
        )) {
            assertFailsWith<IllegalArgumentException>("hi = $hi") { knuthDivide8by3(lo, hi, 9uL, 7uL, 5uL) }
        }
    }

    @Test fun divRem512by256Guards() {
        val lo = UInt256.ZERO
        assertFailsWith<IllegalArgumentException> { divRem512by256(UInt256.ONE, lo, UInt256.ZERO) }
        val d = UInt256(0uL, 0uL, 0uL, 7uL)
        for (hi in listOf(
            UInt256(1uL, 0uL, 0uL, 0uL),
            UInt256(0uL, 1uL, 0uL, 0uL),
            UInt256(0uL, 0uL, 1uL, 0uL),
            UInt256(0uL, 0uL, 0uL, 7uL),
        )) {
            assertFailsWith<IllegalArgumentException>("hi = $hi") { divRem512by256(hi, lo, d) }
        }
    }

    @Test fun divRem512by256HighHalfEqualToDivisor() {
        for (d in listOf(
            UInt256(1uL, 0uL, 0uL, 0uL),
            UInt256(0uL, 1uL, 0uL, 0uL),
            UInt256(0uL, 0uL, 1uL, 0uL),
        )) {
            assertFailsWith<IllegalArgumentException>("d = $d") { divRem512by256(d, UInt256.ZERO, d) }
        }
    }

    // In fixed point with 252 fraction bits, 2^255 is 8, and 8 + 8 overflows.
    @Test fun binaryHornerPolyOverflow() {
        val eight = UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, 0uL)
        val one = UInt256(0x1000_0000_0000_0000uL, 0uL, 0uL, 0uL)
        assertFailsWith<IllegalArgumentException> { binaryHornerPoly(one, arrayOf(eight, eight)) }
    }
}
