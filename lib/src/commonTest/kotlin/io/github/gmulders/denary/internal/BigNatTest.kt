package io.github.gmulders.denary.internal

import kotlin.test.Test
import kotlin.test.assertEquals

class BigNatTest {

    private fun big(digits: String): LongArray =
        digits.reversed().chunked(9).map { it.reversed().toLong() }.toLongArray()

    // A zero limb left on top shows up as a leading 0, so this also catches a
    // result that wasn't trimmed.
    private fun text(a: LongArray): String =
        a.last().toString() + a.dropLast(1).reversed().joinToString("") { it.toString().padStart(9, '0') }

    private fun u256(digits: String): UInt256 =
        digits.fold(UInt256.ZERO) { acc, c -> multiplyUInt256BySmall(acc, 10uL) + UInt256(0uL, 0uL, 0uL, (c - '0').toULong()) }

    @Test fun ofSplitsAUInt256IntoLimbs() {
        assertEquals("0", text(BigNat.of(UInt256.ZERO)))
        assertEquals("999999999", text(BigNat.of(u256("999999999"))))
        assertEquals("1000000000", text(BigNat.of(u256("1000000000"))))
        val max = UInt256(ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE)
        assertEquals("115792089237316195423570985008687907853269984665640564039457584007913129639935", text(BigNat.of(max)))
    }

    @Test fun multiplyCarriesThroughEveryLimb() {
        val nines = big("999999999999999999999999999")
        assertEquals("999999999999999999999999998000000000000000000000000001", text(BigNat.multiply(nines, nines)))
    }

    @Test fun multiplySkipsAZeroLimb() {
        assertEquals("123456789000000000123456789", text(BigNat.multiply(big("1000000000000000001"), big("123456789"))))
    }

    @Test fun multiplyByZeroIsZero() {
        assertEquals("0", text(BigNat.multiply(big("123456789123456789"), BigNat.ZERO)))
    }

    @Test fun timesPow10() {
        assertEquals("123456789", text(BigNat.timesPow10(big("123456789"), 0)))
        assertEquals("9999999990", text(BigNat.timesPow10(big("999999999"), 1)))
        assertEquals("123000000000", text(BigNat.timesPow10(big("123"), 9)))
        assertEquals("1234567891230000000000000", text(BigNat.timesPow10(big("123456789123"), 13)))
        assertEquals("0", text(BigNat.timesPow10(BigNat.ZERO, 20)))
    }

    @Test fun divideBySmallRoundsDown() {
        assertEquals("142857142857142857", text(BigNat.divideBySmall(big("1000000000000000000"), 7L)))
        assertEquals("41152263041152263", text(BigNat.divideBySmall(big("123456789123456789"), 3L)))
    }

    // 3 * 10^20 holds twenty factors 2, and 3 * 5^20 is left without them.
    @Test fun divideOutDividesForAsLongAsItGoes() {
        val (rest, count) = BigNat.divideOut(big("3" + "0".repeat(20)), 2L)
        assertEquals("286102294921875", text(rest))
        assertEquals(20, count)

        val (inNines, nines) = BigNat.divideOut(big("3" + "0".repeat(20)), 512L)
        assertEquals("1144409179687500", text(inNines))
        assertEquals(2, nines)

        val (same, none) = BigNat.divideOut(big("123456789123456789"), 5L)
        assertEquals("123456789123456789", text(same))
        assertEquals(0, none)
    }

    @Test fun divideByAWideDivisor() {
        val d = u256("1000000000000000000000000000000000000000000000000000000000007")
        val (quotient, exact) = BigNat.divide(big("1" + "0".repeat(100)), d)
        assertEquals("9999999999999999999999999999999999999999", text(quotient))
        assertEquals(false, exact)

        val product = "10000000000000000000000000000000000000003000000000000000000070000000000000000000000000000000000000021"
        val (back, backExact) = BigNat.divide(big(product), d)
        assertEquals("10000000000000000000000000000000000000003", text(back))
        assertEquals(true, backExact)
    }

    // 10^68 - 1 is the largest divisor that divide takes.
    @Test fun divideByTheLargestDivisor() {
        val d = u256("9".repeat(68))
        val (quotient, exact) = BigNat.divide(big("1" + "0".repeat(150)), d)
        assertEquals("10000000000000000000000000000000000000000000000000000000000000000000100000000000000", text(quotient))
        assertEquals(false, exact)

        val (back, backExact) = BigNat.divide(big("12345678899999999999999999999999999999999999999999999999999999999999876543211"), d)
        assertEquals("123456789", text(back))
        assertEquals(true, backExact)
    }

    @Test fun divideByPow10RoundsDown() {
        assertEquals("999999999999999999999", text(BigNat.divideByPow10(big("999999999999999999999"), 0)))
        assertEquals("9999999999999999", text(BigNat.divideByPow10(big("999999999999999999999"), 5)))
        assertEquals("123456789", text(BigNat.divideByPow10(big("123456789123456789"), 9)))
        assertEquals("0", text(BigNat.divideByPow10(big("123456789123456789"), 18)))
        assertEquals("0", text(BigNat.divideByPow10(big("123456789123456789"), 30)))
    }

    @Test fun digits() {
        assertEquals(1, BigNat.digits(BigNat.ZERO))
        assertEquals(1, BigNat.digits(big("9")))
        assertEquals(2, BigNat.digits(big("10")))
        assertEquals(9, BigNat.digits(big("999999999")))
        assertEquals(10, BigNat.digits(big("1000000000")))
        assertEquals(77, BigNat.digits(big("1" + "0".repeat(76))))
    }

    @Test fun compare() {
        assertEquals(1, BigNat.compare(big("1000000000"), big("999999999")))
        assertEquals(-1, BigNat.compare(big("1000000001"), big("1000000002")))
        assertEquals(0, BigNat.compare(big("123456789123456789"), big("123456789123456789")))
    }

    @Test fun addCarriesIntoANewLimb() {
        assertEquals("1000000000000000000000000000", text(BigNat.add(big("999999999999999999999999999"), BigNat.ONE)))
        assertEquals("999999999000000123", text(BigNat.add(big("123"), big("999999999000000000"))))
        assertEquals("0", text(BigNat.add(BigNat.ZERO, BigNat.ZERO)))
    }

    @Test fun subtractBorrowsAcrossZeroLimbs() {
        assertEquals("999999999999999999999999999", text(BigNat.subtract(big("1000000000000000000000000000"), BigNat.ONE)))
        assertEquals("123456789000000000", text(BigNat.subtract(big("123456789123456789"), big("123456789"))))
        assertEquals("0", text(BigNat.subtract(big("123456789123456789"), big("123456789123456789"))))
    }

    // Eight limbs, 72 digits, fit in a UInt256, so a longer number loses its
    // lowest limbs.
    @Test fun leadingDigits() {
        val short = "123456789012345678901234567890"
        assertEquals(Triple(u256(short), 0, false), BigNat.leadingDigits(big(short)))

        val top = u256("1" + "0".repeat(71))
        assertEquals(Triple(top, 18, false), BigNat.leadingDigits(big("1" + "0".repeat(89))))
        assertEquals(Triple(top, 18, true), BigNat.leadingDigits(big("1" + "0".repeat(88) + "5")))
        assertEquals(Triple(top, 18, true), BigNat.leadingDigits(big("1" + "0".repeat(79) + "1" + "0".repeat(9))))
    }
}
