package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.divide
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbNearCutoff
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.aroundLine
import io.github.gmulders.denary.props.support.assertMonotone
import io.github.gmulders.denary.props.support.assertMonotoneAcross
import io.github.gmulders.denary.props.support.assertSmallRelativeTo
import io.github.gmulders.denary.props.support.assertWithinUlps
import io.github.gmulders.denary.props.support.bothSigns
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.maxMagnitude
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.valueLe
import io.github.gmulders.denary.quantize.scaleB
import io.github.gmulders.denary.trig.acos
import io.github.gmulders.denary.trig.asin
import io.github.gmulders.denary.trig.atan
import io.github.gmulders.denary.trig.atan2
import io.github.gmulders.denary.trig.cos
import io.github.gmulders.denary.trig.sin
import io.github.gmulders.denary.trig.tan
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.of
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Laws for sin, cos, tan, asin, acos, atan and atan2. */
class TrigPropertyTest {

    // Some arguments lie near the values where sin switches from one method
    // to another, because mistakes are most likely there.
    private val arbTrigArg: Arb<Decimal128> = Arb.choose(1 to arbNearCutoff("sin"), 2 to arbFinite())

    // |x| < 1, for the inverse functions.
    private val arbUnit: Arb<Decimal128> = arbFinite(maxAdjExp = -1)

    @Test
    fun sinAndCosStayBounded() = checkProp(arbTrigArg, arbRoundingMode) { x, mode ->
        val s = sin(x, context(mode), null)
        val c = cos(x, context(mode), null)
        assertTrue(valueLe(s.abs(), Decimal128.ONE), "sin($x) [$mode] = $s escapes [-1, 1]")
        assertTrue(valueLe(c.abs(), Decimal128.ONE), "cos($x) [$mode] = $c escapes [-1, 1]")
    }

    @Test
    fun symmetryUnderNegation() = checkProp(arbTrigArg, arbRoundingMode) { x, mode ->
        // A directed mode rounds a negated result the other way, so sin, tan
        // and atan are checked in HALF_EVEN only.
        val even = context(RoundingMode.HALF_EVEN)
        assertTrue(
            repEq(sin(x.negate(), even, null), sin(x, even, null).negate()),
            "sin not odd at $x",
        )
        assertTrue(
            repEq(tan(x.negate(), even, null), tan(x, even, null).negate()),
            "tan not odd at $x",
        )
        assertTrue(
            repEq(atan(x.negate(), even, null), atan(x, even, null).negate()),
            "atan not odd at $x",
        )
        assertTrue(
            repEq(cos(x.negate(), context(mode), null), cos(x, context(mode), null)),
            "cos not even at $x [$mode]",
        )
    }

    @Test
    fun pythagoreanIdentity() = checkProp(arbTrigArg, arbRoundingMode) { x, mode ->
        val s = sin(x, context(mode), null)
        val c = cos(x, context(mode), null)
        val sum = add(
            multiply(s, s, context(mode), null),
            multiply(c, c, context(mode), null),
            context(mode), null,
        )
        val diff = subtract(sum, Decimal128.ONE, context(RoundingMode.HALF_EVEN), null)
        assertSmallRelativeTo(10, diff, Decimal128.ONE) { "sin($x)^2 + cos($x)^2 [$mode] = $sum" }
    }

    @Test
    fun tanIsTheRatio() = checkProp(arbTrigArg, arbRoundingMode) { x, mode ->
        val c = cos(x, context(mode), null)
        // Next to a pole of tan, the corpora do the checking.
        if (valueLe(c.abs(), TEN_POW_MINUS_10)) return@checkProp
        val lhs = tan(x, context(mode), null)
        val rhs = divide(sin(x, context(mode), null), c, context(mode), null)
        // tan, sin, cos and the divide each round once.
        val diff = subtract(lhs, rhs, context(RoundingMode.HALF_EVEN), null)
        assertSmallRelativeTo(16, diff, maxMagnitude(lhs, rhs)) { "tan($x) [$mode] = $lhs vs sin/cos = $rhs" }
    }

    @Test
    fun inverseRoundTripsOnTheUnitInterval() = checkProp(arbUnit, arbRoundingMode) { x, mode ->
        val viaAsin = sin(asin(x, context(mode), null), context(mode), null)
        assertWithinUlps(25, x, viaAsin) { "sin(asin($x)) [$mode]" }
        // acos(x) lies near π/2, so rounding it costs about 1E-33, and that
        // does not shrink with x. So this leg only runs for |x| >= 0.1.
        if (x.adjustedExponent >= -1) {
            val viaAcos = cos(acos(x, context(mode), null), context(mode), null)
            // Just below 0.1 that error would count as a hundred steps or more,
            // so it is measured against x instead.
            val diff = subtract(x, viaAcos, context(RoundingMode.HALF_EVEN), null)
            assertSmallRelativeTo(16, diff, x) { "cos(acos($x)) [$mode] = $viaAcos" }
        }
    }

    @Test
    fun tanAtanRoundTrips() = checkProp(arbFinite(maxAdjExp = 0), arbRoundingMode) { x, mode ->
        // Rounding atan(x) costs up to 1E-33, and tan multiplies that by
        // 1 + x^2 on the way back. At |x| = 6 that is already 37 steps in a
        // directed mode, so this leg stops there.
        if (x.abs().compareTo(SIX) <= 0) {
            val back = tan(atan(x, context(mode), null), context(mode), null)
            assertWithinUlps(60, x, back) { "tan(atan($x)) [$mode]" }
        }
        // atan shrinks the error of tan, so this leg only has to stay below
        // the pole at π/2.
        if (x.abs().compareTo(ONE_POINT_FIVE) < 0) {
            val back = atan(tan(x, context(mode), null), context(mode), null)
            assertWithinUlps(25, x, back) { "atan(tan($x)) [$mode]" }
        }
    }

    @Test
    fun asinPlusAcosIsHalfPi() = checkProp(arbUnit, arbRoundingMode) { x, mode ->
        val sum = add(asin(x, context(mode), null), acos(x, context(mode), null), context(mode), null)
        val diff = subtract(sum, piHalf, context(RoundingMode.HALF_EVEN), null)
        // asin, acos and the add each round once, and in a directed mode all
        // three can be off in the same direction.
        assertSmallRelativeTo(12, diff, piHalf) { "asin($x) + acos($x) [$mode] = $sum" }
    }

    @Test
    fun inverseSymmetryAndAcosOfOne() = checkProp(arbUnit) { x ->
        val even = context(RoundingMode.HALF_EVEN)
        assertTrue(repEq(asin(x.negate(), even, null), asin(x, even, null).negate()), "asin not odd at $x")
        val s = Decimal128Status()
        val r = acos(Decimal128.ONE, even, s)
        assertTrue(r.isZero && !r.isNegative, "acos(1) = $r, not +0")
        assertFalse(s.isRaised(Signal.INEXACT), "acos(1): spurious INEXACT")
    }

    // The bounds are π/2 and π rounded up, so that they hold in every mode.
    @Test
    fun inverseMonotonicityAndRanges() = checkProp(arbUnit, arbUnit, arbRoundingMode) { x, y, mode ->
        val (lo, hi) = if (valueLe(x, y)) x to y else y to x
        assertTrue(
            valueLe(asin(lo, context(mode), null), asin(hi, context(mode), null)),
            "asin not monotone [$mode] between $lo and $hi",
        )
        assertTrue(
            valueLe(acos(hi, context(mode), null), acos(lo, context(mode), null)),
            "acos not antitone [$mode] between $lo and $hi",
        )
        val a = asin(x, context(mode), null)
        assertTrue(valueLe(a.abs(), piHalfUp), "asin($x) [$mode] = $a out of range")
        val ac = acos(x, context(mode), null)
        assertTrue(
            valueLe(Decimal128.ZERO, ac) && valueLe(ac, piUp),
            "acos($x) [$mode] = $ac out of range",
        )
    }

    @Test
    fun atanMonotoneAndBounded() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, y, mode ->
        val (lo, hi) = if (valueLe(x, y)) x to y else y to x
        assertTrue(
            valueLe(atan(lo, context(mode), null), atan(hi, context(mode), null)),
            "atan not monotone [$mode] between $lo and $hi",
        )
        assertTrue(valueLe(atan(x, context(mode), null).abs(), piHalfUp), "atan($x) [$mode] out of range")
    }

    @Test
    fun atan2QuadrantLaws() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { y, x, mode ->
        val r = atan2(y, x, context(mode), null)
        if (r.isNaN) return@checkProp
        if (!r.isZero) {
            assertTrue(y.isNegative == r.isNegative, "atan2($y, $x) [$mode] = $r: wrong sign")
        }
        assertTrue(valueLe(r.abs(), piUp), "atan2($y, $x) [$mode] = $r beyond π")
        if (x.isNegative) {
            assertTrue(valueLe(piHalfDown, r.abs()), "atan2($y, $x) [$mode] = $r inside ±π/2 although x < 0")
        }
    }

    @Test
    fun atan2MatchesAtanOfTheRatio() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { y, xRaw, mode ->
        val x = xRaw.abs()
        if (x.isZero) return@checkProp
        val sDiv = Decimal128Status()
        val ratio = divide(y, x, context(mode), sDiv)
        if (sDiv.isRaised(Signal.OVERFLOW) || sDiv.isRaised(Signal.UNDERFLOW)) return@checkProp
        val lhs = atan2(y, x, context(mode), null)
        val rhs = atan(ratio, context(mode), null)
        assertWithinUlps(12, lhs, rhs) { "atan2($y, $x) [$mode] = $lhs vs atan(y/x) = $rhs" }
    }

    @Test
    fun atan2OddInY() = checkProp(arbFinite(), arbFinite()) { y, x ->
        val even = context(RoundingMode.HALF_EVEN)
        val r1 = atan2(y, x, even, null)
        val r2 = atan2(y.negate(), x, even, null).negate()
        assertTrue(repEq(r1, r2), "atan2($y, $x) = $r1 but mirrored = $r2")
    }

    private companion object {
        val piHalf: Decimal128 = acos(Decimal128.ZERO)
        val piHalfUp: Decimal128 = acos(Decimal128.ZERO, io.github.gmulders.denary.Decimal128Context(RoundingMode.TOWARD_POSITIVE))
        val piHalfDown: Decimal128 = acos(Decimal128.ZERO, io.github.gmulders.denary.Decimal128Context(RoundingMode.TOWARD_NEGATIVE))
        val piUp: Decimal128 = acos(Decimal128.NEGATIVE_ONE, io.github.gmulders.denary.Decimal128Context(RoundingMode.TOWARD_POSITIVE))
        val TEN_POW_MINUS_10: Decimal128 = Decimal128.parse("1E-10")
        val SIX: Decimal128 = Decimal128.parse("6")
        val ONE_POINT_FIVE: Decimal128 = Decimal128.parse("1.5")
    }

    // These are the values where each function switches from one method to
    // another.
    @Test
    fun monotoneAcrossSwitchPoints() {
        assertMonotoneAcross("sin", ::sin, rising = true, *bothSigns("1E-17", "1E-12", "0.1"))
        assertMonotoneAcross("tan", ::tan, rising = true, *bothSigns("1E-17", "1E-12", "0.1"))
        assertMonotoneAcross("cos", ::cos, rising = false, "1E-17", "1E-10", "0.1")
        assertMonotoneAcross("cos", ::cos, rising = true, "-1E-17", "-1E-10", "-0.1")
        assertMonotoneAcross("atan", ::atan, rising = true, *bothSigns("1E-17", "1E-12", "0.1", "1", "1E+37"))
        // 0.7071... is the square root of one half. Above it x / sqrt(1 - x^2)
        // is more than 1, and asin hands atan its reciprocal.
        assertMonotoneAcross(
            "asin", ::asin, rising = true,
            *bothSigns("1E-17", "1E-12", "0.1", "0.7071067811865475244008443621048490", "0.999999999"),
        )
        assertMonotoneAcross("acos", ::acos, rising = false, *bothSigns("1E-35", "0.1"), "0.999999999")
    }

    @Test
    fun atan2MonotoneAcrossSwitchPoints() = checkProp(
        arbFinite(minAdjExp = -3000, maxAdjExp = 3000),
        // The powers of ten of y/x where atan2 switches. Some of them count
        // for one sign of x only, but atan2 is monotone at all of them.
        Arb.of(-36, -35, -6, 37),
        Arb.boolean(),
        arbRoundingMode,
    ) { x, power, yNegative, mode ->
        // With the digits of x, y/x is exactly that power of ten.
        val line = scaleB(x.abs(), power).let { if (yNegative) it.negate() else it }
        assertMonotone("atan2(y, $x)", mode, rising = !x.isNegative, aroundLine(line)) {
            atan2(it, x, context(mode), null)
        }
    }
}
