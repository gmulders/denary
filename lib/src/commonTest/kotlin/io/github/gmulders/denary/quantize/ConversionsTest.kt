package io.github.gmulders.denary.quantize

import io.github.gmulders.denary.*
import io.github.gmulders.denary.string.*

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ToLongTest {

    @Test fun zeroToLong() = assertEquals(0L, Decimal128.ZERO.toLong())

    @Test fun oneToLong() = assertEquals(1L, Decimal128.ONE.toLong())

    @Test fun negativeOneToLong() = assertEquals(-1L, Decimal128.NEGATIVE_ONE.toLong())

    @Test fun smallInteger() = assertEquals(42L, Decimal128.fromLong(42).toLong())

    @Test fun negativeInteger() = assertEquals(-999L, Decimal128.fromLong(-999).toLong())

    @Test fun longMaxValue() = assertEquals(Long.MAX_VALUE, Decimal128.fromLong(Long.MAX_VALUE).toLong())

    @Test fun longMinValue() = assertEquals(Long.MIN_VALUE, Decimal128.fromLong(Long.MIN_VALUE).toLong())

    @Test fun fractionalTruncated() {
        val d = Decimal128.parse("3.7")
        assertEquals(3L, d.toLong(RoundingMode.TOWARD_ZERO))
    }

    @Test fun fractionalRoundedUp() {
        val d = Decimal128.parse("3.5")
        assertEquals(4L, d.toLong(RoundingMode.HALF_EVEN))
    }

    @Test fun fractionalRoundedDown() {
        val d = Decimal128.parse("2.5")
        assertEquals(2L, d.toLong(RoundingMode.HALF_EVEN))
    }

    @Test fun negativeFractionalTruncated() {
        val d = Decimal128.parse("-3.7")
        assertEquals(-3L, d.toLong(RoundingMode.TOWARD_ZERO))
    }

    @Test fun nanRaisesInvalidOperation() {
        val status = Decimal128Status()
        Decimal128.NaN.toLong(status = status)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun infinityRaisesInvalidOperation() {
        val status = Decimal128Status()
        Decimal128.POSITIVE_INFINITY.toLong(status = status)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun negativeInfinityRaisesInvalidOperation() {
        val status = Decimal128Status()
        Decimal128.NEGATIVE_INFINITY.toLong(status = status)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun outOfRangePositiveRaisesInvalidOperation() {
        val status = Decimal128Status()
        val d = Decimal128.parse("9223372036854775808") // Long.MAX_VALUE + 1
        d.toLong(status = status)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun outOfRangeNegativeRaisesInvalidOperation() {
        val status = Decimal128Status()
        val d = Decimal128.parse("-9223372036854775809") // Long.MIN_VALUE - 1
        d.toLong(status = status)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    // The coefficient is 2^90, and times 10^38 that is 2^128 * 5^38. Kept in
    // 128 bits, that product would wrap to exactly 0.
    @Test fun wrapToZeroRaisesInvalidOperation() {
        val status = Decimal128Status()
        val d = Decimal128.parse("1237940039285380274899124224E38")
        d.toLong(status = status)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun wrapToZeroExactThrows() {
        assertFailsWith<Decimal128Exception> {
            Decimal128.parse("1237940039285380274899124224E38").toLongOrThrow()
        }
    }

    @Test fun fractionalRaisesInexact() {
        val status = Decimal128Status()
        Decimal128.parse("3.14").toLong(status = status)
        assertTrue(status.isRaised(Signal.INEXACT))
    }

    @Test fun exactIntegerNoInexact() {
        val status = Decimal128Status()
        Decimal128.parse("42").toLong(status = status)
        assertTrue(!status.isRaised(Signal.INEXACT))
    }

    @Test fun negativeZeroToLong() = assertEquals(0L, Decimal128.NEGATIVE_ZERO.toLong())

    @Test fun largeIntegerWithExponent() {
        val d = Decimal128.parse("1E+18")
        assertEquals(1_000_000_000_000_000_000L, d.toLong())
    }
}

class ToIntTest {

    // toInt rounds with the mode of its context, and its own default context
    // truncates. So 2.7 gives 2 by default, but 3 with a HALF_EVEN context.
    @Test fun toIntUsesContextRoundingMode() {
        val ctx = Decimal128Context(RoundingMode.HALF_EVEN)
        assertEquals(3, Decimal128.parse("2.7").toInt(ctx = ctx))
    }

    @Test fun toIntDefaultStillTruncates() {
        assertEquals(2, Decimal128.parse("2.7").toInt())
    }

    @Test fun toIntExplicitModeOverridesContext() {
        val ctx = Decimal128Context(RoundingMode.HALF_EVEN)
        assertEquals(2, Decimal128.parse("2.7").toInt(mode = RoundingMode.TOWARD_ZERO, ctx = ctx))
    }

    @Test fun toLongUsesContextRoundingMode() {
        val ctx = Decimal128Context(RoundingMode.HALF_EVEN)
        assertEquals(3L, Decimal128.parse("2.7").toLong(ctx = ctx))
    }

    @Test fun zeroToInt() = assertEquals(0, Decimal128.ZERO.toInt())

    @Test fun oneToInt() = assertEquals(1, Decimal128.ONE.toInt())

    @Test fun intMaxValue() = assertEquals(Int.MAX_VALUE, Decimal128.fromInt(Int.MAX_VALUE).toInt())

    @Test fun intMinValue() = assertEquals(Int.MIN_VALUE, Decimal128.fromInt(Int.MIN_VALUE).toInt())

    @Test fun outOfRangePositive() {
        val status = Decimal128Status()
        val d = Decimal128.parse("2147483648") // Int.MAX_VALUE + 1
        d.toInt(status = status)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun outOfRangeNegative() {
        val status = Decimal128Status()
        val d = Decimal128.parse("-2147483649") // Int.MIN_VALUE - 1
        d.toInt(status = status)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun nanRaisesInvalidOperation() {
        val status = Decimal128Status()
        Decimal128.NaN.toInt(status = status)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun fractionalTruncated() {
        val d = Decimal128.parse("7.9")
        assertEquals(7, d.toInt(RoundingMode.TOWARD_ZERO))
    }

    @Test fun fractionalRaisesInexact() {
        val status = Decimal128Status()
        Decimal128.parse("3.14").toInt(status = status)
        assertTrue(status.isRaised(Signal.INEXACT))
    }
}

class ToLongExactTest {

    @Test fun exactInteger() = assertEquals(42L, Decimal128.fromLong(42).toLongOrThrow())

    @Test fun longMaxValue() = assertEquals(Long.MAX_VALUE, Decimal128.fromLong(Long.MAX_VALUE).toLongOrThrow())

    @Test fun longMinValue() = assertEquals(Long.MIN_VALUE, Decimal128.fromLong(Long.MIN_VALUE).toLongOrThrow())

    @Test fun fractionalThrows() {
        assertFailsWith<Decimal128Exception> {
            Decimal128.parse("3.14").toLongOrThrow()
        }
    }

    @Test fun nanThrows() {
        assertFailsWith<Decimal128Exception> {
            Decimal128.NaN.toLongOrThrow()
        }
    }

    @Test fun infinityThrows() {
        assertFailsWith<Decimal128Exception> {
            Decimal128.POSITIVE_INFINITY.toLongOrThrow()
        }
    }

    @Test fun outOfRangeThrows() {
        assertFailsWith<Decimal128Exception> {
            Decimal128.parse("9223372036854775808").toLongOrThrow()
        }
    }

    @Test fun zeroExact() = assertEquals(0L, Decimal128.ZERO.toLongOrThrow())

    @Test fun negativeZeroExact() = assertEquals(0L, Decimal128.NEGATIVE_ZERO.toLongOrThrow())

    @Test fun integerWithPositiveExponent() {
        val d = Decimal128.parse("1E+3")
        assertEquals(1000L, d.toLongOrThrow())
    }
}

class ToIntExactTest {

    @Test fun exactInteger() = assertEquals(42, Decimal128.fromInt(42).toIntOrThrow())

    @Test fun intMaxValue() = assertEquals(Int.MAX_VALUE, Decimal128.fromInt(Int.MAX_VALUE).toIntOrThrow())

    @Test fun intMinValue() = assertEquals(Int.MIN_VALUE, Decimal128.fromInt(Int.MIN_VALUE).toIntOrThrow())

    @Test fun fractionalThrows() {
        assertFailsWith<Decimal128Exception> {
            Decimal128.parse("3.14").toIntOrThrow()
        }
    }

    @Test fun outOfRangeThrows() {
        assertFailsWith<Decimal128Exception> {
            Decimal128.parse("2147483648").toIntOrThrow()
        }
    }
}

class ToDoubleTest {

    @Test fun zeroToDouble() = assertEquals(0.0, Decimal128.ZERO.toDouble())

    @Test fun negativeZeroToDouble() = assertEquals(-0.0, Decimal128.NEGATIVE_ZERO.toDouble())

    @Test fun oneToDouble() = assertEquals(1.0, Decimal128.ONE.toDouble())

    @Test fun nanToDouble() = assertTrue(Decimal128.NaN.toDouble().isNaN())

    @Test fun positiveInfinityToDouble() = assertEquals(Double.POSITIVE_INFINITY, Decimal128.POSITIVE_INFINITY.toDouble())

    @Test fun negativeInfinityToDouble() = assertEquals(Double.NEGATIVE_INFINITY, Decimal128.NEGATIVE_INFINITY.toDouble())

    @Test fun smallInteger() = assertEquals(42.0, Decimal128.fromInt(42).toDouble())

    @Test fun negativeInteger() = assertEquals(-100.0, Decimal128.fromInt(-100).toDouble())

    @Test fun fractional() = assertEquals(3.14, Decimal128.parse("3.14").toDouble(), 1e-15)

    @Test fun longMaxValueToDouble() {
        val d = Decimal128.fromLong(Long.MAX_VALUE)
        assertEquals(Long.MAX_VALUE.toDouble(), d.toDouble(), 1.0)
    }
}

class FromDoubleTest {

    @Test fun positiveZero() {
        val d = Decimal128.fromDouble(0.0)
        assertTrue(d.isZero)
        assertTrue(!d.isNegative)
    }

    @Test fun negativeZero() {
        val d = Decimal128.fromDouble(-0.0)
        assertTrue(d.isZero)
        assertTrue(d.isNegative)
    }

    @Test fun positiveInfinity() {
        assertTrue(Decimal128.fromDouble(Double.POSITIVE_INFINITY).isPositiveInfinity)
    }

    @Test fun negativeInfinity() {
        assertTrue(Decimal128.fromDouble(Double.NEGATIVE_INFINITY).isNegativeInfinity)
    }

    @Test fun nan() {
        assertTrue(Decimal128.fromDouble(Double.NaN).isNaN)
    }

    @Test fun one() {
        assertEquals("1", Decimal128.fromDouble(1.0).toString())
    }

    @Test fun negativeOne() {
        assertEquals("-1", Decimal128.fromDouble(-1.0).toString())
    }

    @Test fun smallInteger() {
        assertEquals("42", Decimal128.fromDouble(42.0).toString())
    }

    @Test fun powerOfTwo() {
        assertEquals("256", Decimal128.fromDouble(256.0).toString())
    }

    @Test fun half() {
        assertEquals("0.5", Decimal128.fromDouble(0.5).toPlainString())
    }

    @Test fun quarter() {
        assertEquals("0.25", Decimal128.fromDouble(0.25).toPlainString())
    }

    @Test fun pointOneRoundTrip() {
        val d = Decimal128.fromDouble(0.1)
        assertEquals(0.1, d.toDouble())
    }

    @Test fun pointTwoRoundTrip() {
        val d = Decimal128.fromDouble(0.2)
        assertEquals(0.2, d.toDouble())
    }

    @Test fun doubleMaxValue() {
        val d = Decimal128.fromDouble(Double.MAX_VALUE)
        assertEquals(Double.MAX_VALUE, d.toDouble())
    }

    @Test fun fromDoubleLargeExactDecimals() {
        // Each expected value is the exact binary value of the double, rounded
        // to 34 digits, half-even.
        assertEquals(
            "1.797693134862315708145274237317044E+308",
            Decimal128.fromDouble(Double.MAX_VALUE).toString(),
        )
        assertEquals(
            "1.071508607186267320948425049060002E+301",
            Decimal128.fromDouble(2.0.pow(1000)).toString(),
        )
        assertEquals(
            "1.606938044258990275541962092341163E+60",
            Decimal128.fromDouble(2.0.pow(200)).toString(),
        )
        assertEquals(
            "1.641022202085112483038361255377408E+44",
            Decimal128.fromDouble(123456789.0 * 2.0.pow(120)).toString(),
        )
    }

    @Test fun fromDoubleRoundTripsAcrossExponentRange() {
        // Every positive binary exponent, and each double has to come back
        // exactly.
        for (n in 1..1023) {
            val powerOfTwo = 2.0.pow(n)
            assertEquals(powerOfTwo, Decimal128.fromDouble(powerOfTwo).toDouble(), "2^$n")
            val withMantissa = 1.3333333333333333 * powerOfTwo
            if (withMantissa.isFinite()) {
                assertEquals(withMantissa, Decimal128.fromDouble(withMantissa).toDouble(), "1.333*2^$n")
            }
        }
    }

    @Test fun doubleMinValue() {
        val d = Decimal128.fromDouble(Double.MIN_VALUE)
        assertTrue(d.isFinite)
        assertTrue(!d.isZero)
        assertEquals(Double.MIN_VALUE, d.toDouble())
    }

    @Test fun doubleMinNormal() {
        val minNormal = Double.MIN_VALUE * (1L shl 52).toDouble()
        assertEquals(minNormal, Decimal128.fromDouble(minNormal).toDouble())
    }

    @Test fun negativeDoubleMaxValue() {
        val d = Decimal128.fromDouble(-Double.MAX_VALUE)
        assertEquals(-Double.MAX_VALUE, d.toDouble())
    }

    // Each of these 34-digit values lies very close to the midpoint between two
    // doubles, so toDouble has to get the last bit right. The expected doubles
    // come from Java's BigDecimal, which rounds correctly.
    private fun assertToDouble(dec: String, expected: String) {
        val got = Decimal128.parse(dec).toDouble()
        assertEquals(expected.toDouble().toRawBits(), got.toRawBits(), "toDouble($dec)")
    }

    @Test fun correctlyRoundedNearMidpoint1() =
        assertToDouble("-4829736689659058545405649939063298E130", "-4.829736689659059E163")
    @Test fun correctlyRoundedNearMidpoint2() =
        assertToDouble("8032517398709943610301232042302047E231", "8.032517398709944E264")
    @Test fun correctlyRoundedNearMidpoint3() =
        assertToDouble("-5410859074753707492300437011580620E211", "-5.410859074753708E244")
    @Test fun correctlyRoundedNearMidpoint4() =
        assertToDouble("1204915849522118908845863826749468E266", "1.204915849522119E299")
    @Test fun correctlyRoundedNearMidpoint5() =
        assertToDouble("-9267114078547912233136887965417163E266", "-9.267114078547913E299")
    @Test fun correctlyRoundedNearMidpoint6() =
        assertToDouble("-3192826432523529413183318207570976E241", "-3.1928264325235296E274")
    @Test fun correctlyRoundedNearMidpoint7() =
        assertToDouble("-2976808686244104138346458508910533E-223", "-2.9768086862441044E-190")
    @Test fun correctlyRoundedNearMidpoint8() =
        assertToDouble("3249311795926157741599097100719052E-287", "3.249311795926158E-254")
    @Test fun correctlyRoundedNearMidpoint9() =
        assertToDouble("8008728739048427826058919003078754E-221", "8.008728739048428E-188")
    @Test fun correctlyRoundedNearMidpoint10() =
        assertToDouble("4412561770375861630444487986797047E-86", "4.412561770375862E-53")
    @Test fun correctlyRoundedNearMidpoint11() =
        assertToDouble("-8848964612839923724882402215934935E-276", "-8.848964612839924E-243")

    // toDouble rounds with the mode of its context. 0.1 lies between two
    // doubles, closer to the upper one, so nearest and TOWARD_POSITIVE round up,
    // and TOWARD_ZERO and TOWARD_NEGATIVE round down.
    @Test fun toDoubleTowardZeroRoundsDown() {
        val ctx = Decimal128Context(RoundingMode.TOWARD_ZERO)
        assertEquals(0x3fb9999999999999L, Decimal128.parse("0.1").toDouble(ctx).toRawBits())
    }

    @Test fun toDoubleTowardNegativeRoundsDownForPositive() {
        val ctx = Decimal128Context(RoundingMode.TOWARD_NEGATIVE)
        assertEquals(0x3fb9999999999999L, Decimal128.parse("0.1").toDouble(ctx).toRawBits())
    }

    @Test fun toDoubleTowardPositiveRoundsUp() {
        val ctx = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
        assertEquals(0x3fb999999999999aL, Decimal128.parse("0.1").toDouble(ctx).toRawBits())
    }

    @Test fun toDoubleNearestStillRoundsUp() {
        assertEquals(0x3fb999999999999aL, Decimal128.parse("0.1").toDouble().toRawBits())
    }

    // A value far below the smallest subnormal double rounds to zero in nearest,
    // but rounding away from zero lifts it to the smallest subnormal.
    @Test fun toDoubleTinyTowardPositiveGivesSmallestSubnormal() {
        val ctx = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
        assertEquals(1L, Decimal128.parse("1E-6176").toDouble(ctx).toRawBits())
    }

    @Test fun toDoubleTinyNearestGivesZero() {
        assertEquals(0.0, Decimal128.parse("1E-6176").toDouble())
    }

    @Test fun toDoubleNegativeTinyTowardNegativeGivesSmallestSubnormal() {
        val ctx = Decimal128Context(RoundingMode.TOWARD_NEGATIVE)
        assertEquals((1L shl 63) or 1L, Decimal128.parse("-1E-6176").toDouble(ctx).toRawBits())
    }

    // Rounding toward zero turns an overflow into the largest finite double.
    @Test fun toDoubleOverflowTowardZeroGivesMaxValue() {
        val ctx = Decimal128Context(RoundingMode.TOWARD_ZERO)
        assertEquals(Double.MAX_VALUE, Decimal128.parse("1E400").toDouble(ctx))
    }

    @Test fun toDoubleOverflowNearestGivesInfinity() {
        assertEquals(Double.POSITIVE_INFINITY, Decimal128.parse("1E400").toDouble())
    }

    @Test fun fromDoubleExactSmallIntegers() {
        for (i in -100..100) {
            val d = Decimal128.fromDouble(i.toDouble())
            assertEquals(i.toLong(), d.toLong(), "fromDouble($i)")
        }
    }

    @Test fun fromDoublePreservesExactBinaryValue() {
        // 0.1 as a Double is not exactly 0.1. Its exact value is
        // 0.1000000000000000055511151231257827021181583404541015625.
        val d = Decimal128.fromDouble(0.1)
        assertEquals(0.1, d.toDouble())
        assertEquals("0.1000000000000000055511151231257827", d.toString())
    }

    @Test fun roundTripVariousDoubles() {
        val values = doubleArrayOf(
            1.0, -1.0, 0.5, -0.5, 0.1, 0.2, 0.3,
            1.23456789, -9.87654321,
            1e10, 1e-10, 1e100, 1e-100,
            1e300, 1e-300,
            123456789.0, -987654321.0,
        )
        for (v in values) {
            val d = Decimal128.fromDouble(v)
            assertEquals(v, d.toDouble(), "round-trip failed for $v")
        }
    }

    @Test fun subnormalDoubleRoundTrip() {
        val subnormal = Double.MIN_VALUE * 3.0
        val d = Decimal128.fromDouble(subnormal)
        assertEquals(subnormal, d.toDouble(), "subnormal round-trip failed")
    }
}

class FromDoubleHardCasesTest {
    // fromDouble drops low digits on the way, and that makes its value come
    // out a tiny bit too small. These doubles lie so close above a rounding
    // boundary, less than 2e-18 of the last digit, that they round to the wrong
    // side as soon as fromDouble keeps too few digits. The first five go
    // through the loop for a negative exponent, the last two through the one
    // for a positive exponent.
    @Test fun roundsCorrectlyJustAboveARoundingBoundary() {
        val cases = listOf(
            Triple(0x39e4cc30070b024cL, RoundingMode.HALF_EVEN, "8.203209874205996567069157084970562E-30"),
            Triple(0x3a19ff3c08cdc2dfL, RoundingMode.HALF_EVEN, "8.203209874205996567069157084970562E-29"),
            Triple(0x37b71d61e8290b9eL, RoundingMode.HALF_EVEN, "2.653446060235444058902303640847874E-40"),
            Triple(0x37c71d61e8290b9eL, RoundingMode.TOWARD_ZERO, "5.306892120470888117804607281695747E-40"),
            Triple(0x10dd031a1e00ec04L, RoundingMode.TOWARD_ZERO, "1.913562761593907401352720423654414E-227"),
            Triple(0x5094b7857b5b31feL, RoundingMode.HALF_EVEN, "1.535264561964862576922096559729732E+80"),
            Triple(0x6c68f46b9ebe9128L, RoundingMode.HALF_EVEN, "1.680197972643443238359634709602917E+214"),
        )
        for ((bits, mode, expected) in cases) {
            val ctx = Decimal128Context.DEFAULT.with(roundingMode = mode)
            val actual = Decimal128.fromDouble(Double.fromBits(bits), ctx).toString()
            assertEquals(expected, actual, "fromDouble of bits ${bits.toString(16)} in $mode")
        }
    }

    // 5^19 * 2^300 is 10^19 * 2^281, so the first block of 19 digits that
    // fromDouble drops is all zeros.
    @Test fun fromDoubleDropsABlockOfZeros() {
        val x = 19073486328125.0 * 2.0.pow(300)
        assertEquals("3.885337784451458141838923813647038E+103", Decimal128.fromDouble(x).toString())
    }
}

class FromFloatTest {
    @Test fun zero() {
        val d = Decimal128.fromFloat(0.0f)
        assertTrue(d.isZero)
        assertTrue(!d.isNegative)
    }

    @Test fun negativeZero() {
        val d = Decimal128.fromFloat(-0.0f)
        assertTrue(d.isZero)
        assertTrue(d.isNegative)
    }

    @Test fun infinity() {
        assertTrue(Decimal128.fromFloat(Float.POSITIVE_INFINITY).isPositiveInfinity)
        assertTrue(Decimal128.fromFloat(Float.NEGATIVE_INFINITY).isNegativeInfinity)
    }

    @Test fun nan() {
        assertTrue(Decimal128.fromFloat(Float.NaN).isNaN)
    }

    @Test fun exactIntegers() {
        for (i in -100..100) {
            val d = Decimal128.fromFloat(i.toFloat())
            assertEquals(i.toLong(), d.toLong(), "fromFloat($i)")
        }
    }

    @Test fun half() {
        assertEquals("0.5", Decimal128.fromFloat(0.5f).toPlainString())
    }

    @Test fun matchesFromDouble() {
        val values = floatArrayOf(1.0f, -1.0f, 0.5f, 0.1f, 0.25f, 42.0f, 1e10f, 1e-10f)
        for (v in values) {
            assertEquals(
                Decimal128.fromDouble(v.toDouble()),
                Decimal128.fromFloat(v),
                "fromFloat($v) should match fromDouble($v.toDouble())"
            )
        }
    }

    @Test fun roundTrip() {
        val values = floatArrayOf(1.0f, -1.0f, 0.5f, 0.25f, 42.0f, 1e6f)
        for (v in values) {
            val d = Decimal128.fromFloat(v)
            assertEquals(v, d.toFloat(), "round-trip failed for $v")
        }
    }
}

class ToByteDefaultArgsTest {
    @Test fun basic() = assertEquals(42.toByte(), Decimal128.fromLong(42).toByte())
}

class ToUByteDefaultArgsTest {
    @Test fun basic() = assertEquals(200.toUByte(), Decimal128.fromLong(200).toUByte())
}

class ToShortDefaultArgsTest {
    @Test fun basic() = assertEquals(1000.toShort(), Decimal128.fromLong(1000).toShort())
}

class ToUShortDefaultArgsTest {
    @Test fun basic() = assertEquals(60000.toUShort(), Decimal128.fromLong(60000).toUShort())
}

class ToUIntDefaultArgsTest {
    @Test fun basic() = assertEquals(3000000000u, Decimal128.fromLong(3000000000).toUInt())
}

class ToULongDefaultArgsTest {
    @Test fun basic() = assertEquals(42uL, Decimal128.fromLong(42).toULong())

    // The same input as ToLongTest.wrapToZeroRaisesInvalidOperation, for an
    // unsigned result.
    @Test fun wrapToZeroRaisesInvalidOperation() {
        val status = Decimal128Status()
        val d = Decimal128.parse("1237940039285380274899124224E38")
        d.toULong(status = status)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }
}

class ExactConversionsTest {
    @Test fun toByteOrThrow() = assertEquals(42.toByte(), Decimal128.fromLong(42).toByteOrThrow())
    @Test fun toUByteOrThrow() = assertEquals(200.toUByte(), Decimal128.fromLong(200).toUByteOrThrow())
    @Test fun toShortOrThrow() = assertEquals(1000.toShort(), Decimal128.fromLong(1000).toShortOrThrow())
    @Test fun toUShortOrThrow() = assertEquals(60000.toUShort(), Decimal128.fromLong(60000).toUShortOrThrow())
    @Test fun toUIntOrThrow() = assertEquals(3000000000u, Decimal128.fromLong(3000000000).toUIntOrThrow())
    @Test fun toULongOrThrow() = assertEquals(42uL, Decimal128.fromLong(42).toULongOrThrow())

    @Test fun noInexactTrapWhenInexactIsNotSignalled() {
        val ctx = Decimal128Context(RoundingMode.TOWARD_ZERO, traps = setOf(Signal.INEXACT))
        assertEquals(2, Decimal128.parse("2.5").toInt(signalInexact = false, ctx = ctx))
        assertEquals(2u, Decimal128.parse("2.5").toUInt(signalInexact = false, ctx = ctx))
    }

    @Test fun tooLargeAndFractionalThrowsOnlyInvalid() {
        val signed = assertFailsWith<Decimal128Exception> { Decimal128.parse("300.5").toByteOrThrow() }
        assertEquals(setOf(Signal.INVALID_OPERATION), signed.signals)
        val unsigned = assertFailsWith<Decimal128Exception> { Decimal128.parse("300.5").toUByteOrThrow() }
        assertEquals(setOf(Signal.INVALID_OPERATION), unsigned.signals)
    }
}

class ToFloatTest {
    @Test fun basic() = assertEquals(3.14f, Decimal128.parse("3.14").toFloat(), 0.001f)

    @Test fun defaultArgs() {
        val f = Decimal128.parse("2.5").toFloat()
        assertEquals(2.5f, f)
    }

    @Test fun sNaNToFloat() {
        val status = Decimal128Status()
        val snan = Decimal128.parse("sNaN")
        val f = snan.toFloat(Decimal128Context.DEFAULT, status)
        assertTrue(f.isNaN())
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun negativeNaNToFloat() {
        val f = Decimal128.parse("-NaN").toFloat()
        assertTrue(f.isNaN())
        assertTrue(f.toRawBits() < 0)
    }

    @Test fun negativeZeroToFloat() {
        val f = Decimal128.NEGATIVE_ZERO.toFloat()
        assertEquals(-0.0f, f)
    }

    @Test fun subnormalToFloat() {
        val status = Decimal128Status()
        val tiny = Decimal128.parse("1E-45")
        val f = tiny.toFloat(Decimal128Context.DEFAULT, status)
        assertTrue(f > 0f)
        assertTrue(status.isRaised(Signal.UNDERFLOW))
    }

    @Test fun inexactToFloat() {
        val status = Decimal128Status()
        val pi = Decimal128.parse("3.141592653589793238462643383279503")
        pi.toFloat(Decimal128Context.DEFAULT, status)
        assertTrue(status.isRaised(Signal.INEXACT))
    }

    // toFloat rounds with the mode of its context, as toDouble does.
    @Test fun toFloatTowardZeroRoundsDown() {
        val ctx = Decimal128Context(RoundingMode.TOWARD_ZERO)
        assertEquals(0x3dccccccL.toInt(), Decimal128.parse("0.1").toFloat(ctx).toRawBits())
    }

    @Test fun toFloatNearestStillRoundsUp() {
        assertEquals(0x3dcccccdL.toInt(), Decimal128.parse("0.1").toFloat().toRawBits())
    }

    @Test fun toFloatTinyTowardPositiveGivesSmallestSubnormal() {
        val ctx = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
        assertEquals(1, Decimal128.parse("1E-6176").toFloat(ctx).toRawBits())
    }

    @Test fun toFloatOverflowTowardZeroGivesMaxValue() {
        val ctx = Decimal128Context(RoundingMode.TOWARD_ZERO)
        assertEquals(Float.MAX_VALUE, Decimal128.parse("1E400").toFloat(ctx))
    }

    // Just below the smallest normal float, so it underflows, even though it
    // rounds up to that normal.
    @Test fun roundingUpToTheSmallestNormalStillUnderflows() {
        val status = Decimal128Status()
        val f = Decimal128.parse("1.175494298273595095788096377582386E-38").toFloat(status = status)
        assertEquals(Float.fromBits(0x00800000), f)
        assertTrue(status.isRaised(Signal.UNDERFLOW))
        assertTrue(status.isRaised(Signal.INEXACT))
    }
}

class ToDoubleExtraTest {
    @Test fun sNaNToDouble() {
        val status = Decimal128Status()
        val snan = Decimal128.parse("sNaN")
        val d = snan.toDouble(Decimal128Context.DEFAULT, status)
        assertTrue(d.isNaN())
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun negativeNaNToDouble() {
        val d = Decimal128.parse("-NaN").toDouble()
        assertTrue(d.isNaN())
        assertTrue(d.toRawBits() < 0)
    }

    @Test fun subnormalToDouble() {
        val status = Decimal128Status()
        val tiny = Decimal128.parse("5E-324")
        val d = tiny.toDouble(Decimal128Context.DEFAULT, status)
        assertTrue(d > 0.0)
        assertTrue(status.isRaised(Signal.UNDERFLOW))
    }

    // Just below the smallest normal double, so they underflow, even though they
    // round up to that normal. The second one only underflows because we check
    // for tininess before rounding.
    @Test fun roundingUpToTheSmallestNormalStillUnderflows() {
        for (text in listOf(
            "2.225073858507201197815615526864950E-308",
            "2.225073858507201321332026987176586E-308",
        )) {
            val status = Decimal128Status()
            val d = Decimal128.parse(text).toDouble(status = status)
            assertEquals(Double.fromBits(0x0010000000000000L), d, text)
            assertTrue(status.isRaised(Signal.UNDERFLOW), text)
            assertTrue(status.isRaised(Signal.INEXACT), text)
        }
    }

    @Test fun theSmallestNormalDoesNotUnderflow() {
        val status = Decimal128Status()
        val d = Decimal128.parse("2.225073858507201383090232717332405E-308").toDouble(status = status)
        assertEquals(Double.fromBits(0x0010000000000000L), d)
        assertTrue(!status.isRaised(Signal.UNDERFLOW))
    }

    @Test fun overflowToDouble() {
        val status = Decimal128Status()
        val huge = Decimal128.parse("1E309")
        val d = huge.toDouble(Decimal128Context.DEFAULT, status)
        assertTrue(d.isInfinite())
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    @Test fun exactDoubleNotInexact() {
        val status = Decimal128Status()
        val exact = Decimal128.parse("0.5")
        exact.toDouble(Decimal128Context.DEFAULT, status)
        assertTrue(!status.isRaised(Signal.INEXACT))
    }

    @Test fun exactLargeCoefficientCohortNotInexact() {
        // 10^16 is exact in binary64, so writing it out in 17 digits must not
        // make it inexact.
        val status = Decimal128Status()
        val d = Decimal128.parse("10000000000000000").toDouble(Decimal128Context.DEFAULT, status)
        assertEquals(1.0E16, d)
        assertTrue(!status.isRaised(Signal.INEXACT))
    }

    @Test fun exactPowerOfTwoNotInexact() {
        // 2^60 has 19 digits and no trailing zeros, but it is still exact in
        // binary64.
        val status = Decimal128Status()
        val d = Decimal128.parse("1152921504606846976").toDouble(Decimal128Context.DEFAULT, status)
        assertEquals(1152921504606846976.0, d)
        assertTrue(!status.isRaised(Signal.INEXACT))
    }

    @Test fun inexactSeventeenDigitsStillSignals() {
        val status = Decimal128Status()
        Decimal128.parse("12345678901234567").toDouble(Decimal128Context.DEFAULT, status)
        assertTrue(status.isRaised(Signal.INEXACT))
    }
}

class ToFloatExtraTest {
    @Test fun overflowToFloat() {
        val status = Decimal128Status()
        val huge = Decimal128.parse("1E39")
        val f = huge.toFloat(Decimal128Context.DEFAULT, status)
        assertTrue(f.isInfinite())
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    @Test fun positiveInfinityToFloat() = assertEquals(Float.POSITIVE_INFINITY, Decimal128.POSITIVE_INFINITY.toFloat())
    @Test fun negativeInfinityToFloat() = assertEquals(Float.NEGATIVE_INFINITY, Decimal128.NEGATIVE_INFINITY.toFloat())

    @Test fun defaultStatusOnly() {
        val status = Decimal128Status()
        Decimal128.parse("2.5").toFloat(status = status)
        assertTrue(!status.isRaised(Signal.INEXACT))
    }

    @Test fun ctxOnlyNoStatus() {
        val f = Decimal128.parse("2.5").toFloat(Decimal128Context.DEFAULT)
        assertEquals(2.5f, f)
    }

    @Test fun exactFloatNotInexact() {
        val status = Decimal128Status()
        val exact = Decimal128.parse("0.5")
        exact.toFloat(Decimal128Context.DEFAULT, status)
        assertTrue(!status.isRaised(Signal.INEXACT))
    }

    @Test fun roundTripEqualButInexactStillSignals() {
        // 2^-50 has 35 digits, so this is 2^-50 rounded to 34 digits. It isn't
        // 2^-50 itself, but it rounds to it as a float, and that is inexact.
        val status = Decimal128Status()
        val twoPowMinus50 = Float.fromBits(77 shl 23)
        val d = Decimal128.parse("8.881784197001252323389053344726562E-16")
        val f = d.toFloat(Decimal128Context.DEFAULT, status)
        assertEquals(twoPowMinus50, f)
        assertTrue(status.isRaised(Signal.INEXACT))
    }

    @Test fun exactFloatLongCohortNotInexact() {
        // 2^24 is exact in a float, with or without trailing zeros.
        val status = Decimal128Status()
        val f = Decimal128.parse("16777216.00").toFloat(Decimal128Context.DEFAULT, status)
        assertEquals(16777216.0f, f)
        assertTrue(!status.isRaised(Signal.INEXACT))
    }
}

class ToDoubleLargeExpTest {

    @Test fun toDoubleLargePositiveExponentCorrectlyRounded() {
        // This value lies just above the midpoint between two doubles, so a
        // small error on the low side would round it down, to the double
        // ending in 9b.
        val d = Decimal128.parse("1629396320480640228097323777015888E+133")
        val expected = Double.fromBits(0x6271af3193aded9cL)
        assertEquals(expected, d.toDouble())
    }

    @Test fun toDoubleLargePositiveExponentBatch() {
        // A few more values with a large positive exponent.
        val cases = listOf(
            "9999999999999999999999999999999999E+33" to 1e+67,
            "1234567890123456789012345678901234E+100" to 1.234567890123457e+133,
            "5555555555555555555555555555555555E+200" to 5.555555555555555e+233,
        )
        for ((input, expected) in cases) {
            val result = Decimal128.parse(input).toDouble()
            assertEquals(expected, result, "toDouble($input)")
        }
    }

    // The coefficient is 144115188075856 * 2^64, and times 5^3 it has exactly
    // 55 + 64 bits. So the bits below the 55 we keep are one whole word of
    // zeros, and the conversion is exact.
    @Test fun toDoubleDropsAWholeWordOfZeros() {
        val d = Decimal128.parse("2658455991569834106990855555383296E3")
        assertEquals(2.658455991569834E36, d.toDouble())
    }
}

class OutOfRangeIntConversionTest {

    @Test fun nanToIntIsZero() = assertEquals(0, Decimal128.NaN.toInt())

    @Test fun positiveInfinityToIntBecomesMax() =
        assertEquals(Int.MAX_VALUE, Decimal128.POSITIVE_INFINITY.toInt())

    @Test fun negativeInfinityToIntBecomesMin() =
        assertEquals(Int.MIN_VALUE, Decimal128.NEGATIVE_INFINITY.toInt())

    @Test fun overflowPositiveToIntBecomesMax() =
        assertEquals(Int.MAX_VALUE, Decimal128.parse("2147483648").toInt())

    @Test fun overflowNegativeToIntBecomesMin() =
        assertEquals(Int.MIN_VALUE, Decimal128.parse("-2147483649").toInt())

    @Test fun nanToLongIsZero() = assertEquals(0L, Decimal128.NaN.toLong())

    @Test fun overflowToLongBecomesMax() =
        assertEquals(Long.MAX_VALUE, Decimal128.parse("1E40").toLong())

    @Test fun nanToByteIsZero() = assertEquals(0.toByte(), Decimal128.NaN.toByte())

    @Test fun overflowToByteBecomesMax() =
        assertEquals(Byte.MAX_VALUE, Decimal128.parse("200").toByte())

    @Test fun nanToUIntIsZero() = assertEquals(0u, Decimal128.NaN.toUInt())

    @Test fun negativeToUIntIsZero() = assertEquals(0u, Decimal128.parse("-1").toUInt())

    @Test fun negativeInfinityToUIntIsZero() =
        assertEquals(0u, Decimal128.NEGATIVE_INFINITY.toUInt())

    @Test fun overflowToUIntBecomesMax() =
        assertEquals(UInt.MAX_VALUE, Decimal128.parse("4294967296").toUInt())

    // The OrThrow variants throw instead.
    @Test fun nanToIntExactThrows() {
        assertFailsWith<Decimal128Exception> { Decimal128.NaN.toIntOrThrow() }
    }

    @Test fun overflowToIntExactThrows() {
        assertFailsWith<Decimal128Exception> { Decimal128.parse("2147483648").toIntOrThrow() }
    }
}

class BinaryNaNTest {
    @Test fun doubleNaNPayloadSurvivesTheRoundTrip() {
        val d = Double.fromBits(0x7FF8000000000123L)
        assertEquals(d.toRawBits(), Decimal128.fromDouble(d).toDouble().toRawBits())
    }

    @Test fun floatNaNPayloadSurvivesTheRoundTrip() {
        val f = Float.fromBits(0x7FC00123)
        assertEquals(f.toRawBits(), Decimal128.fromFloat(f).toFloat().toRawBits())
    }

    @Test fun negativeDoubleNaNKeepsItsSign() {
        assertTrue(Decimal128.fromDouble(Double.fromBits(-0x8000000000000L)).isNegative)
    }

    @Test fun signalingDoubleNaNRaisesInvalid() {
        val status = Decimal128Status()
        val x = Decimal128.fromDouble(Double.fromBits(0x7FF0000000000123L), status = status)
        assertTrue(x.isQuietNaN)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }
}
