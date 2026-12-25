package io.github.gmulders.denary.trig

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.exp.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import io.github.gmulders.denary.log.*
import io.github.gmulders.denary.power.*

/**
 * Return the hyperbolic sine of [x].
 *
 * Special cases:
 * - `sinh(±0)` -> ±0
 */
@Ieee754("9.2")
fun sinh(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> sinhImpl(x, ctx.roundingMode, signals) }

private fun sinhImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return x.toCanonical()
    if (x.isZero) return zeroWithSignOf(x)

    val sign = x.isNegative
    val adjustedExp = x.adjustedExponent

    return when {
        // For tiny x, sinh(x) = x + x^3/6 + ... and the cubic term is
        // negligible at this magnitude.
        adjustedExp < -Decimal128.PRECISION / 2 -> {
            // |sinh(x)| > |x| strictly (correction is positive).
            x.roundWithinHalfUlpAndRaise(exactCloserToZero = false, mode, status)
        }

        adjustedExp < -10 -> smallSeries(SmallSeries.SINH, x, Decimal128.ONE, overPi = false, sign, mode, status)

        // For |x| < 10 we halve x until it is below 0.5, where a polynomial is
        // accurate, and get back to x by doubling with sinh(2t) = 2 sinh(t) cosh(t).
        adjustedExp <= 0 -> {
            val xBin = x.toBinaryFixed()
            val (sinhDec, _, places) = sinhCoshScaled(xBin)
            raiseInexact(status)
            roundToDecimal128From256(sign, sinhDec, -places, mode, status)
        }

        // For |x| >= 10 we use sinh(x) = (e^x - e^-x)/2.
        else -> sinhViaExp(x, sign, mode, status)
    }
}

/**
 * Return the hyperbolic cosine of [x].
 */
@Ieee754("9.2")
fun cosh(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> coshImpl(x, ctx.roundingMode, signals) }

private fun coshImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return Decimal128.POSITIVE_INFINITY
    if (x.isZero) return Decimal128.ONE

    val adjustedExp = x.adjustedExponent

    return when {
        // For tiny x, cosh(x) = 1 + x^2/2 + ..., which is so close to 1 that
        // we know how to round.
        adjustedExp < -Decimal128.PRECISION / 2 -> {
            raiseInexact(status)
            // cosh(x) > 1 strictly.
            roundedOne(false, mode)
        }

        adjustedExp < -10 ->
            smallSeries(SmallSeries.COSH, x, Decimal128.ONE, overPi = false, negative = false, mode, status)

        // For |x| < 10 we halve x until it is below 0.5, where a polynomial is
        // accurate, and get back to x by doubling with cosh(2t) = 2 cosh(t)^2 - 1.
        adjustedExp <= 0 -> {
            val xBin = x.toBinaryFixed()
            val (_, coshDec, places) = sinhCoshScaled(xBin)
            raiseInexact(status)
            roundToDecimal128From256(false, coshDec, -places, mode, status)
        }

        // For |x| >= 10 we use cosh(x) = (e^x + e^-x)/2.
        else -> coshViaExp(x, mode, status)
    }
}

/**
 * Return the hyperbolic tangent of [x].
 *
 * Special cases:
 * - `tanh(±0)` -> ±0
 */
@Ieee754("9.2")
fun tanh(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> tanhImpl(x, ctx.roundingMode, signals) }

private fun tanhImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) {
        return if (x.isNegative) Decimal128.NEGATIVE_ONE else Decimal128.ONE
    }
    if (x.isZero) return zeroWithSignOf(x)

    val sign = x.isNegative
    val adjustedExp = x.adjustedExponent

    return when {
        // For tiny x, tanh(x) = x - x^3/3 + ... and the cubic term is
        // negligible at this magnitude.
        adjustedExp < -Decimal128.PRECISION / 2 -> {
            // |tanh(x)| < |x| strictly.
            x.roundWithinHalfUlpAndRaise(exactCloserToZero = true, mode, status)
        }

        adjustedExp < -10 -> smallSeries(SmallSeries.TANH, x, Decimal128.ONE, overPi = false, sign, mode, status)

        // For |x| < 10 we work out sinh(x) and cosh(x) the same way as sinh
        // and cosh do, and divide them.
        adjustedExp <= 0 -> {
            val xBin = x.toBinaryFixed()
            val (sinhDec, coshDec) = sinhCoshScaled(xBin)
            val (quotient, exp) = divideExtended(sinhDec, coshDec, EXTENDED_SCALE)
            raiseInexact(status)
            roundToDecimal128From256(sign, quotient, exp, mode, status)
        }

        // For |x| >= 10 we use tanh(x) = 1 - 2/(e^(2x) + 1).
        else -> tanhViaExp(x, sign, mode, status)
    }
}

/**
 * Return the inverse hyperbolic sine of [x].
 *
 * Special cases:
 * - `asinh(±0)` -> ±0
 */
@Ieee754("9.2")
fun asinh(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> asinhImpl(x, ctx.roundingMode, signals) }

private fun asinhImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return x.toCanonical()
    if (x.isZero) return zeroWithSignOf(x)

    val sign = x.isNegative
    val adjustedExp = x.adjustedExponent

    return when {
        // For tiny x, asinh(x) = x - x^3/6 + ... and the cubic term is
        // negligible at this magnitude.
        adjustedExp < -Decimal128.PRECISION / 2 -> {
            // |asinh(x)| < |x| strictly.
            x.roundWithinHalfUlpAndRaise(exactCloserToZero = true, mode, status)
        }

        adjustedExp < -12 -> smallSeries(SmallSeries.ASINH, x, Decimal128.ONE, overPi = false, sign, mode, status)

        // For |x| < 0.1 we use a polynomial in x^2 for asinh(x)/x, with the
        // positive and the negative terms added up apart.
        adjustedExp < -1 -> {
            val xBin = x.toBinaryFixed()
            val t = binaryFixedMul(xBin, xBin)
            val t2 = binaryFixedMul(t, t)
            val pEven = binaryHornerPoly(t2, ASINH_EVEN_COEFFS)
            val pOdd = binaryHornerPoly(t2, ASINH_ODD_COEFFS)
            val p = pEven - binaryFixedMul(t, pOdd)
            val resultBin = binaryFixedMul(xBin, p)
            val (decCoeff, decExp) = binaryFixedToDecimal(resultBin)
            raiseInexact(status)
            roundToDecimal128From256(sign, decCoeff, decExp, mode, status)
        }

        // For large |x|, asinh(x) = ln(2|x|) + 1/(4x^2) - ..., and the terms
        // after 1/(4x^2) are too small to have impact on the result.
        adjustedExp > LN_OF_TWICE_X_ADJUSTED_EXP -> {
            val (lnVal, _, lnScale) = lnScaled(x.abs())
            val sum = lnVal + LN2_EXTENDED.divPow10(EXTENDED_SCALE - lnScale) + quarterInverseSquare(x, lnScale)
            raiseInexact(status)
            roundToDecimal128From256(sign, sum, -lnScale, mode, status, trueValue = JUST_ABOVE)
        }

        // Otherwise asinh(x) = ln(|x| + sqrt(x^2 + 1)). We form x^2 + 1
        // exactly and take its root to 76 digits.
        else -> {
            val (sqrtCoeff, sqrtExp) = sqrtScaledExtended(squarePlusOne(x, plus = true), squarePlusOneExp(x))
            val argCoeff = sqrtCoeff + multiplyUInt256ByPow10(x.coefficientToUInt256(), x.exponent - sqrtExp)
            val (lnVal, _, lnScale) = lnScaledUInt256(argCoeff, sqrtExp)
            raiseInexact(status)
            roundToDecimal128From256(sign, lnVal, -lnScale, mode, status)
        }
    }
}

/**
 * Return the inverse hyperbolic cosine of [x].
 *
 * Special cases:
 * - `acosh(1)` -> +0
 * - `acosh(x)` for x < 1 -> NaN
 */
@Ieee754("9.2")
fun acosh(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> acoshImpl(x, ctx.roundingMode, signals) }

private fun acoshImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan

    if (x < Decimal128.ONE) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }
    if (x.isInfinite) return Decimal128.POSITIVE_INFINITY
    if (x == Decimal128.ONE) return Decimal128.ZERO

    val adjustedExp = x.adjustedExponent

    // Near 1 we write x = 1 + t, and use acosh(1 + t) = sqrt(2t) * p(t).
    if (adjustedExp == 0) {
        val t = subtractImpl(x, Decimal128.ONE, mode, null)

        // For t below 1E-9 we take the root in decimal and add up the series
        // for p(t). The polynomial below keeps a fixed number of places after
        // the point, and that leaves too few digits of a t this small.
        if (t.adjustedExponent < -9) {
            val (coeff, exp) = acosNearOne(t.coefficientToUInt256(), t.exponent, hyperbolic = true)
            raiseInexact(status)
            return roundToDecimal128From256(false, coeff, exp, mode, status)
        }

        // For t < 0.1 we use a polynomial for p(t).
        if (t.adjustedExponent < -1) {
            val tBin = t.toBinaryFixed()
            val t2 = binaryFixedMul(tBin, tBin)
            val pEven = binaryHornerPoly(t2, ACOSH_EVEN_COEFFS)
            val pOdd = binaryHornerPoly(t2, ACOSH_ODD_COEFFS)
            val p = pEven - binaryFixedMul(tBin, pOdd)
            val sqrtTwoT = binaryFixedSqrt(shlUInt256(tBin, 1))
            val resultBin = binaryFixedMul(sqrtTwoT, p)
            val (decCoeff, decExp) = binaryFixedToDecimal(resultBin)
            raiseInexact(status)
            return roundToDecimal128From256(false, decCoeff, decExp, mode, status)
        }
    }

    return when {
        // For large x, acosh(x) = ln(2x) - 1/(4x^2) - ..., and the terms
        // after 1/(4x^2) are too small to have impact on the result.
        adjustedExp > LN_OF_TWICE_X_ADJUSTED_EXP -> {
            val (lnVal, _, lnScale) = lnScaled(x)
            val sum = lnVal + LN2_EXTENDED.divPow10(EXTENDED_SCALE - lnScale) - quarterInverseSquare(x, lnScale)
            raiseInexact(status)
            roundToDecimal128From256(false, sum, -lnScale, mode, status, trueValue = JUST_ABOVE)
        }

        // Otherwise acosh(x) = ln(x + sqrt(x^2 - 1)). We form x^2 - 1
        // exactly, so nothing cancels away near 1, and take its root to
        // 76 digits.
        else -> {
            val (sqrtCoeff, sqrtExp) = sqrtScaledExtended(squarePlusOne(x, plus = false), squarePlusOneExp(x))
            val argCoeff = sqrtCoeff + multiplyUInt256ByPow10(x.coefficientToUInt256(), x.exponent - sqrtExp)
            val (lnVal, _, lnScale) = lnScaledUInt256(argCoeff, sqrtExp)
            raiseInexact(status)
            roundToDecimal128From256(false, lnVal, -lnScale, mode, status)
        }
    }
}

/**
 * Return the inverse hyperbolic tangent of [x].
 *
 * Special cases:
 * - `atanh(±0)` -> ±0
 * - `atanh(±1)` -> ±Inf
 * - `atanh(x)` for |x| > 1 -> NaN
 */
@Ieee754("9.2")
fun atanh(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> atanhImpl(x, ctx.roundingMode, signals) }

private fun atanhImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }
    if (x.isZero) return zeroWithSignOf(x)

    val cmpAbs = compareAbsToOne(x)
    if (cmpAbs > 0) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }
    if (cmpAbs == 0) {
        raise(status, Signal.DIVISION_BY_ZERO)
        return if (x.isNegative) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
    }

    val sign = x.isNegative
    val adjustedExp = x.adjustedExponent
    val coeff = x.internalCoefficient

    return when {
        // For tiny x, atanh(x) = x + x^3/3 + ... and the cubic term is
        // negligible at this magnitude.
        adjustedExp < -Decimal128.PRECISION / 2 -> {
            // |atanh(x)| > |x| strictly (correction is positive).
            x.roundWithinHalfUlpAndRaise(exactCloserToZero = false, mode, status)
        }

        adjustedExp < -12 -> smallSeries(SmallSeries.ATANH, x, Decimal128.ONE, overPi = false, sign, mode, status)

        // For |x| < 0.1 we use a polynomial in x^2 for atanh(x)/x.
        adjustedExp < -1 -> {
            val xBin = x.toBinaryFixed()
            val t = binaryFixedMul(xBin, xBin)
            val p = binaryHornerPoly(t, ATANH_MINIMAX_COEFFS)
            val resultBin = binaryFixedMul(xBin, p)
            val (decCoeff, decExp) = binaryFixedToDecimal(resultBin)
            raiseInexact(status)
            roundToDecimal128From256(sign, decCoeff, decExp, mode, status)
        }

        // Otherwise atanh(x) = ln((1 + |x|)/(1 - |x|)) / 2. We form 1 + |x|
        // and 1 - |x| exactly, and divide them to 76 digits.
        else -> {
            val absExp = -x.exponent
            val c = coeff.toUInt256()
            val oneAtScale = pow10UInt256(absExp)
            val oneMinusX256 = oneAtScale - c
            val onePlusX256 = oneAtScale + c
            val divScale = EXTENDED_SCALE - onePlusX256.decimalDigits() + oneMinusX256.decimalDigits()
            val pow = pow10UInt256(divScale)
            val (numHi, numLo) = mul256x256Full(onePlusX256, pow)
            val ratioCoeff = divRem512by256(numHi, numLo, oneMinusX256).first
            val (lnVal, _, lnScale) = lnScaledUInt256(ratioCoeff, -divScale)
            val halved = lnVal.divRemScalar(2uL).first
            raiseInexact(status)
            roundToDecimal128From256(sign, halved, -lnScale, mode, status)
        }
    }
}

private fun sinhCoshScaled(xBin: UInt256): Triple<UInt256, UInt256, Int> {
    // The polynomials are accurate for s up to 0.5, which is 2^251 here. So we
    // halve x until it is below that, and double the argument back up as many
    // times at the end.
    val doublings = maxOf(0, xBin.bitLength() - 251)
    val sBin = shrUInt256(xBin, doublings)
    val t = binaryFixedMul(sBin, sBin)
    val sinhSBin = binaryFixedMul(sBin, binaryHornerPoly(t, SINH_MINIMAX_COEFFS))
    val coshSBin = binaryHornerPoly(t, COSH_MINIMAX_COEFFS)
    val (sinhDec76, _) = binaryFixedToDecimal(sinhSBin)
    val (coshDec76, _) = binaryFixedToDecimal(coshSBin)
    if (doublings == 0) return Triple(sinhDec76, coshDec76, EXTENDED_SCALE)

    // We do the doubling in decimal, with 70 digits after the point. That
    // leaves room in a UInt256 for 7 digits before it, and cosh(10) is only
    // about 11013.
    val trim = EXTENDED_SCALE - DOUBLING_SCALE
    var sinhVal = sinhDec76.divPow10(trim)
    var coshVal = coshDec76.divPow10(trim)

    // Each step doubles the argument, with sinh(2t) = 2 sinh(t) cosh(t) and
    // cosh(2t) = 2 cosh(t)^2 - 1.
    repeat(doublings) {
        val newSinh = multiplyUInt256BySmall(mulDivPow10(sinhVal, coshVal, DOUBLING_SCALE), 2uL)
        val newCosh = multiplyUInt256BySmall(mulDivPow10(coshVal, coshVal, DOUBLING_SCALE), 2uL) - POW10_70
        sinhVal = newSinh
        coshVal = newCosh
    }

    return Triple(sinhVal, coshVal, DOUBLING_SCALE)
}

private const val DOUBLING_SCALE = 70

private fun sinhViaExp(
    x: Decimal128,
    sign: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 = sinhCoshViaExp(x.abs(), sign, addTerms = false, mode, status)

private fun coshViaExp(
    x: Decimal128,
    mode: RoundingMode, status: Decimal128Status?,
): Decimal128 = sinhCoshViaExp(x.abs(), false, addTerms = true, mode, status)

/**
 * Return sinh(x), or cosh(x) when [addTerms] is set, for x >= 10, with the
 * sign [sign].
 */
private fun sinhCoshViaExp(
    absX: Decimal128,
    sign: Boolean,
    addTerms: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // From 1E5 on sinh and cosh overflow, so we don't bother.
    if (absX.adjustedExponent >= 5) return raiseOverflow(sign, mode, status)

    val xCoeff = absX.internalCoefficient
    val xExp = absX.exponent

    // We work out e^x and e^-x to about 76 digits, combine them and halve, so
    // only the final result is rounded.
    val (posCoeff, posExp) = expExtended(false, xCoeff, xExp)
    val (negCoeff, negExp) = expExtended(true, xCoeff, xExp)

    // exp(-x) is always the smaller of the two here, so lining it up with
    // exp(x) shifts it down. Whatever that drops sits dozens of digits below
    // the last digit we keep, so it cannot reach the rounding decision.
    val negAligned = negCoeff.divPow10(posExp - negExp)
    val combined = if (addTerms) posCoeff + negAligned else posCoeff - negAligned

    // Halving an odd sum cuts off half a unit, so we tell the rounding.
    val (half, rem) = combined.divRemScalar(2uL)
    raiseInexact(status)
    return roundToDecimal128From256(sign, half, posExp, mode, status,
        trueValue = if (rem == 0uL) EXACT else JUST_ABOVE)
}

// tanh(x) is very close to ±1 but never reaches it: it approaches the limit
// from below, so this is just the shared near-limit rounding.
private fun tanhNearOne(negative: Boolean, mode: RoundingMode): Decimal128 =
    nearLimitResult(negative, ONE_P34_D128, NEG_ONE_P34_D128, approachFromAbove = false, mode)

/**
 * Return tanh(x) for |x| >= 10. [sign] is the sign of x.
 */
private fun tanhViaExp(
    x: Decimal128, sign: Boolean,
    mode: RoundingMode, status: Decimal128Status?,
): Decimal128 {
    val absX = x.abs()

    // We use tanh(|x|) = 1 - c, with the correction c = 2/(e^(2|x|) + 1).

    // From 100 on, 1 - |tanh(x)| is far below half the gap under 1, so we
    // know how to round straight away. This also keeps 2x small enough for
    // expExtended.
    if (absX.adjustedExponent >= 2) {
        raiseInexact(status)
        return tanhNearOne(sign, mode)
    }

    // 2x is exact: the coefficient just doubles.
    val (eCoeff, eExp) = expExtended(false, absX.internalCoefficient shl 1, absX.exponent)

    // From about 88 on, e^(2x) is too big for the division below, and
    // 1 - |tanh(x)| is far below half the gap under 1 anyway.
    if (eExp > 0) {
        raiseInexact(status)
        return tanhNearOne(sign, mode)
    }

    // We work out c to 76 digits and round it up, so 1 - c never sits above
    // the truth.
    val denominator = eCoeff + pow10UInt256(-eExp)
    val (numHi, numLo) = mul256x256Full(TWO_EXTENDED, pow10UInt256(-eExp))
    val (quotient, remainder) = divRem512by256(numHi, numLo, denominator)
    val correction = if (remainder.isZero) quotient else quotient + UInt256.ONE

    // When c is below half the gap under 1, we know how to round.
    if (correction < TANH_HALF_SPACING_EXTENDED) {
        raiseInexact(status)
        return tanhNearOne(sign, mode)
    }

    raiseInexact(status)
    return roundToDecimal128From256(
        sign, ONE_EXTENDED - correction, -EXTENDED_SCALE,
        mode, status, trueValue = JUST_ABOVE,
    )
}

// Half the gap between 1 and the number just below it, at 76 digits after
// the point. Below 1 the numbers are 1E-34 apart, so this is 5E-35. Above 1
// the gap is ten times bigger.
private val TANH_HALF_SPACING_EXTENDED: UInt256 =
    multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, 5uL), EXTENDED_SCALE - 35)

private val TWO_EXTENDED: UInt256 = multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, 2uL), EXTENDED_SCALE)

/**
 * Return 1/(4x^2) with [scale] digits after the point, cut off, for
 * |x| >= 1E18.
 */
private fun quarterInverseSquare(x: Decimal128, scale: Int): UInt256 {
    val c = x.coefficientToUInt256()
    val cSquared = mul256x256Full(c, c).second
    val twoE = 2 * x.exponent
    return if (twoE >= 0) {
        // Once the divisor passes 10^scale the term is under one unit, and
        // the divisor itself might not fit, so just drop it.
        if (cSquared.decimalDigits() + twoE > scale) return UInt256.ZERO
        val divisor = multiplyUInt256BySmall(multiplyUInt256ByPow10(cSquared, twoE), 4uL)
        pow10UInt256(scale).divRem(divisor).first
    } else {
        // The numerator 10^(scale - 2e) can pass 77 digits, so build it in
        // 512 bits.
        val (hi, lo) = mul256x256Full(pow10UInt256(scale), pow10UInt256(-twoE))
        divRem512by256(hi, lo, multiplyUInt256BySmall(cSquared, 4uL)).first
    }
}

/**
 * Return x^2 + 1, or x^2 - 1 when [plus] is false, as an exact whole number
 * at the exponent that [squarePlusOneExp] gives, for 0.1 <= |x| < 1E18.
 *
 * With x = c * 10^e the square is c^2 * 10^(2e). For a negative e the one
 * becomes 10^(-2e) at that exponent, at most 10^68 next to a c^2 under
 * 10^68, so the sum fits. For e >= 0 the square is under 10^36 and the one
 * is just one.
 */
private fun squarePlusOne(x: Decimal128, plus: Boolean): UInt256 {
    val c = x.coefficientToUInt256()
    val square = mul256x256Full(c, c).second
    val e = x.exponent
    return if (e < 0) {
        // We count in units of 10^(2e), and 1 is 10^(-2e) of those. For
        // x = 1.5 that gives 225 + 100 units of 10^-2.
        val one = pow10UInt256(-2 * e)
        if (plus) square + one else square - one
    } else {
        val scaled = multiplyUInt256ByPow10(square, 2 * e)
        if (plus) scaled + UInt256.ONE else scaled - UInt256.ONE
    }
}

private fun squarePlusOneExp(x: Decimal128): Int = if (x.exponent < 0) 2 * x.exponent else 0
