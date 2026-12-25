package io.github.gmulders.denary.log

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/**
 * Return the base-10 logarithm of [x].
 *
 * Exact for powers of 10, so `log10(1000)` is 3.
 *
 * Special cases:
 * - `log10(±0)` -> -Inf
 * - `log10(negative)` -> qNaN
 * - `log10(1)` -> +0
 */
@Ieee754("9.2")
fun log10(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> log10Impl(x, ctx.roundingMode, signals) }

internal fun log10Impl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isZero) {
        raise(status, Signal.DIVISION_BY_ZERO)
        return Decimal128.NEGATIVE_INFINITY
    }
    if (x.isNegative) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }
    if (x.isInfinite) return Decimal128.POSITIVE_INFINITY

    if (x.internalCoefficient.isPowerOf10()) return Decimal128.fromInt(x.adjustedExponent)

    // log10(x) = ln(x) / ln(10), so we multiply ln(x) by 1/ln(10), both at
    // about 76 digits, and round once.
    val (lnValue, lnNeg, lnScale) = lnScaled(x)
    val log10Scaled = mulDivPow10(lnValue, INV_LN10_EXTENDED, EXTENDED_SCALE)

    return roundToDecimal128Scaled(log10Scaled, lnNeg, mode, status, scale = lnScale)
}
