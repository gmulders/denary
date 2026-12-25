package io.github.gmulders.denary.internal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class KnuthDivisionTest {

    private val M = ULong.MAX_VALUE
    private val H = 0x7FFF_FFFF_FFFF_FFFFuL

    private fun verify512(hi: UInt256, lo: UInt256, d: UInt256, q: UInt256, rem: UInt256) {
        val (cHi, cLo) = mul256x256Full(q, d)
        val (sHi, sLo) = add512(cHi, cLo, UInt256.ZERO, rem)
        assertEquals(hi, sHi, "hi mismatch"); assertEquals(lo, sLo, "lo mismatch")
        assertTrue(rem.compareTo(d) < 0, "remainder >= divisor")
    }

    private fun verify256(u: UInt256, d: UInt256, q: UInt256, r: UInt256) {
        val (pH, pL) = mul256x256Full(q, d)
        assertTrue(pH.isZero, "overflow"); assertEquals(u, pL + r)
        assertTrue(r.compareTo(d) < 0, "remainder >= divisor")
    }

    private fun rt512(d: UInt256, q: UInt256, rem: UInt256) {
        val (pH, pL) = mul256x256Full(q, d)
        val (hi, lo) = add512(pH, pL, UInt256.ZERO, rem)
        val (gQ, gR) = divRem512by256(hi, lo, d)
        assertEquals(q, gQ, "q mismatch"); assertEquals(rem, gR, "r mismatch")
    }

    private fun rt256(u: UInt256, d: UInt256) {
        val (q, r) = u.divRem(d); verify256(u, d, q, r)
    }

    private fun d8(lo: UInt256, hi: UInt256, d: UInt256) {
        val (q, r) = knuthDivide8by4(lo, hi, d); verify512(hi, lo, d, q, r)
    }

    private fun d512(hi: UInt256, lo: UInt256, d: UInt256) {
        val (q, r) = divRem512by256(hi, lo, d); verify512(hi, lo, d, q, r)
    }

    @Test fun d128_simple() { val (q, r) = knuthDivide2by1(0uL, 100uL, 7uL); assertEquals(14uL, q); assertEquals(2uL, r) }
    @Test fun d128_high() { val (q, r) = knuthDivide2by1(1uL, 0uL, 3uL); assertEquals(6148914691236517205uL, q); assertEquals(1uL, r) }
    @Test fun d128_large() { val d = (1uL shl 40) + 7uL; val (q, r) = knuthDivide2by1(0uL, M, d); assertEquals(M, q * d + r) }
    @Test fun d128_norm() { val d = 0x8000_0000_0000_0001uL; val (q, r) = knuthDivide2by1(1uL, 42uL, d); assertEquals(42uL, q * d + r); assertTrue(r < d) }

    @Test fun exact8by4() { val d = multiplyUInt256ByPow10(UInt256.ONE, 76); val (hi, lo) = mul256x256Full(d, UInt256(0uL,0uL,0uL,3uL)); val (q, r) = knuthDivide8by4(lo, hi, d); assertEquals(UInt256(0uL,0uL,0uL,3uL), q); assertEquals(UInt256.ZERO, r) }
    @Test fun basic4by2() { rt256(uint256FromDecimalString("123456789012345678901234567890123456"), UInt256(0uL, 0uL, 0xABCD_1234uL, 0x5678_9ABCuL)) }
    @Test fun basic4by3() { rt256(UInt256(1uL, 0uL, 0uL, 0uL), UInt256(0uL, 1uL, 0uL, 0uL)) }
    @Test fun basic4by4() { val d = uint256FromDecimalString("57896044618658097711785492504343953926634992332820282019728792003956564819967"); val (q, r) = knuthDivide4by4(d + d + UInt256.ONE, d); assertEquals(UInt256(0uL,0uL,0uL,2uL), q); assertEquals(UInt256.ONE, r) }

    // The division picks its method by the number of words in the divisor,
    // and divRem512by256 also checks for a zero high half. One case for each.
    @Test fun disp_hi0() { rt512(multiplyUInt256ByPow10(UInt256.ONE, 25), multiplyUInt256ByPow10(UInt256.ONE, 25), UInt256.ZERO) }
    @Test fun disp_n1() { d512(UInt256(0uL,0uL,0uL,1uL), UInt256(0uL,0uL,0uL,100uL), UInt256(0uL,0uL,0uL,7uL)) }
    @Test fun disp_n2() { d512(UInt256(0uL,0uL,0uL,1uL), multiplyUInt256ByPow10(UInt256.ONE,50), UInt256(0uL,0uL,0xABCDuL,0x5678uL)) }
    @Test fun disp_n3() { d512(UInt256(0uL,0uL,0uL,1uL), multiplyUInt256ByPow10(UInt256.ONE,50), UInt256(0uL,0x42uL,0xABCDuL,0x5678uL)) }
    @Test fun disp256_n1() { rt256(uint256FromDecimalString("123456789012345678901234567890"), UInt256(0uL,0uL,0uL,17uL)) }
    @Test fun disp256_n2() { rt256(uint256FromDecimalString("123456789012345678901234567890"), UInt256(0uL,0uL,0x42uL,0x1234uL)) }
    @Test fun disp256_n3() { rt256(uint256FromDecimalString("123456789012345678901234567890"), UInt256(0uL,0x42uL,0xABCDuL,0x1234uL)) }
    @Test fun disp256_n4() { rt256(uint256FromDecimalString("123456789012345678901234567890123456789012345678901234567890"), uint256FromDecimalString("99999999999999999999999999999999999999999999999")) }

    // After normalizing, (H, M, M, M) is MAX in every word but the lowest.
    // With a guess of 1 and small words in the remainder, the carry of the
    // multiply-subtract then wraps around in every word.
    private val dAllMax = UInt256(H, M, M, M)

    @Test fun covf_8by4_j0() { d8(UInt256.ZERO, UInt256(0uL,0uL,0uL,1uL), dAllMax) }
    @Test fun ovf_8by4_j3_all_max() { d512(UInt256(H, M, M, 0uL), UInt256.ZERO, dAllMax) }
    @Test fun covf_4by4() {
        rt256(dAllMax + dAllMax - UInt256.ONE, dAllMax) // guess 2
        rt256(dAllMax + UInt256.ONE, dAllMax) // guess 1
    }
    @Test fun covf_4by2() { rt256(UInt256(0uL, 1uL, 0uL, 0uL), UInt256(0uL, 0uL, M, M)); rt256(UInt256(0uL, 0uL, H, M) + UInt256.ONE, UInt256(0uL, 0uL, H, M)) }
    @Test fun covf_4by2_j2_sum_wrap() { rt256(UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, 0uL), UInt256(0uL, 0uL, H, M)) }
    @Test fun covf_4by3() { rt256(UInt256(1uL, 0uL, 0uL, 0uL), UInt256(0uL, M, M, M)); rt256(UInt256(0uL, H, M, M) + UInt256.ONE, UInt256(0uL, H, M, M)) }
    @Test fun covf_4by3_j1() { rt256(UInt256(H, 0uL, 0uL, 0uL), UInt256(0uL, H, M, M)); rt256(UInt256(H, M, M - 2uL, 0uL), UInt256(0uL, H, M, M)) }
    @Test fun covf_8by2() { d512(UInt256(0uL,0uL,0uL,1uL), UInt256.ZERO, UInt256(0uL,0uL,M,M)) }
    @Test fun covf_8by3() { d512(UInt256(0uL,0uL,0uL,1uL), UInt256.ZERO, UInt256(0uL,M,M,M)) }

    // A guess that is one too high, so the divisor is added back. The divisor
    // has a top word, then 0, then MAX, and the dividend repeats that top word
    // with zeros below it. A two-word divisor never adds back, because there
    // refineQhat checks the guess against the whole divisor, so ab_4by2 only
    // checks that the guess comes out right.
    private val abd4 = UInt256(0x8000_0000_0000_0000uL, 0uL, M, M)

    @Test fun ab_8by4_j0() { val lo = UInt256(0uL, 1uL, M, M-2uL); val (q,_) = knuthDivide8by4(lo, UInt256(0uL,0uL,0uL,1uL), abd4); assertEquals(UInt256.ONE, q) }
    @Test fun ab_8by4_j1() { d8(UInt256.ZERO, UInt256(0uL, 0uL, 0uL, abd4.w3), abd4) }
    @Test fun ab_8by4_j2() { d8(UInt256.ZERO, UInt256(0uL, 0uL, abd4.w3, 0uL), abd4) }
    @Test fun ab_8by4_j3() { d8(UInt256.ZERO, UInt256(0uL, abd4.w3, 0uL, 0uL), abd4) }
    @Test fun ovf_8by4_j3() { d8(UInt256.ZERO, UInt256(abd4.w3, 0uL, 0uL, 0uL), abd4) }
    // hi's top word equals the divisor's top word, with a full low half below it.
    @Test fun ovf_8by4_j3_all_max_full() { d512(UInt256(H, M, M, 0uL), UInt256(M, M, M, M), dAllMax) }

    @Test fun ab_4by4() { rt256(UInt256(0x4000_0000_0000_0000uL, 0uL, M, M).let { it + it - UInt256.ONE }, UInt256(0x4000_0000_0000_0000uL, 0uL, M, M)) }
    @Test fun ab_4by3() { val d = UInt256(0uL, 0x4000_0000_0000_0000uL, 0uL, M); rt256(d + d - UInt256.ONE, d) }
    @Test fun ab_4by2() { val d = UInt256(0uL, 0uL, 0x4000_0000_0000_0000uL, M); rt256(d + d - UInt256.ONE, d) }

    // For a two-word divisor, the top word of the remainder can equal the top
    // word of the divisor. The guess is then the largest word, and refineQhat
    // brings it down, unless the next remainder word plus the divisor's top
    // word doesn't fit in 64 bits.
    @Test fun ovf_4by2_v0_max() { rt256(UInt256(0x8000_0000_0000_0000uL, M-1uL, 0uL, 0uL), UInt256(0uL, 0uL, 0x8000_0000_0000_0000uL, M)) }
    @Test fun ovf_4by2_v0_large() { rt256(UInt256(0x8000_0000_0000_0000uL, 0xBFFF_FFFF_FFFF_FFFFuL, 0uL, 0uL), UInt256(0uL, 0uL, 0x8000_0000_0000_0000uL, 0xC000_0000_0000_0000uL)) }
    @Test fun ovf_4by2_v0_max_full() { rt256(UInt256(0x8000_0000_0000_0000uL, M-1uL, M, M), UInt256(0uL, 0uL, 0x8000_0000_0000_0000uL, M)) }
    // The sum fits, so refineQhat lowers the guess.
    @Test fun ovf_4by2_refine() { rt256(UInt256(0x8000_0000_0000_0000uL, 0uL, 1uL, 0uL), UInt256(0uL, 0uL, 0x8000_0000_0000_0000uL, M)) }
    // The same in the last step, j=0, where the sum fits.
    @Test fun ovf_4by2_j0() { rt256(UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, 0uL), UInt256(0uL, 0uL, 0x8000_0000_0000_0000uL, 0x8000_0000_0000_0001uL)) }
    // At j=0 again, but now the sum doesn't fit.
    @Test fun ovf_4by2_j0_rhat_ovf() { rt256(UInt256(0uL, 0x8000_0000_0000_0000uL, 0x8000_0000_0000_0000uL, 0uL), UInt256(0uL, 0uL, 0x8000_0000_0000_0000uL, M)) }
    @Test fun ovf_4by2_sweep() {
        for (dLow in listOf(0x8000_0000_0000_0000uL, 0xC000_0000_0000_0000uL, M)) {
            for (u2 in listOf(0uL, 1uL, dLow - 1uL))
                for (u10 in listOf(0uL, M))
                    rt256(UInt256(0x8000_0000_0000_0000uL, u2, u10, u10), UInt256(0uL, 0uL, 0x8000_0000_0000_0000uL, dLow))
        }
    }
    // The same for an eight-word dividend.
    @Test fun ovf_8by2_u3_large() { d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256(M-1uL,0uL,0uL,0uL), UInt256(0uL,0uL,0x8000_0000_0000_0000uL,M)) }
    @Test fun ovf_8by2_u3_large_full() { d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256(M-1uL,M,M,M), UInt256(0uL,0uL,0x8000_0000_0000_0000uL,M)) }
    @Test fun ovf_8by2_v0_c000() { d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256(0xBFFF_FFFF_FFFF_FFFFuL,0uL,0uL,0uL), UInt256(0uL,0uL,0x8000_0000_0000_0000uL,0xC000_0000_0000_0000uL)) }
    @Test fun ovf_8by2_cascade() { d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256(M-1uL,M-1uL,0uL,0uL), UInt256(0uL,0uL,0x8000_0000_0000_0000uL,M)) }
    @Test fun ovf_8by2_refine() { d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256(0uL,0uL,1uL,0uL), UInt256(0uL,0uL,0x8000_0000_0000_0000uL,M)) }
    @Test fun ovf_8by2_j1() { d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256(0uL,0uL,0uL,0uL), UInt256(0uL,0uL,0x8000_0000_0000_0000uL,0x8000_0000_0000_0001uL)) }
    // At j=0, where the sum doesn't fit.
    @Test fun ovf_8by2_j0_rhat_ovf() { d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256(0x8000_0000_0000_0000uL-3uL,0x8000_0000_0000_0000uL,0uL,0uL), UInt256(0uL,0uL,0x8000_0000_0000_0000uL,M)) }
    // At j=0, where the sum fits.
    @Test fun ovf_8by2_j0_refine() { d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256(0x8000_0000_0000_0000uL-3uL,0x8000_0000_0000_0000uL-1uL,2uL,0uL), UInt256(0uL,0uL,0x8000_0000_0000_0000uL,M)) }

    // Add-backs for a three-word divisor. hi must not be zero, or the division
    // takes the four-word path, and it must be below d.
    private val abd3 = UInt256(0uL, 0x8000_0000_0000_0000uL, 0uL, M)
    @Test fun ab_8by3_j0() { d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0001uL), UInt256.ZERO, abd3) }
    // At j=1, where the guess is 2 and too high.
    @Test fun ab_8by3_j1() { d512(UInt256(0uL,0uL,0uL,1uL), UInt256.ZERO, abd3) }
    @Test fun ab_8by3_j2() { d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256.ZERO, abd3) }
    @Test fun ab_8by3_j3() { d512(UInt256(0uL,0uL,0x8000_0000_0000_0000uL,0uL), UInt256.ZERO, abd3) }
    @Test fun ovf_8by3_j3() { d512(UInt256(0uL,0x8000_0000_0000_0000uL,0uL,0uL), UInt256.ZERO, abd3) }

    // The carry case for a three-word divisor: after normalizing, (0, H, M, M)
    // is MAX in every word but the lowest.
    private val dAllMax3 = UInt256(0uL, H, M, M)
    @Test fun covf_8by3_j0() { d512(UInt256(0uL,0uL,0uL,1uL), UInt256.ZERO, dAllMax3) }
    @Test fun covf_8by3_j1() { d512(UInt256(0uL,0uL,1uL,0uL), UInt256.ZERO, dAllMax3) }
    @Test fun covf_8by3_j2() { d512(UInt256(0uL,1uL,0uL,0uL), UInt256.ZERO, dAllMax3) }
    @Test fun covf_8by3_max() { d512(UInt256(0uL,0uL,0uL,1uL), UInt256(M,M,M,M), dAllMax3) }

    // Divisors whose top bit is already set, so normalizing shifts by zero.

    @Test fun s0_4by2() { rt256(UInt256(0uL,0uL,0x8000_0000_0000_0001uL,M) + UInt256.ONE, UInt256(0uL,0uL,0x8000_0000_0000_0001uL,M)) }
    @Test fun s0_4by3() { rt256(UInt256(0uL,0x8000_0000_0000_0001uL,M,M) + UInt256.ONE, UInt256(0uL,0x8000_0000_0000_0001uL,M,M)) }
    @Test fun s0_8by2() { d512(UInt256(0uL,0uL,0uL,1uL), UInt256(M,M,M,M), UInt256(0uL,0uL,0x8000_0000_0000_0001uL,M)) }
    @Test fun s0_8by3() { d512(UInt256(0uL,0uL,0uL,1uL), UInt256(M,M,M,M), UInt256(0uL,0x8000_0000_0000_0001uL,M,M)) }

    // The divisor's lowest word is MAX, so the add-back carries out of the
    // lowest word.
    @Test fun ab4_carry() {
        val d = UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, M)
        d8(UInt256.ZERO, UInt256(0uL, 0uL, 0uL, 1uL), d)
    }

    // A few divisor shapes against a few dividends, for each size.
    @Test fun param_8by4() {
        for (d in listOf(dAllMax, abd4, multiplyUInt256ByPow10(UInt256.ONE, 76)))
            for (hi in listOf(UInt256(0uL,0uL,0uL,1uL), UInt256(0uL, 0uL, 1uL, 0uL)))
                for (lo in listOf(UInt256.ZERO, UInt256(M,M,M,M)))
                    d8(lo, hi, d)
    }

    @Test fun param_4by() {
        for (d in listOf(UInt256(0uL,0uL,0uL,7uL), UInt256(0uL,0uL,M,M), UInt256(0uL,M,M,M),
                         UInt256(0x8000_0000_0000_0000uL,0uL,0uL,0uL), dAllMax))
            for (f in listOf(UInt256.ZERO, UInt256.ONE, UInt256(M,M,M,M))) {
                val u = d + f; if (u.compareTo(d) >= 0) rt256(u, d)
            }
    }

    @Test fun all_8by3() {
        // The carry case at each position
        d512(UInt256(0uL,0uL,0uL,1uL), UInt256.ZERO, dAllMax3)
        d512(UInt256(0uL,0uL,1uL,0uL), UInt256.ZERO, dAllMax3)
        d512(UInt256(0uL,1uL,0uL,0uL), UInt256.ZERO, dAllMax3)
        d512(UInt256(0uL,0uL,0uL,1uL), UInt256(M,M,M,M), dAllMax3)
        // A large hi for the top steps
        d512(UInt256(0uL,0uL,0uL,H), UInt256.ZERO, dAllMax3)
        d512(UInt256(0uL,0uL,H,0uL), UInt256.ZERO, dAllMax3)
        // Guess 1 with small words at j=0, so the carry wraps around
        rt512(dAllMax3, UInt256(0uL, 0uL, 2uL, 1uL), UInt256(0uL, 0uL, 0uL, 2uL))
    }

    @Test fun all_8by2() {
        val d2 = UInt256(0uL, 0uL, M, M)
        // The carry case at each position
        d512(UInt256(0uL,0uL,0uL,1uL), UInt256.ZERO, d2)
        d512(UInt256(0uL,0uL,1uL,0uL), UInt256.ZERO, d2)
        d512(UInt256(0uL,0uL,0uL,1uL), UInt256(M,M,M,M), d2)
        d512(UInt256(0uL,0uL,1uL,0uL), UInt256(M,M,M,M), d2)
        // A large hi for the top steps
        d512(UInt256(0uL,0uL,0uL,H), UInt256.ZERO, d2)
        d512(UInt256(0uL,0uL,H,0uL), UInt256.ZERO, d2)
        d512(UInt256(0uL,0uL,0uL,H), UInt256(M,M,M,M), d2)
        // (0, 0, H, M) needs a shift of one bit
        val d2b = UInt256(0uL, 0uL, H, M)
        d512(UInt256(0uL,0uL,0uL,1uL), UInt256.ZERO, d2b)
        d512(UInt256(0uL,0uL,0uL,H), UInt256.ZERO, d2b)
        d512(UInt256(0uL,0uL,0uL,H), UInt256(M,M,M,M), d2b)
    }

    @Test fun param_512by2and3() {
        for (d in listOf(UInt256(0uL,0uL,M,M), UInt256(0uL,0uL,0x8000_0000_0000_0000uL,M),
                         UInt256(0uL,M,M,M), UInt256(0uL,0x8000_0000_0000_0000uL,M,M),
                         UInt256(0uL,H,M,M)))
            for (q in listOf(1uL, 42uL)) {
                rt512(d, UInt256(0uL,0uL,0uL,q), UInt256.ZERO)
                rt512(d, UInt256(0uL,0uL,0uL,q), d - UInt256.ONE)
            }
    }

    // With a guess of 1, the subtraction borrows out of the lowest word into
    // word 1, which is 0.
    @Test fun cov_4by4_u1_borrow() {
        rt256(UInt256(0xC000_0000_0000_0000uL, 0uL, 0uL, 0uL),
              UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, M))
    }

    // An add-back where word 1 wraps without a carry coming in.
    @Test fun cov_ab4_s_lt_v1() {
        rt256(UInt256(0x8000_0000_0000_0000uL, 1uL, 0uL, 0uL),
              UInt256(0x4000_0000_0000_0000uL, 0uL, M, 0uL))
    }
    // An add-back where word 0 carries into word 1, and word 1 doesn't carry
    // further.
    @Test fun cov_ab4_path_c() {
        rt256(UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, 0uL),
              UInt256(0x4000_0000_0000_0000uL, 0uL, 0uL, M))
    }

    // An add-back with no carry in the lower words, where the top word wraps.
    // That last carry is dropped, because it cancels the borrow of the
    // subtraction.
    @Test fun cov_ab4_s_lt_v3() {
        val d = UInt256(0x4000_0000_0000_0000uL, 0uL, 0uL, 1uL)
        rt256(UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, 0uL), d)
    }
    // Two more add-backs for a four-word divisor, with other word patterns.
    @Test fun cov_ab4_mixed() {
        val d = UInt256(0x4000_0000_0000_0000uL, 0uL, M, 0uL)
        rt256(d + d - UInt256.ONE, d)
        val d2 = UInt256(0x4000_0000_0000_0000uL, 0uL, 0uL, M)
        rt256(d2 + d2 - UInt256.ONE, d2)
    }

    // An add-back where word 1 is MAX and gets a carry, so it wraps to exactly
    // v1. That is a carry too, which is why addBack4 checks s == v1.
    @Test fun cov_ab4_c1_s_eq_v1() {
        d8(UInt256(0uL, 0uL, M, 0uL),
           UInt256(0uL, 0uL, 0uL, 1uL), abd4)
    }
    // The carry case of cov_ab4_path_c, word 1 gets a carry and doesn't carry
    // further, but now in the eight-word division.
    @Test fun cov_ab4_c1_s_ne_v1() {
        d8(UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, 0uL),
           UInt256(0uL, 0uL, 0uL, 1uL),
           UInt256(0x8000_0000_0000_0000uL, 0uL, 0x8000_0000_0000_0000uL, M))
    }

    // The same carry case in the add-back for a three-word divisor.
    @Test fun cov_4by3_ab_branch4() {
        rt256(UInt256(M, M, M, 0uL), UInt256(0uL, 0x8000_0000_0000_0000uL, 0x8000_0000_0000_0000uL, M))
    }

    // Add-backs for a three-word divisor where the first guess is 2. With abd3
    // and a zero lo, word 1 gets a carry and doesn't carry further. In the other
    // cases word 1 wraps.
    @Test fun cov_8by3_ab_trial2() {
        d512(UInt256(0uL, 1uL, 0uL, 0uL), UInt256.ZERO, abd3)
        d512(UInt256(0uL, 1uL, 0uL, 0uL), UInt256(M, M, M, M), abd3)
        d512(UInt256(0uL, 1uL, 0uL, 0uL), UInt256(M, 0uL, 0uL, 0uL), abd3)
        val d3v1 = UInt256(0uL, 0x8000_0000_0000_0000uL, 0x4000_0000_0000_0000uL, M)
        d512(UInt256(0uL, 1uL, 0uL, 0x8000_0000_0000_0000uL), UInt256.ZERO, d3v1)
        d512(UInt256(0uL, 1uL, 0uL, 0x8000_0000_0000_0000uL), UInt256(M, M, M, M), d3v1)
    }

    // The largest-word guess in every step. hi is one below d and lo is MAX in
    // every word, so the quotient is MAX in every word.
    @Test fun cov_8by3_u3_ge_v2() {
        d512(abd3 - UInt256.ONE, UInt256(M, M, M, M), abd3)
    }

    // More add-backs for a three-word divisor. Each hi must be below d.
    @Test fun cov_8by3_ab_varied() {
        // j=1, with words in lo
        d512(UInt256(0uL,0uL,0uL,1uL), UInt256(0uL,0uL,M,0uL), abd3)
        d512(UInt256(0uL,0uL,0uL,1uL), UInt256(0uL,0uL,0uL,M), abd3)
        d512(UInt256(0uL,0uL,0uL,2uL), UInt256.ZERO, abd3)
        // j=0, with words in lo
        d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256(M,M,M,M), abd3)
        // This divisor normalizes to a small lowest word, so word 0 of the
        // add-back doesn't carry.
        val d3c = UInt256(0uL, 0x4000_0000_0000_0000uL, 0uL, 1uL)
        d512(UInt256(0uL,0uL,0uL,1uL), UInt256.ZERO, d3c)
        d512(UInt256(0uL,0uL,0uL,2uL), UInt256.ZERO, d3c)
        d512(UInt256(0uL,0uL,0uL,0x8000_0000_0000_0000uL), UInt256.ZERO, d3c)
        d512(UInt256(0uL,0uL,0x8000_0000_0000_0000uL,0uL), UInt256.ZERO, d3c)
    }

    // Add-backs for a three-word divisor in the four-word division.
    @Test fun cov_4by3_ab_carry() {
        // A divisor that needs no shift
        val d3 = UInt256(0uL, 0x8000_0000_0000_0000uL, 0uL, M)
        rt256(UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, 0uL), d3)
        rt256(UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, M - 1uL), d3)
        rt256(UInt256(0x8000_0000_0000_0000uL, 0uL, 1uL, 0uL), d3)
        // This divisor normalizes to a small lowest word, so neither lower word
        // of the add-back carries, and the top word wraps.
        val d3c = UInt256(0uL, 0x4000_0000_0000_0000uL, 0uL, 1uL)
        rt256(UInt256(0x8000_0000_0000_0000uL, 0uL, 0uL, 0uL), d3c)
        // One more divisor, with a shift of one bit
        val d3b = UInt256(0uL, 0x4000_0000_0000_0000uL, 0uL, M)
        rt256(d3b + d3b - UInt256.ONE, d3b)
    }

    // In the eight-word division by a two-word divisor, the top word of the
    // remainder can equal the top word of the divisor at j=3, right after
    // normalizing. The guess is then the largest word.

    // A shift of one bit, with the word below the top words larger than v1.
    @Test fun ovf_8by2_j3_v0_gt_v1() {
        val d = UInt256(0uL, 0uL, 0x4000_0000_0000_0000uL, M)
        d512(UInt256(0uL, 0uL, 0x4000_0000_0000_0000uL, 0xC000_0000_0000_0001uL),
             UInt256.ZERO, d)
    }

    // hi just below d.
    @Test fun ovf_8by2_j3_hi_near_d() {
        val d = UInt256(0uL, 0uL, 0x4000_0000_0000_0000uL, M)
        d512(UInt256(0uL, 0uL, 0x4000_0000_0000_0000uL, M - 1uL),
             UInt256(M, M, M, M), d)
    }

    // No shift, so the top words are equal from the start.
    @Test fun ovf_8by2_j3_shift0() {
        d512(UInt256(0uL, 0uL, 0x8000_0000_0000_0001uL, 1uL),
             UInt256.ZERO,
             UInt256(0uL, 0uL, 0x8000_0000_0000_0001uL, 2uL))
    }
}
