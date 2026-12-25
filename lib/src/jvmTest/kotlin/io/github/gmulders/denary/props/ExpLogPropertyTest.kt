package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Context
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.divide
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.exp.exp
import io.github.gmulders.denary.exp.exp10m1
import io.github.gmulders.denary.exp.exp2m1
import io.github.gmulders.denary.exp.expm1
import io.github.gmulders.denary.internal.UInt128
import io.github.gmulders.denary.internal.padToFullPrecision
import io.github.gmulders.denary.log.ln
import io.github.gmulders.denary.log.log10
import io.github.gmulders.denary.log.log10p1
import io.github.gmulders.denary.log.log2
import io.github.gmulders.denary.log.log2p1
import io.github.gmulders.denary.log.logp1
import io.github.gmulders.denary.power.exp10
import io.github.gmulders.denary.power.exp2
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbNearCutoff
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.arbZero
import io.github.gmulders.denary.props.support.assertSmallRelativeTo
import io.github.gmulders.denary.props.support.assertWithinUlps
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.valueEq
import io.github.gmulders.denary.props.support.valueLe
import io.github.gmulders.denary.quantize.scaleB
import io.kotest.property.Arb
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.map
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Laws for exp, ln and the other exponentials and logarithms. */
class ExpLogPropertyTest {

    // ulpDistance counts steps of the answer. In a round trip, one unit in the
    // last digit of the intermediate result can be worth up to ten of those,
    // when the intermediate starts with 1.00 and the answer with 9.99.
    private val roundTripUlps = 12
    private val crossFamilyUlps = 6
    private val identityUlps = 5

    private val arbPositive: Arb<Decimal128> = arbFinite().map { it.abs() }

    // Finite values above -1, the domain of logp1.
    private val arbAboveMinusOne: Arb<Decimal128> =
        arbFinite().map { if (it.isNegative && it.adjustedExponent >= 0) it.abs() else it }

    private fun monotone(
        name: String,
        gen: Arb<Decimal128>,
        f: (Decimal128, Decimal128Context, Decimal128Status?) -> Decimal128,
    ) = checkProp(gen, gen, arbRoundingMode) { x, y, mode ->
        val (lo, hi) = if (valueLe(x, y)) x to y else y to x
        val rLo = f(lo, context(mode), null)
        val rHi = f(hi, context(mode), null)
        if (rLo.isNaN || rHi.isNaN) return@checkProp
        assertTrue(valueLe(rLo, rHi), "$name not monotone [$mode]: $name($lo)=$rLo > $name($hi)=$rHi")
    }

    @Test
    fun expMonotone() = monotone("exp", Arb.choose(1 to arbNearCutoff("exp"), 1 to arbFinite()), ::exp)

    @Test
    fun expm1Monotone() = monotone("expm1", Arb.choose(1 to arbNearCutoff("expm1"), 1 to arbFinite()), ::expm1)

    @Test
    fun exp2m1Monotone() = monotone("exp2m1", Arb.choose(1 to arbNearCutoff("exp2m1"), 1 to arbFinite()), ::exp2m1)

    @Test
    fun exp10m1Monotone() = monotone("exp10m1", Arb.choose(1 to arbNearCutoff("exp10m1"), 1 to arbFinite()), ::exp10m1)

    @Test
    fun lnMonotone() = monotone("ln", arbPositive, ::ln)

    @Test
    fun logp1Monotone() = monotone(
        "logp1",
        Arb.choose(1 to arbNearCutoff("logp1"), 1 to arbFinite()).map {
            if (it.isNegative && it.adjustedExponent >= 0) it.abs() else it
        },
        ::logp1,
    )

    @Test
    fun log2p1Monotone() = monotone(
        "log2p1",
        Arb.choose(1 to arbNearCutoff("log2p1"), 1 to arbFinite()).map {
            if (it.isNegative && it.adjustedExponent >= 0) it.abs() else it
        },
        ::log2p1,
    )

    @Test
    fun log10p1Monotone() = monotone(
        "log10p1",
        Arb.choose(1 to arbNearCutoff("log10p1"), 1 to arbFinite()).map {
            if (it.isNegative && it.adjustedExponent >= 0) it.abs() else it
        },
        ::log10p1,
    )

    @Test
    fun log10Monotone() = monotone("log10", arbPositive, ::log10)

    @Test
    fun log2Monotone() = monotone("log2", arbPositive, ::log2)

    @Test
    fun exactValuesAtZero() = checkProp(arbZero, arbRoundingMode) { z, mode ->
        val sExp = Decimal128Status()
        val rExp = exp(z, context(mode), sExp)
        assertTrue(valueEq(rExp, Decimal128.ONE), "exp(${z}{q=${z.exponent}}) [$mode] = $rExp")
        assertTrue(sExp.raised().isEmpty(), "exp($z) [$mode]: spurious signals ${sExp.raised()}")

        for ((name, f) in listOf<Pair<String, (Decimal128, Decimal128Context, Decimal128Status?) -> Decimal128>>(
            "expm1" to ::expm1, "logp1" to ::logp1, "log2p1" to ::log2p1, "log10p1" to ::log10p1,
            "exp2m1" to ::exp2m1, "exp10m1" to ::exp10m1,
        )) {
            val s = Decimal128Status()
            val r = f(z, context(mode), s)
            assertTrue(r.isZero, "$name(${z}{q=${z.exponent}}) [$mode] = $r, not zero")
            assertTrue(r.isNegative == z.isNegative, "$name($z) [$mode]: sign flipped to $r")
            assertTrue(s.raised().isEmpty(), "$name($z) [$mode]: spurious signals ${s.raised()}")
        }
    }

    @Test
    fun expIsNeverNegative() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val s = Decimal128Status()
        val r = exp(x, context(mode), s)
        assertFalse(r.isNegative, "exp($x) [$mode] = $r is negative")
        if (r.isZero) {
            assertTrue(s.isRaised(Signal.UNDERFLOW), "exp($x) [$mode] = 0 without UNDERFLOW")
        }
    }

    // expm1(x) is always above -1, so -1 itself can only come from rounding.
    @Test
    fun expm1Bounds() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val s = Decimal128Status()
        val r = expm1(x, context(mode), s)
        assertTrue(valueLe(Decimal128.NEGATIVE_ONE, r), "expm1($x) [$mode] = $r < -1")
        if (valueEq(r, Decimal128.NEGATIVE_ONE)) {
            assertTrue(s.isRaised(Signal.INEXACT), "expm1($x) [$mode] = -1 exactly without INEXACT")
        }
        assertTrue(valueLe(x, r), "expm1($x) [$mode] = $r < x")
    }

    @Test
    fun logp1IsAtMostItsArgument() = checkProp(arbAboveMinusOne, arbRoundingMode) { x, mode ->
        val r = logp1(x, context(mode), null)
        if (r.isNaN) return@checkProp
        assertTrue(valueLe(r, x), "logp1($x) [$mode] = $r > x")
    }

    @Test
    fun log10OfPowersOfTenIsExact() =
        checkProp(Arb.int(Decimal128.MIN_EXPONENT..Decimal128.MAX_EXPONENT), arbRoundingMode) { k, mode ->
            val powerOfTen = Decimal128.of(false, k, 0uL, 1uL)
            for (variant in listOf(powerOfTen, powerOfTen.padToFullPrecision())) {
                val s = Decimal128Status()
                val r = log10(variant, context(mode), s)
                assertTrue(
                    valueEq(r, Decimal128.fromInt(k)),
                    "log10(1E$k as ${variant}{q=${variant.exponent}}) [$mode] = $r, not $k",
                )
                assertFalse(s.isRaised(Signal.INEXACT), "log10(1E$k) [$mode]: spurious INEXACT")
            }
        }

    // 2^112 is the largest power of two with at most 34 digits.
    @Test
    fun log2OfPowersOfTwoIsExact() = checkProp(Arb.int(0..112), arbRoundingMode) { k, mode ->
        val coeff = if (k < 64) UInt128(0uL, 1uL shl k) else UInt128(1uL shl (k - 64), 0uL)
        val powerOfTwo = Decimal128.of(false, 0, coeff.high, coeff.low)
        val s = Decimal128Status()
        val r = log2(powerOfTwo, context(mode), s)
        assertTrue(valueEq(r, Decimal128.fromInt(k)), "log2(2^$k) [$mode] = $r, not $k")
        assertFalse(s.isRaised(Signal.INEXACT), "log2(2^$k) [$mode]: spurious INEXACT")
    }

    @Test
    fun log2OfReciprocalCancels() = checkProp(arbPositive, arbRoundingMode) { x, mode ->
        val logOfX = log2(x, context(mode), null)
        // Rounding 1/x adds up to 1.5E-33 to its logarithm, whatever x is. Below
        // |log2(x)| = 1 that counts for more than a few units of log2(x), so
        // those x are skipped.
        if (logOfX.isNaN || valueLe(Decimal128.ONE, logOfX.abs()).not()) return@checkProp
        val s = Decimal128Status()
        val inverse = divide(Decimal128.ONE, x, context(mode), s)
        if (s.isRaised(Signal.OVERFLOW) || s.isRaised(Signal.UNDERFLOW)) return@checkProp
        val logOfInverse = log2(inverse, context(mode), null)
        val sum = add(logOfX, logOfInverse, context(RoundingMode.HALF_EVEN), null)
        assertSmallRelativeTo(4, sum, logOfX) { "log2($x) + log2(1/$x) [$mode] = $logOfX + $logOfInverse" }
    }

    @Test
    fun log10ShiftsByScaleExponent() =
        checkProp(arbPositive, Arb.int(-6100..6100), arbRoundingMode) { x, k, mode ->
            val s = Decimal128Status()
            val scaled = scaleB(x, k, context(mode), s)
            if (s.raised().isNotEmpty()) return@checkProp
            val lhs = log10(scaled, context(mode), null)
            val logOfX = log10(x, context(mode), null)
            val rhs = add(logOfX, Decimal128.fromInt(k), context(mode), null)
            val diff = subtract(lhs, rhs, context(RoundingMode.HALF_EVEN), null)
            // When log10(x) and k nearly cancel, the error comes from those big
            // terms and not from the small result, so it is measured against
            // the largest of them.
            val ref = maxMagnitude(lhs, logOfX, Decimal128.fromInt(k))
            assertSmallRelativeTo(4, diff, ref) { "log10(scaleB($x, $k)) [$mode] = $lhs vs $rhs" }
        }

    @Test
    fun log2ShiftsByScaleExponent() =
        checkProp(arbPositive, Arb.int(-6100..6100), arbRoundingMode) { x, k, mode ->
            val s = Decimal128Status()
            val scaled = scaleB(x, k, context(mode), s)
            if (s.raised().isNotEmpty()) return@checkProp
            val lhs = log2(scaled, context(mode), null)
            val logOfX = log2(x, context(mode), null)
            val shift = multiply(Decimal128.fromInt(k), log2Of10, context(RoundingMode.HALF_EVEN), null)
            val rhs = add(logOfX, shift, context(RoundingMode.HALF_EVEN), null)
            val diff = subtract(lhs, rhs, context(RoundingMode.HALF_EVEN), null)
            val ref = maxMagnitude(lhs, logOfX, shift)
            assertSmallRelativeTo(16, diff, ref) { "log2(scaleB($x, $k)) [$mode] = $lhs vs $rhs" }
        }

    @Test
    fun logsAgreeWithLnRatio() = checkProp(arbPositive, arbRoundingMode) { x, mode ->
        val viaLog10 = log10(x, context(mode), null)
        val viaLnFor10 = divide(ln(x, context(mode), null), lnOf10, context(mode), null)
        assertWithinUlps(crossFamilyUlps, viaLog10, viaLnFor10) { "log10($x) [$mode] vs ln ratio" }
        val viaLog2 = log2(x, context(mode), null)
        val viaLnFor2 = divide(ln(x, context(mode), null), lnOf2, context(mode), null)
        assertWithinUlps(crossFamilyUlps, viaLog2, viaLnFor2) { "log2($x) [$mode] vs ln ratio" }
    }

    // exp turns the absolute error of ln(x) into a relative error of x, and
    // that error grows with ln(x). For x between 0.01 and 1000 it stays
    // within ten steps.
    @Test
    fun expOfLnRoundTrips() = checkProp(arbFinite(minAdjExp = -2, maxAdjExp = 2).map { it.abs() }, arbRoundingMode) { x, mode ->
        val r = exp(ln(x, context(mode), null), context(mode), null)
        assertWithinUlps(roundTripUlps, x, r) { "exp(ln($x)) [$mode]" }
    }

    // Rounding exp(x) adds up to 1E-33 to its logarithm, whatever x is. Below
    // |x| = 1 that is more than a few steps of x, so x starts at 1.
    @Test
    fun lnOfExpRoundTrips() = checkProp(arbFinite(minAdjExp = 0, maxAdjExp = 3), arbRoundingMode) { x, mode ->
        val r = ln(exp(x, context(mode), null), context(mode), null)
        assertWithinUlps(6, x, r) { "ln(exp($x)) [$mode]" }
    }

    @Test
    fun expBasem1StaysAboveMinusOne() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        for ((name, f) in listOf<Pair<String, (Decimal128, Decimal128Context, Decimal128Status?) -> Decimal128>>(
            "exp2m1" to ::exp2m1, "exp10m1" to ::exp10m1,
        )) {
            val s = Decimal128Status()
            val r = f(x, context(mode), s)
            assertTrue(valueLe(Decimal128.NEGATIVE_ONE, r), "$name($x) [$mode] = $r < -1")
            if (valueEq(r, Decimal128.NEGATIVE_ONE)) {
                assertTrue(s.isRaised(Signal.INEXACT), "$name($x) [$mode] = -1 exactly without INEXACT")
            }
            assertTrue(r.isZero || r.isNegative == x.isNegative, "$name($x) [$mode] = $r has the wrong sign")
        }
    }

    // 15 steps, for the same reason as in expm1AgreesWithExpAwayFromZero.
    @Test
    fun expBasem1AgreesWithThePowerAwayFromZero() = checkProp(arbFinite(minAdjExp = 0, maxAdjExp = 3), arbRoundingMode) { x, mode ->
        val two = subtract(exp2(x, context(mode), null), Decimal128.ONE, context(mode), null)
        if (two.isFinite) assertWithinUlps(15, exp2m1(x, context(mode), null), two) { "exp2m1($x) [$mode] vs exp2($x) - 1" }
        val ten = subtract(exp10(x, context(mode), null), Decimal128.ONE, context(mode), null)
        if (ten.isFinite) assertWithinUlps(15, exp10m1(x, context(mode), null), ten) { "exp10m1($x) [$mode] vs exp10($x) - 1" }
    }

    // For |x| below 1, exp(x) - 1 loses digits to cancellation, so x starts
    // at 1.
    @Test
    fun expm1AgreesWithExpAwayFromZero() = checkProp(arbFinite(minAdjExp = 0, maxAdjExp = 3), arbRoundingMode) { x, mode ->
        val viaExpm1 = expm1(x, context(mode), null)
        val viaExp = subtract(exp(x, context(mode), null), Decimal128.ONE, context(mode), null)
        // When exp(x) lies just above a power of ten, exp(x) - 1 lies just
        // below it, so one unit in the last digit of exp(x) is worth ten
        // steps of the result.
        assertWithinUlps(15, viaExpm1, viaExp) { "expm1($x) [$mode] vs exp($x) - 1" }
    }

    @Test
    fun logBasep1AgreesWithTheLogarithmWhenAddIsExact() =
        checkProp(arbFinite(minAdjExp = -33, maxAdjExp = 3).map { if (it.isNegative && it.adjustedExponent >= 0) it.abs() else it }, arbRoundingMode) { x, mode ->
            val s = Decimal128Status()
            val onePlusX = add(Decimal128.ONE, x, context(RoundingMode.HALF_EVEN), s)
            if (s.isRaised(Signal.INEXACT)) return@checkProp
            assertWithinUlps(identityUlps, log2p1(x, context(mode), null), log2(onePlusX, context(mode), null)) {
                "log2p1($x) [$mode] vs log2(1 + x)"
            }
            assertWithinUlps(identityUlps, log10p1(x, context(mode), null), log10(onePlusX, context(mode), null)) {
                "log10p1($x) [$mode] vs log10(1 + x)"
            }
        }

    @Test
    fun logp1AgreesWithLnWhenAddIsExact() =
        checkProp(arbFinite(minAdjExp = -33, maxAdjExp = 3).map { if (it.isNegative && it.adjustedExponent >= 0) it.abs() else it }, arbRoundingMode) { x, mode ->
            val s = Decimal128Status()
            val onePlusX = add(Decimal128.ONE, x, context(RoundingMode.HALF_EVEN), s)
            if (s.isRaised(Signal.INEXACT)) return@checkProp
            val viaLogp1 = logp1(x, context(mode), null)
            val viaLn = ln(onePlusX, context(mode), null)
            assertWithinUlps(identityUlps, viaLogp1, viaLn) { "logp1($x) [$mode] vs ln(1 + x)" }
        }

    @Test
    fun expm1Logp1RoundTrips() = checkProp(arbFinite(minAdjExp = -30, maxAdjExp = 3), arbRoundingMode) { x, mode ->
        // Below x = -3, expm1(x) comes close to -1, and 1 + expm1(x) keeps
        // too few digits of e^x for the way back. So those x are made
        // positive.
        val outward = if (x.compareTo(minusThree) < 0) x.abs() else x
        val there = logp1(expm1(outward, context(mode), null), context(mode), null)
        assertWithinUlps(roundTripUlps, outward, there) { "logp1(expm1($outward)) [$mode]" }

        val inward = if (outward.isNegative && outward.adjustedExponent >= 0) outward.abs() else outward
        val back = expm1(logp1(inward, context(mode), null), context(mode), null)
        assertWithinUlps(roundTripUlps, inward, back) { "expm1(logp1($inward)) [$mode]" }
    }

    // Rounding x + y gives exp(x + y) a relative error as large as that
    // rounding, so |x| and |y| stay below 1.
    @Test
    fun expTurnsSumsIntoProducts() =
        checkProp(arbFinite(maxAdjExp = -1), arbFinite(maxAdjExp = -1), arbRoundingMode) { x, y, mode ->
            val viaSum = exp(add(x, y, context(mode), null), context(mode), null)
            val viaProduct = multiply(exp(x, context(mode), null), exp(y, context(mode), null), context(mode), null)
            // x + y, the three exps and the multiply each round once.
            assertWithinUlps(roundTripUlps, viaSum, viaProduct) { "exp($x + $y) [$mode] vs exp*exp" }
        }

    private companion object {
        val log2Of10: Decimal128 = log2(Decimal128.TEN)
        val lnOf10: Decimal128 = ln(Decimal128.TEN)
        val lnOf2: Decimal128 = ln(Decimal128.parse("2"))
        val minusThree: Decimal128 = Decimal128.parse("-3")

        fun maxMagnitude(vararg values: Decimal128): Decimal128 =
            values.reduce { x, y -> if (valueLe(x.abs(), y.abs())) y else x }
    }
}
