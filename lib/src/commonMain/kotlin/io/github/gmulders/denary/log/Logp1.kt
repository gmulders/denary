package io.github.gmulders.denary.log

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

// The polynomial works to about 1E-76 in absolute terms, so the smaller the
// result, the fewer of its digits are good: about 64 at 1E-12. So from this
// adjusted exponent down we sum the Taylor series instead.
internal const val LOGP1_TINY_CUTOFF = -13

/**
 * Compute ln(1 + [x]), accurate for small [x].
 *
 * Computing `ln(1 + x)` directly would lose the digits of a small x when
 * 1 + x is rounded. This function avoids that.
 *
 * Special cases:
 * - `logp1(-1)` -> -Inf
 * - `logp1(x < -1)` -> qNaN
 * - `logp1(±0)` -> ±0
 */
@Ieee754("9.2")
fun logp1(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> logp1Impl(x, ctx.roundingMode, signals) }

internal fun logp1Impl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan

    if (x.isInfinite) {
        if (x.isNegative) {
            raise(status, Signal.INVALID_OPERATION)
            return Decimal128.NaN
        }
        return Decimal128.POSITIVE_INFINITY
    }

    if (x.isZero) return zeroWithSignOf(x)

    val cmp = x.compareTo(Decimal128.NEGATIVE_ONE)
    if (cmp < 0) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }
    if (cmp == 0) {
        raise(status, Signal.DIVISION_BY_ZERO)
        return Decimal128.NEGATIVE_INFINITY
    }

    val adjustedExp = x.adjustedExponent

    // For |x| below 10^-36, logp1(x) = x - x^2/2 + ... is so close to x that
    // x^2/2 can't move the last digit. So we get x, or its neighbour when the
    // rounding mode points that way.
    if (adjustedExp < -(Decimal128.PRECISION + 2)) {
        return x.roundWithinHalfUlpAndRaise(exactCloserToZero = !x.isNegative, mode, status)
    }

    // For |x| below 10^-12 we add up logp1(x) = x - x^2/2 + x^3/3 - ...
    // between a lower and an upper bound.
    if (adjustedExp <= LOGP1_TINY_CUTOFF) {
        return smallSeries(
            if (x.isNegative) SmallSeries.LOGP1_OF_NEGATIVE else SmallSeries.LOGP1,
            x, Decimal128.ONE, overPi = false, negative = x.isNegative, mode, status,
        )
    }

    val (value, negative, scale) = logp1Scaled(x) ?: return lnImpl(x, mode, status)
    return roundToDecimal128Scaled(value, negative, mode, status, scale)
}

/**
 * Compute ln(1 + x) unrounded, as a magnitude with its sign and scale.
 *
 * x must be finite, above -1, and at least 1E-12 in size. For an x of 1E76 or
 * more it returns null, because the 1 then falls below every digit we carry
 * and ln(x) is the answer.
 */
internal fun logp1Scaled(x: Decimal128): Triple<UInt256, Boolean, Int>? {
    val coeff = x.internalCoefficient
    val exp = x.exponent
    val adjustedExp = x.adjustedExponent

    return when {
        // Below 0.1 we calculate ln(1 + x) with the polynomial.
        adjustedExp < -1 -> {
            val xScaled = multiplyUInt256ByPow10(coeff.toUInt256(), EXTENDED_SCALE + exp)
            val result = lnOnePlusDecimal(xScaled, EXTENDED_SCALE, negative = x.isNegative)
            Triple(result, x.isNegative, EXTENDED_SCALE)
        }

        // From 0.1 on we form 1 + x exactly, because rounding it to 34 digits
        // would lose the last digit of x, as in 1 + 0.1234...5 or 1 + 9.99...9.
        exp <= 0 -> {
            val one = pow10UInt256(-exp)
            val sum = if (x.isNegative) one - coeff.toUInt256() else one + coeff.toUInt256()
            lnScaledUInt256(sum, exp)
        }
        adjustedExp < UInt256.MAX_DIGITS - 1 ->
            lnScaledUInt256(multiplyUInt256ByPow10(coeff.toUInt256(), exp) + UInt256.ONE, 0)

        else -> null
    }
}
