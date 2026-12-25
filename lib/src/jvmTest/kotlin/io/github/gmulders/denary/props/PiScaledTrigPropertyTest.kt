package io.github.gmulders.denary.props

import io.github.gmulders.denary.quantize.roundToIntegral
import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.divide
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.aroundLine
import io.github.gmulders.denary.props.support.assertMonotone
import io.github.gmulders.denary.props.support.assertMonotoneAcross
import io.github.gmulders.denary.props.support.assertSmallRelativeTo
import io.github.gmulders.denary.props.support.assertWithinUlps
import io.github.gmulders.denary.props.support.bothSigns
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.cohortVariants
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.maxMagnitude
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.valueEq
import io.github.gmulders.denary.props.support.valueLe
import io.github.gmulders.denary.quantize.scaleB
import io.github.gmulders.denary.trig.acos
import io.github.gmulders.denary.trig.acosPi
import io.github.gmulders.denary.trig.asinPi
import io.github.gmulders.denary.trig.atan2
import io.github.gmulders.denary.trig.atan2Pi
import io.github.gmulders.denary.trig.atanPi
import io.github.gmulders.denary.trig.cosPi
import io.github.gmulders.denary.trig.sin
import io.github.gmulders.denary.trig.sinPi
import io.github.gmulders.denary.trig.tanPi
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.next
import io.kotest.property.arbitrary.of
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Laws for sinPi, cosPi, tanPi, asinPi, acosPi, atanPi and atan2Pi. */
class PiScaledTrigPropertyTest {

    // Whole numbers, written with any number of trailing zeros, because the
    // functions must recognize a whole number however it is written.
    private val arbInteger: Arb<Decimal128> = arbitrary { rs ->
        val n = Arb.long(-1_000_000_000_000L..1_000_000_000_000L).next(rs)
        val variants = cohortVariants(Decimal128.fromLong(n))
        variants[rs.random.nextInt(variants.size)]
    }

    private val arbUnit: Arb<Decimal128> = arbFinite(maxAdjExp = -1)

    @Test
    fun exactSpecialPoints() = checkProp(arbInteger, arbRoundingMode) { n, mode ->
        val s = Decimal128Status()
        val atInteger = sinPi(n, context(mode), s)
        assertTrue(atInteger.isZero, "sinPi(${n}{q=${n.exponent}}) [$mode] = $atInteger, not zero")
        if (!n.isZero) {
            assertEquals(n.isNegative, atInteger.isNegative, "sinPi($n) [$mode]: wrong zero sign")
        }
        assertFalse(s.isRaised(Signal.INEXACT), "sinPi($n) [$mode]: spurious INEXACT")

        val nEven = isEvenInteger(n)
        val cosAtInteger = cosPi(n, context(mode), null)
        assertTrue(
            valueEq(cosAtInteger, if (nEven) Decimal128.ONE else Decimal128.NEGATIVE_ONE),
            "cosPi($n) [$mode] = $cosAtInteger",
        )

        val half = add(n, HALF, context(RoundingMode.HALF_EVEN), null)
        val cosAtHalf = cosPi(half, context(mode), null)
        assertTrue(cosAtHalf.isZero && !cosAtHalf.isNegative, "cosPi($half) [$mode] = $cosAtHalf, not +0")

        // Section 9.2.1 asks for an infinity with DIVISION_BY_ZERO at a pole
        // of tanPi, with the sign of sinPi there.
        val sTan = Decimal128Status()
        val tanAtHalf = tanPi(half, context(mode), sTan)
        assertTrue(tanAtHalf.isInfinite, "tanPi($half) [$mode] = $tanAtHalf, not an infinity")
        assertEquals(!nEven, tanAtHalf.isNegative, "tanPi($half) [$mode] = $tanAtHalf, wrong sign")
        assertTrue(sTan.isRaised(Signal.DIVISION_BY_ZERO), "tanPi($half) [$mode]: DIVISION_BY_ZERO missing")

        val sinAtHalf = sinPi(half, context(mode), null)
        assertTrue(
            valueEq(sinAtHalf, if (nEven) Decimal128.ONE else Decimal128.NEGATIVE_ONE),
            "sinPi($half) [$mode] = $sinAtHalf",
        )

        val tanUp = tanPi(add(n, QUARTER, context(RoundingMode.HALF_EVEN), null), context(mode), null)
        assertTrue(valueEq(tanUp, Decimal128.ONE), "tanPi(n + 0.25) [$mode] = $tanUp at n=$n")
        val tanDown = tanPi(subtract(n, QUARTER, context(RoundingMode.HALF_EVEN), null), context(mode), null)
        assertTrue(valueEq(tanDown, Decimal128.NEGATIVE_ONE), "tanPi(n - 0.25) [$mode] = $tanDown at n=$n")
    }

    @Test
    fun periodicity() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val sAdd = Decimal128Status()
        val shifted = add(x, TWO, context(RoundingMode.HALF_EVEN), sAdd)
        if (sAdd.isRaised(Signal.INEXACT)) return@checkProp
        for ((name, f) in listOf<Pair<String, (Decimal128) -> Decimal128>>(
            "sinPi" to { v -> sinPi(v, context(mode), null) },
            "cosPi" to { v -> cosPi(v, context(mode), null) },
            "tanPi" to { v -> tanPi(v, context(mode), null) },
        )) {
            val r1 = f(shifted)
            val r2 = f(x)
            // Zeros compare by value, because the exact zeros at integers
            // carry the sign of the argument, so sinPi(-1) is -0 while
            // sinPi(1) is +0. The infinities at the poles of tanPi do repeat,
            // because they take the sign of sinPi there.
            val same = when {
                r1.isZero && r2.isZero -> true
                else -> repEq(r1, r2)
            }
            assertTrue(same, "$name not 2-periodic at $x [$mode]: $r1 vs $r2")
        }
    }

    @Test
    fun symmetryUnderNegation() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        // A directed mode rounds a negated result the other way, so the odd
        // functions are checked in HALF_EVEN only.
        val even = context(RoundingMode.HALF_EVEN)
        for ((name, f) in listOf<Pair<String, (Decimal128) -> Decimal128>>(
            "sinPi" to { v -> sinPi(v, even, null) },
            "tanPi" to { v -> tanPi(v, even, null) },
            "atanPi" to { v -> atanPi(v, even, null) },
        )) {
            assertTrue(repEq(f(x.negate()), f(x).negate()), "$name not odd at $x")
        }
        assertTrue(repEq(cosPi(x.negate(), context(mode), null), cosPi(x, context(mode), null)), "cosPi not even at $x [$mode]")
    }

    @Test
    fun asinPiIsOdd() = checkProp(arbUnit) { x ->
        val even = context(RoundingMode.HALF_EVEN)
        assertTrue(repEq(asinPi(x.negate(), even, null), asinPi(x, even, null).negate()), "asinPi not odd at $x")
    }

    @Test
    fun sinPiMatchesSinOfPiX() = checkProp(arbFinite(minAdjExp = -34, maxAdjExp = 1), arbRoundingMode) { x, mode ->
        val lhs = sinPi(x, context(mode), null)
        val product = multiply(pi, x, context(mode), null)
        val rhs = sin(product, context(mode), null)
        val diff = subtract(lhs, rhs, context(RoundingMode.HALF_EVEN), null)
        // π and the product π x are both rounded, and those errors grow with
        // x. Near a whole x the result is tiny while those errors are not, so
        // they are measured against π x, or against 1 when that is larger.
        assertSmallRelativeTo(6, diff, maxMagnitude(product, Decimal128.ONE)) {
            "sinPi($x) [$mode] = $lhs vs sin(π x) = $rhs"
        }
    }

    @Test
    fun asinPiPlusAcosPiIsHalf() = checkProp(arbUnit, arbRoundingMode) { x, mode ->
        val sum = add(asinPi(x, context(mode), null), acosPi(x, context(mode), null), context(mode), null)
        val diff = subtract(sum, HALF, context(RoundingMode.HALF_EVEN), null)
        assertSmallRelativeTo(6, diff, HALF) { "asinPi($x) + acosPi($x) [$mode] = $sum" }
    }

    @Test
    fun tanPiIsTheRatio() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val c = cosPi(x, context(mode), null)
        if (c.isNaN || valueLe(c.abs(), TEN_POW_MINUS_10)) return@checkProp
        val lhs = tanPi(x, context(mode), null)
        if (lhs.isNaN) return@checkProp
        val rhs = divide(sinPi(x, context(mode), null), c, context(mode), null)
        val diff = subtract(lhs, rhs, context(RoundingMode.HALF_EVEN), null)
        // tanPi, sinPi, cosPi and the divide each round once.
        assertSmallRelativeTo(16, diff, maxMagnitude(lhs, rhs)) { "tanPi($x) [$mode] = $lhs vs ratio = $rhs" }
    }

    @Test
    fun atan2PiMatchesTheRadiansFamily() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { y, x, mode ->
        val lhs = atan2Pi(y, x, context(mode), null)
        val sDiv = Decimal128Status()
        val rhs = divide(atan2(y, x, context(mode), null), pi, context(mode), sDiv)
        if (sDiv.isRaised(Signal.UNDERFLOW)) return@checkProp
        assertWithinUlps(12, lhs, rhs) { "atan2Pi($y, $x) [$mode] = $lhs vs atan2/π = $rhs" }
    }

    @Test
    fun sinPiAndCosPiStayBounded() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val s = sinPi(x, context(mode), null)
        val c = cosPi(x, context(mode), null)
        assertTrue(valueLe(s.abs(), Decimal128.ONE), "sinPi($x) [$mode] = $s exceeds 1")
        assertTrue(valueLe(c.abs(), Decimal128.ONE), "cosPi($x) [$mode] = $c exceeds 1")
    }

    // sinPi peaks at the half-integers and cosPi at the whole numbers. The
    // bound is easiest to break right next to a peak, where random arguments
    // almost never land, so these lie 1E-k away from one.
    @Test
    fun sinPiAndCosPiStayBoundedNextToTheirPeaks() = checkProp(
        Arb.int(1..34), Arb.int(0..3), Arb.boolean(), arbRoundingMode,
    ) { k, whole, below, mode ->
        val delta = Decimal128.parse(if (below) "-1E-$k" else "1E-$k")
        val halfInteger = add(Decimal128.parse("$whole.5"), delta, context(RoundingMode.HALF_EVEN), null)
        val integer = add(Decimal128.fromInt(whole), delta, context(RoundingMode.HALF_EVEN), null)
        val s = sinPi(halfInteger, context(mode), null)
        val c = cosPi(integer, context(mode), null)
        assertTrue(valueLe(s.abs(), Decimal128.ONE), "sinPi($halfInteger) [$mode] = $s exceeds 1")
        assertTrue(valueLe(c.abs(), Decimal128.ONE), "cosPi($integer) [$mode] = $c exceeds 1")
    }

    // The limits 0.5 and 1 are exact, so they hold in every rounding mode.
    @Test
    fun ranges() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, y, mode ->
        val unit = if (x.adjustedExponent < 0) x else divide(Decimal128.ONE, x, context(mode), null)
        val asin = asinPi(unit, context(mode), null)
        if (!asin.isNaN) {
            assertTrue(valueLe(asin.abs(), HALF), "asinPi($unit) [$mode] = $asin out of range")
        }
        val acos = acosPi(unit, context(mode), null)
        if (!acos.isNaN) {
            assertTrue(
                valueLe(Decimal128.ZERO, acos) && valueLe(acos, Decimal128.ONE),
                "acosPi($unit) [$mode] = $acos out of range",
            )
        }
        assertTrue(valueLe(atanPi(x, context(mode), null).abs(), HALF), "atanPi($x) [$mode] out of range")
        val a2 = atan2Pi(y, x, context(mode), null)
        if (!a2.isNaN) {
            assertTrue(valueLe(a2.abs(), Decimal128.ONE), "atan2Pi($y, $x) [$mode] = $a2 out of range")
        }
    }

    // These are the values where each function switches from one method to
    // another.
    @Test
    fun monotoneAcrossSwitchPoints() {
        assertMonotoneAcross("sinPi", ::sinPi, rising = true, *bothSigns("1E-38", "1E-12"))
        // Within 1E-18 of its peak at one half, sinPi rounds as a value just
        // below 1.
        assertMonotoneAcross("sinPi", ::sinPi, rising = true, "0.499999999999999999")
        assertMonotoneAcross("sinPi", ::sinPi, rising = false, "0.500000000000000001")
        assertMonotoneAcross("cosPi", ::cosPi, rising = false, "1E-18")
        assertMonotoneAcross("cosPi", ::cosPi, rising = true, "-1E-18")
        assertMonotoneAcross("tanPi", ::tanPi, rising = true, *bothSigns("1E-38", "1E-12", "0.25"))
        // 0.7071... is the square root of one half, see the same test for asin.
        assertMonotoneAcross(
            "asinPi", ::asinPi, rising = true,
            *bothSigns("1E-12", "0.1", "0.7071067811865475244008443621048490", "0.999999999"),
        )
        assertMonotoneAcross("acosPi", ::acosPi, rising = false, *bothSigns("1E-34", "0.1"), "0.999999999")
        assertMonotoneAcross("atanPi", ::atanPi, rising = true, *bothSigns("1E-12", "0.1", "1", "1E+37"))
    }

    @Test
    fun atan2PiMonotoneAcrossSwitchPoints() = checkProp(
        arbFinite(minAdjExp = -3000, maxAdjExp = 3000),
        // The powers of ten of y/x where atan2Pi switches. Some of them count
        // for one sign of x only, but atan2Pi is monotone at all of them.
        Arb.of(-34, -6, 35),
        Arb.boolean(),
        arbRoundingMode,
    ) { x, power, yNegative, mode ->
        // With the digits of x, y/x is exactly that power of ten.
        val line = scaleB(x.abs(), power).let { if (yNegative) it.negate() else it }
        assertMonotone("atan2Pi(y, $x)", mode, rising = !x.isNegative, aroundLine(line)) {
            atan2Pi(it, x, context(mode), null)
        }
    }

    private fun isEvenInteger(n: Decimal128): Boolean {
        if (n.isZero) return true
        // n is a whole number, so n/2 is exact, and n is even when that
        // half is whole too.
        val half = multiply(n, Decimal128.parse("0.5"))
        return valueEq(half, roundToIntegral(half, RoundingMode.TOWARD_ZERO))
    }

    private companion object {
        val TWO: Decimal128 = Decimal128.parse("2")
        val HALF: Decimal128 = Decimal128.parse("0.5")
        val QUARTER: Decimal128 = Decimal128.parse("0.25")
        val TEN_POW_MINUS_10: Decimal128 = Decimal128.parse("1E-10")
        val pi: Decimal128 = acos(Decimal128.NEGATIVE_ONE)
    }
}
