package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.divide
import io.github.gmulders.denary.arithmetic.fma
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.arbZero
import io.github.gmulders.denary.props.support.assertSmallRelativeTo
import io.github.gmulders.denary.props.support.assertWithinUlps
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.maxMagnitude
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.ulpDistance
import io.github.gmulders.denary.props.support.valueEq
import io.github.gmulders.denary.props.support.valueLe
import io.github.gmulders.denary.quantize.scaleB
import io.kotest.property.Arb
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.of
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Laws for multiply, divide and fma. */
class MultiplicationPropertyTest {

    // The round trips are good to two units in the last place of the
    // intermediate result. ulpDistance counts steps of the answer instead,
    // and one unit of the intermediate is worth up to ten of those, when the
    // intermediate starts with 1.00 and the answer with 9.99. So 2 x 10, plus
    // some room.
    private val roundTripUlps = 25

    private val arbNonNaN: Arb<Decimal128> = Arb.choose(
        17 to arbFinite(),
        2 to arbZero,
        1 to Arb.of(Decimal128.POSITIVE_INFINITY, Decimal128.NEGATIVE_INFINITY),
    )
    private val arbFiniteOrZero: Arb<Decimal128> = Arb.choose(9 to arbFinite(), 1 to arbZero)

    @Test
    fun multiplyCommutes() = checkProp(arbNonNaN, arbNonNaN, arbRoundingMode) { x, y, mode ->
        val s1 = Decimal128Status()
        val r1 = multiply(x, y, context(mode), s1)
        val s2 = Decimal128Status()
        val r2 = multiply(y, x, context(mode), s2)
        assertTrue(repEq(r1, r2), "multiply($x, $y) [$mode]: $r1 vs $r2 when swapped")
        assertEquals(s1.raised(), s2.raised(), "multiply($x, $y) [$mode]: signals differ when swapped")
    }

    // No signals, except SUBNORMAL when x is subnormal: that flag is raised
    // for every subnormal result, also an exact one.
    @Test
    fun multiplyByOneIsIdentity() = checkProp(arbNonNaN, arbRoundingMode) { x, mode ->
        val s = Decimal128Status()
        val r = multiply(x, Decimal128.ONE, context(mode), s)
        assertTrue(repEq(r, x), "multiply($x{q=${x.exponent}}, 1) [$mode] = $r{q=${r.exponent}}")
        val allowed = if (r.isSubnormal) setOf(Signal.SUBNORMAL) else emptySet()
        assertTrue(
            s.raised().all { it in allowed },
            "multiply($x, 1) [$mode]: spurious signals ${s.raised()}",
        )
    }

    @Test
    fun multiplyByPowerOfTenMatchesScaleBn() =
        checkProp(arbFinite(), Arb.int(Decimal128.MIN_EXPONENT..Decimal128.MAX_EXPONENT), arbRoundingMode) { x, k, mode ->
            val powerOfTen = Decimal128.of(false, k, 0uL, 1uL)
            val sMul = Decimal128Status()
            val viaMultiply = multiply(x, powerOfTen, context(mode), sMul)
            val sScale = Decimal128Status()
            val viaScale = scaleB(x, k, context(mode), sScale)
            val boundary = setOf(Signal.OVERFLOW, Signal.UNDERFLOW, Signal.INEXACT, Signal.CLAMPED)
            if ((sMul.raised() + sScale.raised()).any { it in boundary }) return@checkProp
            assertTrue(
                valueEq(viaMultiply, viaScale),
                "multiply($x, 1E$k) [$mode] = $viaMultiply but scaleBn = $viaScale",
            )
        }

    @Test
    fun resultSignIsXorOfOperandSigns() = checkProp(arbFiniteOrZero, arbFiniteOrZero, arbRoundingMode) { x, y, mode ->
        val expected = x.isNegative != y.isNegative
        val product = multiply(x, y, context(mode), null)
        if (!product.isNaN) {
            assertEquals(expected, product.isNegative, "multiply($x, $y) [$mode] = $product: wrong sign")
        }
        val quotient = divide(x, y, context(mode), null)
        if (!quotient.isNaN) {
            assertEquals(expected, quotient.isNegative, "divide($x, $y) [$mode] = $quotient: wrong sign")
        }
    }

    @Test
    fun divideBySelfIsExactlyOne() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val s = Decimal128Status()
        val r = divide(x, x, context(mode), s)
        assertTrue(repEq(r, Decimal128.ONE), "divide($x, $x) [$mode] = $r{q=${r.exponent}}")
        assertFalse(s.isRaised(Signal.INEXACT), "divide($x, $x) [$mode]: spurious INEXACT")
    }

    @Test
    fun divideByOneIsIdentity() = checkProp(arbNonNaN, arbRoundingMode) { x, mode ->
        val r = divide(x, Decimal128.ONE, context(mode), null)
        assertTrue(repEq(r, x), "divide($x{q=${x.exponent}}, 1) [$mode] = $r{q=${r.exponent}}")
    }

    @Test
    fun multiplyThenDivideRoundTrips() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, y, mode ->
        val s = Decimal128Status()
        val product = multiply(x, y, context(mode), s)
        val back = divide(product, y, context(mode), s)
        if (s.isRaised(Signal.OVERFLOW) || s.isRaised(Signal.UNDERFLOW)) return@checkProp
        assertWithinUlps(roundTripUlps, x, back) { "divide(multiply($x, $y), $y) [$mode]" }
    }

    @Test
    fun doubleReciprocalRoundTrips() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val s = Decimal128Status()
        val inverse = divide(Decimal128.ONE, x, context(mode), s)
        val back = divide(Decimal128.ONE, inverse, context(mode), s)
        if (s.isRaised(Signal.OVERFLOW) || s.isRaised(Signal.UNDERFLOW)) return@checkProp
        assertWithinUlps(roundTripUlps, x, back) { "divide(1, divide(1, $x)) [$mode]" }
    }

    @Test
    fun fmaCommutesInTheProduct() = checkProp(arbNonNaN, arbNonNaN, arbNonNaN, arbRoundingMode) { x, y, z, mode ->
        val s1 = Decimal128Status()
        val r1 = fma(x, y, z, context(mode), s1)
        val s2 = Decimal128Status()
        val r2 = fma(y, x, z, context(mode), s2)
        assertTrue(repEq(r1, r2), "fma($x, $y, $z) [$mode]: $r1 vs $r2 when swapped")
        assertEquals(s1.raised(), s2.raised(), "fma($x, $y, $z) [$mode]: signals differ when swapped")
    }

    @Test
    fun fmaWithUnitFactorIsAdd() = checkProp(arbNonNaN, arbNonNaN, arbRoundingMode) { x, z, mode ->
        val s1 = Decimal128Status()
        val r1 = fma(x, Decimal128.ONE, z, context(mode), s1)
        val s2 = Decimal128Status()
        val r2 = add(x, z, context(mode), s2)
        assertTrue(repEq(r1, r2), "fma($x, 1, $z) [$mode] = $r1 but add = $r2")
        assertEquals(s1.raised(), s2.raised(), "fma($x, 1, $z) [$mode]: signals differ from add")
    }

    // Zero results are left out, because adding +0 can change the sign of a
    // zero.
    @Test
    fun fmaWithZeroAddendIsMultiply() = checkProp(arbFiniteOrZero, arbFiniteOrZero, arbRoundingMode) { x, y, mode ->
        val viaFma = fma(x, y, Decimal128.ZERO, context(mode), null)
        val viaMultiply = multiply(x, y, context(mode), null)
        if (viaFma.isZero || viaMultiply.isZero) return@checkProp
        assertTrue(valueEq(viaFma, viaMultiply), "fma($x, $y, 0) [$mode] = $viaFma but multiply = $viaMultiply")
    }

    // In a directed mode the chain rounds twice in the same direction, so fma
    // can't lie past it.
    @Test
    fun fmaStaysWithinOneUlpOfMulAdd() = checkProp(arbFinite(), arbFinite(), arbFinite(), arbRoundingMode) { x, y, z, mode ->
        val sMul = Decimal128Status()
        val product = multiply(x, y, context(mode), sMul)
        // Once the product overflows or underflows, the chain works from a
        // value far from the true product, and the two can't be compared.
        if (sMul.isRaised(Signal.OVERFLOW) || sMul.isRaised(Signal.UNDERFLOW)) return@checkProp
        val viaFma = fma(x, y, z, context(mode), null)
        val chain = add(product, z, context(mode), null)
        when (mode) {
            RoundingMode.TOWARD_POSITIVE -> assertTrue(
                valueLe(viaFma, chain),
                "fma($x, $y, $z) [$mode] = $viaFma above the chained $chain",
            )
            RoundingMode.TOWARD_NEGATIVE -> assertTrue(
                valueLe(chain, viaFma),
                "fma($x, $y, $z) [$mode] = $viaFma below the chained $chain",
            )
            else -> {}
        }
        // The two differ by the rounding of the product and one final
        // rounding each. When the add cancels, that is many units of the
        // small result, so the bound is measured against the larger of the
        // product and the addend. An infinity would subtract to NaN, so at
        // overflow we check that the two are neighbours, MAX_VALUE and
        // infinity.
        if (viaFma.isInfinite || chain.isInfinite) {
            assertTrue(
                ulpDistance(viaFma, chain, 1) <= 1,
                "fma($x, $y, $z) [$mode] = $viaFma vs chained $chain at the overflow boundary",
            )
        } else {
            val diff = subtract(viaFma, chain, context(RoundingMode.HALF_EVEN), null)
            // The sum can land a decade above both the product and the
            // addend, so it is in the reference too.
            assertSmallRelativeTo(3, diff, maxMagnitude(product, z, viaFma)) {
                "fma($x, $y, $z) [$mode] = $viaFma vs chained $chain"
            }
        }
    }

    // Only the five IEEE signals are compared. ROUNDED, CLAMPED and SUBNORMAL
    // may differ, because the chain stores the product as a Decimal128 and
    // fma doesn't.
    @Test
    fun fmaMatchesAddWhenProductIsExact() = checkProp(arbFiniteOrZero, arbFiniteOrZero, arbFiniteOrZero, arbRoundingMode) { x, y, z, mode ->
        val sChain = Decimal128Status()
        val product = multiply(x, y, context(mode), sChain)
        if (sChain.isRaised(Signal.INEXACT)) return@checkProp
        val r2 = add(product, z, context(mode), sChain)
        val s1 = Decimal128Status()
        val r1 = fma(x, y, z, context(mode), s1)
        // The value only, because fma takes its preferred exponent from the
        // exact product, and the chain from the stored one, whose exponent may
        // have changed to fit 34 digits.
        assertTrue(valueEq(r1, r2), "fma($x, $y, $z) [$mode] = $r1 but exact-product add = $r2")
        val ieee = setOf(
            Signal.INVALID_OPERATION, Signal.DIVISION_BY_ZERO,
            Signal.OVERFLOW, Signal.UNDERFLOW, Signal.INEXACT,
        )
        assertEquals(
            s1.raised() intersect ieee, sChain.raised() intersect ieee,
            "fma($x, $y, $z) [$mode]: IEEE signals differ from exact-product chain",
        )
    }
}
