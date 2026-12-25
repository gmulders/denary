package io.github.gmulders.denary.log

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

internal fun lnScaled(x: Decimal128): Triple<UInt256, Boolean, Int> {
    require(x.isFinite && !x.isZero && !x.isNegative) { "lnScaled requires positive finite x" }
    return lnScaledUInt256(x.coefficientToUInt256(), x.exponent)
}

internal fun lnScaledUInt256(coeff256: UInt256, exp: Int): Triple<UInt256, Boolean, Int> {
    require(!coeff256.isZero) { "lnScaledUInt256 requires nonzero coefficient" }
    val coeffDigits = coeff256.decimalDigits()
    val adjustedExp = coeffDigits + exp - 1

    val nearOne = lnNearOne(coeff256, exp, adjustedExp)
    if (nearOne != null) return Triple(nearOne.scaled, nearOne.negative, nearOne.scale)

    // General path. Write x = f * 10^m (1 <= f < 10), then
    // ln(x) = ln(f) + m*ln(10). We break down ln(f) further using a table:
    // pick r close to f, compute d = (f-r)/r, and use
    // ln(f) = ln(r) + ln(1+d) where d < 0.1.
    val m = adjustedExp.toLong()

    val fScaleUp = EXTENDED_SCALE - coeffDigits + 1
    val fScaled = multiplyUInt256ByPow10(coeff256, fScaleUp)

    // r follows from f: floor(f * 10) / 10, so r = 1.0, 1.1, ..., 9.9.
    val tableIndex = fScaled.divPow10(EXTENDED_SCALE - 1).w0.toInt() - 10
    val lnRBin = LN_TABLE_BIN[tableIndex]

    val rScaled = multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, (tableIndex + 10).toULong()), EXTENDED_SCALE - 1)
    val diffScaled = fScaled - rScaled
    val (numHi, numLo) = mul256x256Full(diffScaled, ONE_EXTENDED)
    val deltaScaled = divRem512by256(numHi, numLo, rScaled).first

    val deltaBin = decimalToBinaryFixed(deltaScaled, -EXTENDED_SCALE)
    val lnDeltaBin = lnOnePlusBinary(deltaBin, false)
    val lnFBin = lnRBin + lnDeltaBin

    // We have ln(f) in binary. Now we need to add m*ln(10), but m*ln(10)
    // can be huge (up to ~14200) which would overflow the binary fixed-point
    // representation, so we switch to decimal for the final combination.
    val (lnFDec, _) = binaryFixedToDecimal(lnFBin)

    if (m == 0L) return Triple(lnFDec, false, EXTENDED_SCALE)

    // m*ln(10) can reach about 14200, and with 76 decimals that doesn't fit a
    // UInt256, so we add at 72 decimals instead.
    val absM = if (m > 0) m.toULong() else (-m).toULong()
    val (hi, lo) = mul256x256Full(LN10_EXTENDED, UInt256(0uL, 0uL, 0uL, absM))
    val mLn10 = divRem512byPow10(hi, lo, EXTENDED_SCALE - LN_SUM_SCALE)
    val lnF = lnFDec.divPow10(EXTENDED_SCALE - LN_SUM_SCALE)

    return if (m > 0) Triple(lnF + mLn10, false, LN_SUM_SCALE)
           else Triple(mLn10 - lnF, true, LN_SUM_SCALE)
}

internal class LnNearOne(val scaled: UInt256, val negative: Boolean, val scale: Int)

/**
 * Compute ln(x) when x is within 0.1 of 1, or return null when it isn't.
 *
 * Just below 1, splitting x into f * 10^m loses digits: for x = 0.99 that
 * gives ln(9.9) - ln(10), and those two nearly cancel. So we write x = 1 + u
 * or x = 1 - u and calculate ln(1±u) with the polynomial.
 */
internal fun lnNearOne(coeff256: UInt256, exp: Int, adjustedExp: Int): LnNearOne? {
    if (adjustedExp != 0 && adjustedExp != -1) return null
    val above = adjustedExp == 0
    val xScaled = multiplyUInt256ByPow10(coeff256, EXTENDED_SCALE + exp)
    val uBig = if (above) xScaled - ONE_EXTENDED else ONE_EXTENDED - xScaled
    if (uBig >= TENTH_EXTENDED) return null

    // The polynomial gives ln(1±u)/u, which is about 1, so it keeps all its
    // bits, where a tiny ln(1±u) would start with a row of zeros. We pad the
    // exact u with zeros to 76 digits and multiply it by that ratio, which
    // gives the digits of ln(1±u) as a whole number. The ratio stays below
    // 1.06, so the product fits in a UInt256.
    val uBin = decimalToBinaryFixed(uBig, -EXTENDED_SCALE)
    val ratio = lnOnePlusOverU(uBin, negative = !above)
    val uDigits = uBig.decimalDigits()
    val uPadded = multiplyUInt256ByPow10(uBig, EXTENDED_SCALE - uDigits)
    val scaled = binaryFixedMul(uPadded, ratio)
    return LnNearOne(scaled, !above, 2 * EXTENDED_SCALE - uDigits)
}

internal fun lnOnePlusDecimal(uScaled: UInt256, scale: Int, negative: Boolean): UInt256 {
    val uBin = decimalToBinaryFixed(uScaled, -scale)
    val resultBin = lnOnePlusBinary(uBin, negative)
    val (decCoeff, _) = binaryFixedToDecimal(resultBin)
    return decCoeff.divPow10(EXTENDED_SCALE - scale)
}

internal fun lnOnePlusBinary(uBin: UInt256, negative: Boolean): UInt256 {
    if (uBin.isZero) return UInt256.ZERO
    return binaryFixedMul(uBin, lnOnePlusOverU(uBin, negative))
}

/** Compute ln(1 + u)/u, or ln(1 - u)/-u when [negative], for a u up to 0.1. */
internal fun lnOnePlusOverU(uBin: UInt256, negative: Boolean): UInt256 {
    // ln(1+u)/u = 1 - u/2 + u^2/3 - ... alternates in sign, and UInt256 can't
    // go negative. So we sum the even and odd terms apart and subtract once at
    // the end. For 1 - u the odd terms change sign, so there we add.
    val u2 = binaryFixedMul(uBin, uBin)
    val pEven = binaryHornerPoly(u2, LN_EVEN_COEFFS)
    val pOdd = binaryHornerPoly(u2, LN_ODD_COEFFS)
    val uTimesOdd = binaryFixedMul(uBin, pOdd)
    return if (negative) pEven + uTimesOdd else pEven - uTimesOdd
}
