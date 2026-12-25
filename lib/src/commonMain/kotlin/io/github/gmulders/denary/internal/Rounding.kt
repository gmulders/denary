package io.github.gmulders.denary.internal

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import io.github.gmulders.denary.internal.TrueValue.JUST_BELOW

internal fun shouldRoundUp(
    mode: RoundingMode,
    roundDigit: ULong,
    sticky: Boolean,
    lastKeptOdd: Boolean,
    negative: Boolean,
): Boolean {
    if (roundDigit == 0uL && !sticky) return false
    return when (mode) {
        RoundingMode.HALF_EVEN ->
            roundDigit > 5uL || (roundDigit == 5uL && (sticky || lastKeptOdd))
        RoundingMode.HALF_AWAY ->
            roundDigit >= 5uL
        RoundingMode.TOWARD_ZERO -> false
        RoundingMode.TOWARD_POSITIVE -> !negative
        RoundingMode.TOWARD_NEGATIVE -> negative
    }
}

internal fun raiseOverflow(sign: Boolean, mode: RoundingMode, status: Decimal128Status?): Decimal128 {
    raiseAll(status, Signal.OVERFLOW or Signal.INEXACT or Signal.ROUNDED)
    return overflowResult(sign, mode)
}

internal fun raiseUnderflow(sign: Boolean, mode: RoundingMode, status: Decimal128Status?): Decimal128 {
    val uf = underflowResult(sign, mode)
    var signals = Signal.UNDERFLOW or Signal.SUBNORMAL or Signal.INEXACT or Signal.ROUNDED
    if (uf.isZero) signals = signals or Signal.CLAMPED
    raiseAll(status, signals)
    return uf
}

/**
 * Raise the signals that a rounded, inexact transcendental result carries.
 */
internal fun raiseInexact(
    status: Decimal128Status?,
    tiny: Boolean = false,
    clamped: Boolean = false,
) {
    var signals = Signal.INEXACT or Signal.ROUNDED
    if (tiny) signals = signals or Signal.SUBNORMAL or Signal.UNDERFLOW
    if (clamped) signals = signals or Signal.CLAMPED
    raiseAll(status, signals)
}

internal fun expOverflowOrUnderflow(
    negative: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 =
    if (negative) raiseUnderflow(false, mode, status)
    else raiseOverflow(false, mode, status)

internal fun overflowResult(sign: Boolean, mode: RoundingMode): Decimal128 = when (mode) {
    RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY ->
        if (sign) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
    RoundingMode.TOWARD_ZERO ->
        if (sign) Decimal128.NEGATIVE_MAX_VALUE else Decimal128.MAX_VALUE
    RoundingMode.TOWARD_POSITIVE ->
        if (sign) Decimal128.NEGATIVE_MAX_VALUE else Decimal128.POSITIVE_INFINITY
    RoundingMode.TOWARD_NEGATIVE ->
        if (sign) Decimal128.NEGATIVE_INFINITY else Decimal128.MAX_VALUE
}

private val MIN_SUBNORMAL = Decimal128(Decimal128.Kind.FINITE, false, Decimal128.MIN_EXPONENT, UInt128.ONE)
private val NEG_MIN_SUBNORMAL = Decimal128(Decimal128.Kind.FINITE, true, Decimal128.MIN_EXPONENT, UInt128.ONE)

private val ONE_PLUS_ULP = Decimal128(
    Decimal128.Kind.FINITE, false, -(Decimal128.PRECISION - 1),
    UInt128.POWERS_OF_TEN[Decimal128.PRECISION - 1] + UInt128.ONE,
)
private val ONE_MINUS_ULP = Decimal128(
    Decimal128.Kind.FINITE, false, -Decimal128.PRECISION,
    UInt128.POWERS_OF_TEN[Decimal128.PRECISION] - UInt128.ONE,
)
private val ONE_FULL_PRECISION = Decimal128(
    Decimal128.Kind.FINITE, false, -(Decimal128.PRECISION - 1),
    UInt128.POWERS_OF_TEN[Decimal128.PRECISION - 1],
)

/** Return 1 or 1 ± ULP depending on the rounding. */
internal fun roundedOne(isBelowOne: Boolean, mode: RoundingMode): Decimal128 {
    if (isBelowOne) {
        // exact result < 1
        val roundDown = mode == RoundingMode.TOWARD_NEGATIVE
                || mode == RoundingMode.TOWARD_ZERO
        return if (roundDown) ONE_MINUS_ULP else ONE_FULL_PRECISION
    } else {
        // exact result > 1
        val roundUp = mode == RoundingMode.TOWARD_POSITIVE
        return if (roundUp) ONE_PLUS_ULP else ONE_FULL_PRECISION
    }
}

internal fun underflowResult(sign: Boolean, mode: RoundingMode): Decimal128 {
    val roundsAwayFromZero = when (mode) {
        RoundingMode.TOWARD_POSITIVE -> !sign
        RoundingMode.TOWARD_NEGATIVE -> sign
        else -> false
    }
    return if (roundsAwayFromZero) {
        if (sign) NEG_MIN_SUBNORMAL else MIN_SUBNORMAL
    } else {
        if (sign) Decimal128.NEGATIVE_TINY_ZERO else Decimal128.TINY_ZERO
    }
}

/**
 * Where the true value lies compared with the digits we give the rounder:
 * exactly on them, a tiny bit above, or a tiny bit below.
 */
internal enum class TrueValue { EXACT, JUST_ABOVE, JUST_BELOW }

/**
 * Round a number (sign, coefficient, exponent) into a valid Decimal128.
 *
 * @param trueValue where the true value lies compared with the coefficient
 *   followed by the round digit. It is [TrueValue.JUST_ABOVE] when digits
 *   were already lost upstream (e.g. a non-zero division remainder or
 *   truncation from a wider product).
 * @param preShortened `true` when the coefficient was already trimmed upstream,
 *   even without loss, so ROUNDED still fires.
 * @param preRoundDigit the most-significant digit the caller already discarded.
 */
internal fun roundToDecimal128(
    sign: Boolean,
    coefficient: UInt128,
    exponent: Int,
    trueValue: TrueValue = EXACT,
    preShortened: Boolean = false,
    preRoundDigit: ULong = 0uL,
    mode: RoundingMode = RoundingMode.HALF_EVEN,
    status: Decimal128Status? = null,
): Decimal128 {
    require(trueValue != JUST_BELOW || coefficient < UInt128.POWERS_OF_TEN[37]) {
        "Cannot round from just below this value"
    }
    var coeff = coefficient
    var exp = exponent

    if (coeff.isZero) {
        val biased = exp + Decimal128.BIAS
        val coerced = biased.coerceIn(0, Decimal128.MAX_BIASED_EXP)
        if (coerced != biased) raise(status, Signal.CLAMPED)
        return Decimal128.pack(sign, coerced, UInt128.ZERO)
    }

    // We shorten the coefficient to at most 34 digits, and we track what we
    // discarded. roundDigit is the most-significant dropped digit, sticky is
    // true if anything below that digit was non-zero.
    var roundDigit = preRoundDigit
    var sticky = trueValue == JUST_ABOVE
    var shortened = preShortened || trueValue != EXACT || preRoundDigit != 0uL

    // The code below only handles a value that lies on or a bit above the
    // digits it gets. So we write a value JUST_BELOW 1234 as 1233.99...,
    // which is 12339 one exponent lower, with a round digit 9 and sticky set.
    // We multiply by 10 so that we never lose a digit. If we just took 1 off,
    // 1000 would become 999, and the rounder would round one digit too early.
    if (trueValue == JUST_BELOW) {
        coeff = coeff.multiplyByPow10Safe(1) + UInt128.of(roundDigit) - UInt128.ONE
        exp--
        roundDigit = 9uL
        sticky = true
    }

    while (coeff >= UInt128.TEN_POW_34) {
        if (roundDigit != 0uL) sticky = true
        coeff = coeff.divRem10 { roundDigit = it }
        exp++
        shortened = true
    }

    val inexact = roundDigit != 0uL || sticky
    val preRoundDigits = coeff.decimalDigits()

    // We don't round here if the result underflows, because the underflow
    // branch also does that. We want to prevent double rounding.
    val biasedAfterShortening = exp + Decimal128.BIAS
    val deferRoundUp = biasedAfterShortening < 0
    if (!deferRoundUp && shouldRoundUp(mode, roundDigit, sticky, (coeff.low and 1uL) == 1uL, sign)) {
        coeff += UInt128.ONE
        if (coeff >= UInt128.TEN_POW_34) {
            coeff = coeff.divRem10 { }
            exp++
            shortened = true
        }
    }

    val biased = exp + Decimal128.BIAS

    // The exponent overflows. We can try to save it by padding the
    // coefficient with zeroes and decreasing the exponent (e.g. write 12e+6112
    // as 120e+6111).
    if (biased > Decimal128.MAX_BIASED_EXP) {
        val excess = biased - Decimal128.MAX_BIASED_EXP
        val coeffDigits = coeff.decimalDigits()
        val canPad = Decimal128.PRECISION - coeffDigits
        if (excess <= canPad) {
            coeff = coeff.multiplyByPow10Safe(excess)
            var signals = Signal.CLAMPED.bit
            if (inexact) signals = signals or Signal.INEXACT
            if (shortened) signals = signals or Signal.ROUNDED
            raiseAll(status, signals)
            return Decimal128.pack(sign, Decimal128.MAX_BIASED_EXP, coeff)
        }
        raiseAll(status, Signal.OVERFLOW or Signal.INEXACT or Signal.ROUNDED)
        return overflowResult(sign, mode)
    }

    // The exponent underflows. We drop digits from the coefficient and
    // increase the exponent until it fits (e.g. 12345e-6178 becomes
    // 123e-6176). Then we round once. The digits we cut off earlier are even
    // less significant than the digits we drop now, so they only affect the
    // sticky flag.
    if (biased < 0) {
        var b = biased
        var ufRoundDigit = 0uL
        var ufSticky = sticky || roundDigit != 0uL
        while (b < 0 && !coeff.isZero) {
            if (ufRoundDigit != 0uL) ufSticky = true
            coeff = coeff.divRem10 { ufRoundDigit = it }
            b++
        }
        if (b < 0) {
            ufSticky = true
            ufRoundDigit = 0uL
        }
        if (shouldRoundUp(mode, ufRoundDigit, ufSticky, (coeff.low and 1uL) == 1uL, sign)) {
            coeff += UInt128.ONE
        }
        val ufInexact = ufRoundDigit != 0uL || ufSticky

        // Before we did any rounding, the result was tiny (below 1e-6143).
        // The IEEE 754-2019 spec requires us to decide whether the result is
        // tiny before rounding. So we need to set the signals for tininess
        // regardless of what value the result rounded to.
        var signals = Signal.SUBNORMAL or Signal.ROUNDED
        if (ufInexact) signals = signals or Signal.UNDERFLOW or Signal.INEXACT
        if (coeff.isZero) {
            raiseAll(status, signals or Signal.CLAMPED)
            return Decimal128.pack(sign, 0, UInt128.ZERO)
        }
        raiseAll(status, signals)
        return Decimal128.pack(sign, b.coerceAtLeast(0), coeff)
    }

    // The exponent fits. We check whether the value is tiny before we round.
    var signals = 0
    if (inexact) signals = signals or Signal.INEXACT
    if (shortened) signals = signals or Signal.ROUNDED
    val preRoundAdjExp = (biasedAfterShortening - Decimal128.BIAS) + preRoundDigits - 1
    if (preRoundAdjExp < Decimal128.EMIN) {
        signals = signals or Signal.SUBNORMAL
        if (inexact) signals = signals or Signal.UNDERFLOW
    }
    if (signals != 0) raiseAll(status, signals)
    return Decimal128.pack(sign, biased, coeff)
}

/**
 * Round a 256-bit coefficient to a Decimal128.
 *
 * @param trueValue where the true value lies compared with [coefficient].
 */
internal fun roundToDecimal128From256(
    sign: Boolean,
    coefficient: UInt256,
    exponent: Int,
    mode: RoundingMode = RoundingMode.HALF_EVEN,
    status: Decimal128Status? = null,
    trueValue: TrueValue = EXACT,
): Decimal128 {
    var p = coefficient
    var exp = exponent

    if (p.isZero) return roundToDecimal128(sign, UInt128.ZERO, exp,
        trueValue = trueValue, mode = mode, status = status)

    var digits = p.decimalDigits()
    var roundDigit = 0uL
    var sticky = false
    var shortened = false

    if (digits > Decimal128.PRECISION + 1) {
        val bulk = digits - (Decimal128.PRECISION + 1)
        var remaining = bulk
        while (remaining > 0) {
            val step = minOf(remaining, 19)
            p = p.divBySmallPow10(step) { if (it != 0uL) sticky = true }
            remaining -= step
        }
        exp += bulk
        digits = Decimal128.PRECISION + 1
        shortened = true
    }

    if (digits > Decimal128.PRECISION) {
        p = p.divRem10 { roundDigit = it }
        exp++
        shortened = true
    }

    val coeff = UInt128(p.w1, p.w0)

    // When we cut off something non-zero, a value just below the coefficient
    // still lies above the digits we keep.
    return roundToDecimal128(sign, coeff, exp,
        trueValue = if (sticky) JUST_ABOVE else trueValue,
        preShortened = shortened, preRoundDigit = roundDigit,
        mode = mode, status = status)
}

/**
 * Round [value], a BigNat in units of 10^[exponent], to a Decimal128.
 *
 * @param trueValue where the true value lies compared with [value].
 */
internal fun roundToDecimal128FromBigNat(
    sign: Boolean,
    value: LongArray,
    exponent: Int,
    mode: RoundingMode,
    status: Decimal128Status? = null,
    trueValue: TrueValue = EXACT,
): Decimal128 {
    val (top, dropped, rest) = BigNat.leadingDigits(value)
    return roundToDecimal128From256(sign, top, exponent + dropped, mode, status,
        trueValue = if (rest) JUST_ABOVE else trueValue)
}

/**
 * Round a fixed-point value to a Decimal128.
 *
 * The value is always treated as inexact.
 */
internal fun roundToDecimal128Scaled(
    resultScaled: UInt256,
    negative: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
    scale: Int = EXTENDED_SCALE,
): Decimal128 =
    roundToDecimal128From256(
        negative, resultScaled, -scale, mode, status, trueValue = JUST_ABOVE,
    )

internal fun stripAllTrailingZeros(v: Decimal128): Decimal128 {
    // Zero has no trailing zeros to strip, and 0 / 10 is 0 remainder 0, so the
    // loop below would never find a nonzero remainder and would spin forever.
    if (v.coefficientIsZero) return v
    var c = v.internalCoefficient
    var e = v.exponent
    while (true) {
        c = c.divExact10() ?: break
        e++
    }
    return Decimal128(v.kind, v.isNegative, e, c)
}

/**
 * Return the member of [v]'s cohort whose exponent is closest to [preferred].
 *
 * A zero comes back unchanged. Use [zeroAtPreferredExponent] for that.
 */
internal fun closestCohortMember(v: Decimal128, preferred: Long): Decimal128 {
    if (!v.isFinite || v.coefficientIsZero) return v
    var c = v.internalCoefficient
    var e = v.exponent
    if (e > preferred) {
        val steps = minOf(
            e - preferred,
            (e - Decimal128.MIN_EXPONENT).toLong(),
            (Decimal128.PRECISION - c.decimalDigits()).toLong(),
        ).toInt()
        c = c.multiplyByPow10Safe(steps)
        e -= steps
    }
    while (e < preferred && e < Decimal128.MAX_EXPONENT) {
        c = c.divExact10() ?: break
        e++
    }
    return Decimal128(v.kind, v.isNegative, e, c)
}

/**
 * Return ±0 at exponent 0, with the sign of [x].
 */
internal fun zeroWithSignOf(x: Decimal128): Decimal128 =
    if (x.isNegative) Decimal128.NEGATIVE_ZERO else Decimal128.ZERO

/**
 * Put the exact zero [zero] on the [preferred] exponent, or on the nearest end
 * of the exponent range when [preferred] lies outside it. In that case we
 * raise CLAMPED.
 */
internal fun zeroAtPreferredExponent(
    zero: Decimal128,
    preferred: Long,
    status: Decimal128Status?,
): Decimal128 {
    val e = preferred.coerceIn(Decimal128.MIN_EXPONENT.toLong(), Decimal128.MAX_EXPONENT.toLong())
    if (e != preferred) raise(status, Signal.CLAMPED)
    return Decimal128(zero.kind, zero.isNegative, e.toInt(), UInt128.ZERO)
}

internal fun stripTrailingFractionalZeros(v: Decimal128): Decimal128 {
    var c = v.internalCoefficient
    var e = v.exponent
    while (e < 0) {
        c = c.divExact10() ?: break
        e++
    }
    return Decimal128(v.kind, v.isNegative, e, c)
}
