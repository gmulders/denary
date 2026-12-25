package io.github.gmulders.denary.trig

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

private const val PI_SERIES_SCALE = EXTENDED_SCALE

// Up to this adjusted exponent, sinPi and tanPi return π*x.
private const val PI_TIMES_X_TOP = -(Decimal128.PRECISION + 5)

// Up to this adjusted exponent, sinPi and tanPi use the series.
private const val PI_SMALL_SERIES_TOP = -13

// sinPi skips the polynomial when x is closer than 1E-18 to a half-integer.
private const val SIN_PI_PEAK_CUTOFF = 18

/**
 * Return the sine of π * [x].
 *
 * Exact at integer and half-integer arguments.
 *
 * Special cases:
 * - `sinPi(±Inf)` -> qNaN
 * - `sinPi(±0)` -> ±0
 * - `sinPi(±n)` -> ±0 for a positive integer n
 */
@Ieee754("9.2")
fun sinPi(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> sinPiImpl(x, ctx.roundingMode, signals) }

private fun sinPiImpl(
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

    // For tiny x, sinPi(x) = π*x - (π*x)^3/6 + ... and the cubic term is
    // negligible at this magnitude.
    if (x.adjustedExponent <= PI_TIMES_X_TOP) {
        return piTimesX(x, mode, status)
    }

    // For small x the general path loses digits, because it keeps a fixed
    // number of decimals, so we sum the series instead.
    if (x.adjustedExponent <= PI_SMALL_SERIES_TOP) {
        return smallAngleSeries(x, isTan = false, mode, status)
    }

    val xNeg = x.isNegative
    val r = reduceMod2(x.abs())
    return when {
        r.isZero -> if (xNeg) Decimal128.NEGATIVE_ZERO else Decimal128.ZERO
        r == HALF_D128 -> if (xNeg) Decimal128.NEGATIVE_ONE else Decimal128.ONE
        r == Decimal128.ONE -> if (xNeg) Decimal128.NEGATIVE_ZERO else Decimal128.ZERO
        r == THREE_HALVES_D128 -> if (xNeg) Decimal128.ONE else Decimal128.NEGATIVE_ONE
        else -> {
            val (s, sinNeg) = foldSin(r)

            // Near a half-integer, sinPi(x) = ±(1 - (π*d)^2/2 + ...) for the
            // distance d. If d is tiny, the result is so close to ±1 that we
            // know how to round.
            val toHalf = subtract(HALF_D128, s)
            if (toHalf.adjustedExponent < -SIN_PI_PEAK_CUTOFF) {
                raiseInexact(status)
                // |sinPi(x)| < 1 strictly.
                return nearLimitResult(
                    sinNeg xor xNeg, ONE_P34_D128, NEG_ONE_P34_D128, false, mode,
                )
            }

            val resultScaled =
                if (s > QUARTER_D128) cosMinimax(computeAngleScaled(toHalf))
                else sinMinimax(computeAngleScaled(s))
            roundToDecimal128Scaled(resultScaled, sinNeg xor xNeg, mode, status)
        }
    }
}

/**
 * Return the cosine of π * [x].
 *
 * Exact at integer and half-integer arguments.
 *
 * Special cases:
 * - `cosPi(±Inf)` -> qNaN
 * - `cosPi(n + 0.5)` -> +0 for integer n
 */
@Ieee754("9.2")
fun cosPi(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> cosPiImpl(x, ctx.roundingMode, signals) }

private fun cosPiImpl(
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
    if (x.isZero) return Decimal128.ONE

    if (x.adjustedExponent < -Decimal128.PRECISION / 2 - 1) {
        // For tiny x, cosPi(x) = 1 - (π*x)^2/2 + ..., which is so close to 1
        // that we know how to round.
        raiseInexact(status)

        // cosPi(x) < 1 strictly.
        return nearLimitResult(false, ONE_P34_D128, ONE_P34_D128, false, mode)
    }

    val r = reduceMod2(x.abs())
    return when {
        r.isZero -> Decimal128.ONE
        r == HALF_D128 -> Decimal128.ZERO
        r == Decimal128.ONE -> Decimal128.NEGATIVE_ONE
        r == THREE_HALVES_D128 -> Decimal128.ZERO
        else -> {
            val (s, cosNeg, useSin) = foldCos(r)
            val angleScaled = computeAngleScaled(s)
            val resultScaled = if (useSin) sinMinimax(angleScaled) else cosMinimax(angleScaled)
            roundToDecimal128Scaled(resultScaled, cosNeg, mode, status)
        }
    }
}

/**
 * Return the tangent of π * [x].
 *
 * Exact at integer and quarter-integer arguments.
 *
 * Special cases:
 * - `tanPi(±Inf)` -> qNaN
 * - `tanPi(±0)` -> ±0
 * - `tanPi(n)` -> 0 with the sign of n for even n, the opposite sign for odd n
 * - `tanPi(n + 0.5)` -> +Inf for even n, -Inf for odd n
 */
@Ieee754("9.2")
fun tanPi(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> tanPiImpl(x, ctx.roundingMode, signals) }

private fun tanPiImpl(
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

    // For tiny x, tanPi(x) = π*x + (π*x)^3/3 + ... and the cubic term is
    // negligible at this magnitude.
    if (x.adjustedExponent <= PI_TIMES_X_TOP) {
        return piTimesX(x, mode, status)
    }

    // For small x the general path loses digits, because it keeps a fixed
    // number of decimals, so we sum the series instead.
    if (x.adjustedExponent <= PI_SMALL_SERIES_TOP) {
        return smallAngleSeries(x, isTan = true, mode, status)
    }

    val xNeg = x.isNegative
    val r = reduceMod2(x.abs())

    return when {
        r.isZero -> if (xNeg) Decimal128.NEGATIVE_ZERO else Decimal128.ZERO
        // At an odd integer the zero gets the sign opposite to x, as section
        // 9.2.1 asks.
        r == Decimal128.ONE -> if (xNeg) Decimal128.ZERO else Decimal128.NEGATIVE_ZERO
        // A half-integer is a pole. Section 9.2.1 gives the infinity the sign
        // of sinPi there: +Inf at 0.5 and -Inf at 1.5, the other way round
        // for negative x.
        r == HALF_D128 -> {
            raise(status, Signal.DIVISION_BY_ZERO)
            if (xNeg) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
        }
        r == THREE_HALVES_D128 -> {
            raise(status, Signal.DIVISION_BY_ZERO)
            if (xNeg) Decimal128.POSITIVE_INFINITY else Decimal128.NEGATIVE_INFINITY
        }
        r == QUARTER_D128 -> if (xNeg) Decimal128.NEGATIVE_ONE else Decimal128.ONE
        r == THREE_QUARTER_D128 -> if (xNeg) Decimal128.ONE else Decimal128.NEGATIVE_ONE
        r == FIVE_QUARTER_D128 -> if (xNeg) Decimal128.NEGATIVE_ONE else Decimal128.ONE
        r == SEVEN_QUARTER_D128 -> if (xNeg) Decimal128.ONE else Decimal128.NEGATIVE_ONE
        else -> {
            val (s, sinNeg) = foldSin(r)
            val (_, cosNeg) = foldCos(r)
            val tanNeg = sinNeg xor cosNeg xor xNeg

            // Near s = 0.5 the cosine of π*s is tiny and loses digits, so above
            // 0.25 we use tan(π*s) = cos(π*d)/sin(π*d) with d = 0.5 - s.
            val useComplement = s > QUARTER_D128
            val angle = if (useComplement) subtract(HALF_D128, s) else s

            val angleScaled = computeAngleScaled(angle)
            val rBin = decimalToBinaryFixed(angleScaled, -PI_SERIES_SCALE)
            val (sinBin, cosBin) = sinCosBinary(rBin)
            val (sinScaled, _) = binaryFixedToDecimal(sinBin)
            val (cosScaled, _) = binaryFixedToDecimal(cosBin)

            val (quotient, exp) = if (useComplement) {
                divideExtended(cosScaled, sinScaled, PI_SERIES_SCALE)
            } else {
                divideExtended(sinScaled, cosScaled, PI_SERIES_SCALE)
            }

            roundToDecimal128Scaled(quotient, tanNeg, mode, status, scale = -exp)
        }
    }
}

/**
 * Return the arc sine of [x], divided by π.
 *
 * Result in half-revolutions, range [-0.5, 0.5].
 *
 * Special cases:
 * - `asinPi(±0)` -> ±0
 * - `asinPi(x)` for |x| > 1 -> qNaN
 */
@Ieee754("9.2")
fun asinPi(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> asinPiImpl(x, ctx.roundingMode, signals) }

private fun asinPiImpl(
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

    val cmp = compareAbsToOne(x)
    if (cmp > 0) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }
    if (cmp == 0) {
        return if (x.isNegative) NEG_HALF_D128 else HALF_D128
    }

    val xNeg = x.isNegative
    val xAdj = x.adjustedExponent

    // Near |x| = 1 we use asinPi(x) = 0.5 - acos(|x|)/π, with acos from the
    // series in acosNearOne, because the general path loses digits there.
    if (xAdj == -1 && canUseAcosNearOne(x.internalCoefficient, x.exponent)) {
        val epsilon = pow10UInt256(-x.exponent) - x.internalCoefficient.toUInt256()
        val (acosCoeff, acosExp) = acosNearOne(epsilon, x.exponent)
        val acosAtScale = acosCoeff.divPow10(-(acosExp + EXTENDED_SCALE))
        val acosOverPi = divideByPiScaled(acosAtScale)
        val halfScaled = multiplyUInt256ByPow10(UInt256.FIVE, EXTENDED_SCALE - 1)
        return roundToDecimal128Scaled(halfScaled - acosOverPi, xNeg, mode, status)
    }

    return when {
        // For tiny x we add up the series of asin(x) and divide by π, because
        // x^3/6 can still decide which way x/π rounds.
        xAdj < -12 ->
            smallSeries(SmallSeries.ASIN, x, Decimal128.ONE, overPi = true, xNeg, mode, status)

        // For |x| < 0.1: we don't need to use the table, because x/sqrt(1-x^2)
        // stays within the bounds of the minimax polynomial.
        xAdj < -1 -> {
            val xBin = x.toBinaryFixed()
            val xSq = binaryFixedMul(xBin, xBin)
            val oneMinusXSq = BINARY_ONE - xSq
            val sqrtBin = binaryFixedSqrt(oneMinusXSq)
            val ratioBin = binaryFixedDivide(xBin, sqrtBin)
            val atanBin = atanBinary(ratioBin)
            val (atanScaled, _) = binaryFixedToDecimal(atanBin)
            val resultScaled = divideByPiScaled(atanScaled)
            roundToDecimal128Scaled(resultScaled, xNeg, mode, status)
        }

        // General: asinPi(x) = atan(x / sqrt(1-x^2)) / π.
        else -> {
            val resultScaled = divideByPiScaled(asinGeneralScaled(x))
            roundToDecimal128Scaled(resultScaled, xNeg, mode, status)
        }
    }
}

/**
 * Return the arc cosine of [x], divided by π.
 *
 * Result in half-revolutions, range [0, 1].
 *
 * Special cases:
 * - `acosPi(1)` -> +0
 * - `acosPi(x)` for |x| > 1 -> qNaN
 */
@Ieee754("9.2")
fun acosPi(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> acosPiImpl(x, ctx.roundingMode, signals) }

private fun acosPiImpl(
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

    val cmp = compareAbsToOne(x)
    if (cmp > 0) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }

    if (!x.isNegative && cmp == 0) return Decimal128.ZERO
    if (x.isNegative && cmp == 0) return Decimal128.ONE
    if (x.isZero) return HALF_D128

    // For tiny x, acosPi(x) = 0.5 - x/π - ..., which is so close to 0.5 that
    // we know how to round.
    if (x.adjustedExponent < -Decimal128.PRECISION) {
        raiseInexact(status)
        // acosPi(x) < 0.5 for x > 0, and acosPi(x) > 0.5 for x < 0.
        return nearLimitResult(false, HALF_P34_D128, HALF_P34_D128, x.isNegative, mode)
    }

    val coeff = x.internalCoefficient
    val exp = x.exponent

    // Positive x close to 1: with ε = 1-x (exact) below 1E-9, acosPi(x) is
    // sqrt(2*ε) * (1 + ε/12 + 3 * ε^2/160 + ...) / π.
    if (!x.isNegative && x.adjustedExponent == -1 && canUseAcosNearOne(coeff, exp)) {
        val epsilon = pow10UInt256(-exp) - coeff.toUInt256()
        val (acosCoeff, acosExp) = acosNearOne(epsilon, exp)
        val acosAtScale = acosCoeff.divPow10(-(acosExp + EXTENDED_SCALE))
        val resultScaled = divideByPiScaled(acosAtScale)
        return roundToDecimal128Scaled(resultScaled, false, mode, status)
    }

    // For |x| < 0.1: compute asin(x) in binary, then
    // acosPi(x) = (π/2 - asin(x))/π. The general path below would lose digits
    // of a small x.
    if (x.adjustedExponent < -1) {
        val xBin = x.toBinaryFixed()
        val xSq = binaryFixedMul(xBin, xBin)
        val sqrtBin = binaryFixedSqrt(BINARY_ONE - xSq)
        val asinBin = atanBinary(binaryFixedDivide(xBin, sqrtBin))
        val acosBin = if (x.isNegative) PI_HALF_BIN + asinBin else PI_HALF_BIN - asinBin
        val (acosScaled, _) = binaryFixedToDecimal(acosBin)
        return roundToDecimal128Scaled(divideByPiScaled(acosScaled), false, mode, status)
    }

    // General: acosPi(x) = 2 * atan(sqrt((1-x)/(1+x))) / π, and negative x
    // reflects through acosPi(-y) = 1 - acosPi(y) so the ratio stays below 1.
    val doubled = acosGeneralScaled(x.toWorkingScale())
    val overPi = divideByPiScaled(doubled)
    val resultScaled = if (x.isNegative) ONE_EXTENDED - overPi else overPi

    return roundToDecimal128Scaled(resultScaled, false, mode, status)
}

/**
 * Return the arc tangent of [x], divided by π.
 *
 * Result in half-revolutions, range [-0.5, 0.5].
 *
 * Special cases:
 * - `atanPi(±0)` -> ±0
 */
@Ieee754("9.2")
fun atanPi(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> atanPiImpl(x, ctx.roundingMode, signals) }

private fun atanPiImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) {
        return if (x.isNegative) NEG_HALF_D128 else HALF_D128
    }
    if (x.isZero) return zeroWithSignOf(x)

    val cmpAbs = compareAbsToOne(x)
    if (cmpAbs == 0) {
        return if (x.isNegative) NEG_QUARTER_D128 else QUARTER_D128
    }

    val xNeg = x.isNegative
    val adjustedExp = x.adjustedExponent

    return when {
        // For tiny x we add up the series of atan(x) and divide by π, because
        // x^3/3 can still decide which way x/π rounds.
        adjustedExp < -12 ->
            smallSeries(SmallSeries.ATAN, x, Decimal128.ONE, overPi = true, xNeg, mode, status)

        // For very large x, atanPi(x) = ±(0.5 - 1/(π*|x|) + ...), which is
        // so close to ±0.5 that we know how to round.
        adjustedExp > ATAN_HALF_PI_ADJUSTED_EXP -> {
            raiseInexact(status)
            // |atanPi(x)| < 0.5 strictly.
            nearLimitResult(xNeg, HALF_P34_D128, NEG_HALF_P34_D128, false, mode)
        }

        // For |x| < 0.1 we don't need the table, because x itself stays within
        // the bounds of the minimax polynomial.
        adjustedExp < -1 -> {
            val xBin = x.toBinaryFixed()
            val atanBin = atanBinary(xBin)
            val (atanScaled, _) = binaryFixedToDecimal(atanBin)
            val resultScaled = divideByPiScaled(atanScaled)
            roundToDecimal128Scaled(resultScaled, xNeg, mode, status)
        }

        // General: atanPi(x) = atan(x) / π.
        else -> {
            val atanScaled = atanCoreExtended(x.coefficientToUInt256(), x.exponent)
            val resultScaled = divideByPiScaled(atanScaled)
            roundToDecimal128Scaled(resultScaled, xNeg, mode, status)
        }
    }
}

/**
 * Return the arc tangent of [y]/[x], divided by π, in the quadrant given by
 * the signs of [x] and [y].
 *
 * Result in half-revolutions, range [-1, 1].
 *
 * Special cases:
 * - `atan2Pi(±Inf, +Inf)` -> ±1/4
 * - `atan2Pi(±Inf, -Inf)` -> ±3/4
 * - `atan2Pi(±Inf, finite)` -> ±1/2
 * - `atan2Pi(±finite, +Inf)` -> ±0
 * - `atan2Pi(±finite, -Inf)` -> ±1
 * - `atan2Pi(±0, -0)` -> ±1
 * - `atan2Pi(±0, +0)` -> ±0
 * - `atan2Pi(±0, x)` -> ±0 for x > 0, ±1 for x < 0
 * - `atan2Pi(y, ±0)` -> +1/2 for y > 0, -1/2 for y < 0
 */
@Ieee754("9.2")
fun atan2Pi(
    y: Decimal128,
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> atan2PiImpl(y, x, ctx.roundingMode, signals) }

private fun atan2PiImpl(
    y: Decimal128,
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (y.isNaN || x.isNaN) return propagateNaN(y, x, status)

    val yNeg = y.isNegative
    val xNeg = x.isNegative

    if (y.isInfinite && x.isInfinite) return when {
        xNeg && yNeg -> NEG_THREE_QUARTER_D128   // atan2(-Inf, -Inf) / π = -3/4
        xNeg         -> THREE_QUARTER_D128       // atan2(+Inf, -Inf) / π = +3/4
        yNeg         -> NEG_QUARTER_D128         // atan2(-Inf, +Inf) / π = -1/4
        else         -> QUARTER_D128             // atan2(+Inf, +Inf) / π = +1/4
    }

    if (y.isInfinite) return if (yNeg) NEG_HALF_D128 else HALF_D128

    if (x.isInfinite) return when {
        xNeg && yNeg -> Decimal128.NEGATIVE_ONE  // atan2(-y, -Inf) / π = -1
        xNeg         -> Decimal128.ONE           // atan2(+y, -Inf) / π = +1
        yNeg         -> Decimal128.NEGATIVE_ZERO // atan2(-y, +Inf) / π = -0
        else         -> Decimal128.ZERO          // atan2(+y, +Inf) / π = +0
    }

    if (y.isZero) return when {
        xNeg && yNeg -> Decimal128.NEGATIVE_ONE  // atan2(-0, -x) / π = -1
        xNeg         -> Decimal128.ONE           // atan2(+0, -x) / π = +1
        yNeg         -> Decimal128.NEGATIVE_ZERO // atan2(-0, +x) / π = -0
        else         -> Decimal128.ZERO          // atan2(+0, +x) / π = +0
    }

    if (x.isZero) return if (yNeg) NEG_HALF_D128 else HALF_D128

    val absY = y.abs()
    val absX = x.abs()

    if (absY == absX) return when {
        xNeg && yNeg -> NEG_THREE_QUARTER_D128   // |y| == |x|, third quadrant
        xNeg         -> THREE_QUARTER_D128       // |y| == |x|, second quadrant
        yNeg         -> NEG_QUARTER_D128         // |y| == |x|, fourth quadrant
        else         -> QUARTER_D128             // |y| == |x|, first quadrant
    }

    val yAdj = y.adjustedExponent
    val xAdj = x.adjustedExponent

    // When |y| is much bigger than |x|, atan2Pi(y, x) = ±(0.5 - x/(π*|y|) + ...),
    // which is so close to ±0.5 that we know how to round.
    if (yAdj - xAdj > Decimal128.PRECISION) {
        raiseInexact(status)
        // |atan2Pi(y, x)| < 0.5 for x > 0, and > 0.5 for x < 0.
        return nearLimitResult(yNeg, HALF_P34_D128, NEG_HALF_P34_D128, xNeg, mode)
    }

    // When x is negative and |x| is much bigger than |y|,
    // atan2Pi(y, x) = ±(1 - |y/x|/π + ...), which is so close to ±1 that we
    // know how to round.
    if (xAdj - yAdj > Decimal128.PRECISION && xNeg) {
        raiseInexact(status)
        // |atan2Pi(y, x)| < 1 strictly.
        return nearLimitResult(yNeg, ONE_P34_D128, NEG_ONE_P34_D128, false, mode)
    }

    // From here on we work with r = |y/x|, at 76 digits.
    val (ratioCoeff, ratioExp) = divideScaled(absY, absX, extendedQuotientScale(absX))
    val ratioAdjustedExp = ratioExp + ratioCoeff.decimalDigits() - 1

    return when {
        // Small positive-x ratios: the general path below loses a digit
        // per decade, so under 1E-6 we add up the series of atan(y/x) and
        // divide by π.
        ratioAdjustedExp < -6 && !xNeg -> smallSeries(SmallSeries.ATAN, y, x, overPi = true, yNeg, mode, status)

        // General: compute atan(|y/x|) / π, adjust for quadrant.
        else -> {
            val atanScaled = atanCoreExtended(ratioCoeff, ratioExp)

            val resultScaled = if (!xNeg) {
                divideByPiScaled(atanScaled)
            } else {
                // Quadrants II/III: result = 1 - atan/π
                ONE_EXTENDED - divideByPiScaled(atanScaled)
            }
            roundToDecimal128Scaled(resultScaled, yNeg, mode, status)
        }
    }
}

private fun sinMinimax(angleScaled: UInt256): UInt256 {
    val rBin = decimalToBinaryFixed(angleScaled, -PI_SERIES_SCALE)
    val (sinBin, _) = sinCosBinary(rBin)
    val (dec, _) = binaryFixedToDecimal(sinBin)
    return dec
}

private fun cosMinimax(angleScaled: UInt256): UInt256 {
    val rBin = decimalToBinaryFixed(angleScaled, -PI_SERIES_SCALE)
    val (_, cosBin) = sinCosBinary(rBin)
    val (dec, _) = binaryFixedToDecimal(cosBin)
    return dec
}

/**
 * Reduce [x] modulo 2.
 *
 * [x] must be non-negative.
 */
private fun reduceMod2(x: Decimal128): Decimal128 {
    if (x < TWO_D128) return x

    val exp = x.exponent
    if (exp >= 1) return Decimal128.ZERO
    if (exp == 0) {
        val isOdd = x.coeffLo and 1uL == 1uL
        return if (isOdd) Decimal128.ONE else Decimal128.ZERO
    }

    return fmod(x, TWO_D128)
}

/**
 * Fold r ∈ [0, 2) to s ∈ [0, 0.5], with sinPi(r) = ±sin(π*s).
 */
private fun foldSin(r: Decimal128): Pair<Decimal128, Boolean> =
    when {
        r <= HALF_D128 -> r to false
        r <= Decimal128.ONE -> subtract(Decimal128.ONE, r) to false
        r <= THREE_HALVES_D128 -> subtract(r, Decimal128.ONE) to true
        else -> subtract(TWO_D128, r) to true
    }

/**
 * Fold r ∈ [0, 2) to s ∈ [0, 0.25] and return (s, negative, useSin), with
 * cosPi(r) = ±cos(π*s), or ±sin(π*s) when useSin is set.
 *
 * We stop at 0.25 because near 0.5 the cosine is tiny and loses digits.
 */
private fun foldCos(r: Decimal128): Triple<Decimal128, Boolean, Boolean> {
    if (r <= HALF_D128) {
        // r ∈ [0, 0.5]: cos(πr) positive
        return if (r <= QUARTER_D128)
            Triple(r, false, false)                          // cos(πr)
        else
            Triple(subtract(HALF_D128, r), false, true)      // sin(π(0.5-r))
    }

    if (r <= Decimal128.ONE) {
        // r ∈ (0.5, 1]: cos(πr) = -cos(π(1-r)), and (1-r) ∈ [0, 0.5)
        val a = subtract(Decimal128.ONE, r)
        return if (a <= QUARTER_D128)
            Triple(a, true, false)                           // -cos(πa)
        else
            Triple(subtract(HALF_D128, a), true, true)       // -sin(π(0.5-a))
    }

    if (r <= THREE_HALVES_D128) {
        // r ∈ (1, 1.5]: cos(πr) = -cos(π(r-1)), and (r-1) ∈ (0, 0.5]
        val a = subtract(r, Decimal128.ONE)
        return if (a <= QUARTER_D128)
            Triple(a, true, false)                           // -cos(πa)
        else
            Triple(subtract(HALF_D128, a), true, true)       // -sin(π(0.5-a))
    }

    // r ∈ (1.5, 2): cos(πr) = cos(π(2-r)), and (2-r) ∈ (0, 0.5)
    val a = subtract(TWO_D128, r)
    return if (a <= QUARTER_D128)
        Triple(a, false, false)                              // cos(πa)
    else
        Triple(subtract(HALF_D128, a), false, true)          // sin(π(0.5-a))
}

private fun divideByPiScaled(valueScaled: UInt256): UInt256 {
    val (hi, lo) = mul256x256Full(valueScaled, ONE_EXTENDED)
    return divRem512by256(hi, lo, PI_SCALED).first
}

private fun computeAngleScaled(s: Decimal128): UInt256 =
    mulDivPow10(
        a = multiplyUInt256ByPow10(s.coefficientToUInt256(), PI_SERIES_SCALE + s.exponent),
        b = PI_SCALED,
        n = PI_SERIES_SCALE,
    )

/** Multiply [x] by [factor] (a scaled constant) and round to Decimal128. */
private fun multiplyScaledAndRoundInexact(
    x: Decimal128,
    factor: UInt256,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val coeff = x.internalCoefficient
    val target = Decimal128.PRECISION + 2
    val (hi, lo) = mul256x256Full(coeff.toUInt256(), factor)
    val trim = coeff.decimalDigits() + PI_SERIES_SCALE - target
    val result = divRem512byPow10(hi, lo, trim)
    val resultExp = x.exponent - PI_SERIES_SCALE + trim
    return roundToDecimal128(
        sign = x.isNegative, coefficient = result.toUInt128(), exponent = resultExp,
        trueValue = JUST_ABOVE, mode = mode, status = status,
    )
}

/**
 * Return sinPi or tanPi of a small [x] from the series.
 */
private fun smallAngleSeries(
    x: Decimal128,
    isTan: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // sin(t) = t * (1 - t^2/6 + t^4/120 - ...) and
    // tan(t) = t * (1 + t^2/3 + 2*t^4/15 + ...), with t = π*x.
    val coeff = x.internalCoefficient
    val digits = coeff.decimalDigits()
    // π * coeff has 76 or 77 digits more than coeff. We drop the last
    // `digits` of them, so theta keeps 76 or 77 digits however small x is.
    val (piHi, piLo) = mul256x256Full(coeff.toUInt256(), PI_SCALED)
    val theta = divRem512byPow10(piHi, piLo, digits)
    val thetaExp = x.exponent - PI_SERIES_SCALE + digits

    // The factor in brackets is close to 1, so the fixed scale 10^-76 is good
    // enough. Bringing t^2 to that scale takes two divides, because one divide
    // can drop at most 77 digits.
    val (sqHi, sqLo) = mul256x256Full(theta, theta)
    val drop = -(2 * thetaExp + PI_SERIES_SCALE)
    val square = divRem512byPow10(sqHi, sqLo, UInt256.MAX_DIGITS).divPow10(drop - UInt256.MAX_DIGITS)
    val fourth = mulDivPow10(square, square, PI_SERIES_SCALE)
    val sixth = mulDivPow10(fourth, square, PI_SERIES_SCALE)

    // With t^2 under 1E-23 the next terms are under 1E-90 of the result, so
    // three correction terms are enough.
    val factor = if (isTan) {
        ONE_EXTENDED + square.divRemScalar(3uL).first +
            multiplyUInt256BySmall(fourth, 2uL).divRemScalar(15uL).first +
            multiplyUInt256BySmall(sixth, 17uL).divRemScalar(315uL).first
    } else {
        ONE_EXTENDED - square.divRemScalar(6uL).first + fourth.divRemScalar(120uL).first -
            sixth.divRemScalar(5040uL).first
    }
    val result = mulDivPow10(theta, factor, PI_SERIES_SCALE)
    return roundToDecimal128Scaled(result, x.isNegative, mode, status, scale = -thetaExp)
}

private fun piTimesX(x: Decimal128, mode: RoundingMode, status: Decimal128Status?) =
    multiplyScaledAndRoundInexact(x, PI_SCALED, mode, status)
