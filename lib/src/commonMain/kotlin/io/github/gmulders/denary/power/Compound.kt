package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.arithmetic.*

/**
 * Return (1 + [x])^[n].
 *
 * Special cases:
 * - `compound(x, 0)` -> 1, even for a quiet NaN x
 * - `compound(x < -1, n)` -> qNaN, even for n = 0
 * - `compound(-1, n)` -> +0 for n > 0 and +Inf for n < 0
 */
@Ieee754("9.2")
fun compound(
    x: Decimal128,
    n: Int,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> compoundImpl(x, n, ctx.roundingMode, signals) }

private fun compoundImpl(
    x: Decimal128,
    n: Int,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isSignalingNaN) {
        raise(status, Signal.INVALID_OPERATION)
        return x.quietNaN()
    }

    // The standard defines the domain of compound as x >= -1, so anything
    // below -1 gives NaN and signals INVALID_OPERATION.
    if (x < Decimal128.NEGATIVE_ONE) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }

    if (n == 0) return Decimal128.ONE

    if (x.isQuietNaN) return x.quietNaN()

    // (1 + 0)^n is exactly 1, but the exponent of x still determines the
    // preferred exponent (min(0, x.exponent) * n). So we give the 1 trailing
    // zeros to get as close to it as 34 digits allow, e.g. (1 + 0E-5)^2 is
    // 1.0000000000. When 34 digits aren't enough, e.g. for (1 + 0E-100)^7, the
    // result sits above its preferred exponent, so we raise ROUNDED.
    val preferredExp = minOf(0, x.exponent).toLong() * n
    if (x.isZero) {
        val paddedExp = preferredExp.coerceIn(-(Decimal128.PRECISION - 1).toLong(), 0L).toInt()
        if (preferredExp < paddedExp) raise(status, Signal.ROUNDED)
        return Decimal128(Decimal128.Kind.FINITE, false, paddedExp, UInt128.POWERS_OF_TEN[-paddedExp])
    }

    if (x == Decimal128.NEGATIVE_ONE) {
        if (n > 0) return zeroAtPreferredExponent(Decimal128.ZERO, preferredExp, status)
        raise(status, Signal.DIVISION_BY_ZERO)
        return Decimal128.POSITIVE_INFINITY
    }

    if (x.isInfinite) {
        return if (n > 0) Decimal128.POSITIVE_INFINITY else Decimal128.ZERO
    }

    if (n == 1) return addImpl(Decimal128.ONE, x, mode, status)

    // For small x we use the binomial series,
    // (1 + x)^n = 1 + n*x + n(n-1)/2 * x^2 + ...
    // nxAdj tells us how small n*x is without multiplying; it is the exponent
    // of the first digit of n*x, or one more.
    // E.g. for 250 * 3.7E-20 = 9.25E-18 it is -20 + 3 = -17.
    val nxAdj = x.adjustedExponent + nDigits(n)
    when {
        // |n*x| < 10^-35, less than half the step between 1 and the number
        // just below it, which is 10^-34. So the result rounds to 1, or in a
        // directed mode to the neighbour of 1 on the side of the true result.
        nxAdj <= -(Decimal128.PRECISION + 2) -> {
            raiseInexact(status)
            val resultBelowOne = x.isNegative xor (n < 0)
            return roundedOne(resultBelowOne, mode)
        }
        // |n*x| < 10^-17, so each term of the series is less than 10^-17 times
        // the one before, and the first three terms nearly always settle the
        // result.
        nxAdj <= -(Decimal128.PRECISION / 2 + 1) -> {
            return compoundTinyX(x, n, mode, status)
        }
    }

    // When 1 + x is exact, compound(x, n) is pown(1 + x, n).
    val addStatus = Decimal128Status()
    val onePlusX = addImpl(Decimal128.ONE, x, RoundingMode.HALF_EVEN, addStatus)
    if (!addStatus.isRaised(Signal.INEXACT)) return pownImpl(onePlusX, n, mode, status)

    // When we get here, 1 + x doesn't fit in 34 digits, so we put it in a
    // UInt256 and then use repeated squaring.
    val xCoeff = x.coefficientToUInt256()
    val result = when {
        // A fraction. After the tiny-x branches the exponent is at least -60,
        // so 1 + x fits easily in a UInt256.
        x.exponent < 0 -> {
            val oneScaled = pow10UInt256(-x.exponent)
            val sumCoeff = if (x.isNegative) oneScaled - xCoeff else oneScaled + xCoeff
            integerPowerWide(sumCoeff, x.exponent, n.toLong(), preferredExp, mode, status)
        }
        // A whole x below 1E+76: x + 1 has at most 76 digits.
        x.adjustedExponent <= UInt256.MAX_DIGITS - 2 -> {
            val sumCoeff = multiplyUInt256ByPow10(xCoeff, x.exponent) + UInt256.ONE
            integerPowerWide(sumCoeff, 0, n.toLong(), preferredExp, mode, status)
        }
        // From 1E+76 on, the +1 falls below the 76th digit, so we pass x
        // itself and set baseBelow to say that the true base is a little
        // higher.
        else -> integerPowerWide(xCoeff, x.exponent, n.toLong(), preferredExp, mode, status, baseBelow = true)
    }

    raiseRoundedAbovePreferred(result, preferredExp, status)
    return result
}

private fun nDigits(n: Int): Int {
    val absN = if (n >= 0) n.toLong() else -(n.toLong())
    return when {
        absN < 10 -> 1
        absN < 100 -> 2
        absN < 1_000 -> 3
        absN < 10_000 -> 4
        absN < 100_000 -> 5
        absN < 1_000_000 -> 6
        absN < 10_000_000 -> 7
        absN < 100_000_000 -> 8
        absN < 1_000_000_000 -> 9
        else -> 10
    }
}

/**
 * Return (1 + [x])^[n] from the first three terms of the binomial series,
 * 1 + n*x + n(n-1)/2 * x^2.
 *
 * When they land too close to a rounding boundary, [binomialSeries] takes
 * over.
 */
private fun compoundTinyX(
    x: Decimal128,
    n: Int,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // We add up the terms as whole numbers in units of 10^-76, so 1 is 10^76.
    val absN = if (n >= 0) n.toLong() else -(n.toLong())
    val xCoeff = x.coefficientToUInt256()
    val nxCoeff = multiplyUInt256BySmall(xCoeff, absN.toULong())
    val nxNeg = x.isNegative xor (n < 0)

    // We drop the digits of n*x below 10^-76. The check at the end makes sure
    // that can't change the result.
    val nxShift = EXTENDED_SCALE + x.exponent
    val nxAtScale = if (nxShift >= 0) multiplyUInt256ByPow10(nxCoeff, nxShift)
                    else nxCoeff.divPow10(-nxShift)
    val sum = if (nxNeg) ONE_EXTENDED - nxAtScale else ONE_EXTENDED + nxAtScale

    val absNLong = absN.toULong()
    val absNMinusOne = if (n > 0) absNLong - 1uL else absNLong + 1uL
    val halfNn1 = UInt256(0uL, 0uL, 0uL, absNLong * absNMinusOne / 2uL)
    val xSq = mul256x256Full(xCoeff, xCoeff).second
    val (corrHi, corrLo) = mul256x256Full(xSq, halfNn1)
    val corrShift = EXTENDED_SCALE + 2 * x.exponent

    val corrAtScale = if (corrShift >= 0) multiplyUInt256ByPow10(corrLo, corrShift)
                      else divRem512byPow10(corrHi, corrLo, -corrShift)
    val total = sum + corrAtScale

    // The terms we left out add up to less than 2|n*x|^3, which is below
    // 10^(3 * nxDigits - 151) units, and each cut loses less than a unit.
    val nxDigits = nxAtScale.decimalDigits()
    val maxError = pow10UInt256(maxOf(0, 3 * nxDigits - 151)) + UInt256(0uL, 0uL, 0uL, 2uL)

    val stepDigits = EXTENDED_SCALE - Decimal128.PRECISION + if (total < ONE_EXTENDED) 0 else 1
    val step = pow10UInt256(stepDigits)
    val offset = total.divRem(step).second
    fun near(boundary: UInt256) =
        (if (offset >= boundary) offset - boundary else boundary - offset) <= maxError
    if (near(UInt256.ZERO) || near(step.divRemScalar(2uL).first) || near(step)) {
        return binomialSeries(x, Decimal128.fromLong(n.toLong()), mode, status)
    }

    return roundToDecimal128Scaled(total, false, mode, status)
}

/**
 * Return (1 + [x])^[y] from the binomial series, adding terms until the rest
 * can't change the rounding. Both |x| and |x * y| have to be below 10^-17,
 * and the result must not be exact.
 */
internal fun binomialSeries(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // The binomial series is (1 + x)^y multiplied out:
    //
    //   1 + y*x + y(y-1)/2 * x^2 + y(y-1)(y-2)/6 * x^3 + ...
    //
    // For a whole positive y the coefficients are row y of Pascal's triangle,
    // and they reach 0 after the x^y term, so the series ends there. For any
    // other y it goes on forever. We get each coefficient from the one before,
    // times y - k + 1 and divided by k, where k is the power of x.
    //
    // The terms are not all positive, because x can be negative and so can
    // y - k + 1. So we keep the sign of each term as we go. And because |x|
    // and |x*y| are below 10^-17, each term is less than 10^-17 times the one
    // before.
    //
    // We add the terms one at a time. Everything still to come is less than
    // twice the next term, so when the sum plus or minus that rounds the same
    // way at both ends, the true value rounds there too and we stop.

    // |x| is c * 10^-q and |y| is d * 10^-t, so the x^k term is a whole
    // number in units of 10^(-(q + t) * k), divided by k!. That division
    // doesn't come out exactly when y isn't whole, so we keep the sum times
    // k!. Before each new term we multiply the sum by k * 10^(q + t), so it's
    // in the same units.
    val q = -x.exponent
    val c = BigNat.of(x.coefficientToUInt256())
    val t = maxOf(0, -y.exponent)
    val d = multiplyUInt256ByPow10(y.coefficientToUInt256(), maxOf(0, y.exponent))
    val oneInUnitsOfY = pow10UInt256(t)
    // We keep the positive and the negative terms apart, because a BigNat
    // can't be negative.
    var plus = BigNat.ONE
    var minus = BigNat.ZERO
    var term = BigNat.ONE
    var termNegative = false
    var k = 0
    while (true) {
        // y - k, as a size and a sign, in units of 10^-t.
        val kInUnitsOfY = multiplyUInt256BySmall(oneInUnitsOfY, k.toULong())
        val factorNegative = y.isNegative || d < kInUnitsOfY
        val factor = when {
            y.isNegative -> d + kInUnitsOfY
            factorNegative -> kInUnitsOfY - d
            else -> d - kInUnitsOfY
        }
        k++
        term = BigNat.multiply(BigNat.multiply(term, BigNat.of(factor)), c)
        termNegative = termNegative xor factorNegative xor x.isNegative
        val kTimes = BigNat.of(UInt256(0uL, 0uL, 0uL, k.toULong()))
        plus = BigNat.timesPow10(BigNat.multiply(plus, kTimes), q + t)
        minus = BigNat.timesPow10(BigNat.multiply(minus, kTimes), q + t)

        // Dividing by k! rounds down, so the upper end gets one unit more to
        // stay above the true value. The true value is never exactly on a
        // boundary, so the loop ends.
        val sum = BigNat.subtract(plus, minus)
        val margin = BigNat.add(term, term)
        val lowEnd = divideByFactorial(BigNat.subtract(sum, margin), k)
        val highEnd = BigNat.add(divideByFactorial(BigNat.add(sum, margin), k), BigNat.ONE)
        val low = roundToDecimal128FromBigNat(false, lowEnd, -(q + t) * k, mode)
        val high = roundToDecimal128FromBigNat(false, highEnd, -(q + t) * k, mode)
        if (low == high) {
            raiseInexact(status)
            return low
        }

        if (termNegative) minus = BigNat.add(minus, term)
        else plus = BigNat.add(plus, term)
    }
}

/** [a] divided by [k]!, rounded down. */
internal fun divideByFactorial(a: LongArray, k: Int): LongArray {
    // Rounding down after each of the divisions by 2, 3, ..., k gives the
    // same as rounding down once after dividing by k!.
    var result = a
    for (divisor in 2..k) result = BigNat.divideBySmall(result, divisor.toLong())
    return result
}
