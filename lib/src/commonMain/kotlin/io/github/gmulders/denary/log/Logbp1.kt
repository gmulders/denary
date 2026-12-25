package io.github.gmulders.denary.log

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

/**
 * Compute log2(1 + [x]), accurate for small [x].
 *
 * Exact when 1 + [x] is a power of two, so `log2p1(7)` is 3 and
 * `log2p1(-0.75)` is -2.
 *
 * Special cases:
 * - `log2p1(-1)` -> -Inf
 * - `log2p1(x < -1)` -> qNaN
 * - `log2p1(±0)` -> ±0
 */
@Ieee754("9.2")
fun log2p1(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 = withTraps(ctx, status) { signals ->
    logBasep1(
        x, ctx.roundingMode, signals,
        inverseLnBase = INV_LN2_EXTENDED,
        exactLog = ::exactLog2,
        logOfLargeX = ::log2Impl,
    )
}

/**
 * Compute log10(1 + [x]), accurate for small [x].
 *
 * Exact when 1 + [x] is a power of ten, so `log10p1(99)` is 2 and
 * `log10p1(-0.9)` is -1.
 *
 * Special cases:
 * - `log10p1(-1)` -> -Inf
 * - `log10p1(x < -1)` -> qNaN
 * - `log10p1(±0)` -> ±0
 */
@Ieee754("9.2")
fun log10p1(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> log10p1Impl(x, ctx.roundingMode, signals) }

private fun log10p1Impl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // For x = 10^n, log10(1 + x) = n + 10^-n / ln(10) - ..., just above n. For
    // a large n we would lose that extra and return n as if it were exact. So
    // from n = 35 on we return n here, rounded as an inexact value.
    if (x.isFinite && !x.isNegative && !x.isZero && x.isPowerOf10() && x.adjustedExponent > Decimal128.PRECISION) {
        val n = UInt128(0uL, x.adjustedExponent.toULong())
        val padding = Decimal128.PRECISION - n.decimalDigits()
        return roundToDecimal128(
            sign = false,
            coefficient = n * UInt128.POWERS_OF_TEN[padding],
            exponent = -padding,
            trueValue = JUST_ABOVE,
            mode = mode,
            status = status,
        )
    }
    return logBasep1(
        x, mode, status,
        inverseLnBase = INV_LN10_EXTENDED,
        exactLog = ::exactLog10,
        logOfLargeX = ::log10Impl,
    )
}

// log_b(1 + x) = ln(1 + x) / ln(b). We compute ln(1 + x) the way logp1 does,
// without rounding, and multiply by 1/ln(b) at 76 digits, so we round only
// once.
private inline fun logBasep1(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
    inverseLnBase: UInt256,
    exactLog: (sum: UInt256, exponent: Int) -> Int?,
    logOfLargeX: (Decimal128, RoundingMode, Decimal128Status?) -> Decimal128,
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

    val coeff = x.internalCoefficient
    val exp = x.exponent

    // Tiny |x|: ln(1 + x) = x - x^2/2 + x^3/3 - ..., summed to 76 digits
    // counted from the first digit of x.
    if (x.adjustedExponent <= LOGP1_TINY_CUTOFF) {
        val scaleExp = exp + coeff.decimalDigits() - (UInt256.MAX_DIGITS - 1)
        val sum = tinyTaylorSum(
            coeff.toUInt256(), exp, scaleExp,
            divisor = { k -> k.toULong() },
            negativeTerm = { k -> if (x.isNegative) true else (k and 1) == 0 },
        )
        val scaled = mulDivPow10(sum.magnitude, inverseLnBase, EXTENDED_SCALE)
        return roundToDecimal128From256(sum.negative, scaled, scaleExp,
            mode, status, trueValue = JUST_ABOVE)
    }

    // With an exponent above 0, 1 + x ends in a 1, so it can't be a power of 2
    // or 10.
    if (exp <= 0) {
        val one = pow10UInt256(-exp)
        val sum = if (x.isNegative) one - coeff.toUInt256() else one + coeff.toUInt256()
        val exact = exactLog(sum, exp)
        if (exact != null) return Decimal128.fromInt(exact)
    }

    val (lnValue, negative, scale) = logp1Scaled(x) ?: return logOfLargeX(x, mode, status)
    val scaled = mulDivPow10(lnValue, inverseLnBase, EXTENDED_SCALE)
    return roundToDecimal128Scaled(scaled, negative, mode, status, scale)
}

private fun stripTrailingZeros(sum: UInt256, exponent: Int): Pair<UInt256, Int> {
    var value = sum
    var exp = exponent
    while (true) {
        val (quotient, remainder) = value.divRemScalar(10uL)
        if (remainder != 0uL) return value to exp
        value = quotient
        exp++
    }
}

// n when sum * 10^exponent is exactly 2^n, and null otherwise. Once the
// trailing zeros are gone, a whole power of two has exponent 0, and a
// fractional one is 2^-k = 5^k * 10^-k.
internal fun exactLog2(sum: UInt256, exponent: Int): Int? {
    val (value, exp) = stripTrailingZeros(sum, exponent)
    if (exp > 0) return null
    if (exp == 0) {
        val n = value.bitLength() - 1
        // Past 2^112 the power has more than 34 digits, so it can't be one of ours.
        if (n > 112) return null
        return if (value == UInt128.TWO.pow(n).toUInt256()) n else null
    }
    val k = -exp
    // And past 5^48 too.
    if (k > 48) return null
    return if (value == UInt128.FIVE.pow(k).toUInt256()) -k else null
}

// n when sum * 10^exponent is exactly 10^n, and null otherwise.
private fun exactLog10(sum: UInt256, exponent: Int): Int? {
    val (value, exp) = stripTrailingZeros(sum, exponent)
    return if (value == UInt256.ONE) exp else null
}
