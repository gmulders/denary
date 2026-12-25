package io.github.gmulders.denary.trig

import io.github.gmulders.denary.*
import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.quantize.*

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HyperbolicTest {

    private fun assertDecimalEquals(expected: String, actual: Decimal128, msg: String = "") {
        val exp = Decimal128.parse(expected)
        assertEquals(exp.toString(), actual.toString(), "$msg: expected=$expected actual=$actual")
    }

    @Test
    fun sinhSpecialCases() {
        assertEquals(Decimal128.ZERO, sinh(Decimal128.ZERO))
        assertEquals(Decimal128.NEGATIVE_ZERO, sinh(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, sinh(Decimal128.NaN).isNaN)
        assertEquals(Decimal128.POSITIVE_INFINITY, sinh(Decimal128.POSITIVE_INFINITY))
        assertEquals(Decimal128.NEGATIVE_INFINITY, sinh(Decimal128.NEGATIVE_INFINITY))
    }

    @Test
    fun sinhBasicValues() {
        assertDecimalEquals("0.1001667500198440258237293835219050", sinh(Decimal128.parse("0.1")), "sinh(0.1)")
        assertDecimalEquals("0.5210953054937473616224256264114916", sinh(Decimal128.parse("0.5")), "sinh(0.5)")
        assertDecimalEquals("1.175201193643801456882381850595601", sinh(Decimal128.parse("1")), "sinh(1)")
    }

    @Test
    fun sinhOddSymmetry() {
        val pos = sinh(Decimal128.parse("1"))
        val neg = sinh(Decimal128.parse("-1"))
        assertEquals(pos.negate().toString(), neg.toString(), "sinh(-1) = -sinh(1)")
    }

    @Test
    fun sinhLargerValues() {
        assertDecimalEquals("3.626860407847018767668213982801262", sinh(Decimal128.parse("2")), "sinh(2)")
        assertDecimalEquals("10.01787492740990189897459361946583", sinh(Decimal128.parse("3")), "sinh(3)")
        assertDecimalEquals("2592352764293536232043.726661466743", sinh(Decimal128.parse("50")), "sinh(50)")
        assertDecimalEquals("-2592352764293536232043.726661466743", sinh(Decimal128.parse("-50")), "sinh(-50)")
        assertDecimalEquals("-221206.6960033300869595608608116515", sinh(Decimal128.parse("-13")), "sinh(-13)")
    }

    @Test
    fun sinhSeriesNearABreakpoint() {
        // Between 1E-17 and 1E-10 sinh adds up its series. For these inputs the
        // true value lies just above a representable number or a tie, so even
        // the smallest terms decide the rounding. Expected values come from
        // mpmath.
        val cases = listOf(
            Triple("7488872387254168494950741019658904E-50", RoundingMode.TOWARD_ZERO, "7.488872387254168494950741019658911E-17"),
            Triple("7488872387254168494950741019658904E-50", RoundingMode.TOWARD_POSITIVE, "7.488872387254168494950741019658912E-17"),
            Triple("8328117702038602411704911497999699E-45", RoundingMode.HALF_EVEN, "8.328117702038602411705007767631996E-12"),
            Triple("7587063837834285101557659651122501E-44", RoundingMode.TOWARD_ZERO, "7.587063837834285101564938621707584E-11"),
            Triple("7587063837834285101557659651122501E-44", RoundingMode.TOWARD_POSITIVE, "7.587063837834285101564938621707585E-11"),
        )
        for ((xStr, mode, expected) in cases) {
            val result = sinh(Decimal128.parse(xStr), Decimal128Context(roundingMode = mode))
            assertEquals(expected, result.toString(), "sinh($xStr) [$mode]")
        }
    }

    @Test
    fun coshSpecialCases() {
        assertEquals(Decimal128.ONE, cosh(Decimal128.ZERO))
        assertEquals(Decimal128.ONE, cosh(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, cosh(Decimal128.NaN).isNaN)
        assertEquals(Decimal128.POSITIVE_INFINITY, cosh(Decimal128.POSITIVE_INFINITY))
        assertEquals(Decimal128.POSITIVE_INFINITY, cosh(Decimal128.NEGATIVE_INFINITY))
    }

    @Test
    fun coshBasicValues() {
        assertDecimalEquals("1.005004168055803598987978442968342", cosh(Decimal128.parse("0.1")), "cosh(0.1)")
        assertDecimalEquals("1.127625965206380785226225161402672", cosh(Decimal128.parse("0.5")), "cosh(0.5)")
        assertDecimalEquals("1.543080634815243778477905620757062", cosh(Decimal128.parse("1")), "cosh(1)")
        assertDecimalEquals("74.20994852478784444410610804448771", cosh(Decimal128.parse("5")), "cosh(5)")
        assertDecimalEquals("221206.6960055904163665419151374368", cosh(Decimal128.parse("13")), "cosh(13)")
        assertDecimalEquals("319921746765027474.6113317017577854", cosh(Decimal128.parse("41")), "cosh(41)")
    }

    @Test
    fun coshEvenSymmetry() {
        val pos = cosh(Decimal128.parse("1"))
        val neg = cosh(Decimal128.parse("-1"))
        assertEquals(pos.toString(), neg.toString(), "cosh(-1) = cosh(1)")
    }

    @Test
    fun tanhSpecialCases() {
        assertEquals(Decimal128.ZERO, tanh(Decimal128.ZERO))
        assertEquals(Decimal128.NEGATIVE_ZERO, tanh(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, tanh(Decimal128.NaN).isNaN)
        assertEquals(Decimal128.ONE, tanh(Decimal128.POSITIVE_INFINITY))
        assertEquals(Decimal128.NEGATIVE_ONE, tanh(Decimal128.NEGATIVE_INFINITY))
    }

    @Test
    fun tanhBasicValues() {
        assertDecimalEquals("0.09966799462495581711830508367835218", tanh(Decimal128.parse("0.1")), "tanh(0.1)")
        assertDecimalEquals("0.4621171572600097585023184836436725", tanh(Decimal128.parse("0.5")), "tanh(0.5)")
        assertDecimalEquals("0.7615941559557648881194582826047936", tanh(Decimal128.parse("1")), "tanh(1)")
    }

    @Test
    fun tanhLargerValues() {
        assertDecimalEquals("-0.9999999999999999915032914894168220", tanh(Decimal128.parse("-20")), "tanh(-20)")
    }

    @Test
    fun tanhOddSymmetry() {
        val pos = tanh(Decimal128.parse("1"))
        val neg = tanh(Decimal128.parse("-1"))
        assertEquals(pos.negate().toString(), neg.toString(), "tanh(-1) = -tanh(1)")
    }

    @Test
    fun hyperbolicPythagoreanIdentity() {
        val x = Decimal128.parse("0.7")
        val s = sinh(x)
        val c = cosh(x)
        val s2 = multiply(s, s)
        val c2 = multiply(c, c)
        val diff = subtract(c2, s2)
        val reduced = trim(diff)
        assertEquals("1", reduced.toString(), "cosh^2(0.7) - sinh^2(0.7) should round to 1")
    }

    @Test
    fun asinhSpecialCases() {
        assertEquals(Decimal128.ZERO, asinh(Decimal128.ZERO))
        assertEquals(Decimal128.NEGATIVE_ZERO, asinh(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, asinh(Decimal128.NaN).isNaN)
        assertEquals(Decimal128.POSITIVE_INFINITY, asinh(Decimal128.POSITIVE_INFINITY))
        assertEquals(Decimal128.NEGATIVE_INFINITY, asinh(Decimal128.NEGATIVE_INFINITY))
    }

    @Test
    fun asinhBasicValues() {
        assertDecimalEquals("0.09983407889920756332730312470476944", asinh(Decimal128.parse("0.1")), "asinh(0.1)")
        assertDecimalEquals("0.8813735870195430252326093249797923", asinh(Decimal128.parse("1")), "asinh(1)")
    }

    @Test
    fun asinhOddSymmetry() {
        val pos = asinh(Decimal128.parse("1"))
        val neg = asinh(Decimal128.parse("-1"))
        assertEquals(pos.negate().toString(), neg.toString(), "asinh(-1) = -asinh(1)")
    }

    @Test
    fun acoshSpecialCases() {
        assertEquals(Decimal128.ZERO, acosh(Decimal128.ONE))
        assertEquals(true, acosh(Decimal128.NaN).isNaN)
        assertEquals(Decimal128.POSITIVE_INFINITY, acosh(Decimal128.POSITIVE_INFINITY))
        assertEquals(true, acosh(Decimal128.parse("0.5")).isNaN, "acosh(0.5) domain error")
    }

    @Test
    fun acoshOfOneIsPlusZero() {
        for (zeros in 0..33) {
            val one = Decimal128.parse(if (zeros == 0) "1" else "1." + "0".repeat(zeros))
            for (mode in RoundingMode.entries) {
                val status = Decimal128Status()
                val r = acosh(one, Decimal128Context(roundingMode = mode), status)
                assertTrue(r.isZero && !r.isNegative, "acosh($one) [$mode] = $r, not +0")
                assertTrue(!status.isRaised(Signal.INEXACT), "acosh($one) [$mode]: spurious INEXACT")
            }
        }
    }

    @Test
    fun acoshBasicValues() {
        assertDecimalEquals("1.316957896924816708625046347307968", acosh(Decimal128.parse("2")), "acosh(2)")
    }

    @Test
    fun atanhSpecialCases() {
        assertEquals(Decimal128.ZERO, atanh(Decimal128.ZERO))
        assertEquals(Decimal128.NEGATIVE_ZERO, atanh(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, atanh(Decimal128.NaN).isNaN)
        assertEquals(Decimal128.POSITIVE_INFINITY, atanh(Decimal128.ONE))
        assertEquals(Decimal128.NEGATIVE_INFINITY, atanh(Decimal128.NEGATIVE_ONE))
        assertEquals(true, atanh(Decimal128.parse("2")).isNaN, "atanh(2) domain error")
    }

    @Test
    fun atanhBasicValues() {
        assertDecimalEquals("0.1003353477310755806357265520600389", atanh(Decimal128.parse("0.1")), "atanh(0.1)")
        assertDecimalEquals("0.2027325540540821909890065577321746", atanh(Decimal128.parse("0.2")), "atanh(0.2)")
        assertDecimalEquals("0.1240898136094589985521293650437963", atanh(Decimal128.parse("0.1234567890123456789012345678901234")), "atanh(34-digit)")
        assertDecimalEquals("0.5493061443340548456976226184612629", atanh(Decimal128.parse("0.5")), "atanh(0.5)")
    }

    @Test
    fun atanhNearOne() {
        // Close to 1, 1 + x can have more than 34 digits, and then it must not be
        // rounded before the division. The expected values come from mpmath.
        assertDecimalEquals("9.667876285680362744119198394656201",
            atanh(Decimal128.parse("0.9999999919902428510240074632610446")), "atanh near 1")
        assertDecimalEquals("-9.667876285680362744119198394656201",
            atanh(Decimal128.parse("-0.9999999919902428510240074632610446")), "atanh near -1")
        assertDecimalEquals("21.41641301750635646545415521361745",
            atanh(Decimal128.parse("0.9999999999999999995")), "atanh closer to 1")
        // The closest x below 1, where the ratio (1+x)/(1-x) is largest.
        assertDecimalEquals("39.49052017117874928301447079036328",
            atanh(Decimal128.parse("0.9999999999999999999999999999999999")), "atanh at the last x below 1")
        assertDecimalEquals("8.405621390759131923771565318790248",
            atanh(Decimal128.parse("0.9999999")), "atanh(0.9999999)")
    }

    @Test
    fun atanhTinyDirectedRounding() {
        val x = Decimal128.parse("1.234567890123456789012345678901234E-32")
        val ctx = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
        val status = Decimal128Status()
        val result = atanh(x, ctx, status)
        assertEquals("1.234567890123456789012345678901235E-32", result.toString(),
            "atanh(tiny) toward positive should nudge up")
    }

    @Test
    fun atanhOddSymmetry() {
        val pos = atanh(Decimal128.parse("0.5"))
        val neg = atanh(Decimal128.parse("-0.5"))
        assertEquals(pos.negate().toString(), neg.toString(), "atanh(-0.5) = -atanh(0.5)")
    }

    @Test
    fun sinhTinyRaisesInexact() {
        val status = Decimal128Status()
        val result = sinh(Decimal128.parse("1E-33"), Decimal128Context.DEFAULT, status)
        assertEquals("1.000000000000000000000000000000000E-33", result.toString())
        assertEquals(true, status.isRaised(Signal.INEXACT), "INEXACT for sinh(1E-33)")
        assertEquals(true, status.isRaised(Signal.ROUNDED), "ROUNDED for sinh(1E-33)")
    }

    @Test fun coshTinyXRoundsToOneWithInexact() {
        // cosh(x) = 1 + x^2/2 + ..., and for an x this small the x^2/2 lies far
        // below the 34th digit. So the result rounds to 1, and it is inexact.
        val status = Decimal128Status()
        val r = cosh(Decimal128.parse("1E-40"), Decimal128Context.DEFAULT, status)
        assertEquals(Decimal128.ONE, r)
        assertTrue(status.isRaised(Signal.INEXACT))
    }

    @Test fun coshTinyXRoundsUpUnderTowardPositive() {
        // cosh(x) is above 1, so rounding up gives the next number above 1.
        val ctx = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
        assertEquals("1.000000000000000000000000000000001", cosh(Decimal128.parse("1E-40"), ctx).toString())
    }

    @Test fun acoshTopOfDecadeDirectedRounding() {
        // x + 1 has 35 digits, one more than x. Rounded down, acosh(x) ends in
        // 247, and rounding x + 1 on the way would give 246.
        val x = Decimal128.parse("9999999999999999999999999999999999E-32")
        val ctx = Decimal128Context(RoundingMode.TOWARD_NEGATIVE)
        assertEquals(
            Decimal128.parse("5.298292365610484590701666834943247"),
            acosh(x, ctx),
        )
    }

    // For a short x around 1E-15 the first two terms of the series can be a
    // Decimal128 exactly, and then the third term decides the rounding:
    // tanh(x) is just above x - x^3/3, asinh(x) just above x - x^3/6 and
    // atanh(x) just above x + x^3/3.
    @Test fun tanhAsinhAndAtanhOfAShortSmallXSeeTheThirdTerm() {
        val up = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
        val down = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
        val wide = Decimal128.parse("3.9E-14")
        assertEquals("3.899999999999999999999999998022701E-14", tanh(wide, up).toString())
        assertEquals("3.899999999999999999999999998022700E-14", tanh(wide, down).toString())
        val x = Decimal128.parse("3E-16")
        assertEquals("2.999999999999999999999999999999956E-16", asinh(x, up).toString())
        assertEquals("2.999999999999999999999999999999955E-16", asinh(x, down).toString())
        assertEquals("3.000000000000000000000000000000091E-16", atanh(x, up).toString())
        assertEquals("3.000000000000000000000000000000090E-16", atanh(x, down).toString())
    }

    // With s = sqrt(2t), acosh(1 + t) = s - s^3/24 + 3s^5/640 - ... For a
    // short s the first two terms can be a Decimal128 or a tie exactly, and
    // then the third term decides the rounding. Expected values come from
    // mpmath.
    @Test fun acoshJustAboveOneSeesTheThirdTerm() {
        val cases = listOf(
            // s = 3E-13, and s - s^3/24 is a Decimal128
            "1.000000000000000000000000045" to listOf(
                "2.999999999999999999999999988750000E-13", "2.999999999999999999999999988750000E-13",
                "2.999999999999999999999999988750000E-13", "2.999999999999999999999999988750001E-13",
                "2.999999999999999999999999988750000E-13",
            ),
            // s = 7.5E-14, and s - s^3/24 is a tie
            "1.0000000000000000000000000028125" to listOf(
                "7.499999999999999999999999998242188E-14", "7.499999999999999999999999998242188E-14",
                "7.499999999999999999999999998242187E-14", "7.499999999999999999999999998242188E-14",
                "7.499999999999999999999999998242187E-14",
            ),
            // s = 3E-15
            "1.0000000000000000000000000000045" to listOf(
                "2.999999999999999999999999999998875E-15", "2.999999999999999999999999999998875E-15",
                "2.999999999999999999999999999998875E-15", "2.999999999999999999999999999998876E-15",
                "2.999999999999999999999999999998875E-15",
            ),
            // s = 6E-16
            "1.00000000000000000000000000000018" to listOf(
                "5.999999999999999999999999999999910E-16", "5.999999999999999999999999999999910E-16",
                "5.999999999999999999999999999999910E-16", "5.999999999999999999999999999999911E-16",
                "5.999999999999999999999999999999910E-16",
            ),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val ctx = Decimal128Context(roundingMode = mode)
                assertEquals(want, acosh(Decimal128.parse(x), ctx).toString(), "acosh($x) $mode")
            }
        }
    }

    // x is just below 1E-16, so x^2/2 falls just short of 5E-33, and the x^4/24
    // term nearly makes up the difference. That leaves cosh(x) less than 2E-34
    // of a step above a 34-digit number. The expected results are for
    // HALF_EVEN, HALF_AWAY, TOWARD_ZERO, TOWARD_POSITIVE and TOWARD_NEGATIVE.
    @Test
    fun coshOfASmallArgumentNextToARoundingBoundary() {
        val cases = listOf(
            "9.999999999999999999999999999999996E-17" to listOf(
                "1.000000000000000000000000000000005", "1.000000000000000000000000000000005",
                "1.000000000000000000000000000000005", "1.000000000000000000000000000000006",
                "1.000000000000000000000000000000005",
            ),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val result = cosh(Decimal128.parse(x), Decimal128Context(roundingMode = mode))
                assertEquals(want, result.toString(), "cosh($x) in $mode")
            }
        }
    }

    @Test
    fun sinhDirectedRoundingRespectsTheSign() {
        val x = Decimal128.parse("-10.00000000000000000000000001")
        val up = sinh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        val even = sinh(x, Decimal128Context(roundingMode = RoundingMode.HALF_EVEN), null)
        val down = sinh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("-11013.23287470339337723652466497869", up.toString())
        assertEquals("-11013.23287470339337723652466497869", even.toString())
        assertEquals("-11013.23287470339337723652466497870", down.toString())
    }

    // tanh(x) = x - x^3/3 + ..., so the result lies just below x, and the two
    // directed modes must differ.
    @Test
    fun tanhTinyPathNudgesDirectedModes() {
        val x = Decimal128.parse("1.0000000000000000001E-33")
        val up = tanh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        val down = tanh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("1.000000000000000000100000000000000E-33", up.toString())
        assertEquals("1.000000000000000000099999999999999E-33", down.toString())
    }

    // For these x, sinh(x) and cosh(x) round to the same number, close to
    // exp(x)/2. The expected values come from mpmath.
    @Test
    fun sinhIsHalfExpInTheExpBand() {
        val cases = listOf(
            "99.99999999999" to "1.344058570894627138497299301476489E+43",
            "40.00000000000000000000000001" to "117692633418509992.7039499565514437",
            "99.999999999999999999999999999" to "1.344058570908067724206312774445948E+43",
        )
        for ((x, expected) in cases) {
            assertEquals(expected, sinh(Decimal128.parse(x)).toString(), "sinh($x)")
            assertEquals(expected, cosh(Decimal128.parse(x)).toString(), "cosh($x)")
        }
    }

    // The true sinh(40) is 117692633418509992.7039499553745174001302..., just
    // above a number of 34 digits.
    @Test
    fun sinhAtFortyKeepsItsLastDigit() {
        val x = Decimal128.parse("40")
        val up = sinh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        val down = sinh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("117692633418509992.7039499553745175", up.toString())
        assertEquals("117692633418509992.7039499553745174", down.toString())
    }

    // The true cosh(40) is 117692633418509992.70394995537451740437861...,
    // also just above a number of 34 digits.
    @Test
    fun coshAtFortyKeepsItsLastDigit() {
        val x = Decimal128.parse("40")
        val up = cosh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        val down = cosh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("117692633418509992.7039499553745175", up.toString())
        assertEquals("117692633418509992.7039499553745174", down.toString())
    }

    // The true tanh(39.5) is 9.81E-35 below 1, more than half the spacing
    // there, so even HALF_EVEN rounds down to 34 nines.
    @Test
    fun tanhRoundsDownWhenTheCorrectionIsVisible() {
        val x = Decimal128.parse("39.5")
        val even = tanh(x, Decimal128Context(roundingMode = RoundingMode.HALF_EVEN), null)
        val down = tanh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("0.9999999999999999999999999999999999", even.toString())
        assertEquals("0.9999999999999999999999999999999999", down.toString())
    }

    // sinh(1.8E-14) is x + x^3/6 + x^5/120 + ..., and the first two terms fit
    // in 34 digits, so only the third decides the directed modes.
    @Test
    fun sinhNudgesWhenTheQuinticTermFallsBelowTheWorkingScale() {
        val x = Decimal128.parse("1.8E-14")
        val up = sinh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        val even = sinh(x, Decimal128Context(roundingMode = RoundingMode.HALF_EVEN), null)
        val down = sinh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("1.800000000000000000000000000097201E-14", up.toString())
        assertEquals("1.800000000000000000000000000097200E-14", even.toString())
        assertEquals("1.800000000000000000000000000097200E-14", down.toString())
    }

    // sinh is odd, so for -x the directed modes swap roles.
    @Test
    fun sinhNudgesTheNegativeQuinticWitnessTheOtherWay() {
        val x = Decimal128.parse("-1.8E-14")
        val up = sinh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        val down = sinh(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("-1.800000000000000000000000000097200E-14", up.toString())
        assertEquals("-1.800000000000000000000000000097201E-14", down.toString())
    }
}
