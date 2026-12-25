package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.arithmetic.ScaledProduct
import io.github.gmulders.denary.arithmetic.dot
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.arithmetic.scaledProd
import io.github.gmulders.denary.arithmetic.scaledProdDiff
import io.github.gmulders.denary.arithmetic.scaledProdSum
import io.github.gmulders.denary.arithmetic.sum
import io.github.gmulders.denary.arithmetic.sumAbs
import io.github.gmulders.denary.arithmetic.sumSquare
import io.github.gmulders.denary.arithmetic.toDecimal128
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.javaMode
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.valueEq
import io.kotest.property.Arb
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Laws for sum, dot, sumSquare, sumAbs and the scaled products.
 *
 * The oracle is java.math.BigDecimal, which adds and multiplies exactly and
 * rounds once. It has no exponent limits, so the comparisons against it stay
 * in the middle of the range, and the properties without it cover the ends.
 */
class ReductionPropertyTest {

    private val arbMiddle: Arb<Decimal128> = arbFinite(minAdjExp = -60, maxAdjExp = 60)
    private val arbMiddleList: Arb<List<Decimal128>> = Arb.list(arbMiddle, 0..10)
    private val arbAnyList: Arb<List<Decimal128>> = Arb.list(arbFinite(), 0..10)
    private val arbMiddlePairs: Arb<List<Pair<Decimal128, Decimal128>>> =
        Arb.list(arbMiddle, 0..16).map { all -> all.chunked(2).filter { it.size == 2 }.map { it[0] to it[1] } }

    private fun big(x: Decimal128) = BigDecimal(x.toString())

    private fun value(p: ScaledProduct) = big(p.product).scaleByPowerOfTen(Math.toIntExact(p.scale))

    // One unit of the 34th digit of x.
    private fun unit(x: BigDecimal) = BigDecimal.ONE.scaleByPowerOfTen(x.precision() - x.scale() - 34)

    // The smaller unit counts, so that 9.99...9 and 10.0...0 pass and two
    // values ten small units apart do not.
    private fun atMostOneUnitApart(a: BigDecimal, b: BigDecimal) = (a - b).abs() <= unit(a).min(unit(b))

    private fun assertRoundsFrom(exact: BigDecimal, actual: Decimal128, status: Decimal128Status, mode: RoundingMode, what: String) {
        val rounded = exact.round(MathContext(34, javaMode(mode)))
        assertTrue(valueEq(Decimal128.parse(rounded.toString()), actual), "$what [$mode] = $actual, exact sum rounds to $rounded")
        assertEquals(rounded.compareTo(exact) != 0, status.isRaised(Signal.INEXACT), "$what [$mode]: INEXACT")
    }

    @Test
    fun theSumsAreTheExactSumRoundedOnce() = checkProp(arbMiddleList, arbRoundingMode) { values, mode ->
        val s = Decimal128Status()
        assertRoundsFrom(values.fold(BigDecimal.ZERO) { acc, x -> acc + big(x) }, sum(values, context(mode), s), s, mode, "sum($values)")
        val sAbs = Decimal128Status()
        assertRoundsFrom(values.fold(BigDecimal.ZERO) { acc, x -> acc + big(x).abs() }, sumAbs(values, context(mode), sAbs), sAbs, mode, "sumAbs($values)")
        val sSquare = Decimal128Status()
        assertRoundsFrom(values.fold(BigDecimal.ZERO) { acc, x -> acc + big(x) * big(x) }, sumSquare(values, context(mode), sSquare), sSquare, mode, "sumSquare($values)")
    }

    @Test
    fun dotIsTheExactSumOfProductsRoundedOnce() = checkProp(arbMiddlePairs, arbRoundingMode) { pairs, mode ->
        val p = pairs.map { it.first }
        val q = pairs.map { it.second }
        val s = Decimal128Status()
        assertRoundsFrom(pairs.fold(BigDecimal.ZERO) { acc, (x, y) -> acc + big(x) * big(y) }, dot(p, q, context(mode), s), s, mode, "dot($p, $q)")
    }

    @Test
    fun theOrderOfTheValuesDoesNotMatter() = checkProp(arbAnyList, arbRoundingMode) { values, mode ->
        val other = values.reversed()
        for ((name, f) in listOf("sum" to ::sum, "sumAbs" to ::sumAbs, "sumSquare" to ::sumSquare)) {
            val s1 = Decimal128Status()
            val s2 = Decimal128Status()
            val r1 = f(values, context(mode), s1)
            val r2 = f(other, context(mode), s2)
            assertTrue(repEq(r1, r2), "$name($values) [$mode] = $r1, reversed $r2")
            assertEquals(s1.raised(), s2.raised(), "$name($values) [$mode]: signals")
        }
        val p1 = scaledProd(values, context(mode), null)
        val p2 = scaledProd(other, context(mode), null)
        // Next to a rounding boundary the 76 digits that a scaled product
        // keeps depend on the order, and then the last digit may differ.
        if (isNextToABoundary(values.fold(BigDecimal.ONE) { acc, x -> acc * big(x) })) {
            assertTrue(atMostOneUnitApart(value(p1), value(p2)), "scaledProd($values) [$mode] = $p1, reversed $p2")
        } else {
            assertTrue(repEq(p1.product, p2.product) && p1.scale == p2.scale, "scaledProd($values) [$mode] = $p1, reversed $p2")
        }
    }

    @Test
    fun theSumsAgreeWithEachOther() = checkProp(arbAnyList, arbRoundingMode) { values, mode ->
        val s1 = Decimal128Status()
        val s2 = Decimal128Status()
        val square = sumSquare(values, context(mode), s1)
        val viaDot = dot(values, values, context(mode), s2)
        assertTrue(repEq(square, viaDot), "sumSquare($values) [$mode] = $square, dot gives $viaDot")
        assertEquals(s1.raised(), s2.raised(), "sumSquare($values) [$mode]: signals")

        val s3 = Decimal128Status()
        val s4 = Decimal128Status()
        val abs = sumAbs(values, context(mode), s3)
        val viaSum = sum(values.map { it.abs() }, context(mode), s4)
        assertTrue(repEq(abs, viaSum), "sumAbs($values) [$mode] = $abs, sum gives $viaSum")
        assertEquals(s3.raised(), s4.raised(), "sumAbs($values) [$mode]: signals")
    }

    private fun assertScaledRoundsFrom(exact: BigDecimal, product: Decimal128, scale: Long, status: Decimal128Status, mode: RoundingMode, what: String) {
        if (exact.signum() == 0) {
            assertTrue(product.isZero && scale == 0L, "$what [$mode] = $product, $scale for a zero product")
            return
        }
        val rounded = exact.round(MathContext(34, javaMode(mode)))
        val actual = value(ScaledProduct(product, scale))
        val magnitude = big(product).abs()
        assertTrue(magnitude >= BigDecimal.ONE && magnitude < BigDecimal.TEN, "$what [$mode]: product part $product is not in [1, 10)")
        if (isNextToABoundary(exact)) {
            assertTrue(atMostOneUnitApart(rounded, actual), "$what [$mode] = $product * 10^$scale, more than one unit from $rounded")
            // A directed mode stays on its own side of the product.
            val onItsSide = when (mode) {
                RoundingMode.TOWARD_POSITIVE -> actual >= exact
                RoundingMode.TOWARD_NEGATIVE -> actual <= exact
                RoundingMode.TOWARD_ZERO -> actual.abs() <= exact.abs()
                else -> true
            }
            assertTrue(onItsSide, "$what [$mode] = $product * 10^$scale, on the wrong side of the product")
            assertEquals(setOf(Signal.INEXACT), status.raised() - Signal.ROUNDED, "$what [$mode]: signals")
            return
        }
        assertEquals(0, rounded.compareTo(actual), "$what [$mode] = $product * 10^$scale, exact product rounds to $rounded")
        assertEquals(setOf(Signal.INEXACT).filter { rounded.compareTo(exact) != 0 }.toSet(), status.raised() - Signal.ROUNDED, "$what [$mode]: signals")
    }

    /**
     * `true` if [exact] is not a 34-digit value or a tie between two of them,
     * but lies within 1E-70 of one, counted against its own size. The scaled
     * products keep 76 digits, which cannot always place such a product, and
     * then their last digit may be one unit off. The lists here are short, so
     * 1E-70 is wide enough.
     */
    private fun isNextToABoundary(exact: BigDecimal): Boolean {
        val digits = exact.abs().stripTrailingZeros().unscaledValue()
        val length = digits.toString().length
        if (length <= 34) return false
        val betweenBoundaries = BigInteger.valueOf(5) * BigInteger.TEN.pow(length - 35)
        val pastOne = digits.mod(betweenBoundaries)
        val distance = pastOne.min(betweenBoundaries - pastOne)
        return distance.signum() != 0 && distance * BigInteger.TEN.pow(70) <= digits
    }

    @Test
    fun theScaledProductsAreTheExactProductRoundedOnce() = checkProp(arbAnyList, arbRoundingMode) { values, mode ->
        val s = Decimal128Status()
        val r = scaledProd(values, context(mode), s)
        assertScaledRoundsFrom(values.fold(BigDecimal.ONE) { acc, x -> acc * big(x) }, r.product, r.scale, s, mode, "scaledProd($values)")
    }

    private val ieeeSignals = setOf(
        Signal.INVALID_OPERATION, Signal.DIVISION_BY_ZERO, Signal.OVERFLOW, Signal.UNDERFLOW, Signal.INEXACT,
    )

    // The second step gets a status of its own, so that we see the signals
    // it raises itself and not those of the first.
    private fun assertPutBackTogetherIsTheProduct(a: Decimal128, b: Decimal128, mode: RoundingMode) {
        val putBack = Decimal128Status()
        val r = scaledProd(listOf(a, b), context(mode), null).toDecimal128(context(mode), putBack)
        val direct = Decimal128Status()
        val m = multiply(a, b, context(mode), direct)
        assertTrue(valueEq(m, r) && m.isNegative == r.isNegative, "scaledProd($a, $b) [$mode] gives $r, and multiply $m")
        assertEquals(direct.raised() intersect ieeeSignals, putBack.raised() intersect ieeeSignals, "scaledProd($a, $b) [$mode]: signals")
    }

    @Test
    fun aScaledProductOfTwoPutBackTogetherIsTheirProduct() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { a, b, mode ->
        assertPutBackTogetherIsTheProduct(a, b, mode)
    }

    // The product of two of these lies around the smallest values, where a
    // result is subnormal and keeps fewer than 34 digits.
    private val arbRootOfTiny: Arb<Decimal128> = arbFinite(minAdjExp = -3100, maxAdjExp = -3050)

    @Test
    fun aSubnormalScaledProductOfTwoPutBackTogetherIsTheirProduct() = checkProp(arbRootOfTiny, arbRootOfTiny, arbRoundingMode) { a, b, mode ->
        assertPutBackTogetherIsTheProduct(a, b, mode)
    }

    @Test
    fun theScaledProductsOfSumsAreExactToo() = checkProp(arbMiddlePairs, arbRoundingMode) { pairs, mode ->
        val p = pairs.map { it.first }
        val q = pairs.map { it.second }
        val sSum = Decimal128Status()
        val viaSum = scaledProdSum(p, q, context(mode), sSum)
        assertScaledRoundsFrom(pairs.fold(BigDecimal.ONE) { acc, (x, y) -> acc * (big(x) + big(y)) }, viaSum.product, viaSum.scale, sSum, mode, "scaledProdSum($p, $q)")
        val sDiff = Decimal128Status()
        val viaDiff = scaledProdDiff(p, q, context(mode), sDiff)
        assertScaledRoundsFrom(pairs.fold(BigDecimal.ONE) { acc, (x, y) -> acc * (big(x) - big(y)) }, viaDiff.product, viaDiff.scale, sDiff, mode, "scaledProdDiff($p, $q)")
    }

    @Test
    fun aDifferenceIsASumWithTheSignTurned() = checkProp(arbAnyList, arbAnyList, arbRoundingMode) { first, second, mode ->
        val n = minOf(first.size, second.size)
        val p = first.take(n)
        val q = second.take(n)
        val diff = scaledProdDiff(p, q, context(mode), null)
        val sum = scaledProdSum(p, q.map { it.negate() }, context(mode), null)
        assertTrue(repEq(diff.product, sum.product) && diff.scale == sum.scale, "scaledProdDiff($p, $q) [$mode] = $diff, as a sum $sum")
    }
}
