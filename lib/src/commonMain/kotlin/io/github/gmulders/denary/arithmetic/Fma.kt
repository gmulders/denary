package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

/**
 * Compute `(x * y) + z` with a single rounding (fused multiply-add).
 */
@Ieee754("5.4.1", operations = ["fusedMultiplyAdd"])
fun fma(
    x: Decimal128,
    y: Decimal128,
    z: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> fmaImpl(x, y, z, ctx.roundingMode, signals) }

private fun fmaImpl(
    x: Decimal128,
    y: Decimal128,
    z: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isNaN || y.isNaN || z.isNaN) return propagateNaN3(x, y, z, status)

    val productSign = x.isNegative xor y.isNegative

    if (x.isInfinite || y.isInfinite) {
        if (x.isZero || y.isZero) {
            raise(status, Signal.INVALID_OPERATION)
            return Decimal128.NaN
        }
        val product = if (productSign) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
        return addImpl(product, z, mode, status)
    }

    if (z.isInfinite) return z.toCanonical()

    if (x.coefficientIsZero || y.coefficientIsZero) {
        val zeroVal = Decimal128(Decimal128.Kind.FINITE, productSign, x.exponent + y.exponent, UInt128.ZERO)
        return addImpl(zeroVal, z, mode, status)
    }

    val xCoeff = x.internalCoefficient
    val yCoeff = y.internalCoefficient
    // The product has at most 68 digits (so it fits in a 77-digit UInt256)
    val pCoeff = multiply256(xCoeff, yCoeff)
    val pExp = x.exponent + y.exponent
    val pDigits = pCoeff.decimalDigits()

    val zCoeffRaw = z.internalCoefficient

    // When z is zero, fma(x,y,0) = x*y, so just round the exact product and
    // adjust the exponent toward min(productExp, zExp).
    if (zCoeffRaw.isZero) {
        val preferredExp = maxOf(minOf(pExp, z.exponent), -Decimal128.BIAS)
        // When we round the product to its preferred exponent, we might
        // trigger a CLAMPED due to "folding" (this is where we select the
        // cohort member that still fits in the max exponent if the preferred
        // exponent is larger than the max exponent). But that CLAMPED should
        // not happen in fma, because the preferred exponent for fma is the
        // smaller of the preferred exponent of the product and the exponent of
        // `z`, and `z`'s exponent is never above the maximum. So we filter it
        // out.
        // A CLAMPED from an underflow to zero is a different thing, and that
        // one we keep.
        val productStatus = Decimal128Status()
        val result = fmaRound(pCoeff, productSign, pExp, Residue.EXACT, false, mode, productStatus)
        raiseAllExcept(productStatus, status, Signal.CLAMPED)
        val foldedAtTop = result.isFinite && !result.isZero && result.exponent == Decimal128.MAX_EXPONENT
        if (productStatus.isRaised(Signal.CLAMPED) && !foldedAtTop) {
            raise(status, Signal.CLAMPED)
        }
        // We pad the result with zeros, toward the preferred exponent. The
        // exact result has that exponent, so if it needs more than 34 digits
        // there, we drop digits, even if they are only zeros, and that raises
        // ROUNDED.
        if (result.isFinite && !result.isZero && preferredExp < result.exponent) {
            val padDigits = minOf(
                result.exponent - preferredExp,
                Decimal128.PRECISION - result.coefficientDigits(),
            )
            if (padDigits > 0) {
                val newCoeff = result.internalCoefficient.multiplyByPow10Safe(padDigits)
                val padded = Decimal128(result.kind, result.isNegative, result.exponent - padDigits, newCoeff)
                if (preferredExp < padded.exponent) raise(status, Signal.ROUNDED)
                return padded
            }
            raise(status, Signal.ROUNDED)
        }
        return result
    }

    val zCoeff = zCoeffRaw.toUInt256()
    val zExp = z.exponent
    val zSign = z.isNegative
    val zDigits = zCoeff.decimalDigits()

    val isSubtract = productSign != zSign

    val mCoeff: UInt256; val mExp: Int; val mDigits: Int; val mSign: Boolean
    val nCoeff: UInt256; val nDigits: Int; val nExp: Int
    if (pExp >= zExp) {
        mCoeff = pCoeff; mExp = pExp; mDigits = pDigits; mSign = productSign
        nCoeff = zCoeff; nExp = zExp; nDigits = zDigits
    } else {
        mCoeff = zCoeff; mExp = zExp; mDigits = zDigits; mSign = zSign
        nCoeff = pCoeff; nExp = pExp; nDigits = pDigits
    }

    val qDelta = mExp - nExp
    val maxDigitsM = if (isSubtract) 2 * Decimal128.PRECISION + 1 else Decimal128.PRECISION
    val headroom = maxOf(maxDigitsM - mDigits, 0)
    val shiftLeft = minOf(headroom, qDelta)
    val shiftRight = qDelta - shiftLeft

    val scaledM = if (shiftLeft > 0) multiplyUInt256ByPow10(mCoeff, shiftLeft) else mCoeff
    val resultExp = mExp - shiftLeft

    var resultCoeff: UInt256
    var resultSign: Boolean
    var residue: Residue

    when {
        shiftRight == 0 -> {
            // The exponents match, so the sum is exact.
            if (!isSubtract) {
                resultCoeff = scaledM + nCoeff
                resultSign = mSign
            } else {
                val cmp = scaledM.compareTo(nCoeff)
                when {
                    cmp > 0 -> { resultCoeff = scaledM - nCoeff; resultSign = mSign }
                    cmp < 0 -> { resultCoeff = nCoeff - scaledM; resultSign = !mSign }
                    else -> {
                        val exactZeroSign = mode == RoundingMode.TOWARD_NEGATIVE
                        return roundToDecimal128(exactZeroSign, UInt128.ZERO, resultExp,
                            mode = mode, status = status)
                    }
                }
            }
            residue = Residue.EXACT
        }

        shiftRight >= nDigits -> {
            // n falls below the last digit of m, so n only matters for the
            // rounding.
            if (!isSubtract) {
                resultCoeff = scaledM
                resultSign = mSign
                residue = negligibleResidue(nCoeff, nDigits, shiftRight)
            } else {
                resultCoeff = scaledM - UInt256.ONE
                resultSign = mSign
                residue = negligibleResidue(nCoeff, nDigits, shiftRight).flip()
            }
        }

        else -> {
            // Part of n falls below the last digit of m. We cut it off and
            // remember how much it was.
            val (truncN, truncResidue) = divPow10WithResidue(nCoeff, shiftRight)

            if (!isSubtract) {
                resultCoeff = scaledM + truncN
                resultSign = mSign
                residue = truncResidue
            } else {
                // m has 69 digits here and truncN fewer, so the difference is never
                // negative, and we don't need to compare.
                if (truncResidue == Residue.EXACT) {
                    resultCoeff = scaledM - truncN; resultSign = mSign
                    residue = Residue.EXACT
                } else {
                    // The real n is a bit more than truncN, so the result lies just
                    // below scaledM - truncN. We take one off and turn the residue
                    // around.
                    resultCoeff = scaledM - truncN - UInt256.ONE
                    resultSign = mSign
                    residue = truncResidue.flip()
                }
            }
        }
    }

    // If alignment dropped digits from n, the rounder needs to know so it can
    // raise ROUNDED.
    val discarded = shiftRight > 0
    // The rounder can't fold the result at the top like we did when `z` is
    // zero. Either the result keeps n's exponent, which fits, or m already has
    // all its digits, so there is no room to pad.
    return fmaRound(resultCoeff, resultSign, resultExp, residue, discarded, mode, status)
}

internal enum class Residue {
    EXACT, LT_HALF, HALF, GT_HALF;

    fun flip(): Residue = when (this) {
        LT_HALF -> GT_HALF
        GT_HALF -> LT_HALF
        HALF -> HALF
        EXACT -> EXACT
    }
}

private fun negligibleResidue(nCoeff: UInt256, nDigits: Int, shiftRight: Int): Residue {
    if (shiftRight > nDigits) return Residue.LT_HALF
    // shiftRight == nDigits: compare nCoeff with half a ULP = 5 * 10^(shiftRight-1)
    val half = multiplyUInt256ByPow10(UInt256.FIVE, shiftRight - 1)
    val cmp = nCoeff.compareTo(half)
    return when {
        cmp == 0 -> Residue.HALF
        cmp < 0 -> Residue.LT_HALF
        else -> Residue.GT_HALF
    }
}

private fun divPow10WithResidue(coeff: UInt256, n: Int): Pair<UInt256, Residue> {
    val quotient = coeff.divPow10(n)
    val reconstructed = multiplyUInt256ByPow10(quotient, n)
    val remainder = coeff - reconstructed
    if (remainder.isZero) return quotient to Residue.EXACT
    val half = multiplyUInt256ByPow10(UInt256.FIVE, n - 1)
    val cmp = remainder.compareTo(half)
    val residue = when {
        cmp < 0 -> Residue.LT_HALF
        cmp == 0 -> Residue.HALF
        else -> Residue.GT_HALF
    }
    return quotient to residue
}

private fun fmaRound(
    coeff: UInt256,
    sign: Boolean,
    exp: Int,
    residue: Residue,
    discarded: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    var big = coeff
    var resultExp = exp
    var roundDigit = 0uL
    var sticky = false

    val inexactResidue = residue != Residue.EXACT
    var shortened = discarded || inexactResidue

    // Translate the residue into roundDigit + sticky for the rounder.
    when (residue) {
        Residue.EXACT -> { /* nothing */ }
        Residue.LT_HALF -> { roundDigit = 0uL; sticky = true }
        Residue.HALF -> { roundDigit = 5uL; sticky = false }
        Residue.GT_HALF -> { roundDigit = 5uL; sticky = true }
    }

    val bigDigits = big.decimalDigits()
    if (bigDigits > UInt128.MAX_DIGITS) {
        if (roundDigit != 0uL) sticky = true
        val bulkShift = bigDigits - (UInt128.MAX_DIGITS + 1)
        if (bulkShift > 0) {
            val quotient = big.divPow10(bulkShift)
            val reconstructed = multiplyUInt256ByPow10(quotient, bulkShift)
            if (big != reconstructed) sticky = true
            big = quotient
        }
        big = big.divRem10 { roundDigit = it }
        resultExp += bulkShift + 1
        shortened = true
    }

    val coefficient = big.toUInt128()

    return roundToDecimal128(sign, coefficient, resultExp,
        trueValue = if (sticky) JUST_ABOVE else EXACT,
        preShortened = shortened,
        preRoundDigit = roundDigit,
        mode = mode, status = status)
}
