package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.comparison.maximum
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.arbSpecial
import io.github.gmulders.denary.props.support.arbZero
import io.github.gmulders.denary.props.support.bitEq
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.valueEq
import io.github.gmulders.denary.props.support.valueLe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.of
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Laws for add and subtract, and for the operations on the sign. */
class AdditionPropertyTest {

    // No NaNs in the laws that swap the operands. The standard leaves open
    // which payload comes out, and swapping may change it.
    private val arbNonNaN: Arb<Decimal128> = Arb.choose(
        17 to arbFinite(),
        2 to arbZero,
        1 to Arb.of(Decimal128.POSITIVE_INFINITY, Decimal128.NEGATIVE_INFINITY),
    )
    private val arbFiniteOrZero: Arb<Decimal128> = Arb.choose(9 to arbFinite(), 1 to arbZero)

    @Test
    fun addCommutes() = checkProp(arbNonNaN, arbNonNaN, arbRoundingMode) { x, y, mode ->
        val s1 = Decimal128Status()
        val r1 = add(x, y, context(mode), s1)
        val s2 = Decimal128Status()
        val r2 = add(y, x, context(mode), s2)
        assertTrue(repEq(r1, r2), "add($x, $y) [$mode]: $r1 vs $r2 when swapped")
        assertEquals(s1.raised(), s2.raised(), "add($x, $y) [$mode]: signals differ when swapped")
    }

    @Test
    fun subtractIsAddOfNegated() = checkProp(arbNonNaN, arbNonNaN, arbRoundingMode) { x, y, mode ->
        val s1 = Decimal128Status()
        val r1 = subtract(x, y, context(mode), s1)
        val s2 = Decimal128Status()
        val r2 = add(x, y.negate(), context(mode), s2)
        assertTrue(repEq(r1, r2), "subtract($x, $y) [$mode]: $r1 vs add(x, -y) $r2")
        assertEquals(s1.raised(), s2.raised(), "subtract($x, $y) [$mode]: signals differ from add(x, -y)")
    }

    @Test
    fun subtractSelfIsSignedZeroWithSameQuantum() = checkProp(arbFiniteOrZero, arbRoundingMode) { x, mode ->
        val s = Decimal128Status()
        val r = subtract(x, x, context(mode), s)
        assertTrue(r.isZero, "subtract($x, $x) [$mode] = $r, not zero")
        assertEquals(
            mode == RoundingMode.TOWARD_NEGATIVE, r.isNegative,
            "subtract($x, $x) [$mode]: wrong zero sign $r",
        )
        assertEquals(x.exponent, r.exponent, "subtract($x, $x) [$mode]: quantum not preserved in $r")
        assertFalse(s.isRaised(Signal.INEXACT), "subtract($x, $x) [$mode]: spurious INEXACT")
    }

    @Test
    fun addingAnyZeroCohortIsExact() = checkProp(arbFinite(), arbZero, arbRoundingMode) { x, z, mode ->
        val s = Decimal128Status()
        val r = add(x, z, context(mode), s)
        assertTrue(valueEq(r, x), "add($x, ${z}{q=${z.exponent}}) [$mode] = $r, not $x")
        assertFalse(s.isRaised(Signal.INEXACT), "add($x, ${z}{q=${z.exponent}}) [$mode]: spurious INEXACT")
    }

    // In a directed mode, swapping the operands also swaps the direction, so
    // we use HALF_EVEN. x = y is left out, because then both results are +0.
    @Test
    fun subtractAntisymmetricUnderHalfEven() = checkProp(arbNonNaN, arbNonNaN) { x, y ->
        if (valueEq(x, y)) return@checkProp
        val s1 = Decimal128Status()
        val r1 = subtract(x, y, context(RoundingMode.HALF_EVEN), s1)
        val s2 = Decimal128Status()
        val r2 = subtract(y, x, context(RoundingMode.HALF_EVEN), s2)
        assertTrue(repEq(r1, r2.negate()), "subtract($x, $y) = $r1 but -subtract($y, $x) = ${r2.negate()}")
        assertEquals(s1.raised(), s2.raised(), "subtract($x, $y): signals differ when swapped")
    }

    @Test
    fun copyOpsRoundTrip() = checkProp(Arb.choose(3 to arbFinite(), 1 to arbSpecial)) { x ->
        assertTrue(bitEq(x, x.negate().negate()), "copyNegate not an involution on $x")
        assertTrue(bitEq(x.abs(), x.abs().abs()), "copyAbs not idempotent on $x")
        assertTrue(bitEq(x, x.copySign(x)), "copySign(x, x) changed $x")
    }

    @Test
    fun absIsMaxOfPlusAndMinus() = checkProp(arbFiniteOrZero, arbRoundingMode) { x, mode ->
        val viaAbs = x.abs()
        val viaMax = maximum(x, x.negate(), context(mode), null)
        assertTrue(valueEq(viaAbs, viaMax), "abs($x) [$mode] = $viaAbs but max(x, -x) = $viaMax")
    }

    // The larger of the two is representable, and the true sum is at least
    // that, so rounding can't take the sum below it.
    @Test
    fun sumOfMagnitudesDominatesTheLarger() = checkProp(arbFiniteOrZero, arbFiniteOrZero, arbRoundingMode) { x, y, mode ->
        val sum = add(x.abs(), y.abs(), context(mode), null)
        val larger = maximum(x.abs(), y.abs(), context(mode), null)
        assertTrue(valueLe(larger, sum), "add(|$x|, |$y|) [$mode] = $sum < max = $larger")
    }
}
