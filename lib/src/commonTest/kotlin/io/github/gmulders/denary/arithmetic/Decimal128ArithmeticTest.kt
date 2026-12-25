package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import io.github.gmulders.denary.string.*

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Decimal128AdditionTest {

    @Test fun onePlusOne() =
        assertEquals("2", (Decimal128.fromInt(1) + Decimal128.fromInt(1)).toString())

    @Test fun onePlusNegOne() =
        assertTrue((Decimal128.fromInt(1) + Decimal128.fromInt(-1)).isZero)

    @Test fun hundredPlus23() =
        assertEquals("123", (Decimal128.fromInt(100) + Decimal128.fromInt(23)).toString())

    @Test fun decimalAddition() {
        val sum = Decimal128.parse("1.5") + Decimal128.parse("2.3")
        assertEquals("3.8", sum.toPlainString())
    }

    @Test fun addZero() =
        assertEquals("42", (Decimal128.ZERO + Decimal128.fromInt(42)).toString())

    @Test fun addInfinity() =
        assertTrue((Decimal128.fromInt(42) + Decimal128.POSITIVE_INFINITY).isPositiveInfinity)

    @Test fun infPlusNegInf() =
        assertTrue((Decimal128.POSITIVE_INFINITY + Decimal128.NEGATIVE_INFINITY).isNaN)

    @Test fun nanPropagation() =
        assertTrue((Decimal128.NaN + Decimal128.fromInt(1)).isNaN)

    @Test fun differentExponents() {
        val result = Decimal128.parse("1E+10") + Decimal128.fromInt(1)
        assertEquals("10000000001", result.toPlainString())
    }
}

class Decimal128SubtractionTest {

    @Test fun fiveMinusThree() =
        assertEquals("2", (Decimal128.fromInt(5) - Decimal128.fromInt(3)).toString())

    @Test fun threeMinusFive() =
        assertEquals("-2", (Decimal128.fromInt(3) - Decimal128.fromInt(5)).toString())

    @Test fun decimalExactness() {
        val result = Decimal128.parse("0.1") + Decimal128.parse("0.2") - Decimal128.parse("0.3")
        assertTrue(result.isZero, "0.1 + 0.2 - 0.3 should be exactly zero, got ${result.toPlainString()}")
    }
}

class Decimal128MultiplicationTest {

    @Test fun sixTimesSeven() =
        assertEquals("42", (Decimal128.fromInt(6) * Decimal128.fromInt(7)).toString())

    @Test fun negTimesPos() =
        assertEquals("-12", (Decimal128.fromInt(-3) * Decimal128.fromInt(4)).toString())

    @Test fun negTimesNeg() =
        assertEquals("12", (Decimal128.fromInt(-3) * Decimal128.fromInt(-4)).toString())

    @Test fun timesZero() =
        assertTrue((Decimal128.ZERO * Decimal128.fromInt(100)).isZero)

    @Test fun infTimesZero() =
        assertTrue((Decimal128.POSITIVE_INFINITY * Decimal128.ZERO).isNaN)

    @Test fun infTimesFinite() =
        assertTrue((Decimal128.POSITIVE_INFINITY * Decimal128.fromInt(2)).isPositiveInfinity)

    @Test fun decimalMultiply() {
        assertEquals("3.75", (Decimal128.parse("1.5") * Decimal128.parse("2.5")).toPlainString())
    }

    @Test fun largeMultiply() {
        val x = Decimal128.parse("9999999999999999")
        val y = Decimal128.parse("9999999999999999")
        assertEquals("99999999999999980000000000000001", (x * y).toPlainString())
    }
}

class Decimal128DivisionTest {

    @Test fun sixDivThree() =
        assertEquals("2", (Decimal128.fromInt(6) / Decimal128.fromInt(3)).toString())

    @Test fun sevenDivTwo() =
        assertEquals("3.5", (Decimal128.fromInt(7) / Decimal128.fromInt(2)).toPlainString())

    @Test fun divByZero() =
        assertTrue((Decimal128.fromInt(1) / Decimal128.ZERO).isPositiveInfinity)

    @Test fun zeroDivZero() =
        assertTrue((Decimal128.ZERO / Decimal128.ZERO).isNaN)

    @Test fun negDivZero() =
        assertTrue((Decimal128.fromInt(-1) / Decimal128.ZERO).isNegativeInfinity)

    @Test fun piApproximation() =
        assertEquals("3.141592920353982300884955752212389", (Decimal128.parse("355") / Decimal128.parse("113")).toString())
}