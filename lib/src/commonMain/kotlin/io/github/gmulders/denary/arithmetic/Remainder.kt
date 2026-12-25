package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/**
 * Return the truncated remainder `x - truncate(x / y) * y`.
 *
 * This is the remainder of the `%` operator. It keeps the sign of [x], and it
 * is always exact, even when x is many times larger than y.
 */
@Extension
fun fmod(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals ->
        remainderSpecialCases(x, y, ctx.roundingMode, signals)
            ?: computeRemainder(x, y, nearestMode = false, mode = ctx.roundingMode, status = signals)
    }

/**
 * Return the IEEE remainder `x - n * y`, where `n` is `x / y` rounded to the nearest integer.
 *
 * One way to look at this is that it returns the remainder closest to 0.
 *
 * It can be negative; `remainder(8, 3)` is `-1`, not `2`. When two remainders
 * are equally close, as `1` and `-1` are for `remainder(7, 2)`, the one with
 * the even quotient wins. It is always exact, even when x is many times larger
 * than y.
 */
@Ieee754("5.3.1")
fun remainder(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals ->
        remainderSpecialCases(x, y, ctx.roundingMode, signals)
            ?: computeRemainder(x, y, nearestMode = true, mode = ctx.roundingMode, status = signals)
    }

/**
 * Handle the NaN, infinity, and zero cases, or return `null` when both
 * operands are finite and non-zero.
 */
private fun remainderSpecialCases(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128? {
    if (x.isNaN || y.isNaN) return propagateNaN(x, y, status)

    if (x.isInfinite) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }
    // An infinite divisor leaves x as the remainder. We still send it through
    // the rounder, so that a subnormal x raises SUBNORMAL, as it would in add
    // or multiply.
    if (y.isInfinite) {
        return roundToDecimal128(x.sign, x.internalCoefficient, x.exponent,
            mode = mode, status = status)
    }

    if (y.coefficientIsZero) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }

    if (x.coefficientIsZero) {
        val exp = minOf(x.exponent, y.exponent)
        return roundToDecimal128(x.sign, UInt128.ZERO, exp,
            mode = mode, status = status)
    }

    return null
}

/**
 * Compute remainder (truncated or nearest) using exact arithmetic.
 */
private fun computeRemainder(
    x: Decimal128, y: Decimal128,
    nearestMode: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val xCoeff = x.internalCoefficient
    val yCoeff = y.internalCoefficient
    val xExp = x.exponent
    val yExp = y.exponent
    val expDiff = xExp - yExp
    val xDigits = xCoeff.decimalDigits()
    val yDigits = yCoeff.decimalDigits()

    // If the scaled dividend overflows UInt256, we use modular arithmetic.
    if (expDiff > 0 && xDigits + expDiff > UInt256.MAX_DIGITS) {
        return modularRemainder(x, y, xCoeff, yCoeff, expDiff, nearestMode, mode, status)
    }

    // Align to the same exponent (the lower one).
    val resultExp = minOf(xExp, yExp)
    val xScaled: UInt256
    val yScaled: UInt256

    if (expDiff >= 0) {
        xScaled = if (expDiff > 0) multiplyUInt256ByPow10(xCoeff.toUInt256(), expDiff) else xCoeff.toUInt256()
        yScaled = yCoeff.toUInt256()
    } else {
        xScaled = xCoeff.toUInt256()
        yScaled = if (yDigits + (-expDiff) <= UInt256.MAX_DIGITS) {
            multiplyUInt256ByPow10(yCoeff.toUInt256(), -expDiff)
        } else {
            // Lining y up with x would take more than 77 digits. That is more
            // than a UInt256 holds. But x has at most 34, so |y| dwarfs |x|;
            // the quotient is 0 and x is its own remainder, so we return x.
            return roundToDecimal128(x.sign, xCoeff, xExp,
                mode = mode, status = status)
        }
    }

    // Dividing by a UInt128 is cheaper, so we do that when we can. But a y
    // that we scaled up can need all of a UInt256.
    if (expDiff < 0) {
        val (quotient, remainder) = xScaled.divRem(yScaled)
        return finishRemainder(x, (quotient.w0 and 1uL) != 0uL, remainder, yScaled,
            nearestMode, resultExp, mode, status)
    }

    val (quotient, remainder) = xScaled.divRem(yCoeff)
    return finishRemainder(x, (quotient.w0 and 1uL) != 0uL, remainder.toUInt256(), yScaled,
        nearestMode, resultExp, mode, status)
}

/**
 * Turn the truncated quotient and [remainder] into the final result.
 *
 * For the IEEE remainder, that is whichever is closer to zero: [remainder]
 * itself, or [yScaled] minus it with the sign flipped. A tie goes to the even
 * quotient.
 */
private fun finishRemainder(
    x: Decimal128,
    quotientIsOdd: Boolean, remainder: UInt256, yScaled: UInt256,
    nearestMode: Boolean,
    resultExp: Int,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    var rem = remainder

    if (nearestMode && !rem.isZero) {
        val doubleRem = rem + rem
        val cmp = doubleRem.compareTo(yScaled)
        if (cmp > 0 || (cmp == 0 && quotientIsOdd)) {
            rem = yScaled - rem
            val remCoeff = UInt128(rem.w1, rem.w0)
            return roundToDecimal128(!x.sign, remCoeff, resultExp,
                mode = mode, status = status)
        }
    }

    val remCoeff = UInt128(rem.w1, rem.w0)
    return roundToDecimal128(x.sign, remCoeff, resultExp,
        mode = mode, status = status)
}

/**
 * Compute the remainder when x's exponent is so far above y's that lining x up
 * with y doesn't fit in a UInt256.
 *
 * We don't need the quotient itself, only what is left over and whether the
 * quotient is odd. Both follow from x mod 2y: that is the remainder when the
 * quotient is even, and the remainder plus y when it is odd. We work modulo 2y
 * the whole way: first 10^shift, by repeated squaring, then times xCoeff.
 */
private fun modularRemainder(
    x: Decimal128, y: Decimal128,
    xCoeff: UInt128, yCoeff: UInt128,
    shift: Int,
    nearestMode: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val doubleY = yCoeff + yCoeff
    val xMod2y = mulmod128(xCoeff, modpow10(shift, doubleY), doubleY)
    val quotientIsOdd = xMod2y >= yCoeff
    val remainder = if (quotientIsOdd) xMod2y - yCoeff else xMod2y
    return finishRemainder(x, quotientIsOdd, remainder.toUInt256(), yCoeff.toUInt256(),
        nearestMode, y.exponent, mode, status)
}

/** Compute 10^n mod m via repeated squaring. */
private fun modpow10(n: Int, modulus: UInt128): UInt128 {
    var base = UInt128.TEN
    if (base >= modulus) base = UInt128.TEN.divRem(modulus).second
    var result = UInt128.ONE
    var exp = n
    while (exp > 0) {
        if (exp % 2 == 1) result = mulmod128(result, base, modulus)
        exp /= 2
        if (exp > 0) base = mulmod128(base, base, modulus)
    }
    return result
}

/** Compute (a * b) mod m using 256-bit intermediate. */
private fun mulmod128(a: UInt128, b: UInt128, m: UInt128): UInt128 {
    val product = multiply256(a, b)
    val (_, remainder) = product.divRem(m.toUInt256())
    return remainder.toUInt128()
}
