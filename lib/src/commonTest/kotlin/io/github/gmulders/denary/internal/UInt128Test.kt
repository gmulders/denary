package io.github.gmulders.denary.internal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UInt128Test {

    @Test fun zeroIsZero() = assertTrue(UInt128.ZERO.isZero)

    @Test fun bitLength() {
        assertEquals(0, UInt128.ZERO.bitLength())
        assertEquals(64, UInt128(0uL, ULong.MAX_VALUE).bitLength())
        assertEquals(65, UInt128(1uL, 0uL).bitLength())
    }

    @Test fun divExact10SingleWord() {
        assertEquals(UInt128.of(123uL), UInt128.of(1230uL).divExact10())
    }

    @Test fun divExact10NotAMultiple() {
        assertNull(UInt128.of(1234uL).divExact10())
    }

    @Test fun divExact10AcrossHighWord() {
        // 10^30 spills into the high word and is a multiple of ten.
        assertEquals(UInt128.POWERS_OF_TEN[29], UInt128.POWERS_OF_TEN[30].divExact10())
    }

    @Test fun divExact10AcrossHighWordNotAMultiple() {
        assertNull((UInt128.POWERS_OF_TEN[30] + UInt128.ONE).divExact10())
    }

    @Test fun divExact10Zero() {
        assertEquals(UInt128.ZERO, UInt128.ZERO.divExact10())
    }
    @Test fun oneIsNotZero() = assertFalse(UInt128.ONE.isZero)

    @Test fun addition() {
        assertEquals(UInt128.of(2uL), UInt128.ONE + UInt128.ONE)
    }

    @Test fun subtraction() {
        assertEquals(UInt128.of(9uL), UInt128.TEN - UInt128.ONE)
    }

    @Test fun multiplication() {
        assertEquals(UInt128.of(100uL), UInt128.TEN * UInt128.TEN)
    }

    @Test fun carryOnAdd() {
        val big = UInt128.of(ULong.MAX_VALUE)
        val result = big + UInt128.ONE
        assertEquals(1uL, result.high)
        assertEquals(0uL, result.low)
    }

    @Test fun divRem64() {
        val (q, r) = UInt128.of(17uL).divRem(5uL)
        assertEquals(UInt128.of(3uL), q)
        assertEquals(2uL, r)
    }

    @Test fun maxCoefficient() {
        val s = UInt128.MAX_COEFFICIENT.toDecimalString()
        assertEquals("9999999999999999999999999999999999", s)
        assertEquals(34, UInt128.MAX_COEFFICIENT.decimalDigits())
    }

    @Test fun tenPow34() {
        assertEquals(UInt128.TEN_POW_34, UInt128.MAX_COEFFICIENT + UInt128.ONE)
    }

    @Test fun powersOfTen() {
        assertEquals(UInt128.ONE, UInt128.POWERS_OF_TEN[0])
        assertEquals(UInt128.TEN, UInt128.POWERS_OF_TEN[1])
        assertEquals(UInt128.of(1_000_000_000_000_000_000uL), UInt128.POWERS_OF_TEN[18])
    }

    @Test fun shiftLeftCarry() {
        val r = UInt128.ONE shl 64
        assertEquals(1uL, r.high)
        assertEquals(0uL, r.low)
    }

    @Test fun shiftRoundTrip() {
        assertEquals(UInt128.TEN, (UInt128.TEN shl 30) shr 30)
    }

    @Test fun fromDecimalString() {
        assertEquals(
            UInt128.of(12345678901234567890uL),
            UInt128.fromDecimalString("12345678901234567890")
        )
    }

    @Test fun divRem128() {
        val bigNum = UInt128.fromDecimalString("100000000000000000000")  // 10^20
        val (q, r) = bigNum.divRem(UInt128.fromDecimalString("3"))
        assertEquals(UInt128.of(1uL), r)
        assertEquals(bigNum, q * UInt128.of(3uL) + UInt128.of(1uL))
    }

    @Test fun equalsNonUInt128() = assertFalse(UInt128.ONE.equals("not a UInt128"))

    @Test fun hashCodeConsistent() {
        val a = UInt128(42uL, 99uL)
        val b = UInt128(42uL, 99uL)
        assertEquals(a.hashCode(), b.hashCode())
    }

    @Test fun shlLargeShift() = assertEquals(UInt128.ZERO, UInt128.ONE shl 128)

    @Test fun shrZeroShift() = assertEquals(UInt128.ONE, UInt128.ONE shr 0)
    @Test fun shrLargeShift() = assertEquals(UInt128.ZERO, UInt128.ONE shr 128)
    @Test fun shrCrossWord() = assertEquals(UInt128(0uL, 1uL), UInt128(1uL, 0uL) shr 64)

    @Test fun divRemSmallerThanDivisor() {
        val small = UInt128(0uL, 5uL)
        val big = UInt128(0uL, 10uL)
        val (q, r) = small.divRem(big)
        assertEquals(UInt128.ZERO, q)
        assertEquals(small, r)
    }

    @Test fun toStringZero() = assertEquals("0", UInt128.ZERO.toString())
    @Test fun toStringOne() = assertEquals("1", UInt128.ONE.toString())

    // toDecimalString peels off 19 digits at a time, so the cases worth checking
    // are the chunk boundaries (around 10^19 and 10^38) and the zero-padding of
    // every chunk below the top one.
    @Test fun toStringChunkBoundary() {
        assertEquals("10000000000000000000", UInt128.POWERS_OF_TEN[19].toString())
        assertEquals("100000000000000000000", UInt128.POWERS_OF_TEN[20].toString())
    }

    @Test fun toStringPadsLowChunkWithLeadingZeros() {
        // 10^19 + 5: the low chunk is just 5 but must print as 19 digits.
        assertEquals("10000000000000000005", (UInt128.POWERS_OF_TEN[19] + UInt128.of(5uL)).toString())
    }

    @Test fun toStringThreeChunksWithInteriorZeros() {
        // 10^38 spans three chunks, and the lower two are all zeros.
        assertEquals(
            "100000000000000000000000000000000000000",
            UInt128.POWERS_OF_TEN[38].toString(),
        )
    }

    @Test fun toStringFullWidth() {
        // 2^128 - 1, the widest a UInt128 gets (39 digits, three chunks).
        assertEquals(
            "340282366920938463463374607431768211455",
            UInt128(ULong.MAX_VALUE, ULong.MAX_VALUE).toString(),
        )
    }

    @Test fun decimalDigitsOne() = assertEquals(1, UInt128.ONE.decimalDigits())
    @Test fun decimalDigitsZero() = assertEquals(1, UInt128.ZERO.decimalDigits())
    @Test fun decimalDigitsBoundary() {
        val tenPow9 = UInt128.POWERS_OF_TEN[9]
        assertEquals(10, tenPow9.decimalDigits())
        assertEquals(9, (tenPow9 - UInt128.ONE).decimalDigits())
    }
}