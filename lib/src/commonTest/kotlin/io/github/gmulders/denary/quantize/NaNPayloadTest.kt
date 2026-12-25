package io.github.gmulders.denary.quantize

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.UInt128

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NaNPayloadTest {

    @Test fun getPayloadQNaNWithPayload() {
        val nan = Decimal128(Decimal128.Kind.QNAN, false, 0, UInt128.of(42uL))
        assertEquals("42", getPayload(nan).toString())
    }

    @Test fun getPayloadSNaNWithPayload() {
        val snan = Decimal128(Decimal128.Kind.SNAN, false, 0, UInt128.of(123uL))
        assertEquals("123", getPayload(snan).toString())
    }

    @Test fun getPayloadQNaNNoPayload() {
        assertEquals("0", getPayload(Decimal128.NaN).toString())
    }

    @Test fun getPayloadSNaNNoPayload() {
        assertEquals("0", getPayload(Decimal128.SIGNALING_NAN).toString())
    }

    @Test fun getPayloadFinite() {
        assertEquals("-1", getPayload(Decimal128.fromInt(42)).toString())
    }

    @Test fun getPayloadZero() {
        assertEquals("-1", getPayload(Decimal128.ZERO).toString())
    }

    @Test fun getPayloadInfinity() {
        assertEquals("-1", getPayload(Decimal128.POSITIVE_INFINITY).toString())
    }

    @Test fun getPayloadNegativeInfinity() {
        assertEquals("-1", getPayload(Decimal128.NEGATIVE_INFINITY).toString())
    }

    @Test fun getPayloadNegativeNaN() {
        val negNan = Decimal128(Decimal128.Kind.QNAN, true, 0, UInt128.of(7uL))
        val payload = getPayload(negNan)
        assertEquals("7", payload.toString())
        assertTrue(!payload.isNegative)
    }

    @Test fun setPayloadValidInteger() {
        val result = setPayload(Decimal128.fromInt(42))
        assertTrue(result.isQuietNaN)
        assertEquals("42", getPayload(result).toString())
    }

    @Test fun setPayloadZero() {
        val result = setPayload(Decimal128.ZERO)
        assertTrue(result.isQuietNaN)
        assertEquals("0", getPayload(result).toString())
    }

    @Test fun setPayloadZeroWithAnyExponent() {
        for (text in listOf("0E+40", "0E-40")) {
            val quiet = setPayload(Decimal128.parse(text))
            assertTrue(quiet.isQuietNaN, text)
            assertEquals("0", getPayload(quiet).toString(), text)
            assertTrue(setPayloadSignaling(Decimal128.parse(text)).isSignalingNaN, text)
        }
    }

    // -0 counts as negative here. Where the standard means to treat -0 as
    // zero, it says so, and section 9.7 doesn't.
    @Test fun setPayloadNegativeZero() {
        assertEquals(Decimal128.ZERO.toString(), setPayload(Decimal128.NEGATIVE_ZERO).toString())
        assertTrue(!setPayload(Decimal128.NEGATIVE_ZERO).isNegative)
        assertTrue(setPayloadSignaling(Decimal128.NEGATIVE_ZERO).isZero)
    }

    @Test fun setPayloadNegative() {
        val result = setPayload(Decimal128.fromInt(-1))
        assertTrue(result.isZero)
        assertTrue(!result.isNegative)
    }

    @Test fun setPayloadFractional() {
        val result = setPayload(Decimal128.parse("1.5"))
        assertTrue(result.isZero)
    }

    @Test fun setPayloadNaN() {
        val result = setPayload(Decimal128.NaN)
        assertTrue(result.isZero)
    }

    @Test fun setPayloadInfinity() {
        val result = setPayload(Decimal128.POSITIVE_INFINITY)
        assertTrue(result.isZero)
    }

    @Test fun setPayloadTooLarge() {
        // A payload has at most 33 digits, so 10^33 is too large.
        val tenPow33 = Decimal128(Decimal128.Kind.FINITE, false, 0, UInt128.POWERS_OF_TEN[33])
        val result = setPayload(tenPow33)
        assertTrue(result.isZero)
    }

    @Test fun setPayloadWrappingLargeRejected() {
        // This is about 3.4E+38, far over 10^33. Its coefficient times 10^20
        // would wrap in 128 bits to a number below 10^33, but it must still be
        // rejected.
        val result = setPayload(Decimal128.parse("3402823669209384635E+20"))
        assertTrue(result.isZero)
    }

    @Test fun setPayloadSignalingWrappingLargeRejected() {
        val result = setPayloadSignaling(Decimal128.parse("3402823669209384635E+20"))
        assertTrue(result.isZero)
    }

    @Test fun setPayloadCraftedWrapToTinyTargetRejected() {
        // Here the coefficient times 10^33 would wrap in 128 bits to 2^33, which
        // is below 10^33, but it must still be rejected.
        val result = setPayload(Decimal128.parse("2817143490265439268029219661E+33"))
        assertTrue(result.isZero)
    }

    @Test fun setPayloadMaxValid() {
        val maxPayload = UInt128.POWERS_OF_TEN[33] - UInt128.ONE
        val n = Decimal128(Decimal128.Kind.FINITE, false, 0, maxPayload)
        val result = setPayload(n)
        assertTrue(result.isQuietNaN)
        assertEquals(maxPayload, result.internalCoefficient)
    }

    @Test fun setPayloadSignalingValid() {
        val result = setPayloadSignaling(Decimal128.fromInt(99))
        assertTrue(result.isSignalingNaN)
        assertEquals("99", getPayload(result).toString())
    }

    @Test fun setPayloadSignalingInvalid() {
        val result = setPayloadSignaling(Decimal128.fromInt(-1))
        assertTrue(result.isZero)
    }

    @Test fun setPayloadIntegerWithPositiveExponent() {
        val n = Decimal128.parse("5E+2")
        val result = setPayload(n)
        assertTrue(result.isQuietNaN)
        assertEquals("500", getPayload(result).toString())
    }

    @Test fun setPayloadIntegerFractionalZeros() {
        val n = Decimal128.parse("42.00")
        val result = setPayload(n)
        assertTrue(result.isQuietNaN)
        assertEquals("42", getPayload(result).toString())
    }

    @Test fun setPayloadHugeExponentReturnsZero() {
        assertEquals(Decimal128.ZERO, setPayload(Decimal128.parse("1E34")))
    }

    @Test fun setPayloadDeepFractionReturnsZero() {
        assertEquals(Decimal128.ZERO, setPayload(Decimal128.parse("1E-35")))
    }
}
