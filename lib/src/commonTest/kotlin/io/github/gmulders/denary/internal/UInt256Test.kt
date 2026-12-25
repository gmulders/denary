@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.gmulders.denary.internal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UInt256Test {

    private val M = ULong.MAX_VALUE

    @Test fun divExact10Multiple() {
        assertEquals(UInt256(0uL, 0uL, 0uL, 123uL), UInt256(0uL, 0uL, 0uL, 1230uL).divExact10())
    }

    @Test fun divExact10NotAMultiple() {
        assertNull(UInt256(0uL, 0uL, 0uL, 1234uL).divExact10())
    }

    @Test fun divExact10AcrossWords() {
        // 10^40 spans several words and is a multiple of ten.
        val p40 = multiplyUInt256ByPow10(UInt256.ONE, 40)
        val p39 = multiplyUInt256ByPow10(UInt256.ONE, 39)
        assertEquals(p39, p40.divExact10())
        assertNull((p40 + UInt256.ONE).divExact10())
    }

    @Test fun zeroIsZero() = assertTrue(UInt256.ZERO.isZero)
    @Test fun oneIsNotZero() = assertFalse(UInt256.ONE.isZero)

    @Test fun equality() {
        assertEquals(UInt256(0uL, 0uL, 0uL, 42uL), UInt256(0uL, 0uL, 0uL, 42uL))
        assertFalse(UInt256.ZERO == UInt256.ONE)
    }

    @Test fun toStringZero() = assertEquals("0", UInt256.ZERO.toDecimalString())
    @Test fun toStringOne() = assertEquals("1", UInt256.ONE.toDecimalString())
    @Test fun toStringSmall() = assertEquals("12345", UInt256(0uL, 0uL, 0uL, 12345uL).toDecimalString())

    @Test fun divRemScalarMatchesDivRem10() {
        val v = UInt256(0uL, 0uL, 0uL, 12345uL)
        var rem = 0uL
        val q = v.divRem10 { rem = it }
        assertEquals(v.divRemScalar(10uL), q to rem)
    }

    @Test fun divRemScalarBy7() {
        val v = UInt256(0uL, 0uL, 0uL, 100uL)
        val (q, r) = v.divRemScalar(7uL)
        assertEquals(UInt256(0uL, 0uL, 0uL, 14uL), q)
        assertEquals(2uL, r)
    }

    @Test fun divRemScalarLargeValue() {
        val v = multiplyUInt256ByPow10(UInt256.ONE, 50)
        val (q, r) = v.divRemScalar(3uL)
        assertEquals(1uL, r)
        val reconstructed = multiplyUInt256BySmall(q, 3uL) + UInt256.ONE
        assertEquals(v, reconstructed)
    }

    @Test fun divRemUInt256Simple() {
        val a = UInt256(0uL, 0uL, 0uL, 100uL)
        val b = UInt256(0uL, 0uL, 0uL, 7uL)
        val (q, rem) = a.divRem(b)
        assertEquals(UInt256(0uL, 0uL, 0uL, 14uL), q)
        assertEquals(UInt256(0uL, 0uL, 0uL, 2uL), rem)
    }

    @Test fun divRemUInt256DividendLessThanDivisor() {
        val a = UInt256(0uL, 0uL, 0uL, 5uL)
        val b = UInt256(0uL, 0uL, 0uL, 100uL)
        val (q, rem) = a.divRem(b)
        assertEquals(UInt256.ZERO, q)
        assertEquals(a, rem)
    }

    @Test fun divRemUInt256Equal() {
        val a = UInt256(0uL, 0uL, 0uL, 42uL)
        val (q, rem) = a.divRem(a)
        assertEquals(UInt256.ONE, q)
        assertEquals(UInt256.ZERO, rem)
    }

    @Test fun divRemUInt256Large() {
        val a = multiplyUInt256ByPow10(UInt256.ONE, 50)
        val b = multiplyUInt256ByPow10(UInt256.ONE, 25)
        val (q, rem) = a.divRem(b)
        assertEquals(b, q)
        assertEquals(UInt256.ZERO, rem)
    }

    @Test fun divRemUInt256Reconstruction() {
        val a = uint256FromDecimalString("123456789012345678901234567890")
        val b = uint256FromDecimalString("9876543210")
        val (q, rem) = a.divRem(b)
        val (productHi, productLo) = mul256x256Full(q, b)
        assertTrue(productHi.isZero)
        assertEquals(a, productLo + rem)
    }

    @Test fun divPow10Zero() {
        val v = UInt256(0uL, 0uL, 0uL, 12345uL)
        assertEquals(v, v.divPow10(0))
    }

    @Test fun divPow10Small() {
        val v = UInt256(0uL, 0uL, 0uL, 12345uL)
        assertEquals(UInt256(0uL, 0uL, 0uL, 12uL), v.divPow10(3))
    }

    @Test fun divPow10RoundTrip() {
        val v = UInt256.ONE
        val scaled = multiplyUInt256ByPow10(v, 50)
        assertEquals(v, scaled.divPow10(50))
    }

    @Test fun toUInt128Low() {
        val v = UInt256(99uL, 88uL, 77uL, 66uL)
        assertEquals(UInt128(77uL, 66uL), v.toUInt128())
    }

    @Test fun mulFullByZero() {
        val a = UInt256(0uL, 0uL, 0uL, 42uL)
        val (hi, lo) = mul256x256Full(a, UInt256.ZERO)
        assertTrue(hi.isZero)
        assertTrue(lo.isZero)
    }

    @Test fun mulFullByOne() {
        val a = UInt256(1uL, 2uL, 3uL, 4uL)
        val (hi, lo) = mul256x256Full(a, UInt256.ONE)
        assertTrue(hi.isZero)
        assertEquals(a, lo)
    }

    @Test fun mulFullSmallProduct() {
        val a = UInt256(0uL, 0uL, 0uL, 12345uL)
        val b = UInt256(0uL, 0uL, 0uL, 67890uL)
        val (hi, lo) = mul256x256Full(a, b)
        assertTrue(hi.isZero)
        assertEquals(UInt256(0uL, 0uL, 0uL, 12345uL * 67890uL), lo)
    }

    @Test fun mulFullMatchesMultiply256() {
        val a128 = UInt128(0x1234_5678_9ABC_DEF0uL, 0xFEDC_BA98_7654_3210uL)
        val b128 = UInt128(0xAAAA_BBBB_CCCC_DDDDuL, 0x1111_2222_3333_4444uL)
        val expected = multiply256(a128, b128)
        val (hi, lo) = mul256x256Full(a128.toUInt256(), b128.toUInt256())
        assertTrue(hi.isZero)
        assertEquals(expected, lo)
    }

    @Test fun mulFullOverflows256() {
        // 2^128 squared is 2^256, the smallest value that needs the high half.
        val pow128 = UInt256(0uL, 1uL, 0uL, 0uL)
        val (hi, lo) = mul256x256Full(pow128, pow128)
        assertTrue(lo.isZero)
        assertEquals(UInt256(0uL, 0uL, 0uL, 1uL), hi)
    }

    @Test fun mulFullLargeProduct() {
        val a = multiplyUInt256ByPow10(UInt256.ONE, 50)
        val b = multiplyUInt256ByPow10(UInt256.ONE, 50)
        val (hi, lo) = mul256x256Full(a, b)
        // 10^100 needs more than 256 bits.
        assertFalse(hi.isZero)
        // Dividing it by 10^50 gives 10^50 back.
        val result = mulDivPow10(a, b, 50)
        assertEquals(b, result)
    }

    @Test fun mulFullCommutative() {
        val a = uint256FromDecimalString("123456789012345678901234567890")
        val b = uint256FromDecimalString("987654321098765432109876543210")
        val (hiAB, loAB) = mul256x256Full(a, b)
        val (hiBA, loBA) = mul256x256Full(b, a)
        assertEquals(hiAB, hiBA)
        assertEquals(loAB, loBA)
    }

    // Dividing 10^100 by only 10^10 leaves 10^90, which doesn't fit the 256
    // bits that come back, so both functions refuse.
    @Test fun divRem512byPow10RefusesAQuotientThatWouldNotFit() {
        val pow50 = multiplyUInt256ByPow10(UInt256.ONE, 50)
        val (hi, lo) = mul256x256Full(pow50, pow50)
        assertFailsWith<IllegalArgumentException> { divRem512byPow10(hi, lo, 10) }
        assertFailsWith<IllegalArgumentException> { mulDivPow10(pow50, pow50, 10) }
    }

    @Test fun divRem512byPow10KeepsAQuotientThatFits() {
        val pow50 = multiplyUInt256ByPow10(UInt256.ONE, 50)
        val (hi, lo) = mul256x256Full(pow50, pow50)
        assertEquals(multiplyUInt256ByPow10(UInt256.ONE, 40), divRem512byPow10(hi, lo, 60))
    }

    @Test fun mulDivPow10Identity() {
        val a = uint256FromDecimalString("12345678901234567890")
        val pow50 = multiplyUInt256ByPow10(UInt256.ONE, 50)
        val result = mulDivPow10(a, pow50, 50)
        assertEquals(a, result)
    }

    // 1 times 0.5, in fixed point with 50 decimals.
    @Test fun mulDivPow10TaylorStep() {
        val scale = 50
        val term = multiplyUInt256ByPow10(UInt256.ONE, scale)
        val rScaled = multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, 5uL), scale - 1)
        val result = mulDivPow10(term, rScaled, scale)
        assertEquals(rScaled, result)
    }

    @Test fun parseZero() = assertEquals(UInt256.ZERO, uint256FromDecimalString("0"))
    @Test fun parseOne() = assertEquals(UInt256.ONE, uint256FromDecimalString("1"))
    @Test fun parseSmall() = assertEquals(UInt256(0uL, 0uL, 0uL, 12345uL), uint256FromDecimalString("12345"))

    @Test fun parseRoundTrip() {
        val s = "99999999999999999999999999999999999999999999999999"  // 50 nines
        val v = uint256FromDecimalString(s)
        assertEquals(s, v.toDecimalString())
    }

    @Test fun toStringPadsInteriorZeroChunks() {
        // toDecimalString peels off 19 digits at a time. These values land
        // exactly on the chunk boundaries with all-zero low chunks, so they
        // catch any missing zero-padding between chunks.
        for (s in listOf(
            "10000000000000000000",                                       // 10^19, two chunks
            "10000000000000000000000000000000000000",                     // 10^38, three chunks
            "10000000000000000000000000000000000000000000000000000000000", // 10^57, four chunks
            "10000000000000000005",                                       // low chunk is just "5"
        )) {
            assertEquals(s, uint256FromDecimalString(s).toDecimalString())
        }
    }

    @Test fun parseLn10Scaled() {
        // ln(10) * 10^50, a large multi-word value.
        val s = "230258509299404568401799145468436420760110148862877"
        val v = uint256FromDecimalString(s)
        assertEquals(s, v.toDecimalString())
    }

    @Test fun parseMaxFitting() {
        // 2^256 - 1
        val maxStr = "115792089237316195423570985008687907853269984665640564039457584007913129639935"
        val v = uint256FromDecimalString(maxStr)
        assertEquals(maxStr, v.toDecimalString())
    }

    @Test fun decimalDigitsZero() = assertEquals(1, UInt256.ZERO.decimalDigits())
    @Test fun decimalDigitsOne() = assertEquals(1, UInt256.ONE.decimalDigits())
    @Test fun decimalDigits50() {
        val v = multiplyUInt256ByPow10(UInt256.ONE, 49) // 10^49 = 50 digits
        assertEquals(50, v.decimalDigits())
    }

    @Test fun divRemScalarRoundTrip() {
        val s = "1234567890123456789012345678901234"
        val u256 = uint256FromDecimalString(s)
        val (q, r) = u256.divRemScalar(7uL)
        val reconstructed = multiplyUInt256BySmall(q, 7uL) + UInt256(0uL, 0uL, 0uL, r)
        assertEquals(u256, reconstructed)
    }

    @Test fun mulDivPow10LnIdentity() {
        val ln10 = uint256FromDecimalString("230258509299404568401799145468436420760110148862877")
        val invLn10 = uint256FromDecimalString("43429448190325182765112891891660508229439700580367")
        // The product comes out just above 1, so rounded down it is exactly 1.
        assertEquals(multiplyUInt256ByPow10(UInt256.ONE, 50), mulDivPow10(ln10, invLn10, 50))
    }

    @Test fun equalsNonUInt256() = assertFalse(UInt256.ONE.equals("not a UInt256"))

    @Test fun hashCodeConsistent() {
        val a = UInt256(1uL, 2uL, 3uL, 4uL)
        val b = UInt256(1uL, 2uL, 3uL, 4uL)
        assertEquals(a.hashCode(), b.hashCode())
    }

    // The borrow out of w0 meets MAX in w1, so it runs on through every word.
    @Test fun minusBorrowW1MaxValue() {
        assertEquals(UInt256(M, M, 0uL, M), UInt256.ZERO - UInt256(0uL, 0uL, M, 1uL))
    }

    // Equal w1 values cancel without borrow, even when both are MAX.
    @Test fun minusW1MaxNoBorrow() {
        assertEquals(UInt256.ONE, UInt256(0uL, 0uL, M, 1uL) - UInt256(0uL, 0uL, M, 0uL))
    }

    @Test fun minusW2MaxNoBorrow() {
        assertEquals(UInt256.ZERO, UInt256(0uL, M, 0uL, 0uL) - UInt256(0uL, M, 0uL, 0uL))
    }

    // w0 of a is smaller than w0 of b, so it borrows from w1.
    @Test fun minusSimpleBorrow() {
        assertEquals(UInt256(M, M, M - 5uL, M), UInt256(0uL, 0uL, 5uL, 0uL) - UInt256(0uL, 0uL, 10uL, 1uL))
    }

    // The same as minusBorrowW1MaxValue, with MAX in w2 as well.
    @Test fun minusBorrowW2MaxValue() {
        assertEquals(UInt256(M, 0uL, 0uL, M), UInt256.ZERO - UInt256(0uL, M, M, 1uL))
    }

    @Test fun divRemEqualValues() {
        val v = UInt256(0uL, 0uL, 42uL, 99uL)
        val (q, r) = v.divRem(v)
        assertEquals(UInt256.ONE, q)
        assertEquals(UInt256.ZERO, r)
    }

    // 2^128 divided by a two-word divisor, 2^64.
    @Test fun divRemMultiWordDivisor() {
        val (q, r) = UInt256(0uL, 1uL, 0uL, 0uL).divRem(UInt256(0uL, 0uL, 1uL, 0uL))
        assertEquals(UInt256(0uL, 0uL, 1uL, 0uL), q)
        assertEquals(UInt256.ZERO, r)
    }

    @Test fun shlBy128() {
        val v = UInt256(0uL, 0uL, 0uL, 1uL)
        val result = shlUInt256(v, 128)
        assertEquals(UInt256(0uL, 1uL, 0uL, 0uL), result)
    }

    @Test fun shlBy192() {
        val v = UInt256(0uL, 0uL, 0uL, 1uL)
        val result = shlUInt256(v, 192)
        assertEquals(UInt256(1uL, 0uL, 0uL, 0uL), result)
    }

    @Test fun shlBy200() {
        val v = UInt256(0uL, 0uL, 0uL, 1uL)
        val result = shlUInt256(v, 200)
        assertEquals(UInt256(1uL shl 8, 0uL, 0uL, 0uL), result)
    }

    @Test fun shlBy256() {
        assertEquals(UInt256.ZERO, shlUInt256(UInt256.ONE, 256))
    }

    @Test fun shrBy128() {
        val v = UInt256(0uL, 1uL, 0uL, 0uL)
        val result = shrUInt256(v, 128)
        assertEquals(UInt256(0uL, 0uL, 0uL, 1uL), result)
    }

    @Test fun shrBy192() {
        val v = UInt256(1uL, 0uL, 0uL, 0uL)
        val result = shrUInt256(v, 192)
        assertEquals(UInt256(0uL, 0uL, 0uL, 1uL), result)
    }

    @Test fun shrBy200() {
        val v = UInt256(1uL shl 8, 0uL, 0uL, 0uL)
        val result = shrUInt256(v, 200)
        assertEquals(UInt256(0uL, 0uL, 0uL, 1uL), result)
    }

    @Test fun shlByZero() = assertEquals(UInt256.ONE, shlUInt256(UInt256.ONE, 0))
    @Test fun shrByZero() = assertEquals(UInt256.ONE, shrUInt256(UInt256.ONE, 0))

    @Test fun shlBy64Exact() {
        val v = UInt256(0uL, 0uL, 0uL, 1uL)
        assertEquals(UInt256(0uL, 0uL, 1uL, 0uL), shlUInt256(v, 64))
    }

    @Test fun shrBy64Exact() {
        val v = UInt256(0uL, 0uL, 1uL, 0uL)
        assertEquals(UInt256(0uL, 0uL, 0uL, 1uL), shrUInt256(v, 64))
    }

    @Test fun shrBy256() {
        assertEquals(UInt256.ZERO, shrUInt256(UInt256.ONE, 256))
    }

    @Test fun bitLengthW0() {
        assertEquals(1, UInt256.ONE.bitLength())
    }

    @Test fun bitLengthW1() {
        assertEquals(65, UInt256(0uL, 0uL, 1uL, 0uL).bitLength())
    }

    @Test fun bitLengthZero() {
        assertEquals(0, UInt256.ZERO.bitLength())
    }

    // (2^128 - 1)^2 = 2^256 - 2^129 + 1, which still fits the low half.
    @Test fun multiply256Carries() {
        val large = UInt256(0uL, 0uL, M, M)
        val (hi, lo) = mul256x256Full(large, large)
        assertEquals(UInt256.ZERO, hi)
        assertEquals(UInt256(M, M - 1uL, 0uL, 1uL), lo)
    }

    // (2^128 - 1)(2^64 - 1) = 2^192 - 2^128 - 2^64 + 1
    @Test fun multiplyBySmallCarry() {
        assertEquals(UInt256(0uL, M - 1uL, M, 1uL), multiplyUInt256BySmall(UInt256(0uL, 0uL, M, M), M))
    }

    @Test fun divRem4WordDivisor() {
        val dividend = UInt256(2uL, 0uL, 0uL, 0uL)
        val divisor = UInt256(1uL, 0uL, 0uL, 0uL)
        val (q, r) = dividend.divRem(divisor)
        assertEquals(UInt256(0uL, 0uL, 0uL, 2uL), q)
        assertEquals(UInt256.ZERO, r)
    }

    @Test fun divRem3WordDivisor() {
        val dividend = UInt256(0uL, 2uL, 0uL, 0uL)
        val divisor = UInt256(0uL, 1uL, 0uL, 0uL)
        val (q, r) = dividend.divRem(divisor)
        assertEquals(UInt256(0uL, 0uL, 0uL, 2uL), q)
        assertEquals(UInt256.ZERO, r)
    }

    // The carry into w2 makes that word wrap to exactly zero.
    @Test fun multiplyBySmallCarryW2() {
        assertEquals(UInt256(1uL, 0uL, M - 2uL, 1uL), multiplyUInt256BySmall(UInt256(0uL, 1uL, 1uL, M), M))
    }

    // (2^256 - 1) * 2 = 2^257 - 2
    @Test fun multiply256AllMaxWords() {
        val (hi, lo) = mul256x256Full(UInt256(M, M, M, M), UInt256(0uL, 0uL, 0uL, 2uL))
        assertEquals(UInt256(0uL, 0uL, 0uL, 1uL), hi)
        assertEquals(UInt256(M, M, M, M - 1uL), lo)
    }

    // (2^128 - 1)^2 = 2^256 - 2^129 + 1
    @Test fun multiply256UInt128MaxSquared() {
        val max = UInt128(M, M)
        assertEquals(UInt256(M, M - 1uL, 0uL, 1uL), multiply256(max, max))
    }

    // Both a.hi * b.lo and a.lo * b.hi are large enough to overflow w1.
    @Test fun multiply256UInt128CrossCarries() {
        assertEquals(UInt256(1uL, M - 1uL, M - 1uL, 1uL), multiply256(UInt128(M, M), UInt128(1uL, M)))
    }

    // The cross terms of the product overflow w1 into w2.
    @Test fun multiply256W1Overflow() {
        assertEquals(UInt256(0uL, M - 1uL, 0uL, 1uL), multiply256(UInt128(0uL, M), UInt128(M - 1uL, M)))
    }

    // Near-MAX values in both operands carry in every word.
    @Test fun multiply256AllCarries() {
        assertEquals(UInt256(M - 1uL, M - 2uL, 2uL, 2uL), multiply256(UInt128(M, M - 1uL), UInt128(M - 1uL, M)))
    }

    // The terms of the product overflow w2.
    @Test fun multiply256W2LoOverflow() {
        assertEquals(UInt256(M, 0uL, 0uL, M), multiply256(UInt128(M, M), UInt128(M, 1uL)))
    }

    // The partial products overflow w1.
    @Test fun multiply256CarryW1() {
        val (hi, lo) = mul256x256Full(UInt256(0uL, 0uL, 0uL, M), UInt256(0uL, 0uL, 1uL, M))
        assertEquals(UInt256.ZERO, hi)
        assertEquals(UInt256(0uL, 1uL, M - 2uL, 1uL), lo)
    }

    // The partial products overflow w2.
    @Test fun multiply256CarryW2() {
        val (hi, lo) = mul256x256Full(UInt256(0uL, 0uL, M, M), UInt256(0uL, 0uL, 1uL, M))
        assertEquals(UInt256.ZERO, hi)
        assertEquals(UInt256(1uL, M - 1uL, M - 1uL, 1uL), lo)
    }

    // The carries run through all words and into the high half.
    @Test fun multiply256FullCarryChain() {
        val (hi, lo) = mul256x256Full(UInt256(1uL, M, M, M), UInt256(0uL, 0uL, 0uL, M))
        assertEquals(UInt256(0uL, 0uL, 0uL, 1uL), hi)
        assertEquals(UInt256(M - 2uL, M, M, 1uL), lo)
    }

    @Test fun decimalDigitsAtBoundary() {
        val tenPow10 = multiplyUInt256ByPow10(UInt256.ONE, 10)
        assertEquals(11, tenPow10.decimalDigits())
        assertEquals(10, (tenPow10 - UInt256.ONE).decimalDigits())
    }

    @Test fun pow10MatchesMultiplyingOut() {
        // pow10UInt256 reads 10^0 to 10^77 from a table and hands any other n to
        // multiplyUInt256ByPow10, so this checks the table against that, edges
        // included.
        for (n in listOf(0, 1, 17, 18, 19, 36, 76, 77, 78, 100)) {
            assertEquals(
                multiplyUInt256ByPow10(UInt256.ONE, n),
                pow10UInt256(n),
                "n=$n",
            )
        }
    }
}
