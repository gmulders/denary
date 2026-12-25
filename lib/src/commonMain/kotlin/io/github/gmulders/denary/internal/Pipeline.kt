package io.github.gmulders.denary.internal

import io.github.gmulders.denary.*
import io.github.gmulders.denary.comparison.nextDown
import io.github.gmulders.denary.comparison.nextUp

internal fun Decimal128.padToFullPrecision(): Decimal128 {
    val coeffDigits = internalCoefficient.decimalDigits()
    val pad = minOf(Decimal128.PRECISION - coeffDigits, exponent - Decimal128.MIN_EXPONENT)
    return Decimal128.pack(sign, exponent - pad + Decimal128.BIAS, internalCoefficient.multiplyByPow10Safe(pad))
}

internal fun Decimal128.toWorkingScale(): UInt256 =
    multiplyUInt256ByPow10(internalCoefficient.toUInt256(), WORKING_SCALE + exponent)

internal fun Decimal128.toBinaryFixed(): UInt256 =
    decimalToBinaryFixed(internalCoefficient, exponent)

/** Round a value that lies within half an ulp of [this], and raise the signals for it. */
internal fun Decimal128.roundWithinHalfUlpAndRaise(
    exactCloserToZero: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val result = roundWithinHalfUlp(exactCloserToZero, mode)
    // If the value is the smallest normal number (1E-6143), but its exact
    // value lies closer to zero, we actually have a tiny.
    val tiny = isSubnormal ||
        (exactCloserToZero && adjustedExponent == Decimal128.EMIN && isPowerOf10())
    raiseInexact(status, tiny = tiny, clamped = tiny && result.isZero)
    return result
}

/** Round a value that lies within half an ulp of [this]. */
internal fun Decimal128.roundWithinHalfUlp(exactCloserToZero: Boolean, mode: RoundingMode): Decimal128 {
    val nudge = when (mode) {
        RoundingMode.TOWARD_ZERO -> exactCloserToZero
        RoundingMode.TOWARD_POSITIVE -> exactCloserToZero == isNegative
        RoundingMode.TOWARD_NEGATIVE -> exactCloserToZero != isNegative
        else -> false
    }
    return when {
        nudge && isNegative -> if (exactCloserToZero) nextUp(this) else nextDown(this)
        nudge -> if (exactCloserToZero) nextDown(this) else nextUp(this)
        else -> padToFullPrecision()
    }
}

/**
 * Round a result that is infinitesimally close to [posLimit] or [negLimit].
 *
 * Most rounding modes simply return the limit, but some modes return the
 * nearest neighbour instead.
 *
 * @param approachFromAbove `true` if the exact result is slightly larger than
 *   the limit in magnitude, `false` if slightly smaller.
 */
internal fun nearLimitResult(
    negative: Boolean,
    posLimit: Decimal128,
    negLimit: Decimal128,
    approachFromAbove: Boolean,
    mode: RoundingMode,
): Decimal128 {
    val limit = if (negative) negLimit else posLimit

    val pushesAway = if (approachFromAbove) {
        // When approaching from above, "pushing away" means rounding away from zero.
        when (mode) {
            RoundingMode.TOWARD_POSITIVE -> !negative
            RoundingMode.TOWARD_NEGATIVE -> negative
            else -> false
        }
    } else {
        // When approaching from below, "pushing away" means rounding toward zero.
        when (mode) {
            RoundingMode.TOWARD_ZERO -> true
            RoundingMode.TOWARD_POSITIVE -> negative
            RoundingMode.TOWARD_NEGATIVE -> !negative
            else -> false
        }
    }
    return if (!pushesAway) {
        limit
    } else if (approachFromAbove xor negative) {
        nextUp(limit)
    } else {
        nextDown(limit)
    }
}

internal fun Decimal128.isPowerOf10(): Boolean = powerOf10(internalCoefficient) != null

internal fun UInt128.isPowerOf10(): Boolean = powerOf10(this) != null

internal fun powerOf10(v: UInt128): Int? {
    var c = v
    var k = 0
    while (c > UInt128.ONE) {
        c = c.divExact10() ?: return null
        k++
    }
    return if (c == UInt128.ONE) k else null
}

internal fun powerOf10(v: UInt256): Int? {
    var c = v
    var k = 0
    while (c > UInt256.ONE) {
        c = c.divExact10() ?: return null
        k++
    }
    return if (c == UInt256.ONE) k else null
}

/**
 * The scale for [divideScaled] that makes sure that x / [y] will have 76 or 77
 * significant digits, which is as much as the quotient can hold.
 */
internal fun extendedQuotientScale(y: Decimal128): Int =
    EXTENDED_SCALE - Decimal128.PRECISION + y.coefficientDigits()

/**
 * Divide [x] by [y], and return the quotient as a coefficient, its exponent,
 * and whether the division was exact. The quotient is cut off, not rounded.
 *
 * We pad the dividend to 34 digits first, so the quotient has
 * 34 + [scale] - digits(y) digits, or maybe one more.
 */
internal fun divideScaled(
    x: Decimal128,
    y: Decimal128,
    scale: Int = WORKING_SCALE,
): Triple<UInt256, Int, Boolean> {
    // Pad x to full precision so we don't lose digits (e.g. 0.5 has coeff=5).
    val xCoeff = x.internalCoefficient
    val xDigits = xCoeff.decimalDigits()
    val pad = Decimal128.PRECISION - xDigits
    val xNorm = if (pad > 0) xCoeff.multiplyByPow10Safe(pad) else xCoeff
    val xExp = x.exponent - pad.coerceAtLeast(0)
    val yCoeff = y.internalCoefficient
    val yExp = y.exponent

    val pow = pow10UInt256(scale)
    val (numHi, numLo) = mul256x256Full(xNorm.toUInt256(), pow)
    val (quotient, remainder) = divRem512by256(numHi, numLo, yCoeff.toUInt256())

    return Triple(quotient, xExp - yExp - scale, remainder.isZero)
}

/**
 * Divide two extended-precision coefficients.
 *
 * Both must be at the same scale.
 *
 * The quotient gets [scale] digits after the point, unless [num] has more
 * digits than [den], then the quotient will get fewer digits, so that it still
 * fits in a UInt256.
 */
internal fun divideExtended(num: UInt256, den: UInt256, scale: Int): Pair<UInt256, Int> {
    val excess = (num.decimalDigits() - den.decimalDigits()).coerceAtLeast(0)
    val divScale = (scale - excess).coerceAtLeast(0)
    val pow = pow10UInt256(divScale)
    val (numHi, numLo) = mul256x256Full(num, pow)
    val quotient = divRem512by256(numHi, numLo, den).first
    return quotient to -divScale
}

internal fun compareAbsToOne(x: Decimal128): Int {
    if (x.isZero) return -1
    val adjustedExp = x.adjustedExponent
    if (adjustedExp > 0) return 1
    if (adjustedExp < 0) return -1
    val digits = x.coefficientDigits()
    val oneCoeff = UInt128.POWERS_OF_TEN[digits - 1]
    return x.internalCoefficient.compareTo(oneCoeff)
}
