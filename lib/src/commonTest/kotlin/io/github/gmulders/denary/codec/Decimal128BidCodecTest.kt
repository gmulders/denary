package io.github.gmulders.denary.codec

import io.github.gmulders.denary.*

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class Decimal128BidCodecTest {

    // A NaN is canonical only if G6..G16 (bits 120-110) are all zero, and the
    // payload in T fits. Either way the payload is read from T alone.
    @Test fun nanIsCanonicalOnlyWithG6ToG16Clear() {
        val canonical = Decimal128.fromHexString("7c000000000000000000000000000005")
        assertTrue(canonical.isCanonical)
        assertEquals("NaN5", canonical.toString())
        for (hex in listOf("7d000000000000000000000000000005", "7c004000000000000000000000000005")) {
            val d = Decimal128.fromHexString(hex)
            assertFalse(d.isCanonical, hex)
            assertEquals("NaN5", d.toString(), hex)
        }
    }

    @Test fun bitsRoundTripThroughFromBits() {
        val values = listOf(
            Decimal128.ZERO,
            Decimal128.NEGATIVE_ZERO,
            Decimal128.ONE,
            Decimal128.NEGATIVE_ONE,
            Decimal128.MAX_VALUE,
            Decimal128.NEGATIVE_MAX_VALUE,
            Decimal128.POSITIVE_INFINITY,
            Decimal128.NEGATIVE_INFINITY,
            Decimal128.NaN,
            Decimal128.SIGNALING_NAN,
            Decimal128.parse("1.0"),
            Decimal128.parse("1.00"),
            Decimal128.parse("1.000000000000000000000000000000000"),
            Decimal128.parse("3.141592653589793238462643383279502"),
            Decimal128.parse("-1.00E+100"),
        )
        for (d in values) {
            val (hi, lo) = d.toBits()
            assertEquals(hi to lo, Decimal128.fromBits(hi, lo).toBits(), "bits round-trip failed for $d")
        }
    }

    @Test fun cohortDistinctBits() {
        val x = Decimal128.parse("1.0")
        val y = Decimal128.parse("1.00")
        assertEquals(-1, x.exponent)
        assertEquals(-2, y.exponent)
        assertNotEquals(x.toBits(), y.toBits(),
            "1.0 and 1.00 should have distinct BID encodings")
    }

    // A BID encoding with G0G1 = 11 has a coefficient of at least 2^113, which
    // is more than 34 digits. The decoder must treat it as zero but keep the
    // exponent.
    @Test fun nonCanonicalFiniteBecomesZero() {
        // G0G1G2 = 110, with junk in the coefficient bits and biased exponent 100.
        val biasedExp = 100uL
        val hi = SPECIAL_ENCODING_VALUE or (biasedExp shl EXP_SHIFT_NONCANONICAL) or 0x0F_FFFF_FFFFuL
        val lo = 0xDEAD_BEEF_CAFE_BABEuL
        val d = Decimal128.fromBits(hi, lo)

        assertTrue(d.isFinite)
        assertTrue(d.isZero, "non-canonical finite must canonicalise to zero")
        assertEquals(100 - Decimal128.BIAS, d.exponent,
            "exponent must be read from the non-canonical position")
    }

    @Test fun nonCanonicalReEncodesCanonical() {
        val biasedExp = 100uL
        val hi = SPECIAL_ENCODING_VALUE or (biasedExp shl EXP_SHIFT_NONCANONICAL) or 0x0F_FFFF_FFFFuL
        val lo = 0xDEAD_BEEF_CAFE_BABEuL
        val d = Decimal128.fromBits(hi, lo)
        val (rtHi, _) = d.toBits()

        assertNotEquals(SPECIAL_ENCODING_VALUE, rtHi and SPECIAL_ENCODING_MASK,
            "re-encoded non-canonical finite must have canonical (G0G1 != 11) form")
    }

    @Test fun nanPayloadPreservedThroughBidRoundTrip() {
        val payloadDigits = "1".repeat(Decimal128.PRECISION - 1) // 33 '1' digits
        val d = Decimal128.parse("NaN$payloadDigits")
        assertTrue(d.isNaN)
        assertTrue(d.isQuietNaN)

        val (hi, lo) = d.toBits()
        val rt = Decimal128.fromBits(hi, lo)
        assertTrue(rt.isQuietNaN)
        assertEquals(d.internalCoefficient, rt.internalCoefficient,
            "NaN payload must survive BID round-trip")
    }

    @Test fun signalingNaNPayloadPreserved() {
        val d = Decimal128.parse("sNaN42")
        assertTrue(d.isSignalingNaN)

        val (hi, lo) = d.toBits()
        val rt = Decimal128.fromBits(hi, lo)
        assertTrue(rt.isSignalingNaN)
        assertEquals(d.internalCoefficient, rt.internalCoefficient)
    }

    @Test fun negativeNaNSignPreserved() {
        val d = Decimal128.parse("-NaN")
        assertTrue(d.isNaN)
        assertTrue(d.isNegative)

        val (hi, lo) = d.toBits()
        val rt = Decimal128.fromBits(hi, lo)
        assertTrue(rt.isNaN)
        assertTrue(rt.isNegative)
    }

    @Test fun hexStringIsThirtyTwoLowercaseCharacters() =
        assertEquals("7c000000000000000000000000000000", Decimal128.NaN.toHexString())

    @Test fun hexStringDecodesOne() {
        val d = Decimal128.fromHexString("30400000000000000000000000000001")
        assertEquals("1", d.toString())
        assertEquals(0, d.exponent)
    }

    @Test fun hexStringAcceptsUppercase() {
        val hex = Decimal128.parse("-1.00E+100").toHexString()
        assertEquals(Decimal128.fromHexString(hex).toString(), Decimal128.fromHexString(hex.uppercase()).toString())
    }

    @Test fun hexStringRoundTrips() {
        for (s in listOf("0", "-1.00E+100", "3.141592653589793238462643383279502", "Infinity", "-sNaN42")) {
            val d = Decimal128.parse(s)
            val back = Decimal128.fromHexString(d.toHexString())
            assertEquals(d.toString(), back.toString(), "hex round trip failed for $s")
        }
    }

    @Test fun hexStringRejectsAnythingButThirtyTwoHexDigits() {
        val one = "30400000000000000000000000000001"
        for (bad in listOf("", one.dropLast(1), one + "0", "0x" + one.drop(2), "+" + one.drop(1), " " + one.drop(1), one.dropLast(1) + "g")) {
            assertFailsWith<NumberFormatException>("should reject \"$bad\"") { Decimal128.fromHexString(bad) }
        }
    }

    @Test fun longBadHexIsCutShortInTheMessage() {
        val e = assertFailsWith<NumberFormatException> { Decimal128.fromHexString("0".repeat(50)) }
        assertEquals("Not 32 hex digits: \"" + "0".repeat(40) + "...\"", e.message)
    }
}
