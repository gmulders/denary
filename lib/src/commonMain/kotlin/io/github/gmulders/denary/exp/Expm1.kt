package io.github.gmulders.denary.exp

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

// The table path works to about 1E-76 in absolute terms, so the smaller the
// result, the fewer of its digits are good: about 64 at 1E-12. So from this
// adjusted exponent down we sum the Taylor series instead.
internal const val EXPM1_TINY_CUTOFF = -13

/**
 * Compute e^[x] - 1, accurate for small [x].
 *
 * Computing `e^x - 1` directly loses precision to cancellation when x is
 * small. This function avoids that.
 *
 * Special cases:
 * - `expm1(±0)` -> ±0
 */
@Ieee754("9.2")
fun expm1(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> expm1Impl(x, ctx.roundingMode, signals) }

private fun expm1Impl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return if (x.isNegative) Decimal128.NEGATIVE_ONE else Decimal128.POSITIVE_INFINITY
    if (x.isZero) return zeroWithSignOf(x)

    val sign = x.isNegative
    val coeff = x.internalCoefficient
    val xExp = x.exponent
    val adjustedExp = x.adjustedExponent

    return when {
        // For |x| below 10^-36, expm1(x) = x + x^2/2 + ... is so close to x that
        // x^2/2 can't move the last digit. So we get x, or its neighbour when the
        // rounding mode points that way.
        adjustedExp < -(Decimal128.PRECISION + 2) ->
            x.roundWithinHalfUlpAndRaise(exactCloserToZero = sign, mode, status)

        // For |x| below 10^-12 we add up expm1(x) = x + x^2/2! + x^3/3! + ...
        // between a lower and an upper bound.
        adjustedExp <= EXPM1_TINY_CUTOFF -> smallSeries(
            if (sign) SmallSeries.EXPM1_OF_NEGATIVE else SmallSeries.EXPM1,
            x, Decimal128.ONE, overPi = false, negative = sign, mode, status,
        )

        // |x| >= 1: exp(x) is far from 1, so exp(x)-1 has no cancellation.
        adjustedExp >= 0 -> expm1ViaExp(x, mode, status)

        // |x| < 1: table-based expm1 using precomputed expm1(k/64) values.
        else -> {
            val xScaled = multiplyUInt256ByPow10(coeff.toUInt256(), EXTENDED_SCALE + xExp)
            expm1BelowOne(xScaled, sign, mode, status)
        }
    }
}

// EXPM1_TABLE goes in steps of 1/64 = 2^-6.
private const val EXPM1_TABLE_BITS = 6

/**
 * Compute e^x - 1 for x = ±[xScaled] / 10^76, with |x| < 1, rounded to a
 * Decimal128.
 *
 * x comes in as a UInt256 and not as a Decimal128, because exp2m1 and
 * exp10m1 pass x * ln(2) or x * ln(10), and that needs more than 34 digits.
 */
internal fun expm1BelowOne(
    xScaled: UInt256,
    sign: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val xBinary = decimalToBinaryFixed(xScaled, -EXTENDED_SCALE)

    // We split |x| = k/64 + z. The table has e^(k/64) - 1, and the polynomial
    // gives us e^z - 1.
    val k = shrUInt256(xBinary, BINARY_SCALE_BITS - EXPM1_TABLE_BITS).w0.toInt()
    val kBinary = shlUInt256(UInt256(0uL, 0uL, 0uL, k.toULong()), BINARY_SCALE_BITS - EXPM1_TABLE_BITS)
    val zBinary = xBinary - kBinary

    // g(z) = (exp(z)-1)/z, so expm1(z) = z * g(z).
    val ez = if (zBinary.isZero) UInt256.ZERO
             else binaryFixedMul(zBinary, binaryHornerPoly(zBinary, EXPM1_MINIMAX_COEFFS))

    // Reconstruct: expm1(|x|) = E1[k] + expm1(z) + E1[k] * expm1(z).
    val e1k = EXPM1_TABLE[k]
    val expm1Pos = if (k == 0) ez else e1k + ez + binaryFixedMul(e1k, ez)

    // For negative x, expm1(-y) = -expm1(y) / exp(y).
    val result = if (sign) binaryFixedDivide(expm1Pos, BINARY_ONE + expm1Pos)
                 else expm1Pos

    val (decCoeff, decExp) = binaryFixedToDecimal(result)
    return roundToDecimal128From256(
        sign = sign, coefficient = decCoeff, exponent = decExp,
        mode = mode, status = status,
        trueValue = JUST_ABOVE,
    )
}

private fun expm1ViaExp(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val coeff = x.internalCoefficient
    val xExp = x.exponent
    val sign = x.isNegative

    // For |x| >= 10^5 we stop, just like exp(): a positive x overflows, and
    // for a negative x the result is within a fraction of an ulp of -1.
    if (x.adjustedExponent >= 5) {
        return if (sign) expm1NearNegOne(mode, status)
               else raiseOverflow(false, mode, status)
    }

    // Compute exp(x) unrounded at ~76 digits and subtract 1 at that scale, so
    // we round only once. Rounding exp(x) to 34 digits first and then
    // subtracting 1 rounds twice, which can be off by 1 ulp.
    val (expCoeff, expExp) = expExtended(sign, coeff, xExp)
    return expMinusOneRounded(sign, expCoeff, expExp, mode, status)
}

/**
 * Round e^x - 1 for |x| >= 1, given e^x unrounded as [expCoeff] * 10^[expExp]
 * and the [sign] of x.
 */
internal fun expMinusOneRounded(
    sign: Boolean,
    expCoeff: UInt256,
    expExp: Int,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    raiseInexact(status)

    if (!sign) {
        // x >= 1, so exp(x) >= e and expm1(x) = exp(x) - 1 has no cancellation.
        if (expExp > 0) {
            // exp(x) >= 10^76: the -1 falls far below the 34-digit result and
            // can't change it. This also yields Infinity + OVERFLOW for huge x.
            return roundToDecimal128From256(false, expCoeff, expExp,
                mode, status, trueValue = JUST_ABOVE)
        }
        val one = pow10UInt256(-expExp)
        return roundToDecimal128From256(false, expCoeff - one, expExp,
            mode, status, trueValue = JUST_ABOVE)
    }

    // x <= -1, so exp(x) is in (0, 1/e] and expm1(x) = -(1 - exp(x)). Evaluate
    // 1 - exp(x) at the extended scale 10^-EXTENDED_SCALE.
    val shift = expExp + EXTENDED_SCALE
    val expScaled = if (shift >= 0) multiplyUInt256ByPow10(expCoeff, shift)
                    else expCoeff.divPow10(-shift)
    if (expScaled.isZero) {
        // exp(x) < 10^-76, so expm1(x) sits within less than half a ulp of -1.
        return expm1NearNegOne(mode, status)
    }
    val one = pow10UInt256(EXTENDED_SCALE)
    return roundToDecimal128From256(true, one - expScaled, -EXTENDED_SCALE,
        mode, status, trueValue = JUST_ABOVE)
}

/**
 * Return e^x - 1 for large negative x, where e^x is negligible and the result
 * sits within less than half a ulp of -1.
 */
internal fun expm1NearNegOne(mode: RoundingMode, status: Decimal128Status?): Decimal128 =
    NEG_ONE_P34_D128.roundWithinHalfUlpAndRaise(exactCloserToZero = true, mode, status)
