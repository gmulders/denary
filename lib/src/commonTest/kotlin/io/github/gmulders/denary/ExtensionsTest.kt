package io.github.gmulders.denary

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExtensionConstructorsTest {

    @Test fun stringToDecimal128() =
        assertEquals("1.5", "1.5".toDecimal128().toString())

    @Test fun stringToDecimal128ThrowsOnInvalid() {
        assertFailsWith<NumberFormatException> { "12,5".toDecimal128() }
    }

    @Test fun stringToDecimal128AcceptsNaNLiteral() {
        assertTrue("NaN".toDecimal128().isNaN)
    }

    @Test fun stringToDecimal128OrNullParsesValid() =
        assertEquals("1.5", "1.5".toDecimal128OrNull()?.toString())

    @Test fun stringToDecimal128OrNullReturnsNullOnInvalid() =
        assertNull("12,5".toDecimal128OrNull())

    @Test fun intToDecimal128() =
        assertEquals("42", 42.toDecimal128().toString())

    @Test fun negativeIntToDecimal128() =
        assertEquals("-7", (-7).toDecimal128().toString())

    @Test fun longToDecimal128() =
        assertEquals("9999999999", 9_999_999_999L.toDecimal128().toString())

    @Test fun zeroIntToDecimal128() =
        assertTrue(0.toDecimal128().isZero)

    @Test fun uIntToDecimal128() =
        assertEquals("4000000000", 4_000_000_000u.toDecimal128().toString())

    @Test fun uLongToDecimal128() =
        assertEquals("18446744073709551615", ULong.MAX_VALUE.toDecimal128().toString())

    @Test fun doubleToDecimal128UsesBinaryValue() {
        // 0.5 is exact in binary.
        assertEquals("0.5", 0.5.toDecimal128().toString())
        // 0.1 is not, so its Double is a different number from the decimal 0.1.
        assertTrue(0.1.toDecimal128() != "0.1".toDecimal128())
    }

    @Test fun floatToDecimal128() =
        assertEquals("0.5", 0.5f.toDecimal128().toString())
}

class MixedTypeOperatorsTest {

    @Test fun decimal128PlusInt() =
        assertEquals("3", (Decimal128.ONE + 2).toString())

    @Test fun decimal128MinusInt() =
        assertEquals("8", (Decimal128.fromInt(10) - 2).toString())

    @Test fun decimal128TimesInt() =
        assertEquals("7.0", (Decimal128.parse("3.5") * 2).toString())

    @Test fun decimal128DivInt() =
        assertEquals("5", (Decimal128.fromInt(10) / 2).toString())

    @Test fun intPlusDecimal128() =
        assertEquals("3", (2 + Decimal128.ONE).toString())

    @Test fun intMinusDecimal128() =
        assertEquals("7", (10 - Decimal128.fromInt(3)).toString())

    @Test fun intTimesDecimal128() =
        assertEquals("7.0", (2 * Decimal128.parse("3.5")).toString())

    @Test fun intDivDecimal128() =
        assertEquals("5", (10 / Decimal128.fromInt(2)).toString())

    @Test fun decimal128PlusLong() =
        assertEquals("1000000001", (Decimal128.ONE + 1_000_000_000L).toString())

    @Test fun decimal128TimesLong() =
        assertEquals("6000000000", (Decimal128.fromInt(2) * 3_000_000_000L).toString())

    @Test fun decimal128MinusLong() =
        assertEquals("999999999", (Decimal128.fromInt(2_000_000_000) - 1_000_000_001L).toString())

    @Test fun decimal128DivLong() =
        assertEquals("5", (Decimal128.fromInt(10) / 2L).toString())

    @Test fun longPlusDecimal128() =
        assertEquals("1000000001", (1_000_000_000L + Decimal128.ONE).toString())

    @Test fun longMinusDecimal128() {
        val x = 1_000_000_000L
        val y = Decimal128.ONE
        val result = x.minus(y)
        assertEquals("999999999", result.toString())
    }

    @Test fun longTimesDecimal128() =
        assertEquals("6000000000", (2L * Decimal128.fromLong(3_000_000_000)).toString())

    @Test fun longDivDecimal128() =
        assertEquals("5", (10L / Decimal128.fromInt(2)).toString())
}

class RemOperatorTest {

    @Test fun decimal128RemDecimal128() =
        assertEquals("1", (Decimal128.fromInt(7) % Decimal128.fromInt(3)).toString())

    @Test fun decimal128RemInt() =
        assertEquals("1", (Decimal128.fromInt(7) % 3).toString())

    @Test fun intRemDecimal128() =
        assertEquals("1", (7 % Decimal128.fromInt(3)).toString())

    @Test fun decimal128RemLong() =
        assertEquals("1", (Decimal128.fromInt(7) % 3L).toString())

    @Test fun longRemDecimal128() =
        assertEquals("1", (7L % Decimal128.fromInt(3)).toString())

    @Test fun remWithDecimal() =
        assertEquals("0.5", (Decimal128.parse("2.5") % Decimal128.fromInt(1)).toString())
}

class UnaryOperatorsTest {

    @Test fun unaryMinus() =
        assertEquals("-1", (-Decimal128.ONE).toString())

    @Test fun unaryMinusNegative() =
        assertEquals("1", (-Decimal128.NEGATIVE_ONE).toString())

    @Test fun unaryPlus() {
        val z = +Decimal128.ZERO
        assertTrue(z === Decimal128.ZERO)
    }

    @Test fun unaryPlusIdentity() =
        assertEquals("42", (+Decimal128.fromInt(42)).toString())

    // Both unary operators are quiet. +x hands back the very same value, and
    // -x only flips the sign, so a negative zero and a signaling NaN come
    // through as they are.
    @Test fun unaryPlusLeavesNegativeZeroAndSignalingNaNAlone() {
        assertTrue((+Decimal128.NEGATIVE_ZERO).isNegative)
        assertTrue((+Decimal128.SIGNALING_NAN).isSignalingNaN)
    }

    @Test fun unaryMinusOnlyFlipsTheSign() {
        val minusZero = -Decimal128.ZERO
        assertTrue(minusZero.isZero && minusZero.isNegative)
        val nan = -Decimal128.SIGNALING_NAN
        assertTrue(nan.isSignalingNaN && nan.isNegative)
    }
}

class CollectionExtensionsTest {

    @Test fun sumOfElements() {
        val list = listOf(Decimal128.ONE, Decimal128.fromInt(2), Decimal128.fromInt(3))
        assertEquals("6", list.sum().toString())
    }

    @Test fun sumEmpty() =
        assertTrue(emptyList<Decimal128>().sum().isZero)

    @Test fun sumSingle() =
        assertEquals("42", listOf(Decimal128.fromInt(42)).sum().toString())

    @Test fun minOfElements() {
        val list = listOf(Decimal128.fromInt(3), Decimal128.ONE, Decimal128.fromInt(2))
        assertEquals("1", list.min().toString())
    }

    @Test fun minOrNullEmpty() =
        assertNull(emptyList<Decimal128>().minOrNull())

    @Test fun minEmptyThrows() {
        assertFailsWith<NoSuchElementException> { emptyList<Decimal128>().min() }
    }

    @Test fun maxOfElements() {
        val list = listOf(Decimal128.fromInt(3), Decimal128.ONE, Decimal128.fromInt(2))
        assertEquals("3", list.max().toString())
    }

    @Test fun maxOrNullEmpty() =
        assertNull(emptyList<Decimal128>().maxOrNull())

    @Test fun maxEmptyThrows() {
        assertFailsWith<NoSuchElementException> { emptyList<Decimal128>().max() }
    }

    @Test fun minPropagatesNaN() {
        val list = listOf(Decimal128.ONE, Decimal128.NaN, Decimal128.fromInt(2))
        assertTrue(list.min().isNaN)
    }

    @Test fun maxPropagatesNaN() {
        val list = listOf(Decimal128.ONE, Decimal128.NaN, Decimal128.fromInt(2))
        assertTrue(list.max().isNaN)
    }
}
