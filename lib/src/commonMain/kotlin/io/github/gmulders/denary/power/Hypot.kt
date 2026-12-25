package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import kotlin.math.abs

/**
 * Compute sqrt([x]^2 + [y]^2) without intermediate overflow or underflow.
 *
 * Special cases:
 * - `hypot(±Inf, qNaN)` -> +Inf, in either order
 * - `hypot(±Inf, sNaN)` -> qNaN, in either order
 * - `hypot(±0, ±0)` -> +0
 */
@Ieee754("9.2")
fun hypot(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> hypotImpl(x, y, ctx.roundingMode, signals) }

private fun hypotImpl(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isSignalingNaN || y.isSignalingNaN) {
        raise(status, Signal.INVALID_OPERATION)
        return if (x.isSignalingNaN) x.quietNaN() else y.quietNaN()
    }

    // An infinity wins over a quiet NaN, because Inf^2 + y^2 is Inf whatever y
    // is.
    if (x.isInfinite || y.isInfinite) {
        return Decimal128.POSITIVE_INFINITY
    }

    if (x.isNaN) return x.quietNaN()
    if (y.isNaN) return y.quietNaN()

    // hypot(0, y) = |y| is exact, so it gets the preferred exponent. For hypot
    // it is the smaller of the two exponents of x and y.
    val preferredExp = minOf(x.exponent, y.exponent)
    if (x.isZero && y.isZero) return zeroAtPreferredExponent(Decimal128.ZERO, preferredExp.toLong(), status)
    if (x.isZero || y.isZero) {
        val nonZero = if (x.isZero) y else x
        val result = closestCohortMember(nonZero.abs(), preferredExp.toLong())
        raiseRoundedAbovePreferred(result, preferredExp.toLong(), status)
        if (result.isSubnormal) raise(status, Signal.SUBNORMAL)
        return result
    }

    val cx = x.internalCoefficient
    val cy = y.internalCoefficient
    val ex = x.exponent
    val ey = y.exponent

    // When y is more than 36 powers of ten below x,
    // hypot(x, y) = x + y^2/(2x) - ..., and y^2/(2x) is far below the last
    // digit of x. So we return x, rounded as inexact. We pad it to 34 digits
    // first, so that rounding up turns 1.72 into 1.720...001 and not 1.73.
    val ax = x.adjustedExponent
    val ay = y.adjustedExponent
    val xIsLarger = ax >= ay
    if (abs(ax - ay) > Decimal128.PRECISION + 2) {
        val larger = (if (xIsLarger) x else y).padToFullPrecision()
        return roundToDecimal128(
            sign = false,
            coefficient = larger.internalCoefficient,
            exponent = larger.exponent,
            trueValue = JUST_ABOVE, mode = mode,
            status = status,
        )
    }
    // Bring both coefficients to the smaller exponent. We scale up the one
    // with the larger exponent, which isn't always the larger number. Because
    // the two are at most 36 powers of ten apart, it gets at most 36 + 34 = 70
    // digits and still fits in a UInt256.
    val shift = abs(ex - ey)
    val xHasLargerExp = ex >= ey
    val cxScaled = if (xHasLargerExp) multiplyUInt256ByPow10(cx.toUInt256(), shift) else cx.toUInt256()
    val cyScaled = if (xHasLargerExp) cy.toUInt256() else multiplyUInt256ByPow10(cy.toUInt256(), shift)
    val baseExp = minOf(ex, ey)

    // cx^2 + cy^2 in 512-bit arithmetic.
    val (xSqHi, xSqLo) = mul256x256Full(cxScaled, cxScaled)
    val (ySqHi, ySqLo) = mul256x256Full(cyScaled, cyScaled)
    val (sumHi, sumLo) = add512(xSqHi, xSqLo, ySqHi, ySqLo)

    // We bring the sum to 72 digits, so its root gets 36, two more than we
    // need. We trim or pad by an even number of digits, so the exponent stays
    // even and we can halve it.
    val targetRadicandDigits = 2 * (Decimal128.PRECISION + 2)
    var sqrtInput: UInt256
    var sqrtExp = 2 * baseExp
    var trimExact = true

    if (sumHi.isZero) {
        sqrtInput = sumLo
    } else {
        val hiDigits = sumHi.decimalDigits()
        val totalDigits = hiDigits + UInt256.MAX_DIGITS
        val trimDigits = totalDigits - targetRadicandDigits
        val evenTrim = if (trimDigits % 2 == 0) trimDigits else trimDigits + 1
        val divisor = pow10UInt256(evenTrim)
        val (trimmed, remainder) = divRem512by256(sumHi, sumLo, divisor)
        sqrtInput = trimmed
        trimExact = remainder.isZero
        sqrtExp += evenTrim
    }

    val inputDigits = sqrtInput.decimalDigits()
    if (inputDigits < targetRadicandDigits) {
        val pad = targetRadicandDigits - inputDigits
        val evenPad = if (pad % 2 == 0) pad else pad + 1
        sqrtInput = multiplyUInt256ByPow10(sqrtInput, evenPad)
        sqrtExp -= evenPad
    }

    val sqrtResult = uint256Sqrt(sqrtInput)
    val resultExp = sqrtExp / 2
    val (_, sqLo) = mul256x256Full(sqrtResult, sqrtResult)
    val isExact = trimExact && sqLo == sqrtInput

    if (isExact) {
        // The exact root can be wider than 34 digits, so keep stripping
        // trailing zeros until it fits the format too, not just until it
        // reaches the preferred exponent.
        var c = sqrtResult.toUInt128()
        var e = resultExp
        while (e < preferredExp || c.decimalDigits() > Decimal128.PRECISION) {
            c = c.divExact10() ?: break
            e++
        }
        if (c.decimalDigits() <= Decimal128.PRECISION && e > preferredExp) {
            raise(status, Signal.ROUNDED)
        }
        // The result is exact, but it can still be too large, like
        // hypot(6E+6144, 8E+6144) = 1E+6145, or subnormal. Or it has more than
        // 34 digits, even without its trailing zeros. Rounding handles this.
        return roundToDecimal128(
            sign = false,
            coefficient = c,
            exponent = e,
            mode = mode,
            status = status,
        )
    }

    // Trim to 36 digits and round.
    var result = sqrtResult
    var finalExp = resultExp
    val resultDigits = result.decimalDigits()
    val targetDigits = Decimal128.PRECISION + 2
    if (resultDigits > targetDigits) {
        val trim = resultDigits - targetDigits
        result = result.divPow10(trim)
        finalExp += trim
    }

    return roundToDecimal128(
        sign = false,
        coefficient = result.toUInt128(),
        exponent = finalExp,
        trueValue = JUST_ABOVE,
        mode = mode,
        status = status,
    )
}
