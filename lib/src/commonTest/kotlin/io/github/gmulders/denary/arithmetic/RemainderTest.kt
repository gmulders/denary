package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RemainderTest {

    @Test fun fmodDefaultArgs() {
        val result = fmod(Decimal128.parse("7"), Decimal128.parse("3"))
        assertEquals(Decimal128.ONE, result)
    }

    @Test fun fmodWithContext() {
        val result = fmod(Decimal128.parse("7"), Decimal128.parse("3"), Decimal128Context.DEFAULT)
        assertEquals(Decimal128.ONE, result)
    }

    @Test fun remainderNearDefaultArgs() {
        val result = remainder(Decimal128.parse("7"), Decimal128.parse("4"))
        assertEquals(Decimal128.NEGATIVE_ONE, result)
    }

    @Test fun remainderNearWithContext() {
        val result = remainder(Decimal128.parse("7"), Decimal128.parse("4"), Decimal128Context.DEFAULT)
        assertEquals(Decimal128.NEGATIVE_ONE, result)
    }

    @Test fun remainderNearFlipsSign() {
        // Nearest quotient of 7/4 is 2, so remainder = 7 - 2*4 = -1.
        val result = remainder(Decimal128.parse("7"), Decimal128.parse("4"))
        assertEquals(Decimal128.parse("-1"), result)
    }

    @Test fun remainderNearModularFlipsSign() {
        // 3E80 is too wide to line up with 7 in a UInt256, so the remainder is
        // worked out with modular arithmetic. (3 * 10^80) mod 7 = 6, more than
        // half of 7, so the nearest remainder is 6 - 7 = -1.
        val result = remainder(Decimal128.parse("3E80"), Decimal128.parse("7"))
        assertEquals(Decimal128.parse("-1"), result)
    }

    @Test fun fmodByOneIsZero() {
        // 1E80 takes the modular path, and a whole number divided by 1 leaves
        // nothing over.
        val result = fmod(Decimal128.parse("1E80"), Decimal128.ONE)
        assertTrue(result.isZero)
    }

    @Test fun remainderNearModularExactTieEvenQuotient() {
        // y is 2^45, and 10^44 mod 2^45 = 2^44, exactly half of y. So the
        // remainder is a tie, and with an even quotient it keeps the sign of x.
        val x = Decimal128.parse("1000000000000000000000000000000001E44")
        val y = Decimal128.parse("35184372088832")  // 2^45
        val result = remainder(x, y)
        assertEquals(Decimal128.parse("17592186044416"), result)  // 2^44
    }

    @Test fun remainderNearModularExactTieOddQuotient() {
        // The same tie, but here the quotient is odd, so the remainder takes the
        // other sign.
        val x = Decimal128.parse("1000000000000000000000000000000003E44")
        val y = Decimal128.parse("35184372088832")  // 2^45
        val result = remainder(x, y)
        assertEquals(Decimal128.parse("-17592186044416"), result)  // -2^44
    }

    // GDA reports an error when the quotient has more than 34 digits, but
    // IEEE 754-2019 doesn't. Here the quotients are 10^35, 10^40 and 10^70, and
    // the remainder is exactly 0.
    @Test fun remainderNearLargeQuotientNoError() {
        for (x in listOf("1E35", "1E40", "1E70")) {
            val status = Decimal128Status()
            val result = remainder(Decimal128.parse(x), Decimal128.ONE, Decimal128Context.DEFAULT, status)
            assertTrue(result.isZero, "remainder($x, 1) = $result")
            assertFalse(status.isRaised(Signal.INVALID_OPERATION), x)
        }
    }

    @Test fun remainderNear40DigitQuotient() {
        // The quotient 1E+40 / 7 has 40 digits, and the nearest remainder is -3.
        val result = remainder(Decimal128.parse("1E+40"), Decimal128.parse("7"))
        assertEquals(Decimal128.parse("-3"), result)
    }

    @Test fun remainderNear100DigitQuotient() {
        // 1E+100 is too wide to line up with 7 in a UInt256, so the remainder is
        // worked out with modular arithmetic. It is the same as for 1E+40.
        val result = remainder(Decimal128.parse("1E+100"), Decimal128.parse("7"))
        assertEquals(Decimal128.parse("-3"), result)
    }

    @Test fun fmodZeroAtEmaxNoClamped() {
        // Both operands have exponent 6111, so the zero remainder gets the
        // preferred exponent 6111, and nothing has to be clamped.
        val status = Decimal128Status()
        val result = fmod(Decimal128.parse("6E6111"), Decimal128.parse("3E6111"), Decimal128Context.DEFAULT, status)
        assertTrue(result.isZero)
        assertFalse(status.isRaised(Signal.CLAMPED))
    }

    @Test fun fmodAtEmaxNoTrailingZero() {
        val status = Decimal128Status()
        val result = fmod(Decimal128.parse("34E6111"), Decimal128.parse("11E6111"), Decimal128Context.DEFAULT, status)
        assertEquals("1E+6111", result.toString())
        assertFalse(status.isRaised(Signal.CLAMPED))
    }

    @Test fun remainderNearAtEmaxNoTrailingZeroFlipped() {
        val status = Decimal128Status()
        val result = remainder(Decimal128.parse("37E6111"), Decimal128.parse("21E6111"), Decimal128Context.DEFAULT, status)
        assertEquals("-5E+6111", result.toString())
        assertFalse(status.isRaised(Signal.CLAMPED))
    }

    @Test fun fmodAtEmaxTrailingZeroNoClamped() {
        // 32 mod 11 = 10, so the result is 10E+6111. Its trailing zero is part of
        // the value, not padding.
        val status = Decimal128Status()
        val result = fmod(Decimal128.parse("32E6111"), Decimal128.parse("11E6111"), Decimal128Context.DEFAULT, status)
        assertEquals("1.0E+6112", result.toString())
        assertFalse(status.isRaised(Signal.CLAMPED))
    }

    @Test fun remainderNearAtEmaxTrailingZeroNoClamped() {
        // 32 mod 21 = 11, more than half of 21, so the nearest remainder is
        // 11 - 21 = -10. Again the trailing zero is part of the value.
        val status = Decimal128Status()
        val result = remainder(Decimal128.parse("32E6111"), Decimal128.parse("21E6111"), Decimal128Context.DEFAULT, status)
        assertEquals("-1.0E+6112", result.toString())
        assertFalse(status.isRaised(Signal.CLAMPED))
    }

    @Test fun fmodPreClampedOperandsNoClamped() {
        // Parsing clamps both operands to exponent 6111. The zero remainder then
        // gets exponent 6111, so fmod itself raises no CLAMPED.
        val status = Decimal128Status()
        val result = fmod(Decimal128.parse("1E+6144"), Decimal128.parse("1E+6143"), Decimal128Context.DEFAULT, status)
        assertTrue(result.isZero)
        assertFalse(status.isRaised(Signal.CLAMPED))
    }

    @Test fun modpow10BaseExceedsModulus() {
        // The remainder is worked out modulo 2 * 3 = 6, which is smaller than 10,
        // so modpow10 reduces the base first.
        val result = fmod(Decimal128.parse("1E80"), Decimal128.parse("3"))
        assertEquals(Decimal128.ONE, result)
    }

    @Test fun fmodQuotient40Digits() {
        // The quotient 1E+40 / 7 has 40 digits, but fmod doesn't care how large
        // the quotient is.
        val result = fmod(Decimal128.parse("1E+40"), Decimal128.parse("7"))
        assertEquals(Decimal128.parse("4"), result)
    }

    @Test fun fmodQuotient70Digits() {
        // The quotient has 70 digits. Lined up with 3, 1E+70 still fits in a
        // UInt256, so this stays on the aligned path.
        val result = fmod(Decimal128.parse("1E+70"), Decimal128.parse("3"))
        assertEquals(Decimal128.parse("1"), result)
    }
}
