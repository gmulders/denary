package io.github.gmulders.denary

import io.github.gmulders.denary.string.*
import io.github.gmulders.denary.exp.*
import io.github.gmulders.denary.log.*
import io.github.gmulders.denary.power.*

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Decimal128UnaryTest {

    @Test fun negatePositive() = assertTrue(Decimal128.ONE.negate().isNegative)
    @Test fun negateNegative() = assertFalse(Decimal128.NEGATIVE_ONE.negate().isNegative)
    @Test fun absNegative() = assertEquals("5", Decimal128.fromInt(-5).abs().toString())
    @Test fun absPositive() = assertEquals("5", Decimal128.fromInt(5).abs().toString())

    @Test fun negateKeepsASignalingNaNSignaling() {
        val snan = Decimal128.SIGNALING_NAN
        val negated = snan.negate()
        assertTrue(negated.isNegative)
        assertTrue(negated.isSignalingNaN, "negate should not quiet a signaling NaN")
    }

    @Test fun absClearsTheSignOfANaN() {
        val negNaN = Decimal128.NaN.negate()
        val absNaN = negNaN.abs()
        assertFalse(absNaN.isNegative)
        assertTrue(absNaN.isNaN)
    }

    @Test fun copySignPositiveFromNegative() {
        val result = Decimal128.fromInt(5).copySign(Decimal128.fromInt(-1))
        assertTrue(result.isNegative)
        assertEquals("5", result.abs().toString())
    }

    @Test fun copySignNegativeFromPositive() {
        val result = Decimal128.fromInt(-5).copySign(Decimal128.fromInt(1))
        assertFalse(result.isNegative)
        assertEquals("5", result.toString())
    }

    @Test fun copySignPreservesNaN() {
        val result = Decimal128.SIGNALING_NAN.copySign(Decimal128.fromInt(-1))
        assertTrue(result.isNegative)
        assertTrue(result.isSignalingNaN, "copySign should not quiet signaling NaN")
    }

    @Test fun copySignFromZero() {
        val result = Decimal128.fromInt(42).copySign(Decimal128.ZERO)
        assertFalse(result.isNegative)
    }

    @Test fun copySignFromNegativeZero() {
        val result = Decimal128.fromInt(42).copySign(Decimal128.NEGATIVE_ZERO)
        assertTrue(result.isNegative)
    }
}

class Decimal128SqrtTest {

    @Test fun sqrtFour() = assertEquals("2", sqrt(Decimal128.fromInt(4)).toString())

    @Test fun sqrtQuarter() = assertEquals("0.5", sqrt(Decimal128.parse("0.25")).toPlainString())

    @Test fun sqrtZero() = assertTrue(sqrt(Decimal128.ZERO).isZero)

    @Test fun sqrtInfinity() = assertTrue(sqrt(Decimal128.POSITIVE_INFINITY).isPositiveInfinity)

    @Test fun sqrtNegative() = assertTrue(sqrt(Decimal128.fromInt(-1)).isNaN)

    @Test fun sqrtNaN() = assertTrue(sqrt(Decimal128.NaN).isNaN)
}

class Decimal128ExpTest {

    @Test fun expZero() = assertEquals("1", exp(Decimal128.ZERO).toString())

    @Test fun expOne() =
        assertEquals("2.718281828459045235360287471352662", exp(Decimal128.ONE).toString())

    @Test fun expNegativeOne() =
        assertEquals("0.3678794411714423215955237701614609", exp(Decimal128.NEGATIVE_ONE).toString())

    @Test fun expTwo() =
        assertEquals("7.389056098930650227230427460575008", exp(Decimal128.fromInt(2)).toString())

    @Test fun expPositiveInfinity() = assertTrue(exp(Decimal128.POSITIVE_INFINITY).isPositiveInfinity)

    @Test fun expNegativeInfinity() = assertTrue(exp(Decimal128.NEGATIVE_INFINITY).isZero)

    @Test fun expNaN() = assertTrue(exp(Decimal128.NaN).isNaN)

    @Test fun expLargePositive() {
        val result = exp(Decimal128.fromInt(100000))
        assertTrue(result.isPositiveInfinity)
    }

    @Test fun expLargeNegative() {
        val result = exp(Decimal128.fromInt(-100000))
        assertTrue(result.isZero)
    }
}

class Decimal128LnTest {

    @Test fun lnOne() = assertEquals("0", ln(Decimal128.ONE).toString())

    @Test fun lnE() {
        // e rounded to 34 digits lies just below e, so its logarithm lies just
        // below 1.
        val e = Decimal128.parse("2.718281828459045235360287471352662")
        val result = ln(e)
        assertTrue(result.toString().startsWith("0.999999999999999999999999999999999"))
    }

    @Test fun lnTen() =
        assertEquals("2.302585092994045684017991454684364", ln(Decimal128.fromInt(10)).toString())

    @Test fun lnTwo() =
        assertEquals("0.6931471805599453094172321214581766", ln(Decimal128.fromInt(2)).toString())

    @Test fun lnHalf() {
        // ln(0.5) = -ln(2)
        val result = ln(Decimal128.parse("0.5"))
        assertTrue(result.toString().startsWith("-0.69314718055994530941723212145817"))
    }

    @Test fun lnZero() = assertTrue(ln(Decimal128.ZERO).isNegativeInfinity)

    @Test fun lnNegative() = assertTrue(ln(Decimal128.fromInt(-1)).isNaN)

    @Test fun lnPositiveInfinity() = assertTrue(ln(Decimal128.POSITIVE_INFINITY).isPositiveInfinity)

    @Test fun lnNaN() = assertTrue(ln(Decimal128.NaN).isNaN)
}