package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

/**
 * Return the square root of [x].
 *
 * Special cases:
 * - `sqrt(±0)` -> ±0
 * - `sqrt(negative)` -> qNaN
 */
@Ieee754("5.4.1", operations = ["squareRoot"])
fun sqrt(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> sqrtImpl(x, ctx.roundingMode, signals) }

internal fun sqrtImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan

    if (x.isZero) {
        // Zero keeps its sign, but we divide the exponent by 2, rounded down,
        // so sqrt(0E-3) is 0E-2.
        var zeroExp = x.exponent
        if (zeroExp % 2 != 0) zeroExp -= 1
        val biased = (zeroExp / 2 + Decimal128.BIAS).coerceIn(0, Decimal128.MAX_BIASED_EXP)
        return Decimal128.pack(x.isNegative, biased, UInt128.ZERO)
    }

    if (x.isNegative) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }

    if (x.isInfinite) return Decimal128.POSITIVE_INFINITY

    val r = sqrtScaled(x.internalCoefficient.toUInt256(), x.exponent, Decimal128.PRECISION + 2)
    var resultCoeff = r.root.toUInt128()
    var resultExp = r.resultExp

    // sqrt is exact when the root squares right back to the radicand, like
    // sqrt(4) = 2.
    val (_, sqLo) = mul256x256Full(r.root, r.root)
    val exact = sqLo == r.radicand

    // When it's exact, we strip trailing zeros down to half the exponent of x,
    // so sqrt(4.00) is 2.0.
    if (exact) {
        while (resultExp < r.halfExp) {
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

/** Result of [sqrtScaled]: the integer root, its exponent, the scaled radicand, and e/2. */
internal class SqrtScaled(val root: UInt256, val resultExp: Int, val radicand: UInt256, val halfExp: Int)

/**
 * Compute the square root of [coeff] * 10^[exp] as a whole number with about
 * [targetResultDigits] digits, rounded down.
 *
 * sqrt(c * 10^e) only splits cleanly when e is even, into sqrt(c) * 10^(e/2), so
 * if e is odd we fold a factor of 10 into c first. Then we pad c out to twice
 * targetResultDigits, so its integer square root lands with that many digits.
 */
internal fun sqrtScaled(coeff: UInt256, exp: Int, targetResultDigits: Int): SqrtScaled {
    var e = exp
    val c = if (e % 2 != 0) {
        e -= 1
        multiplyUInt256BySmall(coeff, 10uL)
    } else {
        coeff
    }
    val halfExp = e / 2

    // The padding has to be even so it factors out later as 10^(evenScaleUp / 2).
    val cDigits = c.decimalDigits()
    val scaleUp = (2 * targetResultDigits - cDigits).coerceAtLeast(0)
    val evenScaleUp = if (scaleUp % 2 != 0) scaleUp + 1 else scaleUp

    val radicand = multiplyUInt256ByPow10(c, evenScaleUp)
    val root = uint256Sqrt(radicand)
    return SqrtScaled(root, halfExp - evenScaleUp / 2, radicand, halfExp)
}

/** Compute floor(sqrt([n])) with Newton's method, x' = (x + n/x) / 2. */
internal fun uint256Sqrt(n: UInt256): UInt256 {
    val d = n.decimalDigits()

    // Seed with the square root of the top 14 or 15 digits, calculated in
    // Double arithmetic. We drop an even number of digits, so we can scale
    // back up by exactly 10^(dropped/2). The +1 makes sure we start above the
    // root.
    val topLen = if (d % 2 == 0) minOf(d, 14) else minOf(d, 15)
    val nTop = n.divPow10(d - topLen)
    val sqrtTop = kotlin.math.sqrt(nTop.w0.toDouble()).toLong() + 1
    var x = multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, sqrtTop.toULong()), (d - topLen) / 2)

    // Newton: x' = (x + n/x) / 2. Each step doubles correct digits.
    // Starting from ~7 digits (Double seed), 3 steps reach 56 digits
    // which exceeds the 39-digit max for sqrt(UInt256). 6 is a safe bound.
    repeat(6) {
        val next = (x + n.divRem(x).first).divRemScalar(2uL).first
        if (next >= x) return x
        x = next
    }

    return x
}

/**
 * Compute floor(sqrt(n)) for the 512-bit n = [hi]:[lo], with Newton's method,
 * x' = (x + n/x) / 2.
 *
 * We start at the power of two just above the root, or at 2^256 - 1 when that
 * doesn't fit, and stop at the first step that no longer goes down. We halve
 * x and n/x before adding them, because their sum may not fit in 256 bits.
 */
internal fun uint512Sqrt(hi: UInt256, lo: UInt256): UInt256 {
    if (hi.isZero) return uint256Sqrt(lo)
    // From (2^256 - 1)^2 upwards the root is 2^256 - 1 itself, and no seed
    // can sit above it. The number just below, (2^256 - 1)^2 - 1, has the
    // root 2^256 - 2, and there the last quotient n/x would be 2^256, which
    // doesn't fit. Everywhere else a seed above the root fits, and every
    // quotient n/x then fits too.
    val allOnes = UInt256(ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE)
    val belowAllOnes = allOnes - UInt256.ONE
    if (hi > belowAllOnes) return allOnes
    if (hi == belowAllOnes) return if (lo.isZero) belowAllOnes else allOnes
    val halfBits = (256 + hi.bitLength() + 1) / 2
    var x = if (halfBits >= 256) allOnes else shlUInt256(UInt256.ONE, halfBits)
    while (true) {
        val q = divRem512by256(hi, lo, x).first
        val bothOdd = (x.w0 and 1uL) == 1uL && (q.w0 and 1uL) == 1uL
        val next = shrUInt256(x, 1) + shrUInt256(q, 1) + (if (bothOdd) UInt256.ONE else UInt256.ZERO)
        if (next >= x) return x
        x = next
    }
}

/**
 * Compute the square root of [coeff] * 10^[exp] to about 76 digits, rounded
 * down.
 *
 * For 76 digits the radicand needs ~152, and that takes 512 bits.
 */
internal fun sqrtScaledExtended(coeff: UInt256, exp: Int): Pair<UInt256, Int> {
    require(!coeff.isZero) { "sqrtScaledExtended needs a nonzero radicand" }
    val digits = coeff.decimalDigits()
    // We pad coeff with zeros, so multiply it by 10^pad, up to 152 digits, so
    // its root gets 76. The exponent has to stay even so we can halve it, so
    // sometimes we pad one more, to 153.
    var pad = 2 * EXTENDED_SCALE - digits
    if ((exp - pad) % 2 != 0) pad += 1
    // We can't multiply by 10^pad in one go, because the 512-bit product takes
    // two factors of at most 77 digits. So we split it in two: first we
    // multiply coeff by as much of it as still fits in 77 digits, and then
    // multiply that by the rest into 512 bits.
    val padInPlace = minOf(pad, UInt256.MAX_DIGITS - digits)
    val base = multiplyUInt256ByPow10(coeff, padInPlace)
    val (hi, lo) = mul256x256Full(base, pow10UInt256(pad - padInPlace))
    return uint512Sqrt(hi, lo) to (exp - pad) / 2
}
