package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.arithmetic.fma
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.arbZero
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.valueEq
import io.github.gmulders.denary.props.support.valueLe
import io.github.gmulders.denary.quantize.logB
import io.github.gmulders.denary.quantize.quantize
import io.github.gmulders.denary.quantize.quantum
import io.github.gmulders.denary.quantize.roundToIntegral
import io.github.gmulders.denary.quantize.scaleB
import io.github.gmulders.denary.quantize.trim
import io.kotest.property.Arb
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.int
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Laws for quantize, roundToIntegral, trim, scaleB and logB. */
class QuantizePropertyTest {

    private val arbFiniteOrZero: Arb<Decimal128> = Arb.choose(9 to arbFinite(), 1 to arbZero)

    @Test
    fun quantizeSetsTheExponentAndIsIdempotent() = checkProp(arbFiniteOrZero, arbFiniteOrZero, arbRoundingMode) { x, q, mode ->
        val s = Decimal128Status()
        val r = quantize(x, q, context(mode), s)
        if (r.isNaN) {
            assertTrue(s.isRaised(Signal.INVALID_OPERATION), "quantize($x, q=${q.exponent}) [$mode]: NaN without INVALID")
            return@checkProp
        }
        assertEquals(q.exponent, r.exponent, "quantize($x, q=${q.exponent}) [$mode] = $r{q=${r.exponent}}")
        val s2 = Decimal128Status()
        val r2 = quantize(r, q, context(mode), s2)
        assertTrue(repEq(r, r2), "quantize($x, q=${q.exponent}) [$mode]: not idempotent, $r vs $r2")
        // SUBNORMAL is raised for every subnormal result, also an exact one,
        // so it may come again on the second call.
        assertTrue(
            s2.raised().all { it == Signal.SUBNORMAL && r2.isSubnormal },
            "quantize idempotence [$mode]: second call raised ${s2.raised()}",
        )
    }

    @Test
    fun quantizeErrorIsBounded() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, q, mode ->
        val r = quantize(x, q, context(mode), null)
        if (r.isNaN) return@checkProp
        val step = quantum(q)
        // The difference itself rounds to 34 digits, and a true error just
        // under one step can round up to exactly one step, so the bounds
        // here are non-strict.
        val diff = subtract(r, x, context(RoundingMode.HALF_EVEN), null).abs()
        assertTrue(valueLe(diff, step), "quantize($x, q=${q.exponent}) [$mode] moved by $diff")
        if (mode in setOf(RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY)) {
            // 2|diff| <= step, checked through fma's single rounding.
            val excess = fma(TWO, diff, step.negate(), context(RoundingMode.HALF_EVEN), null)
            assertTrue(valueLe(excess, Decimal128.ZERO), "quantize($x, q=${q.exponent}) [$mode] moved past half a step")
        }
    }

    @Test
    fun quantizeOntoItselfIsExact() = checkProp(arbFiniteOrZero, arbRoundingMode) { x, mode ->
        val s = Decimal128Status()
        val r = quantize(x, x, context(mode), s)
        assertTrue(repEq(r, x), "quantize($x, itself) [$mode] = $r")
        assertTrue(
            s.raised().all { it == Signal.SUBNORMAL && r.isSubnormal },
            "quantize($x, itself) [$mode]: raised ${s.raised()}",
        )
    }

    @Test
    fun roundToIntegralLaws() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val r = roundToIntegral(x, mode)
        assertTrue(r.exponent >= 0, "roundToIntegral($x) [$mode] = $r is not whole")
        assertTrue(valueEq(r, roundToIntegral(r, mode)), "roundToIntegral($x) [$mode] = $r not idempotent")
        val down = roundToIntegral(x, RoundingMode.TOWARD_NEGATIVE)
        val up = roundToIntegral(x, RoundingMode.TOWARD_POSITIVE)
        assertTrue(valueLe(down, x) && valueLe(x, up), "roundToIntegral($x): $down..$up does not bracket")
        val toZero = roundToIntegral(x, RoundingMode.TOWARD_ZERO)
        assertTrue(valueLe(toZero.abs(), x.abs()), "roundToIntegral($x) [TOWARD_ZERO] = $toZero grew")
        // Non-strict for the same reason as the quantize bound: the
        // difference rounds and can land exactly on the limit.
        val diff = subtract(r, x, context(RoundingMode.HALF_EVEN), null).abs()
        assertTrue(valueLe(diff, Decimal128.ONE), "roundToIntegral($x) [$mode] moved by $diff")
        if (mode in setOf(RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY)) {
            assertTrue(valueLe(diff, HALF), "roundToIntegral($x) [$mode] moved by $diff, past a half")
        }
    }

    @Test
    fun trimPreservesTheValue() = checkProp(arbFiniteOrZero, arbRoundingMode) { x, mode ->
        assertTrue(valueEq(trim(x, context(mode), null), x), "trim($x) [$mode] changed the value")
    }

    @Test
    fun scaleBnRoundTripsAndAgreesWithScaleB() = checkProp(arbFiniteOrZero, Arb.int(-300..300), arbRoundingMode) { x, k, mode ->
        assertTrue(repEq(scaleB(x, 0, context(mode), null), x), "scaleB($x, 0) [$mode] changed the operand")
        val s1 = Decimal128Status()
        val shifted = scaleB(x, k, context(mode), s1)
        val s2 = Decimal128Status()
        val back = scaleB(shifted, -k, context(mode), s2)
        if (s1.raised().isEmpty() && s2.raised().isEmpty()) {
            assertTrue(repEq(back, x), "scaleB($x, ±$k) [$mode] = $back{q=${back.exponent}}")
        }
        val s3 = Decimal128Status()
        val viaScaleB = scaleB(x, Decimal128.fromInt(k), context(mode), s3)
        assertTrue(repEq(shifted, viaScaleB), "scaleB($x, $k) [$mode] = $viaScaleB but scaleBn = $shifted")
        assertEquals(s1.raised(), s3.raised(), "scaleB($x, $k) [$mode]: signals differ from scaleBn")
    }

    @Test
    fun logBIsTheAdjustedExponent() = checkProp(arbFinite(), Arb.int(-100..100), arbRoundingMode) { x, k, mode ->
        val l = logB(x, context(mode), null)
        assertTrue(valueEq(l, Decimal128.fromInt(x.adjustedExponent)), "logB($x) [$mode] = $l")
        val mantissa = scaleB(x, -x.adjustedExponent, context(mode), null).abs()
        assertTrue(
            valueLe(Decimal128.ONE, mantissa) && mantissa.compareTo(Decimal128.TEN) < 0,
            "scaleB($x, -logB) [$mode] = $mantissa outside [1, 10)",
        )
        val s = Decimal128Status()
        val shifted = scaleB(x, k, context(mode), s)
        if (s.raised().isEmpty()) {
            assertTrue(
                valueEq(logB(shifted, context(mode), null), Decimal128.fromInt(x.adjustedExponent + k)),
                "logB(scaleB($x, $k)) [$mode] did not shift by $k",
            )
        }
    }

    private companion object {
        val TWO: Decimal128 = Decimal128.parse("2")
        val HALF: Decimal128 = Decimal128.parse("0.5")
    }
}
