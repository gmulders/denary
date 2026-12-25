package io.github.gmulders.denary.trig

import io.github.gmulders.denary.*
import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.quantize.*
import io.github.gmulders.denary.internal.*

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PiScaledTrigTest {

    private fun assertDecimalEquals(expected: String, actual: Decimal128, msg: String = "") {
        val exp = Decimal128.parse(expected)
        assertEquals(exp.toString(), actual.toString(), "$msg: expected=$expected actual=$actual")
    }

    @Test
    fun sinPiSpecialCases() {
        assertEquals(Decimal128.ZERO, sinPi(Decimal128.ZERO))
        assertEquals(Decimal128.NEGATIVE_ZERO, sinPi(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, sinPi(Decimal128.NaN).isNaN)
        assertEquals(true, sinPi(Decimal128.POSITIVE_INFINITY).isNaN)
        assertEquals(true, sinPi(Decimal128.NEGATIVE_INFINITY).isNaN)
    }

    @Test
    fun sinPiExactValues() {
        assertEquals("0", sinPi(Decimal128.ONE).toString(), "sinPi(1)")
        assertEquals("-0", sinPi(Decimal128.NEGATIVE_ONE).toString(), "sinPi(-1)")
        assertEquals("1", sinPi(Decimal128.parse("0.5")).toString(), "sinPi(0.5)")
        assertEquals("-1", sinPi(Decimal128.parse("-0.5")).toString(), "sinPi(-0.5)")
        assertEquals("0", sinPi(Decimal128.parse("2")).toString(), "sinPi(2)")
        assertEquals("-1", sinPi(Decimal128.parse("1.5")).toString(), "sinPi(1.5)")
        assertEquals("1", sinPi(Decimal128.parse("-1.5")).toString(), "sinPi(-1.5)")
    }

    @Test
    fun sinPiBasicValues() {
        assertDecimalEquals("0.5877852522924731291687059546390728", sinPi(Decimal128.parse("0.2")), "sinPi(0.2)")
    }

    @Test
    fun sinPiSymmetry() {
        val pos = sinPi(Decimal128.parse("0.3"))
        val neg = sinPi(Decimal128.parse("-0.3"))
        assertEquals(pos.negate().toString(), neg.toString(), "sinPi(-0.3) = -sinPi(0.3)")
    }

    @Test
    fun cosPiSpecialCases() {
        assertEquals(Decimal128.ONE, cosPi(Decimal128.ZERO))
        assertEquals(Decimal128.ONE, cosPi(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, cosPi(Decimal128.NaN).isNaN)
        assertEquals(true, cosPi(Decimal128.POSITIVE_INFINITY).isNaN)
    }

    @Test
    fun cosPiExactValues() {
        assertEquals("-1", cosPi(Decimal128.ONE).toString(), "cosPi(1)")
        assertEquals("1", cosPi(Decimal128.parse("2")).toString(), "cosPi(2)")
        assertEquals("0", cosPi(Decimal128.parse("0.5")).toString(), "cosPi(0.5)")
        assertEquals("0", cosPi(Decimal128.parse("1.5")).toString(), "cosPi(1.5)")
        assertEquals("-1", cosPi(Decimal128.parse("-1")).toString(), "cosPi(-1)")
    }

    @Test
    fun cosPiEvenSymmetry() {
        val pos = cosPi(Decimal128.parse("0.3"))
        val neg = cosPi(Decimal128.parse("-0.3"))
        assertEquals(pos.toString(), neg.toString(), "cosPi(-0.3) = cosPi(0.3)")
    }

    @Test
    fun tanPiSpecialCases() {
        assertEquals(Decimal128.ZERO, tanPi(Decimal128.ZERO))
        assertEquals(Decimal128.NEGATIVE_ZERO, tanPi(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, tanPi(Decimal128.NaN).isNaN)
        assertEquals(true, tanPi(Decimal128.POSITIVE_INFINITY).isNaN)
    }

    @Test
    fun tanPiExactValues() {
        // Section 9.2.1: tanPi(2n + 1) is -0 for n >= 0.
        assertEquals("-0", tanPi(Decimal128.ONE).toString(), "tanPi(1)")
        assertEquals("1", tanPi(Decimal128.parse("0.25")).toString(), "tanPi(0.25)")
        assertEquals("-1", tanPi(Decimal128.parse("0.75")).toString(), "tanPi(0.75)")
    }

    @Test
    fun asinPiExactValues() {
        assertEquals("0", asinPi(Decimal128.ZERO).toString(), "asinPi(0)")
        assertEquals("0.5", asinPi(Decimal128.ONE).toString(), "asinPi(1)")
        assertEquals("-0.5", asinPi(Decimal128.NEGATIVE_ONE).toString(), "asinPi(-1)")
        assertEquals(true, asinPi(Decimal128.parse("2")).isNaN, "asinPi(2) domain")
        assertDecimalEquals("3.929751645913601180212007226062486E-18",
            asinPi(Decimal128.parse("1.234567890123456789012345678901234E-17")), "asinPi(34-digit tiny)")
    }

    @Test
    fun acosPiExactValues() {
        assertEquals("0.5", acosPi(Decimal128.ZERO).toString(), "acosPi(0)")
        assertEquals("0", acosPi(Decimal128.ONE).toString(), "acosPi(1)")
        assertEquals("1", acosPi(Decimal128.NEGATIVE_ONE).toString(), "acosPi(-1)")
    }

    // acosPi(x) is about 0.5 - x/π. For x = 2E-34, x/π is 6.4E-35, more than
    // half a unit in the last digit of 0.5, so the result steps off 0.5.
    @Test
    fun acosPiTinyPositiveStepsDown() {
        assertEquals("0.4999999999999999999999999999999999",
            acosPi(Decimal128.parse("2E-34")).toString(), "acosPi(2E-34)")
    }

    @Test
    fun acosPiTinyNegativeStepsUp() {
        assertEquals("0.5000000000000000000000000000000001",
            acosPi(Decimal128.parse("-2E-34")).toString(), "acosPi(-2E-34)")
    }

    // For 9.99E-35, x/π is only 3.2E-35, so the result stays at 0.5.
    @Test
    fun acosPiTinyStaysAtHalf() {
        assertEquals("0.5000000000000000000000000000000000",
            acosPi(Decimal128.parse("9.99E-35")).toString(), "acosPi(9.99E-35)")
    }

    @Test
    fun atanPiExactValues() {
        assertEquals("0", atanPi(Decimal128.ZERO).toString(), "atanPi(0)")
        assertEquals("0.25", atanPi(Decimal128.ONE).toString(), "atanPi(1)")
        assertEquals("-0.25", atanPi(Decimal128.NEGATIVE_ONE).toString(), "atanPi(-1)")
        assertEquals("0.5", atanPi(Decimal128.POSITIVE_INFINITY).toString(), "atanPi(+Inf)")
        assertEquals("-0.5", atanPi(Decimal128.NEGATIVE_INFINITY).toString(), "atanPi(-Inf)")
        assertDecimalEquals("3.929751645913601180212007226062486E-18",
            atanPi(Decimal128.parse("1.234567890123456789012345678901234E-17")), "atanPi(34-digit tiny)")
    }

    @Test
    fun atan2PiExactValues() {
        val one = Decimal128.ONE
        val negOne = Decimal128.NEGATIVE_ONE
        val cases = listOf(
            Triple(one, one, "0.25"),
            Triple(one, negOne, "0.75"),
            Triple(negOne, one, "-0.25"),
            Triple(negOne, negOne, "-0.75"),
            Triple(one, Decimal128.ZERO, "0.5"),
            Triple(negOne, Decimal128.ZERO, "-0.5"),
            Triple(Decimal128.ZERO, negOne, "1"),
            Triple(Decimal128.NEGATIVE_ZERO, negOne, "-1"),
        )
        for ((y, x, expected) in cases) {
            for (mode in RoundingMode.entries) {
                val status = Decimal128Status()
                val r = atan2Pi(y, x, Decimal128Context(roundingMode = mode), status)
                assertEquals(expected, r.toString(), "atan2Pi($y, $x) [$mode]")
                assertTrue(!status.isRaised(Signal.INEXACT), "atan2Pi($y, $x) [$mode]: spurious INEXACT")
            }
        }
    }

    @Test
    fun atan2PiSmallRatioGuardDigits() {
        // The same ratios as in TrigTest.atan2SmallRatioGuardDigits, for
        // atan2Pi. The expected values come from mpmath.
        val cases = listOf(
            Triple("7352580509257903909527697290991307E-39", "3", "7.801330216847850034011327834878339E-7"),
            Triple("8928652733404654739945849122317988E-39", "3", "9.473594784454118452747009381120397E-7"),
            Triple("4011773139680191870982648677520711E-39", "3", "4.256623504953430787081640397492499E-7"),
            Triple("5579771949615404857702921030329392E-39", "3", "5.920321914038464235300687227194541E-7"),
            Triple("1.234567890123456789012345678901234E-4", "3", "0.00001309917214565081638700276000252511"),
            Triple("2.5E-3", "7", "0.0001136820973750743253648243821669257"),
            Triple("0.0123456789", "1", "0.003929552011712801473940680662967635"),
            Triple("0.099", "1", "0.03141032802353246747781910062770567"),
        )
        for ((yStr, xStr, expected) in cases) {
            assertDecimalEquals(expected, atan2Pi(Decimal128.parse(yStr), Decimal128.parse(xStr)),
                "atan2Pi($yStr, $xStr)")
        }
    }

    @Test
    fun atan2PiTinyRatioCubicTerm() {
        // Ratios just under 1E-17, where the r^3/3 term is big enough to
        // change the last digit. Expected values come from mpmath.
        val cases = listOf(
            "9.474045082169129040242997101159017E-18" to "3.015682211805357205349985973469098E-18",
            "8.511711798964429116911386722056506E-18" to "2.709362013957595577726755914624381E-18",
            "6.909915092542254654798796070732710E-18" to "2.199494286646782464479270158405115E-18",
            "7.884972038229349152491702629335782E-18" to "2.509864552051156076546522123971809E-18",
            "5.451009865762726634078751119386879E-18" to "1.735110329957653581730298532475287E-18",
            "4.624366234641039597314315238255791E-18" to "1.471981489820753940843859694151364E-18",
            // Deeper ratios where the cubic term no longer matters.
            "1.5E-30" to "4.774648292756860073066512901175431E-31",
            "7E-45" to "2.228169203286534700764372687215201E-45",
        )
        for ((yStr, expected) in cases) {
            assertDecimalEquals(expected, atan2Pi(Decimal128.parse(yStr), Decimal128.ONE),
                "atan2Pi($yStr, 1)")
        }
    }

    @Test
    fun atan2PiCubicTermNearOneAndOneHalf() {
        // A tiny ratio with negative x, and a huge ratio with either sign of
        // x. The r^3/3 term of atan is far below the last digit here, but the
        // results lie so close to a representable number that it still
        // decides the directed roundings. Expected values come from mpmath.
        val small = "9896016858810883479660694397598789E-52"
        val cases = listOf(
            Triple(small, "-1", listOf(
                "0.9999999999999999996849999999999034",
                "0.9999999999999999996849999999999035",
                "0.9999999999999999996849999999999034",
            )),
            Triple("1", small, listOf(
                "0.4999999999999999996849999999999034",
                "0.4999999999999999996849999999999035",
                "0.4999999999999999996849999999999034",
            )),
            Triple("1", "-$small", listOf(
                "0.5000000000000000003150000000000965",
                "0.5000000000000000003150000000000966",
                "0.5000000000000000003150000000000965",
            )),
        )
        val modes = listOf(RoundingMode.TOWARD_ZERO, RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE)
        for ((yStr, xStr, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val result = atan2Pi(Decimal128.parse(yStr), Decimal128.parse(xStr), Decimal128Context(roundingMode = mode))
                assertEquals(want, result.toString(), "atan2Pi($yStr, $xStr) [$mode]")
            }
        }
    }

    @Test
    fun piScaledPythagoreanIdentity() {
        val x = Decimal128.parse("0.3")
        val s = sinPi(x)
        val c = cosPi(x)
        val s2 = multiply(s, s)
        val c2 = multiply(c, c)
        val sum = add(s2, c2)
        val reduced = trim(sum)
        assertEquals("1", reduced.toString(), "sinPi^2(0.3) + cosPi^2(0.3) should round to 1")
    }

    @Test
    fun sinPiTinyXCubicTermNotNegligible() {
        // Near the top of this decade, (π*x)^3/6 is still about half a unit in
        // the last digit.
        val x = Decimal128.parse("9906633578025756018485131213809969E-51")
        val result = sinPi(x)
        assertDecimalEquals("3.112260727053168285268999517603486E-17", result, "sinPi near top of -18 decade")
    }

    // 9.99...9E-19 and 1E-18 are neighbors, and their sinPi and tanPi round to
    // the same number.
    @Test
    fun sinPiAndTanPiOfTwoNeighborsNear1EMinus18() {
        val expected = "3.141592653589793238462643383279503E-18"
        for (x in listOf("9.999999999999999999999999999999999E-19", "1.000000000000000000000000000000000E-18")) {
            assertDecimalEquals(expected, sinPi(Decimal128.parse(x)), "sinPi($x)")
            assertDecimalEquals(expected, tanPi(Decimal128.parse(x)), "tanPi($x)")
        }
    }

    @Test
    fun sinPiTanPiSmallAngleSeriesBand() {
        // From adjusted exponent -38 to -13 sinPi and tanPi add up their series,
        // because the general path keeps a fixed number of decimals and would
        // lose digits here. The expected values come from mpmath at 90 digits.
        val cases = listOf(
            Triple("1.234567890123456789012345678901234E-38",
                "3.878509413969702905342062776052042E-38", "3.878509413969702905342062776052042E-38"),
            Triple("7.777777777777777777777777777777777E-30",
                "2.443460952792061407693167075884058E-29", "2.443460952792061407693167075884058E-29"),
            Triple("-3.333333333333333333333333333333333E-36",
                "-1.047197551196597746154214461093168E-35", "-1.047197551196597746154214461093168E-35"),
            // At the top of the band the cubic term is visible, and sin and
            // tan land on different 34th digits.
            Triple("9.999999999999999999999999999999999E-18",
                "3.141592653589793238462643383279502E-17", "3.141592653589793238462643383279504E-17"),
        )
        for ((input, sinExpected, tanExpected) in cases) {
            val x = Decimal128.parse(input)
            assertDecimalEquals(sinExpected, sinPi(x), "sinPi($input)")
            assertDecimalEquals(tanExpected, tanPi(x), "tanPi($input)")
        }
    }

    @Test
    fun roundToDecimal128ScaledSmallResult() {
        val small = io.github.gmulders.denary.internal.UInt256(0uL, 0uL, 0uL, 12345uL)
        val result = roundToDecimal128Scaled(small, false, RoundingMode.HALF_EVEN, null, scale = 10)
        assertEquals("0.0000012345", result.toString())
    }

    // Three inputs next to a point where a function switches method. sinPi
    // just under 0.5 still lies five units in the last digit below 1. acosPi of
    // an x near 1E-34 needs every digit of x. And atanPi just below 1E-17 still
    // needs x^3/3, which is worth a tenth of a unit there.
    @Test
    fun inputsNextToASwitchOfMethod() {
        val up = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
        val down = Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE)
        assertDecimalEquals("0.9999999999999999999999999999999995",
            sinPi(Decimal128.parse("0.4999999999999999900000000000000001")), "sinPi just under the peak line")
        val tiny = Decimal128.parse("3.141592653589793238462643383279503E-34")
        assertDecimalEquals("0.4999999999999999999999999999999999", acosPi(tiny, up, null), "acosPi(3.14E-34) up")
        assertDecimalEquals("0.4999999999999999999999999999999998", acosPi(tiny, down, null), "acosPi(3.14E-34) down")
        assertDecimalEquals("3.183098861837906715377675267450286E-18",
            atanPi(Decimal128.parse("9.999999999999999999999999999999998E-18")), "atanPi at the tiny cutoff")
    }

    // Here the cubic term of tan(π*x) still crosses a rounding boundary: the
    // true value reads ...479 00118, and π*x alone ...478 99401.
    @Test
    fun tanPiTinyPathRoundsTowardZeroCorrectly() {
        val x = Decimal128.parse("-8.85410087E-19")
        val shifted = Decimal128.parse("1.999999999999999999114589913")
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
        val direct = tanPi(x, ctx, null)
        val reduced = tanPi(shifted, ctx, null)
        assertEquals("-2.781597824733499693579220824239479E-18", direct.toString())
        assertEquals(direct.toString(), reduced.toString(), "tanPi 2-periodicity")
    }

    // Here the cubic term of sin(π*x) still crosses a rounding boundary: the
    // true value reads ...859 4957, and π*x alone ...859 5009.
    @Test
    fun sinPiTinyPathSeesTheCubicTerm() {
        val x = Decimal128.parse("-9.99999999E-19")
        val shifted = Decimal128.parse("1.999999999999999999000000001")
        val ctx = Decimal128Context(roundingMode = RoundingMode.HALF_EVEN)
        val direct = sinPi(x, ctx, null)
        assertEquals("-3.141592650448200584872850144816859E-18", direct.toString())
        assertEquals(direct.toString(), sinPi(shifted, ctx, null).toString(), "sinPi 2-periodicity at $x")
    }

    // At a distance d from 0.5, sinPi lies below 1 by about (π*d)^2/2, which
    // is 4.9E-66 here.
    @Test
    fun sinPiNeverClimbsAboveOneNearItsPeak() {
        val x = Decimal128.parse("0.500000000000000000000000000000001")
        val even = sinPi(x, Decimal128Context(roundingMode = RoundingMode.HALF_EVEN), null)
        val down = sinPi(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("1.000000000000000000000000000000000", even.toString())
        assertEquals("0.9999999999999999999999999999999999", down.toString())
    }

    // Next to the pole at 0.5, cos(π*x) is tiny, and working it out from x
    // itself would lose most of its digits.
    @Test
    fun tanPiKeepsItsDigitsNearThePole() {
        val x = Decimal128.parse("0.500000000000000000000000000000001")
        val even = tanPi(x, Decimal128Context(roundingMode = RoundingMode.HALF_EVEN), null)
        assertEquals("-318309886183790671537767526745028.7", even.toString())
    }

    // IEEE section 9.2.1 makes tanPi(2n + 0.5) +Inf and tanPi(2n + 1.5) -Inf,
    // both with divideByZero.
    @Test
    fun tanPiAtAHalfIntegerIsASignedInfinity() {
        for ((text, negative) in listOf("0.5" to false, "-0.5" to true, "1.5" to true, "-1.5" to false,
                                        "2.5" to false, "99999999999999999999999999999999.5" to true)) {
            val s = Decimal128Status()
            val r = tanPi(Decimal128.parse(text), Decimal128Context.DEFAULT, s)
            assertTrue(r.isInfinite, "tanPi($text) = $r, not an infinity")
            assertEquals(negative, r.isNegative, "tanPi($text) = $r, wrong sign")
            assertTrue(s.isRaised(Signal.DIVISION_BY_ZERO), "tanPi($text): DIVISION_BY_ZERO missing")
        }
    }

    // Here (1 - x)/(1 + x) is about 1.5E-8, where its square root is steep and
    // stretches any error in it. The true value is
    // 0.000077969680318291812414744195833285098551....
    @Test
    fun acosPiKeepsItsDigitsCloseToOne() {
        val x = Decimal128.parse("0.99999997")
        val even = acosPi(x, Decimal128Context(roundingMode = RoundingMode.HALF_EVEN), null)
        val down = acosPi(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("0.00007796968031829181241474419583328510", even.toString())
        assertEquals("0.00007796968031829181241474419583328509", down.toString())
    }
}
