package io.github.gmulders.denary.trig

import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.power.*

private const val TRIG_DOUBLINGS = 5

/**
 * Compute sin(r) and cos(r) in binary fixed point at scale 2^252.
 *
 * [r] is the size of the reduced argument, at most about π/4. The caller
 * puts the sign back.
 */
internal fun sinCosBinary(r: UInt256): Pair<UInt256, UInt256> {
    // Uses secondary reduction by 32 = 2^5, followed by minimax polynomial
    // evaluation and double-angle reconstruction steps.

    val s = shrUInt256(r, TRIG_DOUBLINGS)

    val t = binaryFixedMul(s, s)
    val t2 = binaryFixedMul(t, t)

    // sin(s) = s * (P_even(t^2) - t * P_odd(t^2))
    val sinPEven = binaryHornerPoly(t2, SIN_EVEN_COEFFS)
    val sinPOdd = binaryHornerPoly(t2, SIN_ODD_COEFFS)
    val sinP = sinPEven - binaryFixedMul(t, sinPOdd)
    var sinVal = binaryFixedMul(s, sinP)

    // cos(s) = P_even(t^2) - t * P_odd(t^2)
    val cosPEven = binaryHornerPoly(t2, COS_EVEN_COEFFS)
    val cosPOdd = binaryHornerPoly(t2, COS_ODD_COEFFS)
    var cosVal = cosPEven - binaryFixedMul(t, cosPOdd)

    // Double-angle reconstruction:
    // sin(2theta) = 2*sin(theta)*cos(theta)
    // cos(2theta) = 2*cos^2(theta) - 1
    // Note that every doubling multiplies the error of cos by (a little less
    // than) 4, so the eventual error can be about 10^-73.
    repeat(TRIG_DOUBLINGS) {
        val newSin = shlUInt256(binaryFixedMul(sinVal, cosVal), 1)
        val newCos = shlUInt256(binaryFixedMul(cosVal, cosVal), 1) - BINARY_ONE
        sinVal = newSin
        cosVal = newCos
    }

    return sinVal to cosVal
}

/**
 * Return atan of the magnitude [coeff] * 10^[exp] at 76 decimals.
 */
internal fun atanCoreExtended(coeff: UInt256, exp: Int): UInt256 {
    // Uses table-based argument reduction using the identity
    //   atan(x) = atan(c) + atan((x - c) / (1 + c * x))
    // atan(c) is a table lookup. Since we pick c just below x, (x - c) divided
    // by something bigger than 1 is small enough for the minimax polynomial
    // evaluation.
    // For values above 1, we apply the reciprocal identity
    //   atan(x) = π/2 - atan(1/x).
    val atLeastOne = coeff.decimalDigits() + exp >= 1
    val argScaled = if (!atLeastOne) {
        val shift = EXTENDED_SCALE + exp
        if (shift >= 0) multiplyUInt256ByPow10(coeff, shift) else coeff.divPow10(-shift)
    } else {
        // 1/value at EXTENDED_SCALE is 10^(76 - exp) / coeff. That power of
        // ten can pass what a UInt256 holds, so the numerator lives in 512
        // bits, and once the value reaches 1E76 the reciprocal is below the
        // last digit anyway.
        val power = EXTENDED_SCALE - exp
        when {
            power <= 0 -> UInt256.ZERO
            power <= UInt256.MAX_DIGITS -> divRem512by256(UInt256.ZERO, pow10UInt256(power), coeff).first
            else -> {
                val (hi, lo) = mul256x256Full(ONE_EXTENDED, pow10UInt256(power - EXTENDED_SCALE))
                divRem512by256(hi, lo, coeff).first
            }
        }
    }

    // Table lookup: c = index/20, atan(c) from precomputed table.
    val index = argScaled.divRem(ATAN_TABLE_STEP).first.w0.toInt().coerceIn(0, 20)
    val atanCBin = ATAN_TABLE_BIN[index]

    val cScaled = multiplyUInt256BySmall(ATAN_TABLE_STEP, index.toULong())
    val cx = mulDivPow10(cScaled, argScaled, EXTENDED_SCALE)
    val den = ONE_EXTENDED + cx
    val (numH, numL) = mul256x256Full(argScaled - cScaled, ONE_EXTENDED)
    val rScaled = divRem512by256(numH, numL, den).first

    // Evaluate atan(r) via minimax polynomial.
    val rBin = decimalToBinaryFixed(rScaled, -EXTENDED_SCALE)
    val atanRBin = if (rBin.isZero) UInt256.ZERO else atanBinary(rBin)

    // Combine: atan(x) = atan(c) + atan(r), then reciprocal correction if needed.
    val atanAbsBin = atanCBin + atanRBin
    val finalBin = if (atLeastOne) PI_HALF_BIN - atanAbsBin else atanAbsBin

    val (resultScaled, _) = binaryFixedToDecimal(finalBin)
    return resultScaled
}

/**
 * Evaluate atan([rBin]) via minimax polynomial in binary fixed-point.
 *
 * [rBin] must be small (|r| < 0.1005).
 */
internal fun atanBinary(rBin: UInt256): UInt256 {
    // We split by even and odd: atan(r) = r * (P_even(t^2) - t * P_odd(t^2)),
    // where t = r^2.
    val t = binaryFixedMul(rBin, rBin)
    val t2 = binaryFixedMul(t, t)
    val pEven = binaryHornerPoly(t2, ATAN_EVEN_COEFFS)
    val pOdd = binaryHornerPoly(t2, ATAN_ODD_COEFFS)
    val p = pEven - binaryFixedMul(t, pOdd)
    return binaryFixedMul(rBin, p)
}

/**
 * Compute acos(1 - ε) for a small ε to about 76 digits, using the series
 * acos(1-ε) = sqrt(2ε) * (1 + ε/12 + 3ε^2/160 + 5ε^3/896 + ...).
 *
 * With [hyperbolic] set it computes acosh(1 + ε) instead, which has the same
 * terms with alternating signs.
 */
internal fun acosNearOne(epsilon: UInt256, epsilonExp: Int, hyperbolic: Boolean = false): Pair<UInt256, Int> {
    val twoEps = multiplyUInt256BySmall(epsilon, 2uL)
    val (sqrtCoeff, sqrtExp) = sqrtScaledExtended(twoEps, epsilonExp)
    val epsScaled = multiplyUInt256ByPow10(epsilon, EXTENDED_SCALE + epsilonExp)
    // We add up the series in units of 10^-76, until a term drops below one
    // unit. The first term is t_0 = 1, each next term is
    // t_k = t_(k-1) * ε * (2k-1)^2 / (4k * (2k+1)), where k is the power of ε.
    var correction = ONE_EXTENDED
    var term = ONE_EXTENDED
    var k = 0uL
    while (true) {
        k++
        val odd = 2uL * k - 1uL
        term = multiplyUInt256BySmall(mulDivPow10(term, epsScaled, EXTENDED_SCALE), odd * odd)
            .divRemScalar(4uL * k * (2uL * k + 1uL)).first
        if (term.isZero) break
        if (hyperbolic && k % 2uL == 1uL) correction -= term else correction += term
    }
    val (prodHi, prodLo) = mul256x256Full(sqrtCoeff, correction)
    val resultCoeff = divRem512by256(prodHi, prodLo, ONE_EXTENDED).first
    return resultCoeff to sqrtExp
}
