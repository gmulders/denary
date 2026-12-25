package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

/**
 * Divide [x] by [y].
 */
@Ieee754("5.4.1", operations = ["division"])
fun divide(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> divideImpl(x, y, ctx.roundingMode, signals) }

internal fun divideImpl(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isNaN || y.isNaN) return propagateNaN(x, y, status)

    val resultSign = x.isNegative xor y.isNegative

    if (x.isInfinite && y.isInfinite) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }
    if (x.isInfinite) return if (resultSign) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
    if (y.isInfinite) {
        // finite / Inf is zero. A division normally takes the exponent of x
        // minus that of y, but Inf has no exponent, so we take the smallest
        // one and report that as CLAMPED.
        raise(status, Signal.CLAMPED)
        return Decimal128.pack(resultSign, 0, UInt128.ZERO)
    }

    if (y.coefficientIsZero) {
        if (x.coefficientIsZero) {
            // 0/0 has no answer, so it is invalid (IEEE 754-2019 section 7.2).
            raise(status, Signal.INVALID_OPERATION)
            return Decimal128.NaN
        }
        raise(status, Signal.DIVISION_BY_ZERO)
        return if (resultSign) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
    }

    if (x.coefficientIsZero) {
        return roundToDecimal128(resultSign, UInt128.ZERO, x.exponent - y.exponent,
            mode = mode, status = status)
    }

    val xCoeff = x.internalCoefficient
    val yCoeff = y.internalCoefficient
    val xDigits = xCoeff.decimalDigits()
    val yDigits = yCoeff.decimalDigits()

    // We want the quotient to have at least 35 digits: the 34 we keep plus a
    // round digit.
    val scale = Decimal128.PRECISION + 1 - xDigits + yDigits

    val scaledX256 = multiplyUInt256ByPow10(xCoeff.toUInt256(), scale)

    val (quotient256, remainder128) = scaledX256.divRem(yCoeff)
    var quotient = UInt128(quotient256.w1, quotient256.w0)
    var resultExp = x.exponent - y.exponent - scale

    val maxExp = Decimal128.MAX_EXPONENT
    val preferredExp = x.exponent - y.exponent

    // We scaled x up, so an exact quotient usually ends in zeros: 6 / 2 comes
    // out as 3.000...0. We strip them again, toward the preferred exponent:
    // x.exponent - y.exponent. An inexact quotient keeps all its digits.
    //
    // The exponent can't go above the maximum, though. So if we hit the
    // maximum exponent while there are still zeros left, they stay, and the
    // result is CLAMPED, unless it overflows.
    var wasCapped = false
    if (remainder128.isZero) {
        val targetExp = minOf(preferredExp, maxExp)
        while (resultExp < targetExp) {
            quotient = quotient.divExact10() ?: break
            resultExp++
        }
        val overflows = resultExp + quotient.decimalDigits() - 1 > maxExp + Decimal128.PRECISION - 1
        wasCapped = resultExp == maxExp && resultExp < preferredExp &&
            quotient.divExact10() != null && !overflows
    }

    val result = roundToDecimal128(resultSign, quotient, resultExp,
        trueValue = if (remainder128.isZero) EXACT else JUST_ABOVE,
        mode = mode, status = status)
    if (result.isFinite && !result.isZero && wasCapped) {
        raise(status, Signal.CLAMPED)
    }
    return result
}
