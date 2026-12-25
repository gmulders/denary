package io.github.gmulders.denary.comparison

import io.github.gmulders.denary.*

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Decimal128ComparisonTest {

    @Test fun oneLessThanTwo() = assertTrue(Decimal128.fromInt(1) < Decimal128.fromInt(2))
    @Test fun twoGreaterThanOne() = assertTrue(Decimal128.fromInt(2) > Decimal128.fromInt(1))
    @Test fun negativeLessPositive() = assertTrue(Decimal128.fromInt(-1) < Decimal128.fromInt(1))
    @Test fun zeroEqualsZero() = assertEquals(Decimal128.ZERO, Decimal128.ZERO)
    @Test fun posZeroEqualsNegZero() = assertEquals(Decimal128.ZERO, Decimal128.NEGATIVE_ZERO)
    @Test fun finiteLessThanPosInf() = assertTrue(Decimal128.fromInt(1) < Decimal128.POSITIVE_INFINITY)
    @Test fun negInfLessThanFinite() = assertTrue(Decimal128.NEGATIVE_INFINITY < Decimal128.fromInt(1))

    @Test fun differentExponentsSameValue() {
        val ten = Decimal128.fromInt(10)
        val tenViaExp = Decimal128.parse("1E+1")
        assertEquals(ten, tenViaExp)
    }
}