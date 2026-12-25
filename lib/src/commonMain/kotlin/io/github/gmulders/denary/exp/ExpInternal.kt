package io.github.gmulders.denary.exp

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

private const val EXP_SQUARINGS = 6

/**
 * Compute e^x at ~76 decimal digits, for x = ±[xScaled] / 10^[scale], and
 * return the coefficient and exponent before rounding.
 *
 * [scale] has to be at least 40
 */
internal fun expExtended(
    xScaled: UInt256,
    xNegative: Boolean,
    scale: Int,
): Pair<UInt256, Int> {
    // Argument reduction: write x = m*ln(10) + r, so exp(x) = 10^m * exp(r).
    // We pick m = round(x / ln(10)) to keep |r| small.
    val xForM = xScaled.divPow10(scale - WORKING_SCALE)
    val halfLn10w = LN10_SCALED.divRemScalar(2uL).first
    val mScaled = mulDivPow10(xForM + halfLn10w, INV_LN10_SCALED, 2 * WORKING_SCALE)
    val mLong = mScaled.w0.toLong()
    val m = if (xNegative) -mLong else mLong

    // Determine r = x - m*ln(10). The subtraction cancels the leading digits
    // of a large x, so we take x and ln(10) at 76 decimals. But x has to fit
    // in 77 digits, so every integer digit past the first costs a decimal. |r|
    // is at most ln(10)/2, about 1.15, so r gets as many digits as x has
    // decimals, which is always far more than the result needs.
    val magnitude = xScaled.decimalDigits() - scale
    val rScale = minOf(EXTENDED_SCALE, UInt256.MAX_DIGITS - magnitude)
    val xAtRScale = when {
        rScale == scale -> xScaled
        rScale > scale -> multiplyUInt256ByPow10(xScaled, rScale - scale)
        else -> xScaled.divPow10(scale - rScale)
    }
    val ln10AtRScale = if (rScale >= EXTENDED_SCALE) LN10_EXTENDED
                       else LN10_EXTENDED.divPow10(EXTENDED_SCALE - rScale)

    val mLn10 = multiplyUInt256BySmall(ln10AtRScale, mLong.toULong())
    val rScaled: UInt256
    val rNegative: Boolean
    val cmp = xAtRScale.compareTo(mLn10)
    if (xNegative) {
        if (cmp <= 0) { rScaled = mLn10 - xAtRScale; rNegative = false }
        else { rScaled = xAtRScale - mLn10; rNegative = true }
    } else {
        if (cmp >= 0) { rScaled = xAtRScale - mLn10; rNegative = false }
        else { rScaled = mLn10 - xAtRScale; rNegative = true }
    }

    // Secondary reduction: s = r / 64, so we can evaluate exp(s) with the
    // minimax polynomial, then square 6 times to get exp(r) = exp(s)^64.
    val rBinary = decimalToBinaryFixed(rScaled, -rScale)
    val sBinary = shrUInt256(rBinary, EXP_SQUARINGS)

    // UInt256 can't hold a negative number. The coefficients are all positive,
    // so for s >= 0 every step of the polynomial stays positive. For s < 0 we
    // split it in its even and odd terms, exp(s) = even(s^2) - |s| * odd(s^2),
    // so that the only subtraction comes at the end, where the result is
    // positive.
    val expS = if (sBinary.isZero) {
        decimalToBinaryFixed(UInt128(0uL, 1uL), 0)
    } else if (rNegative) {
        val s2 = binaryFixedMul(sBinary, sBinary)
        val pEven = binaryHornerPoly(s2, EXP_EVEN_COEFFS)
        val pOdd = binaryHornerPoly(s2, EXP_ODD_COEFFS)
        pEven - binaryFixedMul(sBinary, pOdd)
    } else {
        binaryHornerPoly(sBinary, EXP_MINIMAX_COEFFS)
    }

    // Square 6 times to reconstruct exp(r), then convert back to decimal
    // and fold in the 10^m factor.
    var expR = expS
    repeat(EXP_SQUARINGS) { expR = binaryFixedMul(expR, expR) }

    val (decCoeff, decExp) = binaryFixedToDecimal(expR)
    return decCoeff to (decExp + m.toInt())
}

/** Compute exp(x) like the function above, for x = ±[coeff] * 10^[exp]. */
internal fun expExtended(
    sign: Boolean,
    coeff: UInt128,
    exp: Int,
): Pair<UInt256, Int> {
    // Even the last digit of x can decide the rounding, so we keep all of its
    // decimals, up to the 76 that the rest of the computation works with.
    val scale = (-exp).coerceIn(WORKING_SCALE, EXTENDED_SCALE)
    val scaleUp = scale + exp
    val xScaled = if (scaleUp >= 0) {
        multiplyUInt256ByPow10(coeff.toUInt256(), scaleUp)
    } else {
        coeff.toUInt256().divPow10(-scaleUp)
    }
    return expExtended(xScaled, sign, scale)
}

/**
 * Return e^x before rounding, as [expExtended] does, or null when x is so
 * small or so large that [expCore] rounds without computing it.
 */
internal fun expUnrounded(xScaled: UInt256, xNegative: Boolean, scale: Int): Pair<UInt256, Int>? {
    val xDigits = xScaled.decimalDigits()
    // These are the limits of expCore. If you change them here, change them
    // there too.
    if (xScaled.isZero || xDigits <= scale - Decimal128.PRECISION - 2 || xDigits > scale + 5) return null
    return expExtended(xScaled, xNegative, scale)
}

/**
 * Compute e^x for x = ±[xScaled] / 10^[scale], rounded to a Decimal128, with
 * the same limits as [exp]. [scale] has to be at least 40.
 */
internal fun expCore(
    xScaled: UInt256,
    xNegative: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
    scale: Int,
): Decimal128 {
    if (xScaled.isZero) return Decimal128.ONE

    val xDigits = xScaled.decimalDigits()

    // expUnrounded uses the same two limits below. If you change them here,
    // change them there too.
    if (xDigits <= scale - Decimal128.PRECISION - 2) {
        raiseInexact(status)
        return roundedOne(xNegative, mode)
    }

    if (xDigits > scale + 5) {
        return expOverflowOrUnderflow(xNegative, mode, status)
    }

    val (decCoeff, decExp) = expExtended(xScaled, xNegative, scale)

    // e^x is never exact for a nonzero x, so we tell the rounder to treat the
    // value as inexact even when all the dropped digits were zero.
    return roundToDecimal128From256(
        sign = false,
        coefficient = decCoeff,
        exponent = decExp,
        mode = mode,
        status = status,
        trueValue = JUST_ABOVE,
    )
}
