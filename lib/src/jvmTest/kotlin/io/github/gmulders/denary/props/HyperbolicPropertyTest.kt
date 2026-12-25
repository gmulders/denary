package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.divide
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.exp.exp
import io.github.gmulders.denary.log.ln
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.assertMonotoneAcross
import io.github.gmulders.denary.props.support.assertSmallRelativeTo
import io.github.gmulders.denary.props.support.assertWithinUlps
import io.github.gmulders.denary.props.support.bothSigns
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.maxMagnitude
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.valueLe
import io.github.gmulders.denary.trig.acosh
import io.github.gmulders.denary.trig.asinh
import io.github.gmulders.denary.trig.atanh
import io.github.gmulders.denary.trig.cosh
import io.github.gmulders.denary.trig.sinh
import io.github.gmulders.denary.trig.tanh
import io.kotest.property.arbitrary.filter
import io.kotest.property.arbitrary.map
import kotlin.test.Test
import kotlin.test.assertTrue

/** Laws for sinh, cosh, tanh, asinh, acosh and atanh. */
class HyperbolicPropertyTest {

    @Test
    fun symmetryUnderNegation() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        // A directed mode rounds a negated result the other way, so the odd
        // functions are checked in HALF_EVEN only.
        val even = context(RoundingMode.HALF_EVEN)
        for ((name, f) in listOf<Pair<String, (Decimal128) -> Decimal128>>(
            "sinh" to { v -> sinh(v, even, null) },
            "tanh" to { v -> tanh(v, even, null) },
            "asinh" to { v -> asinh(v, even, null) },
            "atanh" to { v -> atanh(v, even, null) },
        )) {
            val r = f(x)
            // Outside the domain both sides are NaN, but negate flips the sign
            // of a NaN too, so they wouldn't compare equal.
            if (r.isNaN) continue
            assertTrue(repEq(f(x.negate()), r.negate()), "$name not odd at $x")
        }
        assertTrue(repEq(cosh(x.negate(), context(mode), null), cosh(x, context(mode), null)), "cosh not even at $x [$mode]")
    }

    @Test
    fun bounds() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val c = cosh(x, context(mode), null)
        assertTrue(valueLe(Decimal128.ONE, c), "cosh($x) [$mode] = $c below 1")
        val s = sinh(x, context(mode), null)
        // Above |x| = 39, cosh and |sinh| differ by less than one unit in the
        // last digit, so a directed mode can round them past each other.
        if (c.isFinite && s.isFinite && valueLe(x.abs(), THIRTY_NINE)) {
            assertTrue(valueLe(s.abs(), c), "cosh($x) [$mode] below |sinh|")
        }
        assertTrue(valueLe(tanh(x, context(mode), null).abs(), Decimal128.ONE), "tanh($x) [$mode] escapes [-1, 1]")
        val ac = acosh(x, context(mode), null)
        if (!ac.isNaN) {
            assertTrue(valueLe(Decimal128.ZERO, ac), "acosh($x) [$mode] = $ac negative")
        }
    }

    @Test
    fun monotonicity() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, y, mode ->
        val (lo, hi) = if (valueLe(x, y)) x to y else y to x
        assertTrue(valueLe(sinh(lo, context(mode), null), sinh(hi, context(mode), null)), "sinh not monotone [$mode]: $lo, $hi")
        assertTrue(valueLe(tanh(lo, context(mode), null), tanh(hi, context(mode), null)), "tanh not monotone [$mode]: $lo, $hi")
        assertTrue(valueLe(asinh(lo, context(mode), null), asinh(hi, context(mode), null)), "asinh not monotone [$mode]: $lo, $hi")
        val (aLo, aHi) = lo.abs() to hi.abs()
        val (mLo, mHi) = if (valueLe(aLo, aHi)) aLo to aHi else aHi to aLo
        assertTrue(valueLe(cosh(mLo, context(mode), null), cosh(mHi, context(mode), null)), "cosh not monotone [$mode]: $mLo, $mHi")
        val hLo = acosh(mLo, context(mode), null)
        val hHi = acosh(mHi, context(mode), null)
        if (!hLo.isNaN && !hHi.isNaN) {
            assertTrue(valueLe(hLo, hHi), "acosh not monotone [$mode]: $mLo, $mHi")
        }
    }

    @Test
    fun atanhIsMonotone() =
        checkProp(arbFinite(maxAdjExp = -1), arbFinite(maxAdjExp = -1), arbRoundingMode) { x, y, mode ->
            val (lo, hi) = if (valueLe(x, y)) x to y else y to x
            assertTrue(
                valueLe(atanh(lo, context(mode), null), atanh(hi, context(mode), null)),
                "atanh not monotone [$mode]: $lo, $hi",
            )
        }

    @Test
    fun hyperbolicPythagoreanIdentity() = checkProp(arbFinite(maxAdjExp = 1).filter { valueLe(it.abs(), TWENTY) }, arbRoundingMode) { x, mode ->
        val c = cosh(x, context(mode), null)
        val s = sinh(x, context(mode), null)
        val c2 = multiply(c, c, context(mode), null)
        val s2 = multiply(s, s, context(mode), null)
        val diff = subtract(subtract(c2, s2, context(mode), null), Decimal128.ONE, context(RoundingMode.HALF_EVEN), null)
        // The rounding errors come from the squares, so they are measured
        // against cosh(x)^2. In a directed mode, cosh and sinh can each be off
        // by almost one unit in the last digit, in opposite directions.
        // Squaring turns that into up to 2 sqrt(10), about 6.3, units of the
        // square. With one more unit for each multiply and one for the
        // subtraction, the result can be about 15.6 units off, even when every
        // step is correctly rounded.
        assertSmallRelativeTo(16, diff, c2) { "cosh($x)^2 - sinh($x)^2 [$mode]" }
    }

    // For a negative x, sinh and cosh nearly cancel, and their rounding errors
    // would be large next to the small sum. So x stays positive.
    @Test
    fun sinhPlusCoshIsExp() = checkProp(
        arbFinite(maxAdjExp = 1).map { it.abs() }.filter { valueLe(it, FORTY_NINE) },
        arbRoundingMode,
    ) { x, mode ->
        val sum = add(sinh(x, context(mode), null), cosh(x, context(mode), null), context(mode), null)
        val viaExp = exp(x, context(mode), null)
        assertWithinUlps(25, viaExp, sum) { "sinh($x) + cosh($x) [$mode] vs exp" }
    }

    @Test
    fun tanhIsTheRatio() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        // Near the point where exp overflows, a directed mode can round sinh
        // to MAX_VALUE and cosh to infinity, so x stays well below it.
        if (!valueLe(x.abs(), FOUR_THOUSAND)) return@checkProp
        val lhs = tanh(x, context(mode), null)
        val rhs = divide(sinh(x, context(mode), null), cosh(x, context(mode), null), context(mode), null)
        if (!rhs.isFinite) return@checkProp
        // tanh, sinh, cosh and the divide each round once, and one unit of
        // sinh or cosh can be worth up to ten units of the ratio.
        val diff = subtract(lhs, rhs, context(RoundingMode.HALF_EVEN), null)
        assertSmallRelativeTo(24, diff, maxMagnitude(lhs, rhs)) { "tanh($x) [$mode] = $lhs vs ratio = $rhs" }
    }

    // tanh is flat far from 0 and cosh is flat near 0, so rounding them to 34
    // digits loses part of x. That is why those two round trips run in a
    // narrower band.
    @Test
    fun inverseRoundTrips() = checkProp(arbFinite(minAdjExp = -40, maxAdjExp = 2), arbRoundingMode) { x, mode ->
        if (valueLe(x.abs(), HUNDRED)) {
            val back = asinh(sinh(x, context(mode), null), context(mode), null)
            assertWithinUlps(25, x, back) { "asinh(sinh($x)) [$mode]" }
        }
        if (valueLe(x.abs(), TWO)) {
            val back = atanh(tanh(x, context(mode), null), context(mode), null)
            assertWithinUlps(25, x, back) { "atanh(tanh($x)) [$mode]" }
        }
        val absX = x.abs()
        if (absX.compareTo(Decimal128.ONE) >= 0 && valueLe(absX, HUNDRED)) {
            val back = acosh(cosh(x, context(mode), null), context(mode), null)
            assertWithinUlps(25, absX, back) { "acosh(cosh($x)) [$mode]" }
        }
    }

    @Test
    fun atanhViaLn() = checkProp(
        arbFinite(minAdjExp = -2, maxAdjExp = -1).filter { valueLe(it.abs(), NINE_TENTHS) },
        arbRoundingMode,
    ) { x, mode ->
        val lhs = atanh(x, context(mode), null)
        val ratio = divide(
            add(Decimal128.ONE, x, context(mode), null),
            subtract(Decimal128.ONE, x, context(mode), null),
            context(mode), null,
        )
        val rhs = multiply(HALF, ln(ratio, context(mode), null), context(mode), null)
        val diff = subtract(lhs, rhs, context(RoundingMode.HALF_EVEN), null)
        // Rounding 1 + x and 1 - x adds an error of a few 1E-34 to the
        // logarithm, whatever x is, so the error is measured against 1.
        assertSmallRelativeTo(6, diff, Decimal128.ONE) { "atanh($x) [$mode] = $lhs vs ln form = $rhs" }
    }

    private companion object {
        val TWO: Decimal128 = Decimal128.parse("2")
        val HALF: Decimal128 = Decimal128.parse("0.5")
        val TWENTY: Decimal128 = Decimal128.parse("20")
        val THIRTY_NINE: Decimal128 = Decimal128.parse("39")
        val FORTY_NINE: Decimal128 = Decimal128.parse("49")
        val FOUR_THOUSAND: Decimal128 = Decimal128.parse("4000")
        val HUNDRED: Decimal128 = Decimal128.parse("100")
        val NINE_TENTHS: Decimal128 = Decimal128.parse("0.9")
    }

    // These are the values where each function switches from one method to
    // another.
    @Test
    fun monotoneAcrossSwitchPoints() {
        assertMonotoneAcross("sinh", ::sinh, rising = true, *bothSigns("1E-17", "1E-10", "10"))
        assertMonotoneAcross("cosh", ::cosh, rising = true, "1E-17", "1E-10", "10")
        assertMonotoneAcross("cosh", ::cosh, rising = false, "-1E-17", "-1E-10", "-10")
        assertMonotoneAcross("tanh", ::tanh, rising = true, *bothSigns("1E-17", "1E-10", "10", "100"))
        assertMonotoneAcross("asinh", ::asinh, rising = true, *bothSigns("1E-17", "1E-12", "0.1", "1E+18"))
        assertMonotoneAcross("acosh", ::acosh, rising = true, "1.000000001", "1.1", "10", "1E+18")
        assertMonotoneAcross("atanh", ::atanh, rising = true, *bothSigns("1E-17", "1E-12", "0.1"))
    }
}
