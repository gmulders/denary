package io.github.gmulders.denary.internal

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import io.github.gmulders.denary.internal.TrueValue.JUST_BELOW

/**
 * The result of [tinyTaylorSum].
 */
internal class TinyTaylorSum(
    val magnitude: UInt256,
    val negative: Boolean,
    /** `true` when the tail subtracts from the sum, `false` when it adds. */
    val tailSubtracts: Boolean,
) {
    /** `true` when the real value sits just above [magnitude] (the tail adds to it). */
    val valueAbove: Boolean get() = negative == tailSubtracts
}

/**
 * Sums a Taylor series for a tiny x, one term at a time, until the terms
 * become zero at the guard scale [scaleExp].
 *
 * Term k is `|x|^k / divisor(k)` (`divisor` is `k!` for exp and expm1, `k` for
 * logp1), and [negativeTerm] says whether it is subtracted.
 */
internal inline fun tinyTaylorSum(
    coeff256: UInt256,
    exp: Int,
    scaleExp: Int,
    divisor: (k: Int) -> ULong,
    negativeTerm: (k: Int) -> Boolean,
): TinyTaylorSum {
    // The first power (|x|), at the guard scale.
    var power = multiplyUInt256ByPow10(coeff256, exp - scaleExp)
    var pos = UInt256.ZERO
    var neg = UInt256.ZERO
    var k = 1
    val coeffDigits = coeff256.decimalDigits()
    // We sum the added and subtracted terms separately, so an alternating
    // series needs no signed arithmetic.
    while (k <= 40) {
        val term = power.divRemScalar(divisor(k)).first
        if (term.isZero) break
        if (negativeTerm(k)) neg += term else pos += term
        k++

        // Break the loop once the next power, |x|^k, is zero. Often the digit
        // counts already show that, and then we skip the long division.
        if (power.decimalDigits() + coeffDigits <= -exp) break
        val (hi, lo) = mul256x256Full(power, coeff256)
        power = divRem512byPow10(hi, lo, -exp)
        if (power.isZero) break
    }
    // We stopped right before term k. That first skipped term is the biggest
    // part of the tail, so its sign tells us which way the real value leans.
    val negative = neg > pos
    val magnitude = if (negative) neg - pos else pos - neg
    return TinyTaylorSum(magnitude, negative, tailSubtracts = negativeTerm(k))
}

/**
 * Sums a Taylor series for a tiny x, one term at a time, and rounds to
 * [Decimal128].
 */
internal inline fun tinyTaylorRounded(
    coeff: UInt256,
    exp: Int,
    mode: RoundingMode,
    status: Decimal128Status?,
    divisor: (k: Int) -> ULong,
    negativeTerm: (k: Int) -> Boolean,
): Decimal128 {
    val scaleExp = exp + coeff.decimalDigits() - (UInt256.MAX_DIGITS - 1)
    val sum = tinyTaylorSum(coeff, exp, scaleExp, divisor, negativeTerm)
    return roundToDecimal128From256(sum.negative, sum.magnitude, scaleExp, mode, status,
        trueValue = if (sum.valueAbove) JUST_ABOVE else JUST_BELOW)
}
