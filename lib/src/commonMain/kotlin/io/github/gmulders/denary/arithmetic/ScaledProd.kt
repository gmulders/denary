package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import io.github.gmulders.denary.internal.TrueValue.JUST_BELOW
import io.github.gmulders.denary.quantize.scaleB

/**
 * A product kept apart from its power of ten.
 *
 * [product] holds the digits, rounded to 34, with the point after the first
 * one, so it is at least 1 and below 10. [scale] says how far the point really
 * moves, so the value is [product] * 10^[scale]. That way a product of many
 * values can't overflow or underflow, even when it is far too large or too
 * small for a Decimal128. That only happens when you call [toDecimal128].
 */
@Extension
data class ScaledProduct(
    @Extension
    val product: Decimal128,
    @Extension
    val scale: Long,
) {
    // Where the true product lies compared with the 34 digits of `product`.
    // It is not in the primary constructor, so copy() and == do not see it,
    // and a scaled product that someone builds or copies counts as exact.
    internal var trueValue: TrueValue = EXACT
        private set

    internal constructor(product: Decimal128, scale: Long, trueValue: TrueValue) : this(product, scale) {
        this.trueValue = trueValue
    }
}

/**
 * Put the two parts back together as [product] * 10^[scale].
 *
 * A product that [scaledProd], [scaledProdSum] or [scaledProdDiff] had to
 * round remembers which way it was rounded. So when the result here is
 * subnormal and loses more digits, the true product is still rounded only
 * once, as long as you use the same rounding mode as the function that made
 * the product. A scaled product that you build or copy yourself counts as
 * exact.
 */
@Extension
fun ScaledProduct.toDecimal128(
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 {
    if (!product.isFinite) return scaleB(product, 0, ctx, status)
    val exponent = product.exponent + scale.coerceIn(-SCALE_LIMIT, SCALE_LIMIT).toInt()
    return withTraps(ctx, status) { signals ->
        roundToDecimal128(
            product.sign, product.internalCoefficient, exponent,
            trueValue = trueValue, mode = ctx.roundingMode, status = signals,
        )
    }
}

// The scale is a Long, and added to the exponent as it is, it could wrap
// an Int. So we clamp it first. We use 100_000 because it fits in an Int,
// but the result would still overflow or underflow.
private const val SCALE_LIMIT = 100_000L

/**
 * Multiply all elements of [p] together and return the result as a [ScaledProduct].
 *
 * With no values the product is 1 and the scale 0. The result is correctly
 * rounded, unless the true product lies closer to a rounding boundary than the
 * 76 digits we keep can show, without being on it. Then the last digit can be
 * one unit off, but a directed rounding mode still never gives a result on the
 * wrong side of the true product.
 */
@Ieee754("9.4")
fun scaledProd(
    p: Iterable<Decimal128>,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): ScaledProduct =
    withTraps(ctx, status) { signals -> scaledProdImpl(p, ctx.roundingMode, signals) }

private fun scaledProdImpl(
    p: Iterable<Decimal128>,
    mode: RoundingMode,
    status: Decimal128Status?,
): ScaledProduct {
    // We may need to go through the values twice, and not every Iterable lets
    // you do that.
    val values = p.toList()
    val product = RunningProduct()
    for (v in values) {
        if (v.isFinite) product.multiply(v.isNegative, v.internalCoefficient.toUInt256(), v.exponent, EXACT) else product.see(v)
    }
    product.resultOrNull(mode, status)?.let { return it }

    val exact = exactProductOrNull(values) ?: return product.resultFromDigits(mode, status)
    return product.exactResult(exact.first, exact.second, mode, status)
}

/**
 * The product of [values] as digits and an exponent, or `null` when it is not
 * a whole number of at most 35 digits times a power of ten. No value is a
 * NaN, an infinity or a zero here.
 */
private fun exactProductOrNull(values: List<Decimal128>): Pair<UInt256, Long>? {
    val counted = CountedProduct()
    for (v in values) {
        if (!counted.multiply(BigNat.of(v.internalCoefficient.toUInt256()), v.exponent)) return null
    }
    return counted.exactOrNull()
}

/**
 * Multiply the sums `p[i] + q[i]` together and return the result as a
 * [ScaledProduct].
 *
 * With no values the product is 1 and the scale 0. The product is rounded as
 * in [scaledProd].
 *
 * @throws IllegalArgumentException when [p] and [q] differ in length.
 */
@Ieee754("9.4")
fun scaledProdSum(
    p: Iterable<Decimal128>,
    q: Iterable<Decimal128>,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): ScaledProduct =
    withTraps(ctx, status) { signals -> scaledProdOfSums(p, q, false, "scaledProdSum", ctx.roundingMode, signals) }

/**
 * Multiply the differences `p[i] - q[i]` together and return the result as a
 * [ScaledProduct].
 *
 * With no values the product is 1 and the scale 0. The product is rounded as
 * in [scaledProd].
 *
 * @throws IllegalArgumentException when [p] and [q] differ in length.
 */
@Ieee754("9.4")
fun scaledProdDiff(
    p: Iterable<Decimal128>,
    q: Iterable<Decimal128>,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): ScaledProduct =
    withTraps(ctx, status) { signals -> scaledProdOfSums(p, q, true, "scaledProdDiff", ctx.roundingMode, signals) }

private fun scaledProdOfSums(
    p: Iterable<Decimal128>,
    q: Iterable<Decimal128>,
    subtract: Boolean,
    operation: String,
    mode: RoundingMode,
    status: Decimal128Status?,
): ScaledProduct {
    // We may need to go through the values twice, and not every Iterable lets
    // you do that.
    val pValues = p.toList()
    val qValues = q.toList()
    val product = RunningProduct()
    forEachPair(pValues, qValues, operation) { x, y ->
        val yNegative = y.isNegative != subtract
        when {
            x.isNaN || y.isNaN -> {
                if (x.isNaN) product.see(x)
                if (y.isNaN) product.see(y)
            }
            x.isInfinite && y.isInfinite && x.isNegative != yNegative -> product.invalid = true
            x.isInfinite -> product.see(x)
            y.isInfinite -> product.see(if (yNegative) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY)
            else -> product.multiplyBySum(x, y, subtract, mode)
        }
    }
    product.resultOrNull(mode, status)?.let { return it }

    val exact = exactProductOfSumsOrNull(pValues, qValues, subtract, operation)
        ?: return product.resultFromDigits(mode, status)
    return product.exactResult(exact.first, exact.second, mode, status)
}

private fun exactProductOfSumsOrNull(
    pValues: List<Decimal128>,
    qValues: List<Decimal128>,
    subtract: Boolean,
    operation: String,
): Pair<UInt256, Long>? {
    val counted = CountedProduct()
    forEachPair(pValues, qValues, operation) { x, y ->
        val high = if (x.exponent >= y.exponent) x else y
        val low = if (x.exponent >= y.exponent) y else x
        val gap = high.exponent - low.exponent
        val highDigits = BigNat.of(high.internalCoefficient.toUInt256())
        val lowDigits = BigNat.of(low.internalCoefficient.toUInt256())
        val stillShort = when {
            low.coefficientIsZero -> counted.multiply(highDigits, high.exponent)
            high.coefficientIsZero -> counted.multiply(lowDigits, low.exponent)
            // More than 112 places apart, the sum has the same factors 2 and
            // 5 as the low one, because the low one is below 10^34 < 2^113.
            // The rest is far longer than 35 digits.
            gap > WIDEST_GAP_TO_COUNT -> false
            else -> {
                val shifted = BigNat.timesPow10(highDigits, gap)
                val yNegative = y.isNegative != subtract
                val sameSign = x.isNegative == yNegative
                val sum = when {
                    sameSign -> BigNat.add(shifted, lowDigits)
                    BigNat.compare(shifted, lowDigits) >= 0 -> BigNat.subtract(shifted, lowDigits)
                    else -> BigNat.subtract(lowDigits, shifted)
                }
                counted.multiply(sum, low.exponent)
            }
        }
        if (!stillShort) return null
    }
    return counted.exactOrNull()
}

private const val WIDEST_GAP_TO_COUNT = 112

/**
 * Finds out whether a product is a whole number of at most 35 digits times a
 * power of ten, which is what an exact result and an exact tie look like.
 *
 * The product itself can be far too long to work out. So we take the factors
 * 2 and 5 out of every value and only count them, and we multiply what is
 * left. A whole number splits into primes in one way only, so what is left
 * never gets shorter again. As soon as it passes 35 digits we know the answer
 * is no.
 */
private class CountedProduct {
    private var twos = 0L
    private var fives = 0L
    private var rest = BigNat.ONE
    private var exponent = 0L

    /**
     * Multiply by `factor * 10^factorExponent`, where [factor] is not zero.
     * Return `false` when the product has got too long.
     */
    fun multiply(factor: LongArray, factorExponent: Int): Boolean {
        exponent += factorExponent
        // We take nine at a time first, because a sum can hold hundreds.
        val (noNineTwos, nineTwos) = BigNat.divideOut(factor, NINE_TWOS)
        val (noTwos, singleTwos) = BigNat.divideOut(noNineTwos, 2L)
        val (noNineFives, nineFives) = BigNat.divideOut(noTwos, NINE_FIVES)
        val (left, singleFives) = BigNat.divideOut(noNineFives, 5L)
        twos += 9 * nineTwos + singleTwos
        fives += 9 * nineFives + singleFives
        if (BigNat.digits(left) > MAX_DIGITS) return false
        rest = BigNat.multiply(rest, left)
        return BigNat.digits(rest) <= MAX_DIGITS
    }

    /**
     * The product as digits and an exponent, or `null` when it has more than
     * 35 digits after all.
     */
    fun exactOrNull(): Pair<UInt256, Long>? {
        // Every 2 that meets a 5 makes a ten and goes to the exponent. The
        // ones that are left over go back into the digits.
        var digits = BigNat.leadingDigits(rest).first
        val unpaired = if (twos > fives) 2uL else 5uL
        var count = if (twos > fives) twos - fives else fives - twos
        while (count > 0) {
            digits = multiplyUInt256BySmall(digits, unpaired)
            if (digits.decimalDigits() > MAX_DIGITS) return null
            count--
        }
        return digits to exponent + minOf(twos, fives)
    }

    private companion object {
        const val MAX_DIGITS = Decimal128.PRECISION + 1
        const val NINE_TWOS = 512L
        const val NINE_FIVES = 1_953_125L
    }
}

/**
 * The product so far, with at most 76 digits and an exponent that can't run out.
 */
private class RunningProduct {
    private var negative = false
    private var digits = UInt256.ONE
    private var exponent = 0L
    // How far the true product can be above digits and below them, at most,
    // in units of the last digit.
    private var slackAbove = 0.0
    private var slackBelow = 0.0
    private var sawZero = false
    private var sawInfinity = false
    private var signalingNaN: Decimal128? = null
    private var quietNaN: Decimal128? = null
    var invalid = false

    fun see(v: Decimal128) {
        when {
            v.isSignalingNaN -> if (signalingNaN == null) signalingNaN = v
            v.isNaN -> if (quietNaN == null) quietNaN = v.quietNaN()
            else -> {
                sawInfinity = true
                negative = negative != v.isNegative
            }
        }
    }

    /**
     * Multiply by `±coefficient * 10^factorExponent`.
     *
     * [trueFactor] says where the true coefficient lies. With JUST_ABOVE it is
     * more than the coefficient, but less than coefficient + 1. With
     * JUST_BELOW it is less, but more than coefficient - 1.
     */
    fun multiply(factorNegative: Boolean, coefficient: UInt256, factorExponent: Int, trueFactor: TrueValue) {
        negative = negative != factorNegative
        if (coefficient.isZero) {
            sawZero = true
            return
        }
        if (sawZero) return
        exponent += factorExponent

        val ourDigits = digits.decimalDigits()
        val theirDigits = coefficient.decimalDigits()
        // The truth so far lies between d - b and d + a, where d is our
        // digits and a and b are the two slacks. For an exact factor c, the
        // true product then lies between d*c - b*c and d*c + a*c. When the
        // true factor is up to 1 more than c, the top end grows by d + a,
        // because (d + a) * (c + 1) = d*c + a*c + d + a. When it is up to 1
        // less, the bottom end drops by less than d, because
        // (d - b) * (c - 1) = d*c - b*c - d + b.
        var above = slackAbove * atMost(coefficient)
        var below = slackBelow * atMost(coefficient)
        if (trueFactor == JUST_ABOVE) above += atMost(digits) + slackAbove
        if (trueFactor == JUST_BELOW) below += atMost(digits)

        val (hi, lo) = mul256x256Full(digits, coefficient)
        // The product of an m-digit and an n-digit number has m + n digits or
        // one fewer, so dropping this many leaves 75 or 76.
        val dropped = ourDigits + theirDigits - KEPT_DIGITS
        if (dropped <= 0) {
            digits = lo
            slackAbove = above
            slackBelow = below
            return
        }
        val kept = divRem512byPow10(hi, lo, dropped)
        val cutSomething = mul256x256Full(kept, pow10UInt256(dropped)) != (hi to lo)
        digits = kept
        exponent += dropped
        // Rounded up generously, so the floating-point sums above can only
        // make the bounds wider than they need to be.
        slackAbove = if (above == 0.0 && !cutSomething) 0.0 else above / tenToThe(dropped) * SLACK_MARGIN + 2.0
        slackBelow = below / tenToThe(dropped) * SLACK_MARGIN
    }

    /**
     * Multiply by x + y, or by x - y when [subtract] is set.
     */
    fun multiplyBySum(x: Decimal128, y: Decimal128, subtract: Boolean, mode: RoundingMode) {
        val yNegative = y.isNegative != subtract
        val xCoeff = x.internalCoefficient.toUInt256()
        val yCoeff = y.internalCoefficient.toUInt256()
        if (xCoeff.isZero && yCoeff.isZero) {
            // The sum of two zeros that have the same sign gets that sign too.
            // Otherwise it is +0, or -0 when rounding toward negative, as in a
            // plain addition.
            val zeroNegative = if (x.isNegative == yNegative) yNegative else mode == RoundingMode.TOWARD_NEGATIVE
            return multiply(zeroNegative, UInt256.ZERO, 0, EXACT)
        }
        if (yCoeff.isZero) return multiply(x.isNegative, xCoeff, x.exponent, EXACT)
        if (xCoeff.isZero) return multiply(yNegative, yCoeff, y.exponent, EXACT)

        // To add the two we line them up on one exponent. We shift the one
        // with the higher exponent up, but only until it fills 76 digits. If
        // that doesn't close the gap, we shift the other one down for the
        // rest, and its tail falls off. So 1E80 + 123456 becomes 10^75 + 1 at
        // exponent 5, and the 23456 is lost.
        val xIsHigh = x.exponent >= y.exponent
        val highCoeff = if (xIsHigh) xCoeff else yCoeff
        val lowCoeff = if (xIsHigh) yCoeff else xCoeff
        val highNegative = if (xIsHigh) x.isNegative else yNegative
        val lowNegative = if (xIsHigh) yNegative else x.isNegative
        val highExp = maxOf(x.exponent, y.exponent)
        val gap = highExp - minOf(x.exponent, y.exponent)

        val shift = minOf(gap, KEPT_DIGITS - highCoeff.decimalDigits())
        val high = multiplyUInt256ByPow10(highCoeff, shift)
        val lost = gap - shift
        val low = if (lost >= UInt256.MAX_DIGITS) UInt256.ZERO else lowCoeff.divPow10(lost)
        val lowCut = lost > 0 && (lost >= UInt256.MAX_DIGITS || multiplyUInt256ByPow10(low, lost) != lowCoeff)
        val sumExp = highExp - shift

        when {
            highNegative == lowNegative -> multiply(highNegative, high + low, sumExp, if (lowCut) JUST_ABOVE else EXACT)
            // The low one is a little more than what we kept of it, so the
            // true difference is a little less than high - low. For
            // 1E80 - 123456 that gives 10^75 - 1, and the truth,
            // 10^75 - 1.23456, is just below it.
            lowCut -> multiply(highNegative, high - low, sumExp, JUST_BELOW)
            high > low -> multiply(highNegative, high - low, sumExp, EXACT)
            high < low -> multiply(lowNegative, low - high, sumExp, EXACT)
            else -> multiply(mode == RoundingMode.TOWARD_NEGATIVE, UInt256.ZERO, 0, EXACT)
        }
    }

    /**
     * The result, or `null` when the 76 digits we kept cannot say which way
     * the product rounds. Then the caller should find out whether the product
     * is on a rounding boundary, and call [exactResult] or [resultFromDigits].
     */
    fun resultOrNull(mode: RoundingMode, status: Decimal128Status?): ScaledProduct? {
        val signaling = signalingNaN
        if (signaling != null) {
            raise(status, Signal.INVALID_OPERATION)
            return ScaledProduct(signaling.quietNaN(), 0)
        }
        if (invalid || (sawInfinity && sawZero)) {
            raise(status, Signal.INVALID_OPERATION)
            return ScaledProduct(quietNaN ?: Decimal128.NaN, 0)
        }
        quietNaN?.let { return ScaledProduct(it, 0) }
        if (sawInfinity) {
            return ScaledProduct(if (negative) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY, 0)
        }
        if (sawZero) return ScaledProduct(if (negative) Decimal128.NEGATIVE_ZERO else Decimal128.ZERO, 0)

        if (slackAbove == 0.0 && slackBelow == 0.0) return finish(digits, exponent, EXACT, mode, status)
        return if (boundaryInRange()) null else resultFromDigits(mode, status)
    }

    /**
     * `true` if a rounding boundary lies between the two ends of the range
     * that holds the true product.
     */
    private fun boundaryInRange(): Boolean {
        if (slackAbove >= MAX_SLACK || slackBelow >= MAX_SLACK) return true
        // The truth lies above lowEnd and below highEnd, and on neither.
        val lowEnd = digits - wholeUnits(slackBelow)
        val highEnd = digits + wholeUnits(slackAbove)
        // A rounded result can only change at a number whose digits past the
        // 35th are all zero. The values with 34 digits and the ties between
        // them are all of that kind. So we look for a multiple of 10^tail
        // between the ends.
        val tail = lowEnd.decimalDigits() - (Decimal128.PRECISION + 1)
        return tail <= 0 || lowEnd.divPow10(tail) != (highEnd - UInt256.ONE).divPow10(tail)
    }

    /** The result from the exact product `exactDigits * 10^exactExponent`. */
    fun exactResult(
        exactDigits: UInt256,
        exactExponent: Long,
        mode: RoundingMode,
        status: Decimal128Status?,
    ): ScaledProduct = finish(exactDigits, exactExponent, EXACT, mode, status)

    /**
     * The result from the digits we kept, for a product that is not on a
     * rounding boundary.
     *
     * We round the digits as a little more or a little less, whichever side
     * has more room for the truth. When no boundary lies in the range, every
     * value in it rounds the same way. When one does, we cannot tell on which
     * side of it the truth is, and the last digit can be one unit off.
     *
     * A directed mode promises a result on one side of the truth, and the
     * likely side would break that. So there we round the end of the range
     * that lies on the side the mode rounds to. The result can still be one
     * unit off, but only further out on that side.
     */
    fun resultFromDigits(mode: RoundingMode, status: Decimal128Status?): ScaledProduct {
        val awayFromZero = if (negative) RoundingMode.TOWARD_NEGATIVE else RoundingMode.TOWARD_POSITIVE
        // No list that fits in memory gets a slack of MAX_SLACK. If one did,
        // we could not name the ends of the range, and so we would take the
        // likely side.
        val hasEnds = slackAbove < MAX_SLACK && slackBelow < MAX_SLACK
        return when {
            mode == RoundingMode.HALF_EVEN || mode == RoundingMode.HALF_AWAY || !hasEnds ->
                finish(digits, exponent, if (slackAbove >= slackBelow) JUST_ABOVE else JUST_BELOW, mode, status)
            mode == awayFromZero -> finish(digits + wholeUnits(slackAbove), exponent, JUST_BELOW, mode, status)
            else -> finish(digits - wholeUnits(slackBelow), exponent, JUST_ABOVE, mode, status)
        }
    }

    private fun finish(
        value: UInt256,
        valueExponent: Long,
        trueValue: TrueValue,
        mode: RoundingMode,
        status: Decimal128Status?,
    ): ScaledProduct {
        var coefficient = value
        var scale = valueExponent
        // An exact product drops its trailing zeros, so the same value always
        // comes out with the same digits, whatever order the factors came in.
        if (trueValue == EXACT) {
            while (true) {
                coefficient = coefficient.divExact10() ?: break
                scale++
            }
        }
        // Put the point after the first digit, and the rest of the size goes
        // to the scale.
        val leadingPlace = coefficient.decimalDigits() - 1
        val rounded = roundToDecimal128From256(negative, coefficient, -leadingPlace, mode, status, trueValue)
        // A row of nines can round up to 10. Then we step the point back by
        // one, which only moves the exponent and so loses nothing. A value
        // just below 1 can round down to a row of nines, and then we step the
        // point forward in the same way.
        val shift = rounded.adjustedExponent
        val product = if (shift == 0) rounded else scaleB(rounded, -shift)
        // We write the rounded digits as long as the digits they came from,
        // so that we can compare the two. When the rounded ones are larger we
        // rounded up, and the true product lies below them.
        val roundedDigits =
            multiplyUInt256ByPow10(rounded.internalCoefficient.toUInt256(), rounded.exponent + leadingPlace)
        val trueProduct = when {
            roundedDigits > coefficient -> JUST_BELOW
            roundedDigits < coefficient -> JUST_ABOVE
            else -> trueValue
        }
        return ScaledProduct(product, scale + leadingPlace + shift, trueProduct)
    }

    private companion object {
        const val KEPT_DIGITS = 76
        // Every factor multiplies the slacks by this, once or twice. It has to
        // cover what the doubles can lose in one step, and stay close to 1, or
        // the slack of a long list grows much faster than the real error does.
        const val SLACK_MARGIN = 1.000000001
        // Up to here a slack still fits in a ULong, which boundaryInRange needs.
        const val MAX_SLACK = 1e18

        const val TWO_TO_64 = 18446744073709551616.0

        // The value as a double, pushed up a little so that the rounding of
        // the conversion can never leave it below the real value.
        fun atMost(v: UInt256): Double =
            (((v.w3.toDouble() * TWO_TO_64 + v.w2.toDouble()) * TWO_TO_64 + v.w1.toDouble()) * TWO_TO_64 +
                v.w0.toDouble()) * SLACK_MARGIN

        // A whole number of units that is more than the slack.
        fun wholeUnits(slack: Double): UInt256 =
            UInt256(0uL, 0uL, 0uL, if (slack == 0.0) 0uL else slack.toULong() + 1uL)

        fun tenToThe(n: Int): Double {
            var result = 1.0
            repeat(n) { result *= 10.0 }
            return result
        }
    }
}
