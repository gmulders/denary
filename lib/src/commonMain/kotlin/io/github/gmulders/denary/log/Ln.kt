package io.github.gmulders.denary.log

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.arithmetic.*

/**
 * Return the natural logarithm of [x].
 *
 * Special cases:
 * - `ln(±0)` -> -Inf
 * - `ln(negative)` -> qNaN
 * - `ln(1)` -> +0
 */
@Ieee754("9.2", operations = ["log"])
fun ln(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> lnImpl(x, ctx.roundingMode, signals) }

internal fun lnImpl(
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
    if (x == Decimal128.ONE) return Decimal128.ZERO

    // Within 1E-12 of 1, ln(x) can lie closer to a rounding boundary than
    // lnNearOne can see, so we pass x - 1 to logp1 instead. We look at x - 1
    // first, so that we don't run lnNearOne for nothing. The subtraction is
    // exact, because x lies between 0.1 and 10.
    val adjustedExp = x.adjustedExponent
    if (adjustedExp == 0 || adjustedExp == -1) {
        val u = subtractImpl(x, Decimal128.ONE, mode, null)
        if (u.adjustedExponent <= LOGP1_TINY_CUTOFF) return logp1Impl(u, mode, status)
    }
    val nearOne = lnNearOne(x.coefficientToUInt256(), x.exponent, adjustedExp)
    if (nearOne != null) {
        return roundToDecimal128Scaled(nearOne.scaled, nearOne.negative, mode, status, nearOne.scale)
    }

    val (resultScaled, resultNeg, resultScale) = lnScaled(x)
    return roundToDecimal128Scaled(resultScaled, resultNeg, mode, status, resultScale)
}
