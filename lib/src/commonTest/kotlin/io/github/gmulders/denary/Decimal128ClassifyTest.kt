package io.github.gmulders.denary

import io.github.gmulders.denary.quantize.quantum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Decimal128ClassifyTest {

    @Test
    fun isNormal() {
        assertTrue(Decimal128.ONE.isNormal)
        assertTrue(Decimal128.parse("1E-6143").isNormal)
        assertFalse(Decimal128.ZERO.isNormal)
        assertFalse(Decimal128.NaN.isNormal)
        assertFalse(Decimal128.POSITIVE_INFINITY.isNormal)
        assertFalse(Decimal128.parse("1E-6144").isNormal) // subnormal
    }

    @Test
    fun isCanonical() {
        assertTrue(Decimal128.ONE.isCanonical)
        assertTrue(Decimal128.NaN.isCanonical)
        assertTrue(Decimal128.POSITIVE_INFINITY.isCanonical)
        assertTrue(Decimal128.ZERO.isCanonical)
    }

    @Test
    fun classify() {
        assertEquals(Decimal128Class.POSITIVE_ZERO, Decimal128.ZERO.classify())
        assertEquals(Decimal128Class.NEGATIVE_ZERO, Decimal128.NEGATIVE_ZERO.classify())
        assertEquals(Decimal128Class.POSITIVE_NORMAL, Decimal128.ONE.classify())
        assertEquals(Decimal128Class.NEGATIVE_NORMAL, Decimal128.NEGATIVE_ONE.classify())
        assertEquals(Decimal128Class.POSITIVE_INFINITY, Decimal128.POSITIVE_INFINITY.classify())
        assertEquals(Decimal128Class.NEGATIVE_INFINITY, Decimal128.NEGATIVE_INFINITY.classify())
        assertEquals(Decimal128Class.QUIET_NAN, Decimal128.NaN.classify())
        assertEquals(Decimal128Class.SIGNALING_NAN, Decimal128.SIGNALING_NAN.classify())
        assertEquals(Decimal128Class.POSITIVE_SUBNORMAL, Decimal128.parse("1E-6176").classify())
        assertEquals(Decimal128Class.NEGATIVE_SUBNORMAL, Decimal128.parse("-1E-6176").classify())
    }

    @Test
    fun quantumIsOneUnitInTheLastPlace() {
        assertEquals(Decimal128.ONE, quantum(Decimal128.parse("123")))
        assertEquals(Decimal128.parse("0.01"), quantum(Decimal128.parse("1.23")))
        assertEquals(Decimal128.parse("1E+10"), quantum(Decimal128.parse("5E+10")))
        assertTrue(quantum(Decimal128.NaN).isNaN)
        assertTrue(quantum(Decimal128.POSITIVE_INFINITY).isInfinite)
    }
}