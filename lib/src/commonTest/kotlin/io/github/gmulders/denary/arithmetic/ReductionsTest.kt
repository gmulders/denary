package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Covers the reductions: [sum], [dot], [sumSquare], [sumAbs], [scaledProd],
 * [scaledProdSum] and [scaledProdDiff].
 */
class ReductionsTest {
    private fun d(s: String) = Decimal128.parse(s)
    private fun v(vararg s: String) = s.map { d(it) }
    private fun ctx(mode: RoundingMode) = Decimal128Context(mode)
    private val inf = Decimal128.POSITIVE_INFINITY
    private val negInf = Decimal128.NEGATIVE_INFINITY

    @Test fun anEmptyVectorGivesPlusZeroOrOne() {
        for (f in listOf(::sum, ::sumSquare, ::sumAbs)) {
            val status = Decimal128Status()
            val r = f(emptyList(), Decimal128Context.DEFAULT, status)
            assertTrue(r.isZero && !r.isNegative)
            assertTrue(status.isClean)
        }
        assertEquals("0", dot(emptyList(), emptyList()).toString())
        assertEquals(ScaledProduct(Decimal128.ONE, 0), scaledProd(emptyList()))
        assertEquals(ScaledProduct(Decimal128.ONE, 0), scaledProdSum(emptyList(), emptyList()))
        assertEquals(ScaledProduct(Decimal128.ONE, 0), scaledProdDiff(emptyList(), emptyList()))
    }

    // Adding from the left would overflow at the second value.
    @Test fun sumDoesNotOverflowOnTheWay() {
        val big = "9E+6144"
        val status = Decimal128Status()
        assertEquals(d(big), sum(v(big, big, "-$big"), Decimal128Context.DEFAULT, status))
        assertFalse(status.isRaised(Signal.OVERFLOW) || status.isRaised(Signal.INEXACT))
    }

    // Adding from the left would lose the 1 at the first step.
    @Test fun sumKeepsWhatCancellationLeaves() {
        val status = Decimal128Status()
        assertEquals("1", sum(v("1", "1E+40", "-1E+40"), Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isClean)
        assertEquals("1E-6176", sum(v("1E+6144", "1E-6176", "-1E+6144")).toString())
    }

    @Test fun sumRoundsOnceWhateverTheOrder() {
        // The exact sum is a tie plus a little, so it must round up. Adding
        // the two small values to the large one in turn rounds down twice.
        val values = v("1000000000000000000000000000000000", "0.5", "1E-40")
        for (order in listOf(values, values.reversed(), listOf(values[1], values[0], values[2]))) {
            val status = Decimal128Status()
            assertEquals("1000000000000000000000000000000001", sum(order, Decimal128Context.DEFAULT, status).toString())
            assertTrue(status.isRaised(Signal.INEXACT))
        }
    }

    @Test fun anExactSumTakesTheSmallestExponentOfItsTerms() {
        assertEquals("3E+3", sum(v("1E+3", "2E+3")).toString())
        assertEquals("3.00", sum(v("1", "2.00")).toString())
        assertEquals("1.00", sum(v("1", "0.00")).toString())
        assertEquals("0.00", sum(v("1.5", "-1.50")).toString())
    }

    // 34 digits cannot reach down to the exponent of the zero, so the zeros
    // below them are dropped. An ordinary addition raises ROUNDED for that, and
    // the sum must agree with it.
    @Test fun anExactSumThatCannotReachItsExponentSaysRounded() {
        for (terms in listOf(v("1", "0E-40"), v("1", "1E-40", "-1E-40"))) {
            val status = Decimal128Status()
            assertEquals("1.000000000000000000000000000000000", sum(terms, Decimal128Context.DEFAULT, status).toString())
            assertEquals(setOf(Signal.ROUNDED), status.raised())
        }
        val plain = Decimal128Status()
        add(d("1"), d("0E-40"), Decimal128Context.DEFAULT, plain)
        assertEquals(setOf(Signal.ROUNDED), plain.raised())

        val reached = Decimal128Status()
        assertEquals("1.00000", sum(v("1", "0E-5"), Decimal128Context.DEFAULT, reached).toString())
        assertTrue(reached.isClean)
    }

    // Each total is a round number that fits at the exponent of its terms, so
    // nothing is clamped, and an ordinary addition or multiplication raises
    // nothing. The last one has an exponent that really is too high.
    @Test fun aSumIsClampedOnlyWhenAnAdditionOrAMultiplicationWouldBe() {
        fun check(expected: (Decimal128Status) -> Decimal128, actual: (Decimal128Status) -> Decimal128, signals: Set<Signal>) {
            val expectedStatus = Decimal128Status()
            val actualStatus = Decimal128Status()
            assertEquals(expected(expectedStatus).toString(), actual(actualStatus).toString())
            assertEquals(signals, expectedStatus.raised())
            assertEquals(signals, actualStatus.raised())
        }
        val default = Decimal128Context.DEFAULT
        val x = d("10000000E+6111")
        val zero = d("0E+6111")
        check({ add(x, zero, default, it) }, { sum(listOf(x), default, it) }, emptySet())
        check({ add(x, x, default, it) }, { sum(listOf(x, x), default, it) }, emptySet())
        check({ add(x, x, default, it) }, { sumAbs(listOf(x, -x), default, it) }, emptySet())

        val y = d("1000E+3055")
        check({ multiply(y, y, default, it) }, { sumSquare(listOf(y), default, it) }, emptySet())
        check({ multiply(y, y, default, it) }, { dot(listOf(y), listOf(y), default, it) }, emptySet())

        val high = d("10E+3060")
        check({ multiply(high, high, default, it) }, { sumSquare(listOf(high), default, it) }, setOf(Signal.CLAMPED))
    }

    @Test fun theSignOfAZeroSumFollowsAddition() {
        assertTrue(sum(v("-0", "-0")).isNegative)
        assertFalse(sum(v("-0", "0")).isNegative)
        assertFalse(sum(v("1", "-1")).isNegative)
        assertTrue(sum(v("1", "-1"), ctx(RoundingMode.TOWARD_NEGATIVE)).isNegative)
        assertFalse(sum(v("0", "0"), ctx(RoundingMode.TOWARD_NEGATIVE)).isNegative)
    }

    @Test fun sumOverflowsAndUnderflowsOnlyAtTheEnd() {
        val overflow = Decimal128Status()
        assertEquals(inf, sum(v("9E+6144", "9E+6144"), Decimal128Context.DEFAULT, overflow))
        assertTrue(overflow.isRaised(Signal.OVERFLOW) && overflow.isRaised(Signal.INEXACT))

        val underflow = Decimal128Status()
        val tiny = dot(v("1E-3100", "1E-3100"), v("3E-3076", "3E-3078"), Decimal128Context.DEFAULT, underflow)
        assertEquals("3E-6176", tiny.toString())
        assertTrue(underflow.isRaised(Signal.UNDERFLOW) && underflow.isRaised(Signal.INEXACT))
    }

    @Test fun theSpecialValuesOfSumAndDot() {
        assertEquals(inf, sum(v("1", "Infinity", "Infinity")))
        assertEquals(negInf, sum(v("-Infinity", "1E+6144")))

        val opposite = Decimal128Status()
        assertTrue(sum(v("Infinity", "1", "-Infinity"), Decimal128Context.DEFAULT, opposite).isNaN)
        assertEquals(setOf(Signal.INVALID_OPERATION), opposite.raised())

        val quiet = Decimal128Status()
        assertTrue(sum(v("1", "NaN", "Infinity"), Decimal128Context.DEFAULT, quiet).isNaN)
        assertTrue(quiet.isClean)

        val signaling = Decimal128Status()
        val r = sum(v("1", "sNaN123", "NaN"), Decimal128Context.DEFAULT, signaling)
        assertEquals("NaN123", r.toString())
        assertEquals(setOf(Signal.INVALID_OPERATION), signaling.raised())

        val zeroTimesInfinity = Decimal128Status()
        assertTrue(dot(v("1", "0"), v("2", "Infinity"), Decimal128Context.DEFAULT, zeroTimesInfinity).isNaN)
        assertEquals(setOf(Signal.INVALID_OPERATION), zeroTimesInfinity.raised())

        assertEquals(negInf, dot(v("1", "-2"), v("2", "Infinity")))
        val bothWays = Decimal128Status()
        assertTrue(dot(v("1", "-2"), v("Infinity", "Infinity"), Decimal128Context.DEFAULT, bothWays).isNaN)
        assertEquals(setOf(Signal.INVALID_OPERATION), bothWays.raised())
    }

    @Test fun dotMultipliesExactlyBeforeItAdds() {
        assertEquals("32", dot(v("1", "2", "3"), v("4", "5", "6")).toString())
        // Each product needs 68 digits, and all but the last one cancel.
        val a = "9999999999999999999999999999999999"
        val status = Decimal128Status()
        assertEquals("1", dot(v(a, a, "1"), v(a, "-$a", "1"), Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isClean)
        // The products are far outside the range, and their sum is not.
        val cancelled = Decimal128Status()
        assertTrue(dot(v("1E+6111", "1E+6111"), v("1E+6111", "-1E+6111"), Decimal128Context.DEFAULT, cancelled).isZero)
        assertFalse(cancelled.isRaised(Signal.OVERFLOW))
    }

    @Test fun dotRefusesVectorsOfDifferentLength() {
        assertFailsWith<IllegalArgumentException> { dot(v("1", "2"), v("1")) }
        assertFailsWith<IllegalArgumentException> { dot(v("1"), v("1", "2")) }
        assertFailsWith<IllegalArgumentException> { scaledProdSum(v("1"), v("1", "2")) }
        assertFailsWith<IllegalArgumentException> { scaledProdDiff(v("1", "2"), v("1")) }
    }

    @Test fun sumSquareAndSumAbs() {
        assertEquals("25", sumSquare(v("3", "-4")).toString())
        assertEquals("7", sumAbs(v("3", "-4")).toString())
        assertEquals("0.25", sumSquare(v("-0.5")).toString())
        assertFalse(sumSquare(v("-0")).isNegative)
        assertFalse(sumAbs(v("-0", "-0")).isNegative)
        // A square outside the range on its own is still an overflow.
        assertEquals(inf, sumSquare(v("1E+4000")))
        assertEquals("2E-6000", sumSquare(v("1E-3000", "1E-3000")).toString())
    }

    // An infinity wins over a quiet NaN here, as it does in hypot.
    @Test fun theSpecialValuesOfSumSquareAndSumAbs() {
        for (f in listOf(::sumSquare, ::sumAbs)) {
            val status = Decimal128Status()
            assertEquals(inf, f(v("NaN", "-Infinity", "1"), Decimal128Context.DEFAULT, status))
            assertTrue(status.isClean)
            assertEquals(inf, f(v("Infinity", "-Infinity"), Decimal128Context.DEFAULT, null))
            assertTrue(f(v("NaN", "1"), Decimal128Context.DEFAULT, null).isNaN)

            val signaling = Decimal128Status()
            assertTrue(f(v("Infinity", "sNaN"), Decimal128Context.DEFAULT, signaling).isNaN)
            assertEquals(setOf(Signal.INVALID_OPERATION), signaling.raised())
        }
    }

    @Test fun scaledProdSplitsTheProductFromItsPowerOfTen() {
        assertEquals(ScaledProduct(d("6"), 0), scaledProd(v("2", "3")))
        assertEquals(ScaledProduct(d("6"), 2), scaledProd(v("20", "30")))
        assertEquals(ScaledProduct(d("-1.5"), -1), scaledProd(v("0.5", "-0.3")))
        assertEquals(ScaledProduct(d("1"), 0), scaledProd(v("4", "0.25")))
    }

    // The true product is 1E+24576, and its exponent is four times the largest
    // one.
    @Test fun scaledProdNeverOverflowsOrUnderflows() {
        val status = Decimal128Status()
        val large = scaledProd(v("1E+6144", "1E+6144", "1E+6144", "1E+6144"), Decimal128Context.DEFAULT, status)
        assertEquals(ScaledProduct(d("1"), 24576), large)
        assertTrue(status.isClean)
        assertEquals(ScaledProduct(d("8"), -18528), scaledProd(v("2E-6176", "2E-6176", "2E-6176")))

        val back = Decimal128Status()
        assertEquals(inf, large.toDecimal128(Decimal128Context.DEFAULT, back))
        assertTrue(back.isRaised(Signal.OVERFLOW))
        assertEquals("6E+2", scaledProd(v("20", "30")).toDecimal128().toString())
    }

    @Test fun scaledProdRoundsOnce() {
        val third = "0.3333333333333333333333333333333333"
        val status = Decimal128Status()
        val r = scaledProd(v(third, third, third), Decimal128Context.DEFAULT, status)
        assertEquals(ScaledProduct(d("3.703703703703703703703703703703703"), -2), r)
        assertTrue(status.isRaised(Signal.INEXACT))
        val down = scaledProd(v(third, third, third), ctx(RoundingMode.TOWARD_ZERO))
        assertEquals("3.703703703703703703703703703703702", down.product.toString())
    }

    private val ieeeSignals = setOf(
        Signal.INVALID_OPERATION, Signal.DIVISION_BY_ZERO, Signal.OVERFLOW, Signal.UNDERFLOW, Signal.INEXACT,
    )

    // The second step gets a status of its own, so that we see the signals
    // it raises itself and not those of the first.
    private fun assertPutBackTogetherIsTheProduct(a: String, b: String) {
        for (mode in RoundingMode.entries) {
            val putBack = Decimal128Status()
            val r = scaledProd(v(a, b), ctx(mode)).toDecimal128(ctx(mode), putBack)
            val direct = Decimal128Status()
            assertEquals(multiply(d(a), d(b), ctx(mode), direct), r, "$mode")
            assertEquals(direct.raised() intersect ieeeSignals, putBack.raised() intersect ieeeSignals, "$mode")
        }
    }

    // The true product is 1.4999...97E-6176. Its 34 digits are 1.5 exactly,
    // and rounding those again would see a tie and give 2E-6176.
    @Test fun aSubnormalResultIsRoundedOnlyOnce() {
        val a = "3E-3088"
        val b = "4999999999999999999999999999999999E-3122"
        assertEquals(ScaledProduct(d("1.500000000000000000000000000000000"), -6176), scaledProd(v(a, b)))
        assertEquals("1E-6176", scaledProd(v(a, b)).toDecimal128().toString())
        val away = ctx(RoundingMode.HALF_AWAY)
        assertEquals("1E-6176", scaledProd(v(a, b), away).toDecimal128(away).toString())
        assertPutBackTogetherIsTheProduct(a, b)
    }

    // The 34 digits of the product are a 3 and zeros, rounded up from a row of
    // nines. The subnormal result only drops four of those zeros, and yet the
    // true product did lose digits.
    @Test fun aSubnormalResultThatLostItsDigitsEarlierSaysUnderflow() {
        val a = "-3E-429"
        val b = "-9999999999999999999999999999999999E-5752"
        val status = Decimal128Status()
        val r = scaledProd(v(a, b)).toDecimal128(Decimal128Context.DEFAULT, status)
        assertEquals("3.00000000000000000000000000000E-6147", r.toString())
        assertTrue(status.isRaised(Signal.UNDERFLOW))
        assertTrue(status.isRaised(Signal.INEXACT))
        assertPutBackTogetherIsTheProduct(a, b)
    }

    @Test fun aRoundedProductSaysInexactWhenItIsPutBackTogether() {
        val third = "0.3333333333333333333333333333333333"
        val status = Decimal128Status()
        val r = scaledProd(v(third, third, third)).toDecimal128(Decimal128Context.DEFAULT, status)
        assertEquals("0.03703703703703703703703703703703703", r.toString())
        assertEquals(setOf(Signal.INEXACT, Signal.ROUNDED), status.raised())
        assertPutBackTogetherIsTheProduct(third, third)

        val exact = Decimal128Status()
        assertEquals("6E+2", scaledProd(v("20", "30")).toDecimal128(Decimal128Context.DEFAULT, exact).toString())
        assertTrue(exact.isClean, "raised ${exact.raised()}")
    }

    // Only the three functions know which way a product was rounded. A copy
    // has the same two parts and compares equal, but it is taken as exactly
    // 1.5E-6176, and that is a tie.
    @Test fun aCopyOrAScaledProductBuiltByHandCountsAsExact() {
        val rounded = scaledProd(v("3E-3088", "4999999999999999999999999999999999E-3122"))
        val copy = rounded.copy()
        val (product, scale) = rounded
        val built = ScaledProduct(product, scale)
        assertEquals(rounded, copy)
        assertEquals(rounded, built)
        assertEquals(rounded.hashCode(), copy.hashCode())
        assertEquals("1E-6176", rounded.toDecimal128().toString())
        assertEquals("2E-6176", copy.toDecimal128().toString())
        assertEquals("2E-6176", built.toDecimal128().toString())

        val third = "0.3333333333333333333333333333333333"
        val status = Decimal128Status()
        scaledProd(v(third, third, third)).copy().toDecimal128(Decimal128Context.DEFAULT, status)
        assertTrue(status.isClean, "raised ${status.raised()}")
    }

    // (1E+3000 - 1E+2950) * 1E+3145 is fifty nines, just below 1E+6145, and
    // 1E+6145 is the first power of ten that is too large.
    @Test fun aProductJustBelowTheLimitOverflowsOnlyWhenItRoundsUp() {
        val p = v("1E+3000", "1E+3145")
        val q = v("1E+2950", "0")
        val status = Decimal128Status()
        assertEquals(inf, scaledProdDiff(p, q).toDecimal128(Decimal128Context.DEFAULT, status))
        assertTrue(status.isRaised(Signal.OVERFLOW))
        assertTrue(status.isRaised(Signal.INEXACT))

        val down = ctx(RoundingMode.TOWARD_ZERO)
        val downStatus = Decimal128Status()
        val largest = scaledProdDiff(p, q, down).toDecimal128(down, downStatus)
        assertEquals("9.999999999999999999999999999999999E+6144", largest.toString())
        assertEquals(setOf(Signal.INEXACT, Signal.ROUNDED), downStatus.raised())
    }

    @Test fun aScaleFarOutsideTheRangeOverflowsOrUnderflows() {
        val high = Decimal128Status()
        assertEquals(negInf, ScaledProduct(d("-1"), Long.MAX_VALUE).toDecimal128(Decimal128Context.DEFAULT, high))
        assertTrue(high.isRaised(Signal.OVERFLOW))
        val low = Decimal128Status()
        val zero = ScaledProduct(d("-1"), Long.MIN_VALUE).toDecimal128(Decimal128Context.DEFAULT, low)
        assertTrue(zero.isZero && zero.isNegative)
        assertTrue(low.isRaised(Signal.UNDERFLOW))
    }

    // 5^200 has 140 digits, far more than the fast path keeps, and yet the
    // whole product is exactly 1.
    @Test fun aLongProductThatEndsExactlyIsExact() {
        val values = List(200) { d("0.5") } + List(200) { d("2") }
        for (mode in RoundingMode.entries) {
            val status = Decimal128Status()
            assertEquals(ScaledProduct(d("1"), 0), scaledProd(values, ctx(mode), status), "$mode")
            assertTrue(status.isClean, "$mode raised ${status.raised()}")
        }
    }

    @Test fun aVeryLongProductThatEndsExactlyIsExact() {
        val values = List(30_000) { d("0.5") } + List(30_000) { d("2") }
        for (mode in RoundingMode.entries) {
            val status = Decimal128Status()
            assertEquals(ScaledProduct(d("1"), 0), scaledProd(values, ctx(mode), status), "$mode")
            assertTrue(status.isClean, "$mode raised ${status.raised()}")
        }
    }

    // A zero adds nothing, however far below its partner it sits.
    @Test fun aZeroPartnerLeavesAnExactProductExact() {
        val values = List(200) { d("0.5") } + List(200) { d("2") }
        val zeros = List(400) { d("0E-6176") }
        for (mode in RoundingMode.entries) {
            val status = Decimal128Status()
            assertEquals(ScaledProduct(d("1"), 0), scaledProdSum(values, zeros, ctx(mode), status), "$mode")
            assertEquals(ScaledProduct(d("1"), 0), scaledProdDiff(zeros, values, ctx(mode), status), "$mode")
            assertTrue(status.isClean, "$mode raised ${status.raised()}")
        }
    }

    // The twos alone run to 91 digits. The whole product is 10^300 times
    // 10000000000000000000000000000000005, which lies halfway between two
    // values of 34 digits.
    @Test fun aLongProductThatEndsOnATieRoundsAsATie() {
        val values = List(300) { d("2") } + List(300) { d("5") } + v("5", "2000000000000000000000000000000001")
        val down = ScaledProduct(d("1.000000000000000000000000000000000"), 334)
        val up = ScaledProduct(d("1.000000000000000000000000000000001"), 334)
        val expected = mapOf(
            RoundingMode.HALF_EVEN to down,
            RoundingMode.HALF_AWAY to up,
            RoundingMode.TOWARD_ZERO to down,
            RoundingMode.TOWARD_POSITIVE to up,
            RoundingMode.TOWARD_NEGATIVE to down,
        )
        for (mode in RoundingMode.entries) {
            val status = Decimal128Status()
            assertEquals(expected[mode], scaledProd(values, ctx(mode), status), "$mode")
            assertTrue(status.isRaised(Signal.INEXACT), "$mode")
        }
    }

    // The sum has 77 digits, one more than the running product keeps. It is
    // 5^73 times 9444732965745282021252249, and the other factor is 2^73.
    @Test fun anExactProductOfASumWithTooManyDigitsIsExact() {
        val p = v("1000000000000634384675774685121753E+43", "9444732965739290427392")
        val q = v("1136868377216160297393798828125", "0")
        for (mode in RoundingMode.entries) {
            val status = Decimal128Status()
            assertEquals(ScaledProduct(d("9.444732965745282021252249"), 97), scaledProdSum(p, q, ctx(mode), status), "$mode")
            assertTrue(status.isClean, "$mode raised ${status.raised()}")
        }
    }

    // Each factor is 1 with something far too small for 76 digits added or
    // taken off, and the product lies on the same side of 1 as its factors.
    @Test fun aProductOfFactorsNextToOneStaysOnTheirSideOfOne() {
        val ones = List(10_000) { d("1") }
        val specks = List(10_000) { d("1E-80") }
        val below = ScaledProduct(d("9.999999999999999999999999999999999"), -1)
        val one = ScaledProduct(d("1.000000000000000000000000000000000"), 0)
        val above = ScaledProduct(d("1.000000000000000000000000000000001"), 0)
        for (mode in RoundingMode.entries) {
            val status = Decimal128Status()
            val roundsDown = mode == RoundingMode.TOWARD_ZERO || mode == RoundingMode.TOWARD_NEGATIVE
            assertEquals(if (roundsDown) below else one, scaledProdDiff(ones, specks, ctx(mode), status), "$mode")
            assertTrue(status.isRaised(Signal.INEXACT), "$mode")
            val roundsUp = mode == RoundingMode.TOWARD_POSITIVE
            assertEquals(if (roundsUp) above else one, scaledProdSum(ones, specks, ctx(mode), null), "$mode")
        }
    }

    // No two values lie further apart than these.
    @Test fun thePairsWithTheWidestGapRoundOnTheRightSide() {
        val large = List(100) { d("1E+6111") }
        val small = List(100) { d("1E-6176") }
        assertEquals(
            ScaledProduct(d("9.999999999999999999999999999999999"), 611_099),
            scaledProdDiff(large, small, ctx(RoundingMode.TOWARD_ZERO)),
        )
        assertEquals(
            ScaledProduct(d("1.000000000000000000000000000000001"), 611_100),
            scaledProdSum(large, small, ctx(RoundingMode.TOWARD_POSITIVE)),
        )
        assertEquals(ScaledProduct(d("1.000000000000000000000000000000000"), 611_100), scaledProdDiff(large, small))
    }

    // In every pair here one value lies too far below the other for the 76
    // digits we keep, and all those pairs pull the product the same way. So
    // the product lies a hair off the value we call `round`, on the side of
    // `next`, and `next` is the answer only in the modes listed after it.
    @Test fun farPartnersThatPullOneWayRoundOnTheRightSide() {
        val up = arrayOf(RoundingMode.TOWARD_POSITIVE)
        val down = arrayOf(RoundingMode.TOWARD_NEGATIVE)
        val upToZero = arrayOf(RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_ZERO)
        val downToZero = arrayOf(RoundingMode.TOWARD_NEGATIVE, RoundingMode.TOWARD_ZERO)

        assertLeans(
            { c, s -> scaledProdSum(v("-1.1E-6161"), v("-5.3E+5474"), c, s) },
            "-5.300000000000000000000000000000000", "-5.300000000000000000000000000000001", 5474, *down,
        )
        assertLeans(
            { c, s -> scaledProdSum(v("-6E+17", "0.156"), v("-2E-2615", "0.154"), c, s) },
            "-1.860000000000000000000000000000000", "-1.860000000000000000000000000000001", 17, *down,
        )
        assertLeans(
            { c, s -> scaledProdSum(v("6.0110E+1665"), v("-4E+27"), c, s) },
            "6.011000000000000000000000000000000", "6.010999999999999999999999999999999", 1665, *downToZero,
        )
        assertLeans(
            { c, s -> scaledProdSum(v("2E-12", "-3E+6"), v("-0E-12", "2E-1109"), c, s) },
            "-6.000000000000000000000000000000000", "-5.999999999999999999999999999999999", -6, *upToZero,
        )
        assertLeans(
            { c, s -> scaledProdDiff(v("3.3E-13"), v("-5E+5115"), c, s) },
            "5.000000000000000000000000000000000", "5.000000000000000000000000000000001", 5115, *up,
        )
        assertLeans(
            { c, s -> scaledProdDiff(v("-7.5", "0E+10"), v("1E-6143", "1E+10"), c, s) },
            "7.500000000000000000000000000000000", "7.500000000000000000000000000000001", 10, *up,
        )
        assertLeans(
            { c, s -> scaledProdDiff(v("7E-50"), v("3.8808613234249375E-4088"), c, s) },
            "7.000000000000000000000000000000000", "6.999999999999999999999999999999999", -50, *downToZero,
        )
        assertLeans(
            { c, s -> scaledProdDiff(v("-9.03E+7", "3.92E-20"), v("-7.0E-4420", "-3.94E-20"), c, s) },
            "-7.097580000000000000000000000000000", "-7.097579999999999999999999999999999", -12, *upToZero,
        )
    }

    private fun assertLeans(
        product: (Decimal128Context, Decimal128Status) -> ScaledProduct,
        round: String,
        next: String,
        scale: Long,
        vararg givesNext: RoundingMode,
    ) {
        for (mode in RoundingMode.entries) {
            val status = Decimal128Status()
            val expected = ScaledProduct(d(if (mode in givesNext) next else round), scale)
            assertEquals(expected, product(ctx(mode), status), "$mode")
            assertTrue(status.isRaised(Signal.INEXACT), "$round $mode")
        }
    }

    // (x + 1) * (x - 1) is x^2 - 1, a hair below a round number. One factor
    // is a little more than the 76 digits we keep of it and the other a
    // little less, so they cannot say on which side of the round number the
    // product lies. Then the last digit may be one unit off, and no more.
    // A directed mode must stay on its own side of the product all the same.
    @Test fun aProductTooCloseToARoundNumberIsAtMostOneUnitOff() {
        for ((x, scale) in listOf("1E+112" to 224L, "1E+113" to 226L, "1E+6111" to 12_222L)) {
            val below = ScaledProduct(d("9.999999999999999999999999999999999"), scale - 1)
            val round = ScaledProduct(d("1.000000000000000000000000000000000"), scale)
            val above = ScaledProduct(d("1.000000000000000000000000000000001"), scale)
            for (mode in RoundingMode.entries) {
                val status = Decimal128Status()
                val r = scaledProdSum(v(x, x), v("1", "-1"), ctx(mode), status)
                // Rounding down should give the value below, and every other
                // mode the round number.
                val allowed = when (mode) {
                    RoundingMode.TOWARD_ZERO, RoundingMode.TOWARD_NEGATIVE -> setOf(below)
                    RoundingMode.TOWARD_POSITIVE -> setOf(round, above)
                    else -> setOf(below, round, above)
                }
                assertTrue(r in allowed, "$x $mode gives $r")
                assertTrue(status.isRaised(Signal.INEXACT), "$x $mode")
            }
            // Both sides of the round number round to it here.
            assertEquals(round, scaledProdSum(v(x, x), v("1", "-1")))
        }
    }

    // The product is 5198502900846881066292879838710291, then 51 zeros, and
    // then 544. The 76 digits we keep end before the 544, so they cannot say
    // that the product lies above the round number. A directed mode must
    // not land on the wrong side of the product all the same.
    @Test fun aDirectedModeStaysOnItsOwnSideOfAProductItCannotPlace() {
        val rest = v("3486786395728286467472819392914527", "15167066392", "10602956156")
        val below = "5.198502900846881066292879838710290"
        val round = "5.198502900846881066292879838710291"
        val above = "5.198502900846881066292879838710292"
        for (sign in listOf("", "-")) {
            val values = v(sign + "9270953320392224740171175457119611") + rest
            val awayFromZero = if (sign == "") RoundingMode.TOWARD_POSITIVE else RoundingMode.TOWARD_NEGATIVE
            for (mode in RoundingMode.entries) {
                val status = Decimal128Status()
                val r = scaledProd(values, ctx(mode), status)
                val allowed = when {
                    mode == awayFromZero -> setOf(above)
                    mode == RoundingMode.HALF_EVEN || mode == RoundingMode.HALF_AWAY -> setOf(below, round, above)
                    else -> setOf(below, round)
                }
                assertTrue(r in allowed.map { ScaledProduct(d(sign + it), 87) }, "$sign $mode gives $r")
                assertTrue(status.isRaised(Signal.INEXACT), "$sign $mode")
            }
        }
    }

    // The product is 1 - 1E-66, which is 9.99...9 * 10^-1 with 66 nines. Rounded
    // to 34 digits that becomes 10 * 10^-1, and it has to come back as 1 * 10^0.
    @Test fun aProductThatRoundsUpToTenStepsBack() {
        val r = scaledProd(v("1.000000000000000000000000000000001", "0.999999999999999999999999999999999"))
        assertEquals(0L, r.scale)
        assertEquals("1.000000000000000000000000000000000", r.product.toString())
    }

    @Test fun theSpecialValuesOfTheScaledProducts() {
        assertEquals(ScaledProduct(negInf, 0), scaledProd(v("2", "-Infinity", "3")))
        assertEquals(ScaledProduct(inf, 0), scaledProd(v("-2", "-Infinity")))

        val zero = scaledProd(v("2", "-0", "3"))
        assertTrue(zero.product.isZero && zero.product.isNegative && zero.scale == 0L)
        assertFalse(scaledProd(v("-2", "-0")).product.isNegative)

        val invalid = Decimal128Status()
        assertTrue(scaledProd(v("0", "Infinity"), Decimal128Context.DEFAULT, invalid).product.isNaN)
        assertEquals(setOf(Signal.INVALID_OPERATION), invalid.raised())

        val quiet = Decimal128Status()
        assertTrue(scaledProd(v("1", "NaN"), Decimal128Context.DEFAULT, quiet).product.isNaN)
        assertTrue(quiet.isClean)

        val signaling = Decimal128Status()
        assertTrue(scaledProd(v("1", "sNaN"), Decimal128Context.DEFAULT, signaling).product.isNaN)
        assertEquals(setOf(Signal.INVALID_OPERATION), signaling.raised())

        val opposite = Decimal128Status()
        assertTrue(scaledProdSum(v("Infinity"), v("-Infinity"), Decimal128Context.DEFAULT, opposite).product.isNaN)
        assertEquals(setOf(Signal.INVALID_OPERATION), opposite.raised())
        val alike = Decimal128Status()
        assertTrue(scaledProdDiff(v("Infinity"), v("Infinity"), Decimal128Context.DEFAULT, alike).product.isNaN)
        assertEquals(setOf(Signal.INVALID_OPERATION), alike.raised())
        assertEquals(ScaledProduct(inf, 0), scaledProdSum(v("Infinity", "1"), v("Infinity", "1")))
        assertEquals(ScaledProduct(negInf, 0), scaledProdDiff(v("1", "1"), v("Infinity", "-1")))
    }

    @Test fun scaledProdSumAndDiffAddExactlyBeforeTheyMultiply() {
        assertEquals(ScaledProduct(d("2.1"), 1), scaledProdSum(v("1", "2"), v("2", "5")))
        assertEquals(ScaledProduct(d("3"), 0), scaledProdDiff(v("1", "2"), v("2", "5")))
        // Rounding 1 + 1E-40 to 34 digits first would give exactly 1.
        val status = Decimal128Status()
        val r = scaledProdSum(v("1", "1"), v("1E-40", "1E-40"), ctx(RoundingMode.TOWARD_POSITIVE), status)
        assertEquals(ScaledProduct(d("1.000000000000000000000000000000001"), 0), r)
        assertTrue(status.isRaised(Signal.INEXACT))
        // A sum of exactly zero gives a zero product.
        val zero = scaledProdSum(v("5", "1.5"), v("3", "-1.50"))
        assertTrue(zero.product.isZero && zero.scale == 0L)
    }

    // 3E+56 + 5E-2125 is a round number and a little more. 76 digits cannot
    // show the little more, and it decides a directed rounding.
    @Test fun aSumThatIsARoundNumberAndALittleMoreRoundsTheRightWay() {
        val p = v("3E+56", "4E+10")
        val q = v("5E-2125", "0")
        val status = Decimal128Status()
        assertEquals(ScaledProduct(d("1.200000000000000000000000000000000"), 67), scaledProdSum(p, q, Decimal128Context.DEFAULT, status))
        assertTrue(status.isRaised(Signal.INEXACT))
        assertEquals("1.200000000000000000000000000000001", scaledProdSum(p, q, ctx(RoundingMode.TOWARD_POSITIVE)).product.toString())
        assertEquals("1.199999999999999999999999999999999", scaledProdDiff(p, q, ctx(RoundingMode.TOWARD_ZERO)).product.toString())
    }

    // Both products here are too hard for the 76 digits we keep, so the
    // values have to be seen again. An Iterable that can be read only once
    // must still give the right answer.
    @Test fun aVectorThatCanBeReadOnlyOnceIsEnough() {
        val values = List(200) { d("0.5") } + List(199) { d("2") }
        assertEquals(ScaledProduct(d("5"), -1), scaledProd(once(values)))
        val p = v("3E+56", "4E+10")
        val q = v("5E-2125", "-7E-2125")
        assertEquals(ScaledProduct(d("1.200000000000000000000000000000000"), 67), scaledProdSum(once(p), once(q)))
    }

    private fun once(values: List<Decimal128>): Iterable<Decimal128> {
        val iterator = values.iterator()
        return Iterable { iterator }
    }
}
