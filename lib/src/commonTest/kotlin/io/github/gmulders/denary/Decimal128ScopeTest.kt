package io.github.gmulders.denary

import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.comparison.*
import io.github.gmulders.denary.exp.*
import io.github.gmulders.denary.log.*
import io.github.gmulders.denary.power.*
import io.github.gmulders.denary.quantize.quantum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Decimal128ScopeTest {

    private val one = Decimal128.ONE
    private val two = Decimal128.fromInt(2)
    private val three = Decimal128.fromInt(3)

    @Test fun operatorsDecimal128() = decimal {
        assertEquals(three, one + two)
        assertEquals(one, three - two)
        assertEquals(Decimal128.fromInt(6), two * three)
        assertEquals(two, Decimal128.fromInt(6) / three)
        assertEquals(one, Decimal128.fromInt(7) % three)
        assertEquals(Decimal128.NEGATIVE_ONE, -one)
    }

    @Test fun operatorsInt() = decimal {
        assertEquals(three, one + 2)
        assertEquals(one, three - 2)
        assertEquals(Decimal128.fromInt(6), two * 3)
        assertEquals(two, Decimal128.fromInt(6) / 3)
        assertEquals(one, Decimal128.fromInt(7) % 3)
        assertEquals(one, 7 % three)
        assertEquals(three, 2 + one)
        assertEquals(one, 3 - two)
        assertEquals(Decimal128.fromInt(6), 2 * three)
        assertEquals(two, 6 / three)
    }

    @Test fun operatorsLong() = decimal {
        assertEquals(three, one + 2L)
        assertEquals(one, three - 2L)
        assertEquals(Decimal128.fromInt(6), two * 3L)
        assertEquals(two, Decimal128.fromInt(6) / 3L)
        assertEquals(three, 2L + one)
        assertEquals(one, 3L - two)
        assertEquals(Decimal128.fromInt(6), 2L * three)
        assertEquals(two, 6L / three)
        assertEquals(one, Decimal128.fromInt(7) % 3L)
        assertEquals(one, 7L % three)
    }

    @Test fun namedArithmetic() = decimal {
        assertEquals(three, add(one, two))
        assertEquals(one, subtract(three, two))
        assertEquals(Decimal128.fromInt(6), multiply(two, three))
        assertEquals(two, divide(Decimal128.fromInt(6), three))
    }

    @Test fun transcendentals() = decimal {
        assertTrue(sqrt(Decimal128.fromInt(4)) == two)
        assertTrue(ln(one).isZero)
        assertTrue(exp(Decimal128.ZERO) == one)
        assertTrue(log10(Decimal128.fromInt(100)) == two)
        assertTrue(log2(Decimal128.fromInt(4)) == two)
        assertTrue(logp1(Decimal128.ZERO).isZero)
        assertTrue(expm1(Decimal128.ZERO).isZero)
        assertTrue(exp10(Decimal128.ZERO) == one)
        assertTrue(exp2(Decimal128.ZERO) == one)
        assertEquals(two, rootn(Decimal128.fromInt(8), 3))
        assertEquals(two, cbrt(Decimal128.fromInt(8)))
        assertTrue(compound(Decimal128.ZERO, 5) == one)
        assertTrue(hypot(three, Decimal128.fromInt(4)) == Decimal128.fromInt(5))
    }

    @Test fun trig() = decimal {
        assertTrue(sin(Decimal128.ZERO).isZero)
        assertTrue(cos(Decimal128.ZERO) == one)
        assertTrue(tan(Decimal128.ZERO).isZero)
        assertTrue(asin(Decimal128.ZERO).isZero)
        assertTrue(atan(Decimal128.ZERO).isZero)
        assertTrue(sinPi(Decimal128.ZERO).isZero)
        assertTrue(cosPi(Decimal128.ZERO) == one)
        assertTrue(tanPi(Decimal128.ZERO).isZero)
        assertTrue(asinPi(Decimal128.ZERO).isZero)
        assertTrue(atanPi(Decimal128.ZERO).isZero)
    }

    @Test fun trigMore() = decimal {
        assertTrue(acos(one).isZero)
        assertTrue(acosPi(one).isZero)
        assertTrue(atan2(Decimal128.ZERO, one).isZero)
        assertTrue(atan2Pi(Decimal128.ZERO, one).isZero)
        assertTrue(sinh(Decimal128.ZERO).isZero)
        assertTrue(cosh(Decimal128.ZERO) == one)
        assertTrue(tanh(Decimal128.ZERO).isZero)
        assertTrue(asinh(Decimal128.ZERO).isZero)
        assertTrue(atanh(Decimal128.ZERO).isZero)
        assertTrue(acosh(one).isZero)
    }

    @Test fun power() = decimal {
        assertEquals(Decimal128.fromInt(8), pow(two, three))
        assertEquals(Decimal128.fromInt(8), powr(two, three))
        assertEquals(Decimal128.fromInt(8), pown(two, 3))
        assertEquals(Decimal128.fromInt(14), fma(two, three, Decimal128.fromInt(8)))
    }

    @Test fun scaleLogB() = decimal {
        assertEquals(two, logB(Decimal128.fromInt(100)))
        assertEquals(Decimal128.fromInt(100), scaleB(one, two))
        assertEquals(Decimal128.fromInt(100), scaleB(one, 2))
    }

    @Test fun minMax() = decimal {
        assertEquals(three, maximum(two, three))
        assertEquals(two, minimum(two, three))
        assertEquals(three, maximumMagnitude(two, three))
        assertEquals(two, minimumMagnitude(two, three))
    }

    @Test fun quantizeTrim() = decimal {
        assertEquals(Decimal128.parse("1.00"), quantize(one, Decimal128.parse("0.01")))
        assertEquals(one, trim(Decimal128.parse("1.00")))
    }

    @Test fun divisionRemainder() = decimal {
        assertEquals(one, remainder(Decimal128.fromInt(7), three))
        assertEquals(Decimal128.NEGATIVE_ONE, remainder(Decimal128.fromInt(7), Decimal128.fromInt(4)))
        assertEquals(one, fmod(Decimal128.fromInt(7), three))
    }

    @Test fun rounding() = decimal {
        assertEquals(three, roundToIntegralExact(Decimal128.parse("2.7")))
    }

    @Test fun adjacent() = decimal {
        assertTrue(nextUp(one) > one)
        assertTrue(nextDown(one) < one)
    }

    @Test fun comparison() = decimal {
        assertTrue(one.compareQuietEqual(one))
        assertFalse(one.compareQuietNotEqual(one))
        assertTrue(two.compareQuietGreater(one))
        assertTrue(two.compareQuietGreaterEqual(one))
        assertTrue(one.compareQuietLess(two))
        assertTrue(one.compareQuietLessEqual(two))
        assertFalse(one.compareQuietUnordered(two))
        assertTrue(one.compareQuietOrdered(two))
        assertTrue(two.compareQuietGreaterUnordered(one))
        assertTrue(one.compareQuietLessUnordered(two))
        assertTrue(two.compareQuietNotLess(one))
        assertTrue(one.compareQuietNotGreater(two))
    }

    @Test fun signalingComparison() = decimal {
        assertTrue(one.compareSignalingEqual(one))
        assertFalse(one.compareSignalingNotEqual(one))
        assertTrue(two.compareSignalingGreater(one))
        assertTrue(two.compareSignalingGreaterEqual(one))
        assertTrue(one.compareSignalingLess(two))
        assertTrue(one.compareSignalingLessEqual(two))
        assertTrue(two.compareSignalingGreaterUnordered(one))
        assertTrue(one.compareSignalingLessUnordered(two))
        assertTrue(two.compareSignalingNotLess(one))
        assertTrue(one.compareSignalingNotGreater(two))
    }

    @Test fun conversions() = decimal {
        assertEquals(42L, Decimal128.fromInt(42).toLong())
        assertEquals(42, Decimal128.fromInt(42).toInt())
        assertEquals(42uL, Decimal128.fromInt(42).toULong())
        assertEquals(42u, Decimal128.fromInt(42).toUInt())
        assertEquals(3.14, Decimal128.parse("3.14").toDouble(), 0.001)
        assertTrue(fromDouble(3.0) == Decimal128.fromInt(3))
        assertTrue(fromFloat(3.0f) == Decimal128.fromInt(3))
    }

    // Inside a scope the rounding mode comes from the scope's context, so
    // HALF_AWAY rounds 2.5 to 3. Outside a scope toInt rounds toward zero and
    // gives 2.
    @Test fun conversionsFollowScopeRoundingMode() {
        val halfAway = Decimal128Context(roundingMode = RoundingMode.HALF_AWAY)
        decimal(halfAway) {
            assertEquals(3, Decimal128.parse("2.5").toInt(signalInexact = false))
            assertEquals(3L, Decimal128.parse("2.5").toLong(signalInexact = false))
            // An explicit mode still wins over the scope context.
            assertEquals(2, Decimal128.parse("2.5").toInt(RoundingMode.TOWARD_ZERO, signalInexact = false))
        }
    }

    // These conversions take their mode from the scope too, and an inexact
    // one raises INEXACT on the scope's status.
    @Test fun addedConversionsFollowScope() {
        val halfAway = Decimal128Context(roundingMode = RoundingMode.HALF_AWAY)
        val status = Decimal128Status()
        decimal(halfAway, status) {
            assertEquals(3.toByte(), Decimal128.parse("2.5").toByte())
            assertEquals(3.toShort(), Decimal128.parse("2.5").toShort())
            assertEquals(3u.toUByte(), Decimal128.parse("2.5").toUByte())
            assertEquals(3u.toUShort(), Decimal128.parse("2.5").toUShort())
            assertEquals(2.5f, Decimal128.parse("2.5").toFloat())
        }
        assertTrue(status.isRaised(Signal.INEXACT), "inexact scope conversions record INEXACT")
    }

    @Test fun roundToIntegralModeRoutesScopeStatus() {
        val status = Decimal128Status()
        val r = decimal(status = status) {
            assertEquals(Decimal128.parse("3"), roundToIntegral(Decimal128.parse("2.5"), RoundingMode.HALF_AWAY))
            roundToIntegral(Decimal128.SIGNALING_NAN, RoundingMode.HALF_AWAY)
        }
        assertTrue(r.isNaN)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION), "sNaN routes INVALID into the scope status")
    }

    @Test fun roundToIntegralModeFollowsTheTrapsOfTheScope() {
        val status = Decimal128Status()
        val ex = assertFailsWith<Decimal128Exception> {
            decimal(Decimal128Context(traps = setOf(Signal.INVALID_OPERATION)), status) {
                roundToIntegral(Decimal128.SIGNALING_NAN, RoundingMode.HALF_AWAY)
            }
        }
        assertEquals(setOf(Signal.INVALID_OPERATION), ex.signals)
        assertEquals(setOf(Signal.INVALID_OPERATION), status.raised())
    }

    @Test fun parse() = decimal {
        assertEquals(Decimal128.parse("42"), parse("42"))
    }

    @Test fun statusCapture() {
        val scope = Decimal128Scope(Decimal128Context.DEFAULT)
        scope.run { one / three }
        assertTrue(scope.status.isRaised(Signal.INEXACT))
    }

    @Test fun decimalBuilderWithStatus() {
        val status = Decimal128Status()
        val result = decimal(status = status) {
            one / three
        }
        assertTrue(result.isFinite)
        assertTrue(status.isRaised(Signal.INEXACT),
            "Status passed to decimal {} should capture signals from the block")
    }

    // The unary operators are quiet inside a scope too, so they raise nothing
    // even under a context that traps everything.
    @Test fun unaryOperatorsStayQuietInsideAScope() {
        val status = Decimal128Status()
        val (plus, minus) = decimal(Decimal128Context.STRICT, status) {
            +Decimal128.NEGATIVE_ZERO to -Decimal128.SIGNALING_NAN
        }
        assertTrue(plus.isZero && plus.isNegative)
        assertTrue(minus.isSignalingNaN && minus.isNegative)
        assertEquals(emptySet(), status.raised())
    }

    private val towardZero = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
    private val towardPositive = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
    private val twoThirdsDown = Decimal128.parse("0.6666666666666666666666666666666666")
    private val twoThirdsUp = Decimal128.parse("0.6666666666666666666666666666666667")

    @Test fun aBlockInsideABlockTakesItsContextAndStatus() {
        val status = Decimal128Status()
        assertEquals(twoThirdsDown, decimal(towardZero, status) { decimal { two / three } })
        assertTrue(status.isRaised(Signal.INEXACT))

        assertFailsWith<Decimal128Exception> {
            decimal(Decimal128Context.STRICT) { decimal { one / Decimal128.ZERO } }
        }
    }

    @Test fun aBlockInsideABlockThatNamesAContextKeepsTheOuterStatus() {
        val status = Decimal128Status()
        assertEquals(twoThirdsUp, decimal(towardZero, status) { decimal(towardPositive) { two / three } })
        assertTrue(status.isRaised(Signal.INEXACT))
    }

    @Test fun aBlockInsideABlockThatNamesAStatusKeepsTheOuterContext() {
        val outer = Decimal128Status()
        val inner = Decimal128Status()
        assertEquals(twoThirdsDown, decimal(towardZero, outer) { decimal(status = inner) { two / three } })
        assertTrue(inner.isRaised(Signal.INEXACT))
        assertTrue(outer.isClean, "raised ${outer.raised()}")
    }

    private fun Decimal128Scope.twoThirds() = two / three

    // This one opens its own block, so it cannot see the block of its caller.
    private fun twoThirdsOnItsOwn() = decimal { two / three }

    @Test fun aHelperFollowsItsCallerWhenItIsAnExtensionOfTheScope() {
        val status = Decimal128Status()
        assertEquals(twoThirdsDown, decimal(towardZero, status) { twoThirds() })
        assertTrue(status.isRaised(Signal.INEXACT))

        val unseen = Decimal128Status()
        assertEquals(twoThirdsUp, decimal(towardZero, unseen) { twoThirdsOnItsOwn() })
        assertTrue(unseen.isClean, "raised ${unseen.raised()}")
    }

    // Each of these has more than 34 digits, so the rounding mode of the
    // block decides the last digit. 2^-120 is the same number as a Float and
    // as a Double, on every platform.
    @Test fun conversionsFollowTheContextOfTheirBlock() {
        val long = "1.0000000000000000000000000000000000001"
        val longUp = Decimal128.parse("1.000000000000000000000000000000001")
        var small = 1.0
        repeat(120) { small /= 2 }
        val smallUp = Decimal128.parse("7.523163845262640050999913838222373E-37")

        fun check(name: String, expected: Decimal128, convert: Decimal128Scope.() -> Decimal128?) {
            val status = Decimal128Status()
            assertEquals(expected, decimal(towardPositive, status) { convert() }, name)
            assertTrue(status.isRaised(Signal.INEXACT), name)
        }
        check("String.toDecimal128", longUp) { long.toDecimal128() }
        check("String.toDecimal128OrNull", longUp) { long.toDecimal128OrNull() }
        check("parseOrNull", longUp) { parseOrNull(long) }
        check("Double.toDecimal128", smallUp) { small.toDecimal128() }
        check("Float.toDecimal128", smallUp) { small.toFloat().toDecimal128() }

        decimal(towardPositive) {
            assertNull("abc".toDecimal128OrNull())
            assertNull(parseOrNull("abc"))
        }
        val trapInexact = Decimal128Context(traps = setOf(Signal.INEXACT))
        assertFailsWith<Decimal128Exception> { decimal(trapInexact) { long.toDecimal128() } }
    }

    @Test fun sumRecordsItsSignalsOnTheScopeStatus() {
        val status = Decimal128Status()
        val total = decimal(status = status) { listOf(Decimal128.MAX_VALUE, Decimal128.MAX_VALUE).sum() }
        assertEquals(Decimal128.POSITIVE_INFINITY, total)
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    @Test fun sumWithAContextAndStatusReportsSignals() {
        val status = Decimal128Status()
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
        val total = sum(listOf(Decimal128.MAX_VALUE, Decimal128.MAX_VALUE), ctx, status)
        assertEquals(Decimal128.MAX_VALUE, total)
        assertTrue(status.isRaised(Signal.OVERFLOW) && status.isRaised(Signal.INEXACT))
        assertTrue(sum(emptyList()).isZero)
    }

    @Test fun sumComputesTheTotal() {
        val total = decimal { listOf(one, two, three).sum() }
        assertEquals(Decimal128.fromInt(6), total)
    }

    @Test fun sumRoutesThroughScopeContext() {
        assertFailsWith<Decimal128Exception> {
            decimal(Decimal128Context.STRICT) {
                listOf(Decimal128.MAX_VALUE, Decimal128.MAX_VALUE).sum()
            }
        }
    }

    @Test fun minRoutesThroughScopeStatus() {
        val status = Decimal128Status()
        decimal(status = status) { listOf(one, Decimal128.SIGNALING_NAN).min() }
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun maxRoutesThroughScopeStatus() {
        val status = Decimal128Status()
        decimal(status = status) { listOf(one, Decimal128.SIGNALING_NAN).max() }
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    // Only the result decides SUBNORMAL, so the order of the list doesn't
    // matter, and a trap doesn't fire on a subnormal along the way.
    @Test fun minRaisesSubnormalForTheResultOnly() {
        val tiny = Decimal128.parse("1E-6160")
        val minusFive = Decimal128.fromInt(-5)
        val trapSubnormal = Decimal128Context(traps = setOf(Signal.SUBNORMAL))
        for (list in listOf(listOf(tiny, Decimal128.parse("2E-6160"), minusFive), listOf(minusFive, tiny, tiny))) {
            val status = Decimal128Status()
            assertEquals(minusFive, decimal(trapSubnormal, status) { list.min() })
            assertFalse(status.isRaised(Signal.SUBNORMAL))
        }
        val status = Decimal128Status()
        assertEquals(tiny, decimal(status = status) { listOf(tiny).min() })
        assertTrue(status.isRaised(Signal.SUBNORMAL))
    }

    @Test fun minOfASignalingNaNAloneIsQuiet() {
        val status = Decimal128Status()
        val result = decimal(status = status) { listOf(Decimal128.SIGNALING_NAN).min() }
        assertTrue(result.isNaN && !result.isSignalingNaN)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun maxKeepsTheFirstSignalingNaN() {
        val list = listOf(Decimal128.parse("NaN1"), Decimal128.parse("sNaN2"), one, Decimal128.parse("sNaN3"))
        assertEquals("NaN2", decimal { list.max() }.toString())
    }

    @Test fun minAndMaxOfNothing() {
        decimal {
            assertNull(emptyList<Decimal128>().minOrNull())
            assertNull(emptyList<Decimal128>().maxOrNull())
            assertFailsWith<NoSuchElementException> { emptyList<Decimal128>().min() }
            assertFailsWith<NoSuchElementException> { emptyList<Decimal128>().max() }
        }
    }

    // A scoped call must give what the explicit call gives with the scope's
    // context, and raise the same signals. The inputs give a different answer
    // for each function of a family, so a call to the wrong one shows too.
    @Test fun scopedCallsMatchExplicitCalls() {
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
        val a = Decimal128.parse("0.7")
        val b = Decimal128.parse("-1.3")
        val c = Decimal128.parse("-0.5")
        val nan = Decimal128.NaN
        val p = listOf(a, b, three)
        val q = listOf(two, a, b)

        fun check(name: String, scoped: Decimal128Scope.() -> Any, explicit: (Decimal128Status) -> Any) {
            val scopeStatus = Decimal128Status()
            val actual = decimal(ctx, scopeStatus) { scoped() }
            val status = Decimal128Status()
            assertEquals(explicit(status).toString(), actual.toString(), name)
            assertEquals(status.raised(), scopeStatus.raised(), "signals of $name")
        }

        check("rSqrt", { rSqrt(a) }) { rSqrt(a, ctx, it) }
        check("log2p1", { log2p1(a) }) { log2p1(a, ctx, it) }
        check("log10p1", { log10p1(a) }) { log10p1(a, ctx, it) }
        check("exp2m1", { exp2m1(a) }) { exp2m1(a, ctx, it) }
        check("exp10m1", { exp10m1(a) }) { exp10m1(a, ctx, it) }
        for ((x, y) in listOf(a to b, a to c, a to nan)) {
            check("maximumNumber($x, $y)", { maximumNumber(x, y) }) { maximumNumber(x, y, ctx, it) }
            check("minimumNumber($x, $y)", { minimumNumber(x, y) }) { minimumNumber(x, y, ctx, it) }
            check("maximumMagnitudeNumber($x, $y)", { maximumMagnitudeNumber(x, y) }) { maximumMagnitudeNumber(x, y, ctx, it) }
            check("minimumMagnitudeNumber($x, $y)", { minimumMagnitudeNumber(x, y) }) { minimumMagnitudeNumber(x, y, ctx, it) }
        }
        check("sumSquare", { p.sumSquare() }) { sumSquare(p, ctx, it) }
        check("sumAbs", { p.sumAbs() }) { sumAbs(p, ctx, it) }
        check("dot", { dot(p, q) }) { dot(p, q, ctx, it) }
        check("scaledProd", { p.scaledProd() }) { scaledProd(p, ctx, it) }
        check("scaledProdSum", { scaledProdSum(p, q) }) { scaledProdSum(p, q, ctx, it) }
        check("scaledProdDiff", { scaledProdDiff(p, q) }) { scaledProdDiff(p, q, ctx, it) }
        // 1.6E-6176 is the smallest value or twice that, whichever way the
        // context rounds.
        val tiny = ScaledProduct(Decimal128.parse("1.6"), -6176)
        check("toDecimal128", { tiny.toDecimal128() }) { tiny.toDecimal128(ctx, it) }
        check("quantum", { quantum(a) }) { quantum(a, ctx, it) }
    }

    // 1E+6000 squared is too large for a Decimal128, and that only shows when
    // the scaled product is put back together.
    @Test fun aScaledProductIsPutBackTogetherUnderTheContextOfItsBlock() {
        val big = listOf(Decimal128.parse("1E+6000"), Decimal128.parse("1E+6000"))

        val strict = Decimal128Status()
        val ex = assertFailsWith<Decimal128Exception> {
            decimal(Decimal128Context.STRICT, strict) { big.scaledProd().toDecimal128() }
        }
        assertTrue(Signal.OVERFLOW in ex.signals)
        assertTrue(strict.isRaised(Signal.OVERFLOW))

        val status = Decimal128Status()
        val largest = decimal(Decimal128Context(RoundingMode.TOWARD_ZERO), status) { big.scaledProd().toDecimal128() }
        assertEquals("9.999999999999999999999999999999999E+6144", largest.toString())
        assertTrue(status.isRaised(Signal.OVERFLOW))

        assertEquals(Decimal128.POSITIVE_INFINITY, scaledProd(big).toDecimal128())
        assertEquals("9.999999999999999999999999999999999E+6144",
            scaledProd(big).toDecimal128(Decimal128Context(RoundingMode.TOWARD_ZERO)).toString())
    }

    @Test fun quantumFollowsTheContextOfItsBlock() {
        val strict = Decimal128Status()
        val ex = assertFailsWith<Decimal128Exception> {
            decimal(Decimal128Context.STRICT, strict) { quantum(Decimal128.SIGNALING_NAN) }
        }
        assertEquals(setOf(Signal.INVALID_OPERATION), ex.signals)
        assertEquals(setOf(Signal.INVALID_OPERATION), strict.raised())

        val status = Decimal128Status()
        val r = decimal(status = status) {
            assertEquals(Decimal128.parse("0.01"), quantum(Decimal128.parse("12.50")))
            quantum(Decimal128.SIGNALING_NAN)
        }
        assertTrue(r.isQuietNaN)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))

        assertEquals(Decimal128.parse("0.01"), quantum(Decimal128.parse("-12.50")))
        assertTrue(quantum(Decimal128.SIGNALING_NAN).isQuietNaN)
    }
}
