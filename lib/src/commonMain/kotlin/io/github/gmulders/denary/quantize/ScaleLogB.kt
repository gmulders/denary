package io.github.gmulders.denary.quantize

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/**
 * Scale [x] by 10^[y], where [y] is a whole number.
 *
 * Only the exponent of [x] changes, so the digits stay as they are unless the
 * result has to be rounded to fit. If [y] is not a whole number, or is
 * infinite, the result is NaN.
 */
@Ieee754("5.3.3")
fun scaleB(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> scaleBImpl(x, y, ctx.roundingMode, signals) }

private fun scaleBImpl(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isNaN || y.isNaN) return propagateNaN(x, y, status)

    val n = scaleFactorOrNull(y)
    if (n == null) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }

    return scaleBImpl(x, n, mode, status)
}

/** Scales [x] by 10^[n]. */
@Ieee754("5.3.3")
fun scaleB(
    x: Decimal128,
    n: Int,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> scaleBImpl(x, n, ctx.roundingMode, signals) }

private fun scaleBImpl(
    x: Decimal128,
    n: Int,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return x.toCanonical()

    val newExp = x.exponent.toLong() + n.toLong()
    val safeExp = newExp.coerceIn(-MAX_SAFE_EXP.toLong(), MAX_SAFE_EXP.toLong()).toInt()

    return roundToDecimal128(
        x.sign, x.internalCoefficient, safeExp,
        mode = mode, status = status,
    )
}

private const val MAX_SAFE_EXP = 100_000

/**
 * Return the exponent of [x] in scientific notation.
 *
 * Special cases:
 * - `logB(±0)` -> -Inf
 */
@Ieee754("5.3.3")
fun logB(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> logBImpl(x, signals) }

private fun logBImpl(
    x: Decimal128,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan

    if (x.isInfinite) return Decimal128.POSITIVE_INFINITY

    if (x.isZero) {
        raise(status, Signal.DIVISION_BY_ZERO)
        return Decimal128.NEGATIVE_INFINITY
    }

    return Decimal128.fromInt(x.adjustedExponent)
}

/**
 * Return [y] as an Int to scale by, or `null` when it is not a whole number.
 */
private fun scaleFactorOrNull(y: Decimal128): Int? {
    if (!y.isFinite) return null
    if (y.coefficientIsZero) return 0

    // Strip the fraction digits. They all have to be zero, or y is not whole.
    var coeff = y.internalCoefficient
    var exp = y.exponent
    while (exp < 0) {
        coeff = coeff.divExact10() ?: return null
        exp++
    }

    // A large y doesn't fit in an Int, so we cap it at MAX_SAFE_EXP. That's
    // far enough out that the result overflows or underflows anyway.
    val magnitude = if (coeff.decimalDigits() + exp > 6) {
        MAX_SAFE_EXP
    } else {
        var v = coeff.low.toLong()
        repeat(exp) { v *= 10 }
        minOf(v, MAX_SAFE_EXP.toLong()).toInt()
    }
    return if (y.isNegative) -magnitude else magnitude
}
