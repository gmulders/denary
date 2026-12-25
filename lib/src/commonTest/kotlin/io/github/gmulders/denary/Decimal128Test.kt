package io.github.gmulders.denary

import io.github.gmulders.denary.string.*
import io.github.gmulders.denary.internal.*

import io.github.gmulders.denary.arithmetic.add
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Decimal128ConstructionTest {

    @Test fun zeroProperties() {
        val z = Decimal128.ZERO
        assertTrue(z.isFinite)
        assertTrue(z.isZero)
        assertFalse(z.isNegative)
        assertEquals(0, z.exponent)
        assertTrue(z.internalCoefficient.isZero)
    }

    @Test fun negativeZero() {
        assertTrue(Decimal128.NEGATIVE_ZERO.isNegative)
        assertTrue(Decimal128.NEGATIVE_ZERO.isZero)
    }

    @Test fun oneProperties() {
        assertEquals(UInt128.ONE, Decimal128.ONE.internalCoefficient)
        assertEquals(0, Decimal128.ONE.exponent)
    }

    @Test fun positiveInfinity() {
        assertTrue(Decimal128.POSITIVE_INFINITY.isInfinite)
        assertFalse(Decimal128.POSITIVE_INFINITY.isFinite)
        assertFalse(Decimal128.POSITIVE_INFINITY.isNaN)
    }

    @Test fun negativeInfinity() {
        assertTrue(Decimal128.NEGATIVE_INFINITY.isInfinite)
        assertTrue(Decimal128.NEGATIVE_INFINITY.isNegative)
    }

    @Test fun quietNaN() {
        assertTrue(Decimal128.NaN.isNaN)
        assertTrue(Decimal128.NaN.isQuietNaN)
        assertFalse(Decimal128.NaN.isFinite)
        assertEquals("-NaN42", Decimal128.parse("-sNaN42").quietNaN().toString())
    }

    @Test fun signalingNaN() {
        assertTrue(Decimal128.SIGNALING_NAN.isSignalingNaN)
    }
}

class Decimal128FromPrimitivesTest {

    @Test fun fromIntZero() = assertTrue(Decimal128.fromInt(0).isZero)

    @Test fun fromInt42() = assertEquals("42", Decimal128.fromInt(42).toString())

    @Test fun fromIntNeg7() = assertEquals("-7", Decimal128.fromInt(-7).toString())

    @Test fun fromLongMax() =
        assertEquals("9223372036854775807", Decimal128.fromLong(Long.MAX_VALUE).toString())

    @Test fun fromLongMin() =
        assertEquals("-9223372036854775808", Decimal128.fromLong(Long.MIN_VALUE).toString())
}

class Decimal128ParseTest {

    private fun parseAndPlain(s: String) = Decimal128.parse(s).toPlainString()

    @Test fun parseZero() = assertEquals("0", parseAndPlain("0"))
    @Test fun parseInteger() = assertEquals("123", parseAndPlain("123"))
    @Test fun parseNegative() = assertEquals("-456", parseAndPlain("-456"))
    @Test fun parseDecimal() = assertEquals("1.5", parseAndPlain("1.5"))
    @Test fun parseSmallDecimal() = assertEquals("0.001", parseAndPlain("0.001"))
    @Test fun parseSciNotationPos() = assertEquals("10000000000", parseAndPlain("1E+10"))
    @Test fun parseSciNotationMixed() = assertEquals("123000", parseAndPlain("1.23E+5"))
    @Test fun parseSciNotationNeg() = assertEquals("-0.0000123", parseAndPlain("-1.23E-5"))
    @Test fun parseInfinity() = assertTrue(Decimal128.parse("Infinity").isPositiveInfinity)
    @Test fun parseNegInf() = assertTrue(Decimal128.parse("-Inf").isNegativeInfinity)
    @Test fun parseNaN() = assertTrue(Decimal128.parse("NaN").isNaN)

    @Test fun parse34DigitMax() {
        val big = "9999999999999999999999999999999999"
        assertEquals(UInt128.MAX_COEFFICIENT, Decimal128.parse(big).internalCoefficient)
    }

    @Test fun piRoundTrip() {
        val pi = "3.141592653589793238462643383279502"
        assertEquals(pi, Decimal128.parse(pi).toPlainString())
    }
}

class Decimal128ToStringTest {

    @Test fun zeroToString() = assertEquals("0", Decimal128.ZERO.toString())
    @Test fun oneToString() = assertEquals("1", Decimal128.ONE.toString())
    @Test fun posInfToString() = assertEquals("Infinity", Decimal128.POSITIVE_INFINITY.toString())
    @Test fun negInfToString() = assertEquals("-Infinity", Decimal128.NEGATIVE_INFINITY.toString())
    @Test fun nanToString() = assertEquals("NaN", Decimal128.NaN.toString())
}

class Decimal128BitRoundTripTest {

    private fun roundTrip(d: Decimal128): Boolean {
        val bits = d.toBits()
        val rt = Decimal128.fromBits(bits.first, bits.second)
        return rt.toBits() == bits
    }

    @Test fun zeroRoundTrips() = assertTrue(roundTrip(Decimal128.ZERO))
    @Test fun oneRoundTrips() = assertTrue(roundTrip(Decimal128.ONE))
    @Test fun infRoundTrips() = assertTrue(roundTrip(Decimal128.POSITIVE_INFINITY))
    @Test fun nanRoundTrips() = assertTrue(roundTrip(Decimal128.NaN))

    @Test fun packUnpackRoundTrip() {
        val coeff = UInt128.fromDecimalString("1234567890123456789012345678901234")
        val d = Decimal128.pack(sign = true, biasedExp = Decimal128.BIAS + 100, coefficient = coeff)
        assertEquals(coeff, d.internalCoefficient)
        assertEquals(100, d.exponent)
        assertTrue(d.isNegative)
    }
}

class Decimal128ExactnessTest {

    @Test fun pointOnePlusPointTwoEqualsPointThree() {
        val x = Decimal128.parse("0.1")
        val y = Decimal128.parse("0.2")
        val sum = add(x, y)
        val expected = Decimal128.parse("0.3")
        assertEquals(expected, sum, "0.1 + 0.2 should equal 0.3")
        assertEquals("0.3", sum.toPlainString())
    }
}