package io.github.gmulders.denary.power

import io.github.gmulders.denary.internal.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SqrtExtendedTest {

    private fun assertIsFloorRoot(hi: UInt256, lo: UInt256, root: UInt256) {
        // root^2 <= n < (root + 1)^2, both products formed in 512 bits.
        val (sqHi, sqLo) = mul256x256Full(root, root)
        assertTrue(compare512(sqHi, sqLo, hi, lo) <= 0, "root too large")
        // root + 1 wraps to zero when the root is all ones, and then the
        // root is as large as a UInt256 gets, so there is nothing to check.
        val up = root + UInt256.ONE
        if (up.isZero) return
        val (upHi, upLo) = mul256x256Full(up, up)
        assertTrue(compare512(upHi, upLo, hi, lo) > 0, "root too small")
    }

    @Test fun exactSquareOfTenToThe76() {
        val (hi, lo) = mul256x256Full(ONE_EXTENDED, ONE_EXTENDED)
        assertEquals(ONE_EXTENDED, uint512Sqrt(hi, lo))
    }

    @Test fun floorRootAcrossTheRange() {
        // A handful of radicands from one word up to nearly 2^512.
        val samples = listOf(
            UInt256.ZERO to UInt256(0uL, 0uL, 0uL, 2uL),
            UInt256.ZERO to multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, 7uL), 70),
            UInt256(0uL, 0uL, 0uL, 1uL) to UInt256.ZERO,
            UInt256(0uL, 0uL, 0uL, 1uL) to UInt256(ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE),
            multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, 3uL), 60) to multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, 9uL), 50),
            UInt256(ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE) to
                UInt256(ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE),
        )
        for ((hi, lo) in samples) assertIsFloorRoot(hi, lo, uint512Sqrt(hi, lo))
    }

    // These are the numbers around (2^256 - 1)^2, where the root goes from
    // 2^256 - 2 to 2^256 - 1. For the second one, Newton's last division
    // would give 2^256.
    @Test fun floorRootNextToTheLargestRoot() {
        val allOnes = UInt256(ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE)
        val belowAllOnes = allOnes - UInt256.ONE
        val twoBelow = belowAllOnes - UInt256.ONE
        val samples = listOf(
            twoBelow to allOnes,
            belowAllOnes to UInt256.ZERO,
            belowAllOnes to UInt256.ONE,
            belowAllOnes to UInt256(0uL, 0uL, 0uL, 2uL),
            allOnes to UInt256.ZERO,
        )
        for ((hi, lo) in samples) assertIsFloorRoot(hi, lo, uint512Sqrt(hi, lo))
        assertEquals(belowAllOnes, uint512Sqrt(belowAllOnes, UInt256.ZERO))
        assertEquals(allOnes, uint512Sqrt(belowAllOnes, UInt256.ONE))
    }

    @Test fun agreesWithTheNarrowRootWhenTheHighHalfIsZero() {
        val n = multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, 123456789uL), 60)
        assertEquals(uint256Sqrt(n), uint512Sqrt(UInt256.ZERO, n))
    }

    @Test fun scaledRootCarriesSeventySixDigits() {
        // sqrt(2) = 1.41421356237309504880168872420969807856967187537694807317667973799...
        val (root, exp) = sqrtScaledExtended(UInt256(0uL, 0uL, 0uL, 2uL), 0)
        val digits = root.decimalDigits()
        assertTrue(digits in 75..77, "digits $digits")
        assertEquals(-(digits - 1), exp)
        val leading = root.divPow10(digits - 40).toString()
        assertEquals("1414213562373095048801688724209698078569", leading)
    }

    @Test fun scaledRootHandlesAnOddExponent() {
        // sqrt(5 * 10^-3) = 0.0707106781186547524400844362104849039284835937688474036588339868995...
        val (root, exp) = sqrtScaledExtended(UInt256(0uL, 0uL, 0uL, 5uL), -3)
        val digits = root.decimalDigits()
        val leading = root.divPow10(digits - 30).toString()
        assertEquals("707106781186547524400844362104", leading)
        assertEquals(-(digits + 1), exp)
    }
}
