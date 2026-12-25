package io.github.gmulders.denary.exp

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

/**
 * Return e^[x].
 */
@Ieee754("9.2")
fun exp(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> expImpl(x, ctx.roundingMode, signals) }

private fun expImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return if (x.isNegative) Decimal128.ZERO else Decimal128.POSITIVE_INFINITY
    if (x.isZero) return Decimal128.ONE

    val sign = x.isNegative
    val coeff = x.internalCoefficient
    val xExp = x.exponent
    val adjustedExp = x.adjustedExponent

    return when {
        // For |x| below 10^-36, exp(x) = 1 + x + ... is so close to 1 that x
        // can't move the last digit. So we get 1, or the number just above or
        // below it when the rounding mode points that way.
        adjustedExp < -(Decimal128.PRECISION + 2) -> {
            raiseInexact(status)
            roundedOne(sign, mode)
        }

        // For |x| >= 10^5, exp(x) is far out of range, so it overflows, or
        // for a negative x underflows. Overflow really starts at about 14150,
        // but the general path catches that part itself.
        adjustedExp >= 5 -> expOverflowOrUnderflow(sign, mode, status)

        // For |x| below 10^-12 we add up e^x = 1 + x + x^2/2! + ... between a
        // lower and an upper bound. The result is so close to 1 that the 76
        // digits of the general path can end before the term that decides the
        // rounding: for x = -(a + a^2/2) the result is 1 - a + a^3/3 - ...
        adjustedExp <= EXPM1_TINY_CUTOFF -> smallSeries(
            if (sign) SmallSeries.EXP_OF_NEGATIVE else SmallSeries.EXP,
            x, Decimal128.ONE, overPi = false, negative = false, mode, status,
        )

        // General path: compute at ~76 digits, then round. exp(x) is never
        // exact for a nonzero x, so we tell the rounder to treat the value as
        // inexact even when all the dropped digits were zero.
        else -> {
            val (decCoeff, decExp) = expExtended(sign, coeff, xExp)
            roundToDecimal128From256(
                sign = false,
                coefficient = decCoeff,
                exponent = decExp,
                mode = mode, status = status,
                trueValue = JUST_ABOVE,
            )
        }
    }
}

