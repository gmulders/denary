package io.github.gmulders.denary.trig

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

/**
 * Return the sine of [x] radians.
 *
 * Special cases:
 * - `sin(±Inf)` -> qNaN
 * - `sin(±0)` -> ±0
 */
@Ieee754("9.2")
fun sin(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> sinImpl(x, ctx.roundingMode, signals) }

private fun sinImpl(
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

    return sinCosCore(x, isSin = true, mode, status)
}

/**
 * Return the cosine of [x] radians.
 *
 * Special cases:
 * - `cos(±Inf)` -> qNaN
 */
@Ieee754("9.2")
fun cos(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> cosImpl(x, ctx.roundingMode, signals) }

private fun cosImpl(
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

    return sinCosCore(x, isSin = false, mode, status)
}

/**
 * Return the tangent of [x] radians.
 *
 * Special cases:
 * - `tan(±Inf)` -> qNaN
 * - `tan(±0)` -> ±0
 */
@Ieee754("9.2")
fun tan(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> tanImpl(x, ctx.roundingMode, signals) }

private fun tanImpl(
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

    return tanCore(x, mode, status)
}

internal data class ReducedArg(
    val rScaled: UInt256,
    val rNeg: Boolean,
    val quadrant: Int,
)

private fun reducePiOver2(x: Decimal128): ReducedArg {
    val exp = x.exponent
    val coeff = x.internalCoefficient
    if (x.adjustedExponent > CODY_WAITE_TOP_ADJUSTED_EXP) return payneHanekReducePiOver2(coeff, exp)
    val absXScaled = x.toWorkingScale()
    // Cody-Waite is the fast path. Close to a multiple of π/2 it returns null,
    // and we reduce again with Payne-Hanek. That is a safety net only: both
    // keep the reduced argument to 76 digits after the point, and both are
    // good to a few units in the last of them.
    return codyWaiteReducePiOver2(absXScaled)
        ?: payneHanekReducePiOver2(coeff, exp)
}

internal fun codyWaiteReducePiOver2(absX: UInt256): ReducedArg? {
    // Cody-Waite argument reduction for moderate inputs.
    //
    // Computes r = x - n * π/2, where n = round(x * 2/π). x and n * π/2 agree
    // in their first digits, so any error in π/2 shows up large in r, and we
    // need π/2 to 112 digits. n times that is too large to compute in one go,
    // so we split π/2 into a high part, a low part and a tail. We subtract n
    // times the high part first, which leaves something small, and then n
    // times the other two.

    // Compute n = round(x * 2/π).
    val (prodHi, prodLo) = mul256x256Full(absX, TWO_OVER_PI_SCALED)
    val tenTimesN = divRem512byPow10(prodHi, prodLo, 2 * WORKING_SCALE - 1)
    val n = (tenTimesN + UInt256.FIVE).divPow10(1)

    // Cody-Waite step 1: r1 = absX - n * PI_HALF_HI.

    // n * π/2 is close to x, so n * PI_HALF_HI is close to absX, which fits.
    val r1: UInt256
    val r1Neg: Boolean
    val (_, nPiHiL) = mul256x256Full(n, PI_HALF_HI)
    if (absX >= nPiHiL) {
        r1 = absX - nPiHiL
        r1Neg = false
    } else {
        r1 = nPiHiL - absX
        r1Neg = true
    }

    // Upscale r1 to scale 76: multiply by 10^36.
    val (_, r1Lo) = mul256x256Full(r1, POW10_36)

    // Cody-Waite step 2: correction = n * (PI_HALF_LO + PI_HALF_TAIL * 10^-36).

    // Both products fit in UInt256 because n has at most 37 digits
    // and each part has 36, totalling ~73 digits (< 2^256).
    val (_, nPiLo) = mul256x256Full(n, PI_HALF_LO)
    val (_, nPiTail) = mul256x256Full(n, PI_HALF_TAIL)

    // n times the tail has 36 digits more than the correction holds. We round
    // those off, as we did for n, so that this step is off by half a unit at
    // most.
    val corrLo = nPiLo + (nPiTail.divPow10(35) + UInt256.FIVE).divPow10(1)

    // Apply the low-part correction to get the final remainder. When the
    // high-part remainder is positive but the low-part correction exceeds it,
    // the true remainder is negative and we need to flip the sign.
    val rScaled: UInt256
    val rNeg: Boolean
    if (r1Neg) {
        rScaled = r1Lo + corrLo
        rNeg = true
    } else if (r1Lo >= corrLo) {
        rScaled = r1Lo - corrLo
        rNeg = false
    } else {
        rScaled = corrLo - r1Lo
        rNeg = true
    }

    val nMod4 = (n.w0 % 4uL).toInt()

    // Close to a multiple of π/2 we let Payne-Hanek reduce again.
    if (rScaled.decimalDigits() <= n.decimalDigits() + 38) return null
    return ReducedArg(rScaled, rNeg, nMod4)
}

internal fun payneHanekReducePiOver2(coeff: UInt128, exp: Int): ReducedArg {
    // Payne-Hanek argument reduction for large inputs.
    //
    // To reduce x modulo π/2, we need the fractional part of x * 2/π. 2/π is
    // an infinite decimal (0.6366197...), and for a huge input like 1E+100,
    // multiplying by all of 2/π would need hundreds of digits. But most of
    // those digits produce the integer part, which we only need mod 4 (the
    // quadrant). Payne-Hanek skips those digits and fetches only the window
    // of 2/π that contributes to the fractional part and the quadrant. That
    // fraction is then multiplied by π/2 to convert back to radians.

    // x is a whole number times 10^exp, so the digits of 2/π before the window
    // make a multiple of 100 when multiplied by x. That changes neither the
    // fraction nor the quadrant.
    val startDigit = exp - 2
    val wHi = extractTwoOverPiWindow(startDigit, 46)
    val wLo = extractTwoOverPiWindow(startDigit + 46, 76)

    // The window is too long for one number, so it comes in two pieces. x
    // times the first gives the integer part and the start of the fraction,
    // and x times the second adds more digits to the fraction.
    val c = coeff.toUInt256()
    val (aHi, aLo) = mul256x256Full(c, wHi)
    val (bHi, bLo) = mul256x256Full(c, wLo)

    val aInt = divRem512byPow10(aHi, aLo, 44)
    val (_, aIntP44Lo) = mul256x256Full(aInt, POW10_44)
    val aFracLo = aLo - aIntP44Lo

    val (shiftHi, shiftLo) = mul256x256Full(aFracLo, ONE_EXTENDED)
    var (totalHi, totalLo) = add512(shiftHi, shiftLo, bHi, bLo)

    var intCarry = 0uL
    if (compare512(totalHi, totalLo, POW10_120_HI, POW10_120_LO) >= 0) {
        intCarry = 1uL
        val (subLo, bw) = sub256WithBorrow(totalLo, POW10_120_LO)
        totalHi = totalHi - POW10_120_HI - if (bw) UInt256.ONE else UInt256.ZERO
        totalLo = subLo
    }

    // Determine the quadrant and whether the remainder is negative.
    // If the fractional part is above 0.5, subtract from 1 and advance
    // the quadrant by one.
    val aboveMid = compare512(totalHi, totalLo, MID_POW10_120_HI, MID_POW10_120_LO) >= 0
    val rNeg: Boolean
    val quadrant: Int

    if (aboveMid) {
        val (subLo, bw) = sub256WithBorrow(POW10_120_LO, totalLo)
        totalHi = POW10_120_HI - totalHi - if (bw) UInt256.ONE else UInt256.ZERO
        totalLo = subLo
        quadrant = ((aInt.w0 + intCarry + 1uL) % 4uL).toInt()
        rNeg = true
    } else {
        quadrant = ((aInt.w0 + intCarry) % 4uL).toInt()
        rNeg = false
    }

    // Reconstruct the remainder: multiply the fractional part by π/2
    // to convert from units of quarter-turns back to radians.
    val fracTop = divRem512byPow10(totalHi, totalLo, 43)
    val (rHi, rLo) = mul256x256Full(fracTop, PI_HALF_SCALED)
    val rScaled = divRem512byPow10(rHi, rLo, 77)

    return ReducedArg(rScaled, rNeg, quadrant)
}

private fun sinCosCore(
    x: Decimal128,
    isSin: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val xNeg = x.isNegative
    val adjustedExp = x.adjustedExponent

    if (isSin && adjustedExp < -Decimal128.PRECISION / 2) {
        // For tiny x, sin(x) = x - x^3/6 + ... and the cubic term is
        // negligible at this magnitude.

        // |sin(x)| < |x| strictly.
        return x.roundWithinHalfUlpAndRaise(exactCloserToZero = true, mode, status)
    }

    if (!isSin && adjustedExp < -Decimal128.PRECISION / 2) {
        // For tiny x, cos(x) = 1 - x^2/2 + ... and the quadratic term
        // is negligible at this magnitude. The result lies just below one and
        // we need to round correctly.
        raiseInexact(status)
        return roundedOne(true, mode)
    }

    if (isSin && adjustedExp < -12) {
        return smallSeries(SmallSeries.SIN, x, Decimal128.ONE, overPi = false, xNeg, mode, status)
    }

    if (!isSin && adjustedExp < -10) {
        return smallSeries(SmallSeries.COS, x, Decimal128.ONE, overPi = false, negative = false, mode, status)
    }

    if (adjustedExp < -1) {
        // For |x| < 0.1: no argument reduction needed (already in (-π/4, π/4)).
        // Convert directly to binary to avoid WORKING_SCALE digit loss when we
        // run it via Cody-Waite.
        val xBin = x.toBinaryFixed()
        val (sinBin, cosBin) = sinCosBinary(xBin)
        val (resultBin, resultNeg) = if (isSin) sinBin to xNeg else cosBin to false
        val (decCoeff, decExp) = binaryFixedToDecimal(resultBin)
        raiseInexact(status)
        return roundToDecimal128From256(resultNeg, decCoeff, decExp, mode, status)
    }

    // For all other inputs, reduce modulo π/2, evaluate sin and cos via
    // minimax polynomials, then pick the right quadrant.
    val (rScaled, rNeg, quadrant) = reducePiOver2(x)

    // When x lies very close to a multiple of π/2, r is tiny, and in two of
    // the four quadrants the result is ±cos(r). For r below 10^-17,
    // cos(r) = 1 - r^2/2 + ... lies less than half an ulp below 1. That is
    // finer than the binary evaluation can see, so round it as just inside ±1
    // right away.
    val resultIsCos = (quadrant % 2 == 1) == isSin
    val rAdjustedExp = rScaled.decimalDigits() - 1 - EXTENDED_SCALE
    if (resultIsCos && rAdjustedExp < -Decimal128.PRECISION / 2) {
        val negative = if (isSin) (quadrant == 3) != xNeg else quadrant == 2
        val one = if (negative) Decimal128.NEGATIVE_ONE else Decimal128.ONE
        return one.roundWithinHalfUlpAndRaise(exactCloserToZero = true, mode, status)
    }

    val rBin = decimalToBinaryFixed(rScaled, -EXTENDED_SCALE)
    val (sinR, cosR) = sinCosBinary(rBin)
    val (sinDec, sinExp) = binaryFixedToDecimal(sinR)
    val (cosDec, cosExp) = binaryFixedToDecimal(cosR)

    val resultScaled: UInt256
    var resultNeg: Boolean
    val resultExp: Int

    if (isSin) {
        when (quadrant) {
            0 -> { resultScaled = sinDec; resultNeg = rNeg; resultExp = sinExp }
            1 -> { resultScaled = cosDec; resultNeg = false; resultExp = cosExp }
            2 -> { resultScaled = sinDec; resultNeg = !rNeg; resultExp = sinExp }
            else -> { resultScaled = cosDec; resultNeg = true; resultExp = cosExp }
        }
        if (xNeg) resultNeg = !resultNeg
    } else {
        when (quadrant) {
            0 -> { resultScaled = cosDec; resultNeg = false; resultExp = cosExp }
            1 -> { resultScaled = sinDec; resultNeg = !rNeg; resultExp = sinExp }
            2 -> { resultScaled = cosDec; resultNeg = true; resultExp = cosExp }
            else -> { resultScaled = sinDec; resultNeg = rNeg; resultExp = sinExp }
        }
    }

    raiseInexact(status)
    return roundToDecimal128From256(
        sign = resultNeg,
        coefficient = resultScaled,
        exponent = resultExp,
        mode = mode,
        status = status,
    )
}

private fun tanCore(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val xNeg = x.isNegative
    val adjustedExp = x.adjustedExponent

    if (adjustedExp < -Decimal128.PRECISION / 2) {
        // For tiny x, tan(x) = x + x^3/3 + ... and the cubic term is
        // negligible at this magnitude.

        // |tan(x)| > |x| strictly.
        val coeff = x.internalCoefficient
        val pad = Decimal128.PRECISION - coeff.decimalDigits()
        return roundToDecimal128(
            sign = xNeg,
            coefficient = if (pad > 0) coeff.multiplyByPow10Safe(pad) else coeff,
            exponent = x.exponent - pad,
            trueValue = JUST_ABOVE, mode = mode, status = status,
        )
    }

    if (adjustedExp < -12) {
        return smallSeries(SmallSeries.TAN, x, Decimal128.ONE, overPi = false, xNeg, mode, status)
    }

    // For |x| < 0.1: no argument reduction needed (already in (-π/4, π/4)).
    // Convert directly to binary to avoid WORKING_SCALE digit loss when we run
    // it via Cody-Waite.
    if (adjustedExp < -1) {
        val xBin = x.toBinaryFixed()
        val (sinBin, cosBin) = sinCosBinary(xBin)
        val tanBin = binaryFixedDivide(sinBin, cosBin)
        val (decCoeff, decExp) = binaryFixedToDecimal(tanBin)
        raiseInexact(status)
        return roundToDecimal128From256(xNeg, decCoeff, decExp, mode, status)
    }

    val (rScaled, rNeg, quadrant) = reducePiOver2(x)
    val rBin = decimalToBinaryFixed(rScaled, -EXTENDED_SCALE)
    val (sinR, cosR) = sinCosBinary(rBin)
    val (sinDec, _) = binaryFixedToDecimal(sinR)
    val (cosDec, _) = binaryFixedToDecimal(cosR)

    val numScaled: UInt256
    val denScaled: UInt256
    var tanNeg: Boolean

    when (quadrant) {
        0, 2 -> { numScaled = sinDec; denScaled = cosDec; tanNeg = rNeg }
        else -> { numScaled = cosDec; denScaled = sinDec; tanNeg = !rNeg }
    }

    if (xNeg) tanNeg = !tanNeg

    // Division: tan = num / den, both at scale 76.
    val (quotient, exp) = divideExtended(numScaled, denScaled, EXTENDED_SCALE)

    raiseInexact(status)
    return roundToDecimal128From256(
        sign = tanNeg,
        coefficient = quotient,
        exponent = exp,
        mode = mode,
        status = status,
    )
}
