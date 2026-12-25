package io.github.gmulders.denary.codec

import io.github.gmulders.denary.*

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Decimal128DpdCodecTest {

    // The declets 0x3FF and 0x0FF both decode to 999. 0x0FF is the canonical
    // one, with the two don't-care bits clear, so a value that uses 0x3FF has
    // the right number but isn't canonical.
    @Test fun nonCanonicalDecletDecodesValueButIsNotCanonical() {
        val d = Decimal128.fromDpdBits(0x2208000000000000uL, 0x00000000000003ffuL)
        assertEquals(Decimal128.parse("999"), d)
        assertFalse(d.isCanonical, "declet 0x3FF is a non-canonical alias of 999")
    }

    @Test fun canonicalDecletIsCanonical() {
        val d = Decimal128.fromDpdBits(0x2208000000000000uL, 0x00000000000000ffuL)
        assertEquals(Decimal128.parse("999"), d)
        assertTrue(d.isCanonical)
    }

    @Test fun infinityWithReservedBitsIsNotCanonical() {
        val d = Decimal128.fromDpdBits(0x7800000000000000uL, 0x0000000000000001uL)
        assertTrue(d.isInfinite)
        assertFalse(d.isCanonical, "infinity with nonzero reserved bits is non-canonical")
    }

    @Test fun canonicalInfinityIsCanonical() {
        val d = Decimal128.fromDpdBits(0x7800000000000000uL, 0uL)
        assertTrue(d.isInfinite)
        assertTrue(d.isCanonical)
    }

    @Test fun nanWithReservedExponentBitsIsNotCanonical() {
        val d = Decimal128.fromDpdBits(0x7c00400000000000uL, 0uL)
        assertTrue(d.isQuietNaN)
        assertFalse(d.isCanonical, "NaN with nonzero reserved exponent bits is non-canonical")
    }

    @Test fun canonicalNaNIsCanonical() {
        val d = Decimal128.fromDpdBits(0x7c00000000000000uL, 0uL)
        assertTrue(d.isQuietNaN)
        assertTrue(d.isCanonical)
    }

    @Test fun dpdHexStringDecodesOne() {
        val d = Decimal128.fromDpdHexString("22080000000000000000000000000001")
        assertEquals("1", d.toString())
        assertEquals(0, d.exponent)
    }

    @Test fun dpdHexStringRoundTrips() {
        for (s in listOf("0", "-1.00E+100", "3.141592653589793238462643383279502", "Infinity", "-sNaN42")) {
            val d = Decimal128.parse(s)
            val back = Decimal128.fromDpdHexString(d.toDpdHexString())
            assertEquals(d.toString(), back.toString(), "DPD hex round trip failed for $s")
        }
    }

    @Test fun dpdHexStringRejectsWrongLength() {
        assertFailsWith<NumberFormatException> { Decimal128.fromDpdHexString("2208") }
    }
}
