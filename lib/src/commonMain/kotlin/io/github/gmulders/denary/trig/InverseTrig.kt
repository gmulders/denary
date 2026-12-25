package io.github.gmulders.denary.trig

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import io.github.gmulders.denary.internal.TrueValue.JUST_BELOW

/**
 * Return the arc tangent of [x], in radians.
 *
 * Special cases:
 * - `atan(±0)` -> ±0
 */
@Ieee754("9.2")
fun atan(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> atanImpl(x, ctx.roundingMode, signals) }

private fun atanImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) {
        raiseInexact(status)
        return piHalfResult(x.isNegative, mode)
    }
    if (x.isZero) return zeroWithSignOf(x)

    val xNeg = x.isNegative
    val adjustedExp = x.adjustedExponent

    return when {
        // For tiny x, atan(x) = x - x^3/3 + ... and the cubic term is
        // negligible at this magnitude.
        adjustedExp < -Decimal128.PRECISION / 2 -> {
            // |atan(x)| < |x| strictly.
            x.roundWithinHalfUlpAndRaise(exactCloserToZero = true, mode, status)
        }

        adjustedExp < -12 -> smallSeries(SmallSeries.ATAN, x, Decimal128.ONE, overPi = false, xNeg, mode, status)

        // For |x| < 0.1 we don't need the table, because x itself stays within
        // the bounds of the minimax polynomial.
        adjustedExp < -1 -> {
            val xBin = x.toBinaryFixed()
            val atanBin = atanBinary(xBin)
            val (decCoeff, decExp) = binaryFixedToDecimal(atanBin)
            raiseInexact(status)
            roundToDecimal128From256(xNeg, decCoeff, decExp, mode, status)
        }

        // For very large x, atan(x) -> ±π/2.
        adjustedExp > ATAN_HALF_PI_ADJUSTED_EXP -> {
            raiseInexact(status)
            piHalfResult(xNeg, mode)
        }

        // General path: compute via table lookup and minimax.
        else -> {
            val resultScaled = atanCoreExtended(x.coefficientToUInt256(), x.exponent)
            roundToDecimal128Scaled(resultScaled, xNeg, mode, status)
        }
    }
}

/**
 * Return the arc sine of [x], in radians.
 *
 * Special cases:
 * - `asin(±0)` -> ±0
 * - `asin(x)` for |x| > 1 -> NaN
 */
@Ieee754("9.2")
fun asin(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> asinImpl(x, ctx.roundingMode, signals) }

private fun asinImpl(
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
        raiseInexact(status)
        return piHalfResult(x.isNegative, mode)
    }

    val xNeg = x.isNegative
    val adjustedExp = x.adjustedExponent

    // Near |x| = 1 we use asin(x) = π/2 - acos(|x|), with acos from the series
    // in acosNearOne. The general path below is less precise when we get
    // closer to 1.
    if (adjustedExp == -1 && canUseAcosNearOne(x.internalCoefficient, x.exponent)) {
        val epsilon = pow10UInt256(-x.exponent) - x.internalCoefficient.toUInt256()
        val (acosCoeff, acosExp) = acosNearOne(epsilon, x.exponent)
        val acosAtScale = acosCoeff.divPow10(-(acosExp + EXTENDED_SCALE))
        return roundToDecimal128Scaled(PI_HALF_SCALED - acosAtScale, xNeg, mode, status)
    }

    return when {
        // For tiny x, asin(x) = x + x^3/6 + ... and the cubic term is
        // negligible at this magnitude.
        adjustedExp < -Decimal128.PRECISION / 2 -> {
            // |asin(x)| > |x| strictly (correction is positive).
            x.roundWithinHalfUlpAndRaise(exactCloserToZero = false, mode, status)
        }

        adjustedExp < -12 -> smallSeries(SmallSeries.ASIN, x, Decimal128.ONE, overPi = false, xNeg, mode, status)

        // For |x| < 0.1: we don't need to use the table, because x/sqrt(1-x^2)
        // stays within the bounds of the minimax polynomial.
        adjustedExp < -1 -> {
            val xBin = x.toBinaryFixed()
            val xSq = binaryFixedMul(xBin, xBin)
            val oneMinusXSq = BINARY_ONE - xSq
            val sqrtBin = binaryFixedSqrt(oneMinusXSq)
            val ratioBin = binaryFixedDivide(xBin, sqrtBin)
            val asinBin = atanBinary(ratioBin)
            val (decCoeff, decExp) = binaryFixedToDecimal(asinBin)
            raiseInexact(status)
            roundToDecimal128From256(xNeg, decCoeff, decExp, mode, status)
        }

        // General: asin(x) = atan(x / sqrt(1 - x^2)).
        else -> roundToDecimal128Scaled(asinGeneralScaled(x), xNeg, mode, status)
    }
}

/**
 * Return asin(|x|) at EXTENDED_SCALE, for 0.1 <= |x| < 1, as
 * atan(|x| / sqrt(1 - x^2)).
 */
internal fun asinGeneralScaled(x: Decimal128): UInt256 {
    val xBin = x.toBinaryFixed()
    val sqrtBin = binaryFixedSqrt(BINARY_ONE - binaryFixedMul(xBin, xBin))
    return if (xBin <= sqrtBin) {
        val (c, e) = binaryFixedToDecimal(binaryFixedDivide(xBin, sqrtBin))
        atanCoreExtended(c, e)
    } else {
        // Past 1/sqrt(2), |x| / sqrt(1 - x^2) is above 1, so we take its
        // reciprocal and use atan(t) = π/2 - atan(1/t).
        val (c, e) = binaryFixedToDecimal(binaryFixedDivide(sqrtBin, xBin))
        PI_HALF_SCALED - atanCoreExtended(c, e)
    }
}

/**
 * Return acos(a) at EXTENDED_SCALE as 2 * atan(sqrt((1 - a) / (1 + a))), where
 * a is [absScaled] at WORKING_SCALE, in [0, 1].
 */
internal fun acosGeneralScaled(absScaled: UInt256): UInt256 {
    val oneMinusAbs = ONE_SCALED - absScaled
    val onePlusAbs = ONE_SCALED + absScaled
    val (numHi, numLo) = mul256x256Full(oneMinusAbs, ONE_EXTENDED)
    val ratioScaled = divRem512by256(numHi, numLo, onePlusAbs).first
    val rootBin = binaryFixedSqrt(decimalToBinaryFixed(ratioScaled, -EXTENDED_SCALE))
    val (c, e) = binaryFixedToDecimal(rootBin)
    return multiplyUInt256BySmall(atanCoreExtended(c, e), 2uL)
}

/**
 * Return the arc cosine of [x], in radians.
 *
 * Special cases:
 * - `acos(1)` -> +0
 * - `acos(x)` for |x| > 1 -> NaN
 */
@Ieee754("9.2")
fun acos(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> acosImpl(x, ctx.roundingMode, signals) }

private fun acosImpl(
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
    if (cmp == 0) {
        if (!x.isNegative) return Decimal128.ZERO
        raiseInexact(status)
        return piResult(false, mode)
    }

    val xCoeff = x.internalCoefficient
    val exp = x.exponent

    return when {
        // For tiny x, acos(x) = π/2 - x - ..., which rounds the same as π/2.
        // The rounded π/2 sits about 0.44 ULP below the true value, so a
        // negative x, which pushes the result up, has about 0.06 ULP of room
        // before the rounding tips. One ULP of π/2 is 1E-33, so that room is
        // about 6E-35, and the cutoff at 1E-35 stays below it.
        x.adjustedExponent < -Decimal128.PRECISION - 1 -> {
            raiseInexact(status)
            piHalfResult(false, mode)
        }

        // For |x| < 0.1: compute asin(x) in binary, then acos(x) = π/2 - asin(x).
        x.adjustedExponent < -1 -> {
            val xBin = x.toBinaryFixed()
            val xSq = binaryFixedMul(xBin, xBin)
            val oneMinusXSq = BINARY_ONE - xSq
            val sqrtBin = binaryFixedSqrt(oneMinusXSq)
            val ratioBin = binaryFixedDivide(xBin, sqrtBin)
            val asinBin = atanBinary(ratioBin)
            val acosBin = if (x.isNegative) PI_HALF_BIN + asinBin else PI_HALF_BIN - asinBin
            val (decCoeff, decExp) = binaryFixedToDecimal(acosBin)
            raiseInexact(status)
            roundToDecimal128From256(false, decCoeff, decExp, mode, status)
        }

        // Positive x close to 1: with ε = 1-x (exact),
        // acos(x) = sqrt(2*ε) * (1 + ε/12 + 3 * ε^2/160 + ...).
        !x.isNegative && x.adjustedExponent == -1 && canUseAcosNearOne(xCoeff, exp) -> {
            val epsilon = pow10UInt256(-exp) - xCoeff.toUInt256()
            val (resultCoeff, resultExp) = acosNearOne(epsilon, exp)
            raiseInexact(status)
            roundToDecimal128From256(false, resultCoeff, resultExp, mode, status)
        }

        // General: acos(x) = 2 * atan(sqrt((1-x)/(1+x))), and negative x
        // reflects through acos(-y) = π - acos(y) so the ratio stays below 1.
        else -> {
            val twiceAtan = acosGeneralScaled(x.toWorkingScale())
            val resultScaled = if (x.isNegative) PI_SCALED - twiceAtan else twiceAtan
            roundToDecimal128Scaled(resultScaled, false, mode, status)
        }
    }
}

/**
 * Return `true` if |x|, given as [xCoeff] * 10^[exp], is close enough to 1 for
 * the series in acosNearOne, that is when 1 - |x| is below 1E-9.
 */
internal fun canUseAcosNearOne(xCoeff: UInt128, exp: Int): Boolean {
    val epsilon = pow10UInt256(-exp) - xCoeff.toUInt256()
    return epsilon.decimalDigits() + exp - 1 < -9
}

/**
 * Return the arc tangent of [y]/[x], in radians, in the quadrant given by the
 * signs of [x] and [y].
 *
 * Special cases:
 * - `atan2(±Inf, +Inf)` -> ±π/4
 * - `atan2(±Inf, -Inf)` -> ±3π/4
 * - `atan2(±Inf, finite)` -> ±π/2
 * - `atan2(±finite, +Inf)` -> ±0
 * - `atan2(±finite, -Inf)` -> ±π
 * - `atan2(±0, -0)` -> ±π
 * - `atan2(±0, +0)` -> ±0
 * - `atan2(±0, x)` -> ±0 for x > 0, ±π for x < 0
 * - `atan2(y, ±0)` -> +π/2 for y > 0, -π/2 for y < 0
 */
@Ieee754("9.2")
fun atan2(
    y: Decimal128,
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> atan2Impl(y, x, ctx.roundingMode, signals) }

private fun atan2Impl(
    y: Decimal128,
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (y.isNaN || x.isNaN) return propagateNaN(y, x, status)

    val yNeg = y.isNegative
    val xNeg = x.isNegative

    if (y.isInfinite && x.isInfinite) {
        raiseInexact(status)
        return if (xNeg) roundConstant(THREE_PI_OVER_4_SCALED, yNeg, mode)
            else roundConstant(PI_OVER_4_SCALED, yNeg, mode)
    }

    if (y.isInfinite) {
        raiseInexact(status)
        return piHalfResult(yNeg, mode)
    }

    if (x.isInfinite) {
        if (xNeg) {
            raiseInexact(status)
            return piResult(yNeg, mode)
        } else {
            return if (yNeg) Decimal128.NEGATIVE_ZERO else Decimal128.ZERO
        }
    }

    if (y.isZero) {
        return if (xNeg) {
            raiseInexact(status)
            piResult(yNeg, mode)
        } else {
            if (yNeg) Decimal128.NEGATIVE_ZERO else Decimal128.ZERO
        }
    }

    if (x.isZero) {
        raiseInexact(status)
        return piHalfResult(yNeg, mode)
    }

    // Calculate |y/x|, so that we can switch on this ratio below. The branches
    // below do not use this value; they recalculate in the precision that they
    // need.
    val absY = y.abs()
    val absX = x.abs()
    val absRatio = divide(absY, absX)

    if (absRatio.isInfinite) {
        raiseInexact(status)
        return piHalfResult(yNeg, mode)
    }

    if (absRatio.isZero) {
        // |y/x| underflowed to zero. For x < 0, the result is ±π.
        // For x > 0, the result is y/x, which underflows.
        if (xNeg) {
            raiseInexact(status)
            return piResult(yNeg, mode)
        }
        return raiseUnderflow(yNeg, mode, status)
    }

    val ratioAdjExp = absRatio.adjustedExponent

    return when {
        // For a huge ratio |y/x|, the result is ±π/2.
        ratioAdjExp > ATAN_HALF_PI_ADJUSTED_EXP -> {
            raiseInexact(status)
            piHalfResult(yNeg, mode)
        }

        // This branch takes every ratio of 1E-6 or more, and for a negative x
        // also the smaller ratios down to 1E-36.
        //
        // It works with 76 digits after the point. For a negative x the angle
        // is near π, so that's plenty. For a positive x the angle is about
        // equal to the ratio, so a ratio of 1E-30 would give an angle of
        // 1E-30, and then the first 29 of those 76 digits are zeros.
        ratioAdjExp > -7 ||
            (xNeg && ratioAdjExp >= -(Decimal128.PRECISION + 2)) -> {
            // The quotient carries 76 digits whatever the magnitudes, so
            // the arc tangent sees the ratio at full precision.
            val (dsCoeff, dsExp) = divideScaled(absY, absX, extendedQuotientScale(absX))
            val atanScaled = atanCoreExtended(dsCoeff, dsExp)
            val resultScaled = if (xNeg) PI_SCALED - atanScaled else atanScaled

            raiseInexact(status)
            roundToDecimal128From256(
                yNeg, resultScaled, -EXTENDED_SCALE,
                mode, status,
            )
        }

        // For a negative x, the result is ±π.
        xNeg -> {
            raiseInexact(status)
            piResult(yNeg, mode)
        }

        // Ratios from 1E-35 up to 1E-6, with x positive: we add up the series
        // of atan(y/x).
        ratioAdjExp >= -(Decimal128.PRECISION + 1) ->
            smallSeries(SmallSeries.ATAN, y, x, overPi = false, yNeg, mode, status)

        // For a ratio r below 1E-35, atan(r) = r - r^3/3 + ... . The cubic
        // term is too small to reach the digits of y/x that we keep. So we
        // only have to know whether the result lies above or below our
        // quotient.
        else -> {
            val (quotient, quotientExp, exact) = divideScaled(absY, absX, absX.coefficientDigits() + 2)

            // When the division comes out even, the quotient is r, and the
            // result lies just below it. When it leaves a remainder, the
            // digits we cut off are worth more than r * 1E-70, because the
            // dividend has at most 70 digits. That is more than r^3/3, so the
            // result lies just above the quotient.
            roundToDecimal128From256(yNeg, quotient, quotientExp, mode, status,
                trueValue = if (exact) JUST_BELOW else JUST_ABOVE)
        }
    }
}

private fun piHalfResult(negative: Boolean, mode: RoundingMode): Decimal128 =
    roundConstant(PI_HALF_SCALED, negative, mode)

private fun piResult(negative: Boolean, mode: RoundingMode): Decimal128 =
    roundConstant(PI_SCALED, negative, mode)

private fun roundConstant(value: UInt256, negative: Boolean, mode: RoundingMode): Decimal128 =
    roundToDecimal128From256(negative, value, -EXTENDED_SCALE, mode)
