package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.flipped
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.comparison.maximum
import io.github.gmulders.denary.power.cbrt
import io.github.gmulders.denary.power.hypot
import io.github.gmulders.denary.power.pown
import io.github.gmulders.denary.power.rSqrt
import io.github.gmulders.denary.power.rootn
import io.github.gmulders.denary.power.sqrt
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.arbZero
import io.github.gmulders.denary.props.support.assertWithinUlps
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.valueEq
import io.github.gmulders.denary.props.support.stepped
import io.github.gmulders.denary.props.support.valueLe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.filter
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.of
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Laws for sqrt, rSqrt, cbrt, rootn and hypot. */
class RootsPropertyTest {

    private val arbPositive: Arb<Decimal128> = arbFinite().map { it.abs() }

    // With at most 17 digits, y squared fits in 34 digits, so it is exact.
    @Test
    fun perfectSquaresComeBackExactly() = checkProp(arbFinite(maxDigits = 17), arbRoundingMode) { y, mode ->
        val sMul = Decimal128Status()
        val square = multiply(y, y, context(RoundingMode.HALF_EVEN), sMul)
        if (sMul.raised().any { it in setOf(Signal.INEXACT, Signal.OVERFLOW, Signal.UNDERFLOW, Signal.CLAMPED) }) {
            return@checkProp
        }
        val s = Decimal128Status()
        val root = sqrt(square, context(mode), s)
        assertTrue(valueEq(root, y.abs()), "sqrt($square) [$mode] = $root, not |$y|")
        assertFalse(s.isRaised(Signal.INEXACT), "sqrt($square) [$mode]: spurious INEXACT on a perfect square")
    }

    @Test
    fun sqrtIsMonotone() = checkProp(arbPositive, arbPositive, arbRoundingMode) { x, y, mode ->
        val (lo, hi) = if (valueLe(x, y)) x to y else y to x
        val rLo = sqrt(lo, context(mode), null)
        val rHi = sqrt(hi, context(mode), null)
        assertTrue(valueLe(rLo, rHi), "sqrt not monotone [$mode]: sqrt($lo)=$rLo > sqrt($hi)=$rHi")
    }

    @Test
    fun rSqrtIsDecreasing() = checkProp(arbPositive, arbPositive, arbRoundingMode) { x, y, mode ->
        if (x.isZero || y.isZero) return@checkProp
        val (lo, hi) = if (valueLe(x, y)) x to y else y to x
        val rLo = rSqrt(lo, context(mode), null)
        val rHi = rSqrt(hi, context(mode), null)
        assertTrue(valueLe(rHi, rLo), "rSqrt not decreasing [$mode]: rSqrt($lo)=$rLo < rSqrt($hi)=$rHi")
    }

    // Each factor can be off by one part in 1E33, and just under 1 a step is
    // 1E-34, so two such errors make 20 steps there.
    @Test
    fun rSqrtTimesSqrtIsOne() = checkProp(arbPositive, arbRoundingMode) { x, mode ->
        if (x.isZero) return@checkProp
        val s = Decimal128Status()
        val r = rSqrt(x, context(mode), s)
        assertFalse(s.isRaised(Signal.OVERFLOW) || s.isRaised(Signal.UNDERFLOW), "rSqrt($x) [$mode] raised ${s.raised()}")
        val product = multiply(r, sqrt(x, context(mode), null), context(mode), null)
        assertWithinUlps(25, product, Decimal128.ONE) { "rSqrt($x) * sqrt($x) [$mode]" }
    }

    @Test
    fun rSqrtOfZeroIsAPole() = checkProp(arbZero, arbRoundingMode) { z, mode ->
        val s = Decimal128Status()
        val r = rSqrt(z, context(mode), s)
        assertTrue(r.isInfinite && r.isNegative == z.isNegative, "rSqrt(${z}{q=${z.exponent}}) [$mode] = $r")
        assertEquals(setOf(Signal.DIVISION_BY_ZERO), s.raised(), "rSqrt($z) [$mode]")
    }

    // The preferred exponent of sqrt is floor(Q(x)/2), also for a zero.
    @Test
    fun sqrtOfZeroCohorts() = checkProp(arbZero, arbRoundingMode) { z, mode ->
        val s = Decimal128Status()
        val r = sqrt(z, context(mode), s)
        assertTrue(r.isZero, "sqrt(${z}{q=${z.exponent}}) [$mode] = $r, not zero")
        assertEquals(z.isNegative, r.isNegative, "sqrt($z) [$mode]: sign changed to $r")
        assertEquals(
            Math.floorDiv(z.exponent, 2), r.exponent,
            "sqrt(${z}{q=${z.exponent}}) [$mode]: exponent not halved in $r{q=${r.exponent}}",
        )
        assertFalse(s.isRaised(Signal.INEXACT), "sqrt($z) [$mode]: spurious INEXACT")
    }

    // 25 steps, for the same reason as the round trips in
    // MultiplicationPropertyTest.
    @Test
    fun sqrtSquaredRoundTrips() = checkProp(arbPositive, arbRoundingMode) { x, mode ->
        if (x.isZero) return@checkProp
        val root = sqrt(x, context(mode), null)
        val s = Decimal128Status()
        val back = multiply(root, root, context(mode), s)
        if (s.isRaised(Signal.OVERFLOW) || s.isRaised(Signal.UNDERFLOW)) return@checkProp
        assertWithinUlps(25, x, back) { "sqrt($x)^2 [$mode]" }
    }

    @Test
    fun rootnTwoIsSqrt() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val s1 = Decimal128Status()
        val viaRootn = rootn(x, 2, context(mode), s1)
        val s2 = Decimal128Status()
        val viaSqrt = sqrt(x, context(mode), s2)
        assertTrue(repEq(viaRootn, viaSqrt), "rootn($x, 2) [$mode] = $viaRootn but sqrt = $viaSqrt")
        assertEquals(s1.raised(), s2.raised(), "rootn($x, 2) [$mode]: signals differ from sqrt")
    }

    @Test
    fun rootnUndoesAnExactPown() = checkProp(arbFinite(maxDigits = 11), Arb.int(2..6), arbRoundingMode) { yRaw, n, mode ->
        val y = if (n % 2 == 0) yRaw.abs() else yRaw
        val sPown = Decimal128Status()
        val p = pown(y, n, context(RoundingMode.HALF_EVEN), sPown)
        if (sPown.raised().any { it in setOf(Signal.INEXACT, Signal.OVERFLOW, Signal.UNDERFLOW, Signal.CLAMPED) }) {
            return@checkProp
        }
        val s = Decimal128Status()
        val r = rootn(p, n, context(mode), s)
        assertTrue(valueEq(r, y), "rootn($p, $n) [$mode] = $r, not $y")
        assertFalse(s.isRaised(Signal.INEXACT), "rootn($p, $n) [$mode]: spurious INEXACT on an exact power")
    }

    @Test
    fun cbrtMatchesRootnThree() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val sCbrt = Decimal128Status()
        val viaCbrt = cbrt(x, context(mode), sCbrt)
        val sRootn = Decimal128Status()
        val viaRootn = rootn(x, 3, context(mode), sRootn)
        assertTrue(repEq(viaCbrt, viaRootn), "cbrt($x) [$mode] = $viaCbrt but rootn(x, 3) = $viaRootn")
        assertEquals(sCbrt.raised(), sRootn.raised(), "cbrt($x) [$mode]: signals differ from rootn")
    }

    @Test
    fun cbrtIsMonotone() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, y, mode ->
        val (lo, hi) = if (valueLe(x, y)) x to y else y to x
        val rLo = cbrt(lo, context(mode), null)
        val rHi = cbrt(hi, context(mode), null)
        assertTrue(valueLe(rLo, rHi), "cbrt($lo) [$mode] = $rLo is above cbrt($hi) = $rHi")
    }

    // Cubing triples the error of the root, and a unit of the root can be
    // worth ten steps of the answer, so this allows 40 steps.
    @Test
    fun cbrtCubedRoundTrips() = checkProp(arbFinite(minAdjExp = -2000, maxAdjExp = 2000), arbRoundingMode) { x, mode ->
        val root = cbrt(x, context(mode), null)
        if (!root.isFinite || root.isZero) return@checkProp
        val s = Decimal128Status()
        val back = pown(root, 3, context(mode), s)
        if (s.isRaised(Signal.OVERFLOW) || s.isRaised(Signal.UNDERFLOW)) return@checkProp
        if (!back.isFinite || back.isZero) return@checkProp
        assertWithinUlps(40, x, back) { "cbrt($x) [$mode] = $root, cubed back" }
    }

    // Raising to the power n multiplies the error of the root by n, and a unit
    // of the root can be worth ten steps of the answer. A subnormal root has
    // lost digits, so it is skipped.
    @Test
    fun rootnRaisedBackRoundTrips() =
        checkProp(arbPositive, Arb.int(-12..12).filter { it != 0 }, arbRoundingMode) { x, n, mode ->
            val root = rootn(x, n, context(mode), null)
            if (!root.isNormal) return@checkProp
            val s = Decimal128Status()
            val back = pown(root, n, context(mode), s)
            if (s.isRaised(Signal.OVERFLOW) || s.isRaised(Signal.UNDERFLOW)) return@checkProp
            assertWithinUlps(10 * abs(n), x, back) { "rootn($x, $n) [$mode] = $root, raised back" }
        }

    // In a directed mode, negating the result turns the direction around, so
    // the mirror image uses the opposite mode.
    @Test
    fun cbrtIsOdd() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val r1 = cbrt(x.negate(), context(mode), null)
        val r2 = cbrt(x, context(mode.flipped()), null).negate()
        assertTrue(repEq(r1, r2), "cbrt(-$x) [$mode] = $r1 but mirrored cbrt = $r2")
    }

    @Test
    fun hypotCommutesAndIgnoresSigns() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, y, mode ->
        val s1 = Decimal128Status()
        val r1 = hypot(x, y, context(mode), s1)
        for ((label, pair) in listOf("swapped" to (y to x), "absolute" to (x.abs() to y.abs()))) {
            val s2 = Decimal128Status()
            val r2 = hypot(pair.first, pair.second, context(mode), s2)
            assertTrue(repEq(r1, r2), "hypot($x, $y) [$mode]: $r1 vs $label $r2")
            assertEquals(s1.raised(), s2.raised(), "hypot($x, $y) [$mode]: signals differ when $label")
        }
    }

    @Test
    fun hypotWithZeroIsMagnitude() = checkProp(arbFinite(), arbZero, arbRoundingMode) { x, z, mode ->
        val r = hypot(x, z, context(mode), null)
        assertTrue(valueEq(r, x.abs()), "hypot($x, ${z}{q=${z.exponent}}) [$mode] = $r, not |x|")
    }

    // Rounding in one mode keeps the order of two values, so both bounds hold
    // after rounding too.
    @Test
    fun hypotIsBracketedByItsOperands() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, y, mode ->
        val r = hypot(x, y, context(mode), null)
        val larger = maximum(x.abs(), y.abs(), context(mode), null)
        val sum = add(x.abs(), y.abs(), context(mode), null)
        assertTrue(valueLe(larger, r), "hypot($x, $y) [$mode] = $r below max(|x|, |y|) = $larger")
        assertTrue(valueLe(r, sum), "hypot($x, $y) [$mode] = $r above |x| + |y| = $sum")
    }

    // Once |y| is more than 36 powers of ten below |x|, hypot returns |x|
    // rounded. These y lie within four steps of that line, on both sides.
    @Test
    fun hypotMonotoneAcrossTheGapOf36() =
        checkProp(arbFinite(minAdjExp = -6100), Arb.int(-4..4), Arb.int(-4..4), arbRoundingMode) { x, i, j, mode ->
            val line = Decimal128.parse("1E${x.adjustedExponent - 36}")
            val y1 = stepped(line, i)
            val y2 = stepped(line, j)
            val (lo, hi) = if (valueLe(y1, y2)) y1 to y2 else y2 to y1
            val rLo = hypot(x, lo, context(mode), null)
            val rHi = hypot(x, hi, context(mode), null)
            assertTrue(valueLe(rLo, rHi), "hypot($x, y) [$mode] not monotone: hypot($lo) = $rLo, hypot($hi) = $rHi")
        }

    @Test
    fun pythagoreanTriplesAreExact() = checkProp(
        Arb.of(Triple(3, 4, 5), Triple(5, 12, 13), Triple(8, 15, 17), Triple(20, 21, 29)),
        Arb.int(-6100..6090),
        Arb.int(0..5), Arb.int(0..5),
        iterations = 400,
    ) { (p, q, h), k, padX, padY ->
        val x = leg(p, k, padX)
        val y = leg(q, k, padY)
        for (mode in RoundingMode.entries) {
            val s = Decimal128Status()
            val r = hypot(x, y, context(mode), s)
            assertTrue(
                valueEq(r, leg(h, k, 0)),
                "hypot(${x}{q=${x.exponent}}, ${y}{q=${y.exponent}}) [$mode] = $r, not ${h}E$k",
            )
            assertFalse(s.isRaised(Signal.INEXACT), "hypot($x, $y) [$mode]: spurious INEXACT on a triple")
        }
    }

    // n * 10^k, written with pad extra trailing zeros, so that the legs of a
    // triple can have different exponents.
    private fun leg(n: Int, k: Int, pad: Int): Decimal128 {
        var coefficient = n.toULong()
        repeat(pad) { coefficient *= 10uL }
        return Decimal128.of(false, k - pad, 0uL, coefficient)
    }
}
