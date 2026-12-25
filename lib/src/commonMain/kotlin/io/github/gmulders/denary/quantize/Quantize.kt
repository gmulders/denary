package io.github.gmulders.denary.quantize

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/**
 * Quantizes [x] to the exponent of [y].
 *
 * So `quantize(1.2345, 0.01)` gives 1.23, and `quantize(1.2, 0.001)` gives
 * 1.200. If the result needs more than 34 digits, or only one of the two is
 * infinite, the result is NaN. A subnormal result doesn't raise UNDERFLOW.
 */
@Ieee754("5.3.2")
fun quantize(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> quantizeImpl(x, y, ctx.roundingMode, signals) }

internal fun quantizeImpl(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isNaN || y.isNaN) return propagateNaN(x, y, status)

    if (x.isInfinite && y.isInfinite) return x.toCanonical()
    if (x.isInfinite || y.isInfinite) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }

    val targetExp = y.exponent
    if (x.coefficientIsZero) return Decimal128.pack(x.sign, targetExp + Decimal128.BIAS, UInt128.ZERO)

    val xCoeff = x.internalCoefficient
    val shift = x.exponent - targetExp

    if (shift >= 0) {
        val digits = xCoeff.decimalDigits() + shift
        if (digits > Decimal128.PRECISION) {
            raise(status, Signal.INVALID_OPERATION)
            return Decimal128.NaN
        }
        val newCoeff = if (shift > 0) xCoeff.multiplyByPow10Safe(shift) else xCoeff
        if (targetExp + newCoeff.decimalDigits() - 1 < Decimal128.EMIN) raise(status, Signal.SUBNORMAL)
        return Decimal128.pack(x.sign, targetExp + Decimal128.BIAS, newCoeff)
    }

    // The target exponent is higher than the current one, so we need to divide
    // the coefficient by 10^(-shift).
    val drop = -shift
    var coeff = xCoeff
    var roundDigit = 0uL
    var sticky = false

    var remaining = drop
    while (remaining > 0 && !coeff.isZero) {
        if (roundDigit != 0uL) sticky = true
        coeff = coeff.divRem10 { roundDigit = it }
        remaining--
    }

    // If we have to drop more digits than the coefficient has, the loop stops
    // early.
    if (remaining > 0) {
        sticky = true
        roundDigit = 0uL
    }

    val inexact = roundDigit != 0uL || sticky
    if (shouldRoundUp(mode, roundDigit, sticky, (coeff.low and 1uL) == 1uL, x.sign)) {
        coeff += UInt128.ONE
    }

    val biased = targetExp + Decimal128.BIAS

    var signals = Signal.ROUNDED.bit
    if (inexact) signals = signals or Signal.INEXACT
    val adjExp = targetExp + coeff.decimalDigits() - 1
    if (!coeff.isZero && adjExp < Decimal128.EMIN) signals = signals or Signal.SUBNORMAL
    raiseAll(status, signals)

    return Decimal128.pack(x.sign, biased, coeff)
}

/**
 * Return the quantum of [x]. This is the value of one unit in the last place,
 * for example `0.01` for `12.50` and for `-12.50`.
 *
 * Special cases:
 * - `quantum(±Infinity)` -> +Infinity
 */
@Ieee754("5.3.2")
fun quantum(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> quantumImpl(x, signals) }

private fun quantumImpl(
    x: Decimal128,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return Decimal128.POSITIVE_INFINITY
    return Decimal128.pack(false, x.exponent + Decimal128.BIAS, UInt128.ONE)
}

/**
 * Strip the trailing zeros after the decimal point from [x].
 *
 * For example `1.200` becomes `1.2`, and `1.0E+3` becomes `1E+3`, but `1200`
 * stays `1200`.
 */
@Extension
fun trim(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> trimImpl(x, signals) }

private fun trimImpl(
    x: Decimal128,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return x.toCanonical()
    if (x.isZero) return Decimal128.pack(x.sign, Decimal128.BIAS, UInt128.ZERO)
    if (x.exponent == 0) return x.toCanonical()

    var coeff = x.internalCoefficient
    var exp = x.exponent
    val limit = if (exp < 0) 0 else Decimal128.MAX_EXPONENT
    while (exp < limit) {
        coeff = coeff.divExact10() ?: break
        exp++
    }

    return Decimal128(Decimal128.Kind.FINITE, x.sign, exp, coeff)
}
