package io.github.gmulders.denary.exp

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import io.github.gmulders.denary.power.asExactInteger

/**
 * Compute 2^[x] - 1, accurate for small [x].
 *
 * Exact when [x] is a whole number and the result fits 34 digits, so
 * `exp2m1(3)` is 7 and `exp2m1(-1)` is -0.5.
 *
 * Special cases:
 * - `exp2m1(±0)` -> ±0
 */
@Ieee754("9.2")
fun exp2m1(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> expBasem1(x, ctx.roundingMode, signals, LN2_EXTENDED, ::twoToTheNMinusOne) }

/**
 * Compute 10^[x] - 1, accurate for small [x].
 *
 * Exact when [x] is a whole number and the result fits 34 digits, so
 * `exp10m1(2)` is 99 and `exp10m1(-1)` is -0.9.
 *
 * Special cases:
 * - `exp10m1(±0)` -> ±0
 */
@Ieee754("9.2")
fun exp10m1(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> expBasem1(x, ctx.roundingMode, signals, LN10_EXTENDED, ::tenToTheNMinusOne) }

// b^x - 1 = expm1(x * ln(b)). We form y = x * ln(b) at 76 digits and then
// do what expm1 does, with y.
private inline fun expBasem1(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
    lnBase: UInt256,
    atWholeNumber: (n: Long, mode: RoundingMode, status: Decimal128Status?) -> Decimal128?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return if (x.isNegative) Decimal128.NEGATIVE_ONE else Decimal128.POSITIVE_INFINITY
    if (x.isZero) return zeroWithSignOf(x)

    // For a whole number x, b^x - 1 is often exact, like 2^3 - 1 = 7. So we
    // work these out exactly.
    val n = asExactInteger(x)
    if (n != null) {
        val result = atWholeNumber(n, mode, status)
        if (result != null) return result
    }

    val sign = x.isNegative
    val coeff = x.internalCoefficient

    // y = |x| * ln(b), cut down to 76 digits. The product of a 34-digit and a
    // 77-digit number can have 111 digits, so we drop the ones we can't keep.
    val (productHi, productLo) = mul256x256Full(coeff.toUInt256(), lnBase)
    val dropped = coeff.decimalDigits() + lnBase.decimalDigits() - (UInt256.MAX_DIGITS - 1)
    val yCoeff = divRem512byPow10(productHi, productLo, dropped)
    val yExp = x.exponent - EXTENDED_SCALE + dropped
    val yAdjustedExp = yCoeff.decimalDigits() - 1 + yExp

    return when {
        // Tiny |y|: b^x - 1 = y + y^2/2 + y^3/6 + ..., summed to 76 digits counted
        // from the first digit of y. This also covers a subnormal x, whose result is
        // tiny too; the rounder raises the signals for that itself.
        yAdjustedExp <= EXPM1_TINY_CUTOFF -> {
            var factorial = 1uL
            tinyTaylorRounded(
                yCoeff, yExp, mode, status,
                divisor = { k -> if (k > 1) factorial *= k.toULong(); factorial },
                negativeTerm = { k -> sign && (k and 1) == 1 },
            )
        }

        // |y| >= 10^5: b^x overflows for a positive x, and for a negative x the
        // result is within a fraction of an ulp of -1.
        yAdjustedExp >= 5 ->
            if (sign) expm1NearNegOne(mode, status) else raiseOverflow(false, mode, status)

        // |y| >= 1: b^x is far from 1, so we take exp(y) unrounded and
        // subtract the 1 before the one rounding.
        yAdjustedExp >= 0 -> {
            val scale = UInt256.MAX_DIGITS - 2 - yAdjustedExp
            val (expCoeff, expExp) = expExtended(yCoeff.atScale(yExp, scale), sign, scale)
            expMinusOneRounded(sign, expCoeff, expExp, mode, status)
        }

        else -> expm1BelowOne(yCoeff.atScale(yExp, EXTENDED_SCALE), sign, mode, status)
    }
}

// The value this * 10^exponent as a whole number of units of 10^-scale.
private fun UInt256.atScale(exponent: Int, scale: Int): UInt256 {
    val shift = exponent + scale
    return if (shift >= 0) multiplyUInt256ByPow10(this, shift) else divPow10(-shift)
}

// 2^n - 1 for a whole n, worked out exactly while it fits a UInt256. If it
// does not fit a UInt256, we return null.
private fun twoToTheNMinusOne(n: Long, mode: RoundingMode, status: Decimal128Status?): Decimal128? {
    if (n in 1..250) {
        val value = shlUInt256(UInt256.ONE, n.toInt()) - UInt256.ONE
        return roundToDecimal128From256(false, value, 0, mode, status)
    }
    if (n in -(UInt256.MAX_DIGITS - 1)..-1) {
        // 2^-k - 1 = -(10^k - 5^k) / 10^k.
        val k = -n.toInt()
        var fiveToTheK = UInt256.ONE
        repeat(k) { fiveToTheK = multiplyUInt256BySmall(fiveToTheK, 5uL) }
        return roundToDecimal128From256(true, pow10UInt256(k) - fiveToTheK, -k, mode, status)
    }
    return null
}

// 10^n - 1 for a whole n is a row of nines: 99...9 for a positive n, and
// -0.99...9 for a negative one. That sits right against 10^n or -1, too
// close for the general path to tell apart, so we always do it here.
private fun tenToTheNMinusOne(n: Long, mode: RoundingMode, status: Decimal128Status?): Decimal128 {
    val guardDigits = Decimal128.PRECISION + 2
    val length = if (n > 0) n else -n
    val nines = UInt128.POWERS_OF_TEN[minOf(length, guardDigits.toLong()).toInt()] - UInt128.ONE
    val cut = length > guardDigits
    if (n > 0) {
        // Far past the largest exponent there is nothing to round. Stopping
        // here also keeps the exponent below within an Int.
        if (n > 2L * Decimal128.EMAX) return raiseOverflow(false, mode, status)
        return roundToDecimal128(
            sign = false, coefficient = nines, exponent = if (cut) (n - guardDigits).toInt() else 0,
            trueValue = if (cut) JUST_ABOVE else EXACT, mode = mode, status = status,
        )
    }
    return roundToDecimal128(
        sign = true, coefficient = nines, exponent = -minOf(length, guardDigits.toLong()).toInt(),
        trueValue = if (cut) JUST_ABOVE else EXACT, mode = mode, status = status,
    )
}
