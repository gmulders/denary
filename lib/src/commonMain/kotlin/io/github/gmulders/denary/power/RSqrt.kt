package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

/**
 * Return the reciprocal square root of [x], 1 / sqrt(x).
 *
 * Exact when the result ends, so `rSqrt(4)` is 0.5 and `rSqrt(0.01)` is 1E+1.
 * An exact result gets as close as it can to the exponent -floor(e/2), where e
 * is the exponent of [x].
 *
 * Special cases:
 * - `rSqrt(±0)` -> ±Inf
 * - `rSqrt(negative)` -> qNaN
 */
@Ieee754("9.2")
fun rSqrt(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> rSqrtImpl(x, ctx.roundingMode, signals) }

private fun rSqrtImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan

    if (x.isZero) {
        raise(status, Signal.DIVISION_BY_ZERO)
        return if (x.isNegative) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
    }

    if (x.isNegative) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }

    if (x.isInfinite) return Decimal128.ZERO

    // We want to split 1 / sqrt(c * 10^e) into 1 / sqrt(c) * 10^(-e/2). This
    // can only be done when e is even. If e is odd we move a factor of 10 into
    // c first.
    var e = x.exponent
    var c = x.internalCoefficient.toUInt256()
    if (e % 2 != 0) {
        e -= 1
        c = multiplyUInt256BySmall(c, 10uL)
    }

    // 1 / sqrt(c) = sqrt(10^2p / c) / 10^p, with p chosen so the root gets 36
    // or 37 digits. Rounding down the quotient and then its root gives the
    // same digits as rounding down once.
    val p = (2 * (Decimal128.PRECISION + 2) + c.decimalDigits()) / 2
    val (numeratorHi, numeratorLo) = mul256x256Full(pow10UInt256(p), pow10UInt256(p))
    val (quotient, remainder) = divRem512by256(numeratorHi, numeratorLo, c)
    val root = uint256Sqrt(quotient)
    val exact = remainder.isZero && mul256x256Full(root, root).second == quotient

    var resultCoeff = root.toUInt128()
    var resultExp = -p - e / 2

    // When it's exact, strip trailing zeros up to the preferred exponent.
    if (exact) {
        val preferred = -e / 2
        while (resultExp < preferred) {
            resultCoeff = resultCoeff.divExact10() ?: break
            resultExp++
        }
    }

    return roundToDecimal128(
        sign = false,
        coefficient = resultCoeff,
        exponent = resultExp,
        trueValue = if (exact) EXACT else JUST_ABOVE,
        mode = mode,
        status = status,
    )
}
