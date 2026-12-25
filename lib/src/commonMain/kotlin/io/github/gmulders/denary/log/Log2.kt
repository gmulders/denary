package io.github.gmulders.denary.log

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/**
 * Return the base-2 logarithm of [x]
 *
 * Exact for powers of 2, so `log2(8)` is 3 and `log2(0.5)` is -1.
 *
 * Special cases:
 * - `log2(±0)` -> -Inf
 * - `log2(negative)` -> qNaN
 * - `log2(1)` -> +0
 */
@Ieee754("9.2")
fun log2(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> log2Impl(x, ctx.roundingMode, signals) }

internal fun log2Impl(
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

    // log2(x) is only exact when x = 2^n for a whole n, so we check for that
    // first.
    val n = exactLog2(x.internalCoefficient.toUInt256(), x.exponent)
    if (n != null) return Decimal128.fromInt(n)

    // log2(x) = ln(x) / ln(2), so we multiply ln(x) by 1/ln(2), both at
    // about 76 digits, and round once.
    val (lnValue, lnNeg, lnScale) = lnScaled(x)
    val log2Scaled = mulDivPow10(lnValue, INV_LN2_EXTENDED, EXTENDED_SCALE)
    return roundToDecimal128Scaled(log2Scaled, lnNeg, mode, status, scale = lnScale)
}
