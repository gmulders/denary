package io.github.gmulders.denary.internal

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import io.github.gmulders.denary.trig.extractTwoOverPiWindow

/**
 * The functions [smallSeries] can work out.
 */
internal enum class SmallSeries {
    ATAN, ATANH, ASIN, ASINH, SIN, SINH, TAN, TANH, COS, COSH,
    EXP, EXP_OF_NEGATIVE, EXPM1, EXPM1_OF_NEGATIVE, LOGP1, LOGP1_OF_NEGATIVE,
}

/**
 * Return the [series] function of [y]/[x], divided by π when [overPi] is set,
 * for a small ratio. The signs of [y] and [x] are ignored, and [negative]
 * gives the sign of the result.
 */
internal fun smallSeries(
    series: SmallSeries,
    y: Decimal128,
    x: Decimal128,
    overPi: Boolean,
    negative: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // Since we can't calculate the series exactly, we work out a lower and an
    // upper bound to a number of digits, and then round both. When they round
    // to the same number, the real value between them rounds there too. If
    // not, we try again with more digits.
    var digits = 50
    while (true) {
        val (bounds, scale) = smallSeriesBounds(series, y, x, overPi, digits)
        val lowStatus = Decimal128Status()
        val highStatus = Decimal128Status()
        val lowResult = roundToDecimal128FromBigNat(negative, bounds.low, -scale, mode, lowStatus,
            trueValue = JUST_ABOVE)
        val highResult = roundToDecimal128FromBigNat(negative, bounds.high, -scale, mode, highStatus,
            trueValue = JUST_ABOVE)
        if (lowResult == highResult && lowStatus.snapshot() == highStatus.snapshot()) {
            raiseAllFrom(lowStatus, status)
            return lowResult
        }
        digits *= 2
    }
}

/**
 * A positive value that lies between [low] and [high], two whole numbers in
 * the same units.
 */
private class Bounds(val low: LongArray, val high: LongArray) {
    operator fun plus(other: Bounds) = Bounds(BigNat.add(low, other.low), BigNat.add(high, other.high))

    operator fun minus(other: Bounds): Bounds {
        val lowest = if (BigNat.compare(low, other.high) > 0) BigNat.subtract(low, other.high) else BigNat.ZERO
        return Bounds(lowest, BigNat.subtract(high, other.low))
    }

    fun times(other: Bounds, scale: Int) = Bounds(
        BigNat.divideByPow10(BigNat.multiply(low, other.low), scale),
        BigNat.add(BigNat.divideByPow10(BigNat.multiply(high, other.high), scale), BigNat.ONE),
    )

    fun dividedBy(n: Int) = Bounds(
        BigNat.divideBySmall(low, n.toLong()),
        BigNat.add(BigNat.divideBySmall(high, n.toLong()), BigNat.ONE),
    )
}

/**
 * Return a lower and an upper bound for the [series] function of [y]/[x],
 * divided by π when [overPi] is set.
 */
private fun smallSeriesBounds(
    series: SmallSeries,
    y: Decimal128,
    x: Decimal128,
    overPi: Boolean,
    digits: Int,
): Pair<Bounds, Int> {
    // First r = y/x. We choose the scale so that r has about [digits] digits
    // in units of 10^-scale, and then r is the coefficient of y times
    // 10^shift, divided by the coefficient of x.
    val shift = digits - y.coefficientDigits() + x.coefficientDigits()
    val scale = shift - y.exponent + x.exponent
    val (rLow, exact) = BigNat.divide(
        BigNat.timesPow10(BigNat.of(y.coefficientToUInt256()), shift), x.coefficientToUInt256(),
    )
    val r = Bounds(rLow, if (exact) rLow else BigNat.add(rLow, BigNat.ONE))
    val square = r.times(r, scale)

    var result = when (series) {
        // tan(r) = sin(r) / cos(r). We write cos(r) as 1 - u, and then
        // u = r^2/2! - r^4/4! + ..., which is the series of sin when it
        // starts at r^2.
        SmallSeries.TAN -> {
            val u = sumSeries(SmallSeries.SIN, square, 2, square, scale)
            sumSeries(SmallSeries.SIN, r, 1, square, scale).times(oneOver(u, plus = false, scale), scale)
        }
        // tanh(r) = sinh(r) / cosh(r) in the same way, with cosh(r) = 1 + u
        // and u = r^2/2! + r^4/4! + ...
        SmallSeries.TANH -> {
            val u = sumSeries(SmallSeries.SINH, square, 2, square, scale)
            sumSeries(SmallSeries.SINH, r, 1, square, scale).times(oneOver(u, plus = true, scale), scale)
        }
        // cos(r) = 1 - u and cosh(r) = 1 + u, with the same u as above.
        SmallSeries.COS -> one(scale) - sumSeries(SmallSeries.SIN, square, 2, square, scale)
        SmallSeries.COSH -> one(scale) + sumSeries(SmallSeries.SINH, square, 2, square, scale)
        // e^r - 1 = r + r^2/2! + r^3/3! + ..., and 1 - e^-r has the same
        // terms with alternating signs.
        SmallSeries.EXPM1 -> sumEveryPower(r, factorial = true, alternating = false, scale)
        SmallSeries.EXPM1_OF_NEGATIVE -> sumEveryPower(r, factorial = true, alternating = true, scale)
        SmallSeries.EXP -> one(scale) + sumEveryPower(r, factorial = true, alternating = false, scale)
        SmallSeries.EXP_OF_NEGATIVE -> one(scale) - sumEveryPower(r, factorial = true, alternating = true, scale)
        // ln(1 + r) = r - r^2/2 + r^3/3 - ..., and -ln(1 - r) has the same
        // terms without the minus signs.
        SmallSeries.LOGP1 -> sumEveryPower(r, factorial = false, alternating = true, scale)
        SmallSeries.LOGP1_OF_NEGATIVE -> sumEveryPower(r, factorial = false, alternating = false, scale)
        else -> sumSeries(series, r, 1, square, scale)
    }

    if (overPi) {
        // Dividing by π is multiplying by 2/π and halving. A couple of digits
        // more of 2/π than we have of the series is plenty.
        val piDigits = digits + 2
        val twoOverPi = twoOverPiDigits(piDigits)
        result = result.times(Bounds(twoOverPi, BigNat.add(twoOverPi, BigNat.ONE)), piDigits).dividedBy(2)
    }
    return result to scale
}

/**
 * Return bounds for the sum of one of these series:
 *
 *     atan(r)  = r - r^3/3 + r^5/5 - r^7/7 + ...
 *     atanh(r) = r + r^3/3 + r^5/5 + r^7/7 + ...
 *     asin(r)  = r + 1/2 * r^3/3 + (1*3)/(2*4) * r^5/5 + (1*3*5)/(2*4*6) * r^7/7 + ...
 *     asinh(r) = r - 1/2 * r^3/3 + (1*3)/(2*4) * r^5/5 - (1*3*5)/(2*4*6) * r^7/7 + ...
 *     sin(r)   = r - r^3/3! + r^5/5! - r^7/7! + ...
 *     sinh(r)  = r + r^3/3! + r^5/5! + r^7/7! + ...
 *
 * [first] is r, [firstN] is 1 and [square] is r^2. The series of sin and sinh
 * can also start at an even power, which gives 1 - cos(r) and cosh(r) - 1.
 * Then [first] is r^2 and [firstN] is 2.
 */
private fun sumSeries(series: SmallSeries, first: Bounds, firstN: Int, square: Bounds, scale: Int): Bounds {
    // For the r^n term we keep what comes before the division by n, which we
    // call the power, and we get it from the power before.
    var power = first
    var n = firstN
    val alternating = series == SmallSeries.ATAN || series == SmallSeries.ASINH || series == SmallSeries.SIN
    return addUp(if (firstN == 1) first else first.dividedBy(firstN), alternating) {
        n += 2
        power = Bounds(
            nextPower(series, power.low, square.low, n, scale),
            BigNat.add(nextPower(series, power.high, square.high, n, scale), BigNat.ONE),
        )
        power.dividedBy(n)
    }
}

/**
 * Return bounds for r + r^2/2 + r^3/3 + ..., or for r + r^2/2! + r^3/3! + ...
 * when [factorial] is set, with alternating signs when [alternating] is set.
 */
private fun sumEveryPower(r: Bounds, factorial: Boolean, alternating: Boolean, scale: Int): Bounds {
    // With factorial set, each term is the one before times r/n, so we need to
    // keep the term itself. Without, we keep r^n and calculate the term by
    // dividing it by n.
    var power = r
    var n = 1
    return addUp(r, alternating) {
        n++
        power = power.times(r, scale)
        if (factorial) {
            power = power.dividedBy(n)
            power
        } else {
            power.dividedBy(n)
        }
    }
}

private fun one(scale: Int): Bounds {
    val one = BigNat.timesPow10(BigNat.ONE, scale)
    return Bounds(one, one)
}

/**
 * Return the next power from the one before, rounded down. A power is a term
 * of the series times n, so for atan it is just r^n.
 */
private fun nextPower(series: SmallSeries, power: LongArray, square: LongArray, n: Int, scale: Int): LongArray {
    var result = BigNat.multiply(power, square)
    when (series) {
        SmallSeries.ASIN, SmallSeries.ASINH -> {
            result = BigNat.multiply(result, BigNat.of(UInt256(0uL, 0uL, 0uL, (n - 2).toULong())))
            result = BigNat.divideBySmall(result, (n - 1).toLong())
        }
        SmallSeries.SIN, SmallSeries.SINH -> result = BigNat.divideBySmall(result, ((n - 2) * (n - 1)).toLong())
        else -> {}
    }
    return BigNat.divideByPow10(result, scale)
}

/**
 * Return bounds for 1/(1 - u), or for 1/(1 + u) when [plus] is set, for a
 * small [u].
 */
private fun oneOver(u: Bounds, plus: Boolean, scale: Int): Bounds {
    // 1/(1 - u) = 1 + u + u^2 + u^3 + ..., and 1/(1 + u) = 1 - u + u^2 - u^3 + ...
    var power = one(scale)
    return addUp(power, alternating = plus) {
        power = power.times(u, scale)
        power
    }
}

/**
 * Return bounds for the sum of [first] and the terms from [nextTerm], with
 * alternating signs when [alternating] is set.
 */
private inline fun addUp(first: Bounds, alternating: Boolean, nextTerm: () -> Bounds): Bounds {
    // We keep the terms we add and the terms we subtract apart, because a
    // BigNat can't be negative.
    var added = first
    var subtracted = Bounds(BigNat.ZERO, BigNat.ZERO)
    var subtract = false
    while (true) {
        val term = nextTerm()
        // Once a term is below one unit we stop. The terms from there on add
        // up to less than two units, because each is far less than half the
        // one before, and they can be on either side.
        if (BigNat.compare(term.high, BigNat.ONE) <= 0) break
        subtract = alternating && !subtract
        if (subtract) subtracted += term else added += term
    }
    val rest = Bounds(BigNat.ZERO, BigNat.add(BigNat.ONE, BigNat.ONE))
    return (added + rest) - (subtracted + rest)
}

/**
 * Return the first [count] digits of 2/π after the point, as a whole number.
 */
private fun twoOverPiDigits(count: Int): LongArray {
    var result = BigNat.ZERO
    var start = 0
    while (start < count) {
        val take = minOf(count - start, UInt256.MAX_DIGITS)
        result = BigNat.add(BigNat.timesPow10(result, take), BigNat.of(extractTwoOverPiWindow(start, take)))
        start += take
    }
    return result
}
