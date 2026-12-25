package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Context
import io.github.gmulders.denary.Decimal128Exception
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.props.support.ALL_OPS
import io.github.gmulders.denary.props.support.Operands
import io.github.gmulders.denary.props.support.PROP_ITERATIONS
import io.github.gmulders.denary.props.support.PropOp
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.bitEq
import io.github.gmulders.denary.props.support.arbSNaN
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.cohortVariants
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.raisedBy
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.valueEq
import io.github.gmulders.denary.props.support.valueLe
import io.github.gmulders.denary.quantize.quantum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Laws that hold for every operation in ALL_OPS.
 *
 * Each test runs over all the operations, so each one gets a fifth of the
 * usual samples.
 */
class UniversalPropertyTest {

    private val perOp = maxOf(25, PROP_ITERATIONS / 5)

    // INEXACT is raised exactly when the results rounded up and down differ.
    // Whether a result is exact doesn't depend on the mode, so both calls have
    // to agree.
    @Test
    fun inexactExactlyWhenDirectedResultsDiffer() {
        for (op in ALL_OPS) {
            checkProp(op.operands, iterations = perOp) { o ->
                val sUp = Decimal128Status()
                val rUp = op.invoke(o, context(RoundingMode.TOWARD_POSITIVE), sUp)
                val sDn = Decimal128Status()
                val rDn = op.invoke(o, context(RoundingMode.TOWARD_NEGATIVE), sDn)
                val differ = !valueEq(rUp, rDn)
                assertEquals(
                    differ, sUp.isRaised(Signal.INEXACT),
                    "$op$o: INEXACT(TOWARD_POSITIVE)=${sUp.isRaised(Signal.INEXACT)} but up=$rUp down=$rDn",
                )
                assertEquals(
                    differ, sDn.isRaised(Signal.INEXACT),
                    "$op$o: INEXACT(TOWARD_NEGATIVE)=${sDn.isRaised(Signal.INEXACT)} but up=$rUp down=$rDn",
                )
            }
        }
    }

    // result(TOWARD_NEGATIVE) <= result(HALF_EVEN) <= result(TOWARD_POSITIVE),
    // the directed pair differs by at most one unit in the last place, and
    // |result(TOWARD_ZERO)| <= |result(HALF_x)| <= the larger directed magnitude.
    @Test
    fun roundingModesBracketTheResult() {
        for (op in ALL_OPS) {
            checkProp(op.operands, iterations = perOp) { o ->
                val rDn = op.invoke(o, context(RoundingMode.TOWARD_NEGATIVE), null)
                val rUp = op.invoke(o, context(RoundingMode.TOWARD_POSITIVE), null)
                val rEven = op.invoke(o, context(RoundingMode.HALF_EVEN), null)
                val rZero = op.invoke(o, context(RoundingMode.TOWARD_ZERO), null)
                val rHalfAway = op.invoke(o, context(RoundingMode.HALF_AWAY), null)

                val all = listOf(rDn, rUp, rEven, rZero, rHalfAway)
                if (all.any { it.isNaN }) {
                    assertTrue(all.all { it.isNaN }, "$op$o: NaN under some modes only: $all")
                    return@checkProp
                }

                assertTrue(
                    valueLe(rDn, rEven) && valueLe(rEven, rUp),
                    "$op$o: bracket violated: down=$rDn even=$rEven up=$rUp",
                )
                // Up and down lie on either side of the true result, so they
                // differ by at most one unit in the last place of the larger
                // one. Equal infinities would subtract to NaN, so we only look
                // when they differ.
                if (!valueEq(rUp, rDn)) {
                    val gap = subtract(rUp, rDn)
                    val qUp = quantum(rUp)
                    val qDn = quantum(rDn)
                    val q = if (valueLe(qUp, qDn)) qDn else qUp
                    assertTrue(
                        valueLe(gap, q),
                        "$op$o: directed gap $gap exceeds one ulp $q (down=$rDn up=$rUp)",
                    )
                }
                // Rounding away from zero gives whichever of up and down is
                // larger in magnitude.
                val rAway = if (valueLe(rDn.abs(), rUp.abs())) rUp else rDn
                for (rHalf in listOf(rEven, rHalfAway)) {
                    assertTrue(
                        valueLe(rZero.abs(), rHalf.abs()) && valueLe(rHalf.abs(), rAway.abs()),
                        "$op$o: magnitude bracket violated: zero=$rZero half=$rHalf away=$rAway",
                    )
                }
            }
        }
    }

    @Test
    fun signalImplications() {
        for (op in ALL_OPS) {
            checkProp(op.operands, arbRoundingMode, iterations = perOp) { o, mode ->
                val raised = raisedBy { op.invoke(o, context(mode), it) }
                if (Signal.INEXACT in raised) {
                    assertTrue(Signal.ROUNDED in raised, "$op$o [$mode]: INEXACT without ROUNDED: $raised")
                }
                if (Signal.OVERFLOW in raised) {
                    assertTrue(
                        Signal.INEXACT in raised && Signal.ROUNDED in raised,
                        "$op$o [$mode]: OVERFLOW without INEXACT+ROUNDED: $raised",
                    )
                }
                if (Signal.UNDERFLOW in raised) {
                    assertTrue(
                        Signal.SUBNORMAL in raised && Signal.INEXACT in raised,
                        "$op$o [$mode]: UNDERFLOW without SUBNORMAL+INEXACT: $raised",
                    )
                }
            }
        }
    }

    @Test
    fun snanOperandRaisesInvalidAndReturnsQuietNaN() {
        for (op in ALL_OPS) {
            checkProp(op.operands, arbSNaN, arbRoundingMode, iterations = maxOf(10, perOp / 4)) { o, snan, mode ->
                for (i in o.xs.indices) {
                    val subst = o.with(i, snan)
                    val status = Decimal128Status()
                    val r = op.invoke(subst, context(mode), status)
                    assertTrue(
                        status.isRaised(Signal.INVALID_OPERATION),
                        "$op$subst [$mode]: sNaN operand did not raise INVALID_OPERATION",
                    )
                    assertTrue(r.isQuietNaN, "$op$subst [$mode]: sNaN operand returned $r, not a quiet NaN")
                }
            }
        }
    }

    @Test
    fun deterministicResultsAndSignals() {
        for (op in ALL_OPS) {
            checkProp(op.operands, arbRoundingMode, iterations = perOp) { o, mode ->
                val s1 = Decimal128Status()
                val r1 = op.invoke(o, context(mode), s1)
                val s2 = Decimal128Status()
                val r2 = op.invoke(o, context(mode), s2)
                assertTrue(repEq(r1, r2), "$op$o [$mode]: $r1 vs $r2 on the second call")
                assertEquals(s1.raised(), s2.raised(), "$op$o [$mode]: signal sets differ between calls")
            }
        }
    }

    // A trap changes nothing but the throw. The call throws for exactly the
    // signals that it raises and that are trapped, and leaves the same signals
    // on the status as the call without traps. When none of the trapped
    // signals is raised, it returns the same result.
    //
    // This goes wrong when an operation raises its signals in more than one
    // step: the throw then comes before the rest of the signals reach the
    // caller's status. We list every operation that fails, not just the first.
    @Test
    fun trapLeavesTheSameSignalsOnTheStatus() {
        val failures = mutableListOf<String>()
        for (op in ALL_OPS) {
            try {
                checkProp(op.operands, arbRoundingMode, iterations = perOp) { o, mode ->
                    assertTrapLeavesTheSameSignals(op, o, mode)
                }
            } catch (e: AssertionError) {
                failures += (e.cause?.message ?: e.message).orEmpty().lineSequence().first()
            }
        }
        assertTrue(failures.isEmpty(), "${failures.size} operations fail:\n" + failures.joinToString("\n"))
    }

    // The same law at operands the generators almost never produce: an exact
    // subnormal result that sits above its preferred exponent, a product or a
    // quotient that is subnormal, and an exact result that is reached through
    // an inexact step.
    @Test
    fun trapLeavesTheSameSignalsOnTheStatusAtPinnedOperands() {
        fun d(text: String) = Decimal128.parse(text)
        val cases = listOf(
            "multiply" to Operands(listOf(d("20E-3089"), d("20E-3089"))),
            "pown" to Operands(listOf(d("20E-3089")), 2),
            "pown" to Operands(listOf(d("10E-3089")), 2),
            "pow" to Operands(listOf(d("20E-3089"), d("2"))),
            "pow" to Operands(listOf(d("400E-4118"), d("1.5"))),
            "powr" to Operands(listOf(d("400E-4118"), d("1.5"))),
            "fma" to Operands(listOf(d("20E-3089"), d("20E-3089"), d("0"))),
            "fma" to Operands(listOf(d("1.234567890123456789012345678901234"), d("3.3"), d("0"))),
            "compound" to Operands(listOf(d("0.1")), 50),
            "rootn" to Operands(listOf(d("2")), 3),
            "rootn" to Operands(listOf(d("-2")), 3),
            "atan2" to Operands(listOf(d("1E-6160"), d("3"))),
            "atan2" to Operands(listOf(d("1E-6160"), d("1"))),
            "atan2Pi" to Operands(listOf(d("1E-6160"), d("3"))),
            "rootn" to Operands(listOf(d("100")), -2),
            "cbrt" to Operands(listOf(d("8"))),
            "fma" to Operands(listOf(d("3E+3072"), d("-2E+3072"), d("-0E+3"))),
        )
        val failures = mutableListOf<String>()
        for ((name, operands) in cases) {
            val op = ALL_OPS.single { it.name == name }
            for (mode in RoundingMode.entries) {
                try {
                    assertTrapLeavesTheSameSignals(op, operands, mode)
                } catch (e: AssertionError) {
                    failures += e.message.orEmpty().lineSequence().first()
                    break
                }
            }
        }
        assertTrue(failures.isEmpty(), "${failures.size} cases fail:\n" + failures.joinToString("\n"))
    }

    private fun assertTrapLeavesTheSameSignals(op: PropOp, o: Operands, mode: RoundingMode) {
        val expectedStatus = Decimal128Status()
        val expectedResult = op.invoke(o, context(mode), expectedStatus)
        val expected = expectedStatus.raised()
        val notRaised = Signal.entries.toSet() - expected
        val trapSets = expected.map { setOf(it) } + listOf(expected, notRaised, Signal.entries.toSet())
        for (traps in trapSets.distinct()) {
            if (traps.isEmpty()) continue
            val status = Decimal128Status()
            var result: Decimal128? = null
            val thrown = try {
                result = op.invoke(o, Decimal128Context(mode, traps), status)
                emptySet()
            } catch (e: Decimal128Exception) {
                e.signals
            }
            val at = "$op$o [$mode] with traps $traps"
            assertEquals(expected intersect traps, thrown, "$at: signals in the exception")
            assertEquals(expected, status.raised(), "$at: signals on the status")
            if (thrown.isEmpty()) assertTrue(bitEq(expectedResult, result!!), "$at: result $result, expected $expectedResult")
        }
    }

    // f(x) has the same value however x is written. This catches a shortcut
    // that looks at how x is written instead of at its value.
    @Test
    fun cohortInvariance() {
        for (op in ALL_OPS.filter { it.cohortInvariant }) {
            checkProp(op.operands, arbRoundingMode, iterations = perOp) { o, mode ->
                val x = o.xs[0]
                if (!x.isFinite) return@checkProp
                val r0 = op.invoke(o, context(mode), null)
                val variants = cohortVariants(x)
                val widest = variants.minByOrNull { it.exponent }!!
                val narrowest = variants.maxByOrNull { it.exponent }!!
                for (variant in listOf(widest, narrowest)) {
                    if (variant.exponent == x.exponent) continue
                    val r = op.invoke(o.with(0, variant), context(mode), null)
                    assertTrue(
                        valueEq(r0, r),
                        "$op [$mode]: $x{q=${x.exponent}} -> $r0 but cohort ${variant}{q=${variant.exponent}} -> $r",
                    )
                }
            }
        }
    }
}
