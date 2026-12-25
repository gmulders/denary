package io.github.gmulders.denary.internal

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.log.lnScaled
import kotlin.test.Test
import kotlin.test.assertTrue

class MathConstantsTest {

    // A reciprocal literal multiplied by the constant it inverts should land on
    // 10^152, give or take the rounding of both literals. A mistyped digit
    // anywhere in the first seventy-odd places throws the product off by far
    // more than that, so this is a cheap guard against a typo.
    private fun assertReciprocal(inverse: UInt256, value: UInt256, tolerance: UInt256) {
        val (hi, lo) = mul256x256Full(inverse, value)
        val diff = if (hi > ONE_EXTENDED_SQ_HI || (hi == ONE_EXTENDED_SQ_HI && lo >= ONE_EXTENDED_SQ_LO)) {
            sub512(hi, lo, ONE_EXTENDED_SQ_HI, ONE_EXTENDED_SQ_LO)
        } else {
            sub512(ONE_EXTENDED_SQ_HI, ONE_EXTENDED_SQ_LO, hi, lo)
        }
        assertTrue(diff.first.isZero && diff.second < tolerance, "product is off 10^152 by ${diff.first}:${diff.second}")
    }

    private fun sub512(aHi: UInt256, aLo: UInt256, bHi: UInt256, bLo: UInt256): Pair<UInt256, UInt256> {
        val lo = aLo - bLo
        val borrow = if (aLo < bLo) UInt256.ONE else UInt256.ZERO
        return Pair(aHi - bHi - borrow, lo)
    }

    @Test fun invLn10ExtendedInvertsLn10Extended() {
        // Both literals are correctly rounded, so the product is within
        // about 1.4 * 10^76 of 10^152.
        assertReciprocal(INV_LN10_EXTENDED, LN10_EXTENDED, multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, 2uL), 76))
    }

    @Test fun invLn2ExtendedInvertsLn2Extended() {
        assertReciprocal(INV_LN2_EXTENDED, LN2_EXTENDED, multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, 2uL), 76))
    }

    @Test fun ln2ExtendedAgreesWithTheLibrary() {
        // The pair above could in principle be consistent with each other and
        // still not be ln(2), so tie them to the library's own ln(2). That is
        // good to roughly 1e-75, which puts the product within 10^78 of 10^152.
        val (ln2, negative, scale) = lnScaled(Decimal128.fromInt(2))
        assertTrue(!negative && scale == EXTENDED_SCALE)
        assertReciprocal(INV_LN2_EXTENDED, ln2, multiplyUInt256ByPow10(UInt256.ONE, 78))
    }

    @Test fun lnSumScaleFitsTheWholeExponentRange() {
        // At the small end of the range |ln(x)| comes close to 6176 * ln(10).
        // With ln(f) added, that still has to fit a UInt256 at LN_SUM_SCALE.
        val (hi, lo) = mul256x256Full(LN10_EXTENDED, UInt256(0uL, 0uL, 0uL, 6177uL))
        val largest = divRem512byPow10(hi, lo, EXTENDED_SCALE - LN_SUM_SCALE)
        assertTrue(largest.bitLength() <= 253, "bit length ${largest.bitLength()}")
    }
}
