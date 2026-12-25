package io.github.gmulders.denary.internal

import kotlin.math.sqrt

// Transcendental functions (exp, log, etc.) do their inner calculations in
// binary fixed point. We use 252 bits of precision and store a value x as the
// whole number x * 2^252. That gives us ~76 decimal digits of precision
// (252 * log10(2) ~= 75.9). This matches EXTENDED_SCALE. This leaves 4 bits of
// space for sums in a polynomial.
//
// So a UInt256 at this scale holds values from 0 up to (but not including) 16.
// All helpers here stay inside that range by construction (a square root of
// something under 16 is under 4), or it refuses a result that would not fit.
// Only binaryFixedToDecimal has a different range, it allows a maximum value
// of 2^256 / 10^76 ~= 11.579.

internal const val BINARY_SCALE_BITS = 252

private const val BINARY_RANGE_MESSAGE = "Value does not fit binary fixed point: it has to be below 16"

internal fun decimalToBinaryFixed(coeff: UInt128, exp: Int): UInt256 =
    decimalToBinaryFixed(coeff.toUInt256(), exp)

internal fun decimalToBinaryFixed(coeff: UInt256, exp: Int): UInt256 =
    when {
        coeff.isZero -> UInt256.ZERO
        exp >= 0 -> {
            // Check that the scaled value does not overflow during
            // multiplication. Only exp 0 and 1 can stay under 16.
            require(exp <= 1 && coeff.bitLength() <= 4) { BINARY_RANGE_MESSAGE }
            val scaled = multiplyUInt256ByPow10(coeff, exp)
            require(scaled.bitLength() <= 4) { BINARY_RANGE_MESSAGE }
            shlUInt256(scaled, BINARY_SCALE_BITS)
        }
        else -> {
            // 10^78 does not fit a UInt256, so for a large -exp we divide in
            // steps of 10^76. Rounding down after each step gives the same
            // result as rounding down once at the end, because
            // floor(floor(N / a) / b) = floor(N / (a * b)).
            val shifted = shl512(coeff, BINARY_SCALE_BITS)
            var hi = shifted.first
            var lo = shifted.second
            var remaining = -exp
            if (remaining > 76) {
                val chunk = pow10UInt256(76)
                while (remaining > 76) {
                    lo = divRem512by256(hi, lo, chunk).first
                    hi = UInt256.ZERO
                    remaining -= 76
                }
            }
            divRem512by256(hi, lo, pow10UInt256(remaining)).first
        }
    }

/**
 * Convert a binary fixed-point value to a decimal coefficient with 76 digits
 * after the point, rounded to nearest.
 *
 * The value has to be below 2^256 / 10^76 ~= 11.579. Above that, the
 * coefficient no longer fits in a UInt256.
 */
internal fun binaryFixedToDecimal(value: UInt256): Pair<UInt256, Int> {
    if (value.isZero) return UInt256.ZERO to 0

    require(value <= BINARY_FIXED_DECIMAL_LIMIT) {
        "Value too large to convert to a 76-digit decimal: needs more than 256 bits"
    }

    // result = value / 2^252 * 10^76
    //        = value / 2^252 * 2^76 * 5^76
    //        = value * 5^76 / 2^(252-76)
    //        = value * 5^76 / 2^176.
    // So we can multiply by 5^76, which is much smaller than 10^76, and shift
    // right.
    val shiftRight = BINARY_SCALE_BITS - EXTENDED_SCALE

    val (hi, lo) = mul256x256Full(value, POW5_76)
    val truncated = shr512(hi, lo, shiftRight)
    // To round to nearest we look at the highest bit we drop, bit 175, which
    // is bit 47 of lo.w2.
    val roundBit = (lo.w2 shr 47) and 1uL == 1uL
    val result = if (roundBit) truncated + UInt256.ONE else truncated

    return result to -EXTENDED_SCALE
}

/**
 * Evaluate a polynomial in binary fixed-point using Horner's method.
 *
 * [coeffs] must be in descending order: `[c_N, c_{N-1}, ..., c_1, c_0]`.
 */
internal fun binaryHornerPoly(x: UInt256, coeffs: Array<UInt256>): UInt256 {
    // Horner: ((c_N * x + c_{N-1}) * x + c_{N-2}) * x + ... + c_0
    var result = coeffs[0]
    for (i in 1 until coeffs.size) {
        val product = binaryFixedMul(result, x)
        result = product + coeffs[i]
        // When the result is smaller than what went in, it has overflown. So
        // the partial sum reached 16.
        require(result >= product) { BINARY_RANGE_MESSAGE }
    }
    return result
}

internal fun binaryFixedMul(a: UInt256, b: UInt256): UInt256 =
    mul256x256Words(a, b) { r7, r6, r5, r4, r3, _, _, _ ->
        val shift = 256 - BINARY_SCALE_BITS  // = 4
        // We will shift four to the left. So the four top bist must be zero or
        // the result won't fit (stay below 16).
        require(r7 shr (64 - shift) == 0uL) { BINARY_RANGE_MESSAGE }
        UInt256(
            (r7 shl shift) or (r6 shr (64 - shift)),
            (r6 shl shift) or (r5 shr (64 - shift)),
            (r5 shl shift) or (r4 shr (64 - shift)),
            (r4 shl shift) or (r3 shr (64 - shift)),
        )
    }

internal fun binaryFixedDivide(a: UInt256, b: UInt256): UInt256 {
    val (hi, lo) = shl512(a, BINARY_SCALE_BITS)
    return divRem512by256(hi, lo, b).first
}

internal fun binaryFixedSqrt(s: UInt256): UInt256 {
    if (s.isZero) return UInt256.ZERO

    // Because a square root halves the scale, we first shift the value 252
    // bits to the left, so that the root comes out at scale 2^252 again.
    val (nHi, nLo) = shl512(s, BINARY_SCALE_BITS)

    // For the Newton iteration we need a starting guess. Using normal Double
    // arithmetic gives us a very good estimate. So we take the most
    // significant bits of s, then take the Double sqrt and then shift up again
    // by half the bits we dropped. When the number of bits that we dropped was
    // an odd number, the result is actually a factor of sqrt(2) too low. The
    // first Newton step fixes that.
    val bitLen = s.bitLength()
    val shift = maxOf(bitLen - 64, 0)
    val topBits = if (shift == 0) s.w0 else shrUInt256(s, shift).w0
    val approxSqrt = sqrt(topBits.toDouble()).toULong()
    val guessShift = (shift + BINARY_SCALE_BITS) / 2
    val seed = shlUInt256(UInt256(0uL, 0uL, 0uL, approxSqrt), guessShift)

    // We use Newton's method in integers: each step replaces x by the average
    // of x and N/x. The result of the first step is the actual answer or above
    // the actual answer. After that, each step brings x down until it reaches
    // the answer. So we know that we reached the answer when x is not getting
    // smaller anymore.
    var x = newtonSqrtStep(nHi, nLo, seed)
    while (true) {
        val next = newtonSqrtStep(nHi, nLo, x)
        if (next >= x) return x
        x = next
    }
}

private fun newtonSqrtStep(nHi: UInt256, nLo: UInt256, x: UInt256): UInt256 {
    val (q, _) = divRem512by256(nHi, nLo, x)
    return shrUInt256(x + q, 1)
}

// Maximum value [binaryFixedToDecimal] accepts. 2^256 / 10^76 ~= 11.579 at
// scale 2^252, so 2^508 / 10^76.
private val BINARY_FIXED_DECIMAL_LIMIT: UInt256 = run {
    // 2^508 does not fit a UInt256, so we start with 2^252 as the high half of
    // a 512-bit number.
    val hi = shlUInt256(UInt256.ONE, BINARY_SCALE_BITS)
    divRem512byPow10(hi, UInt256.ZERO, EXTENDED_SCALE)
}

// 5^76, precomputed for the conversion from binary to decimal.
private val POW5_76: UInt256 = run {
    // A single ULong can fit 5^27, so we build up in chunks of 27.
    var result = UInt256.ONE
    var remaining = EXTENDED_SCALE
    while (remaining > 0) {
        val step = minOf(remaining, 27)
        var pow5 = 1uL
        repeat(step) { pow5 *= 5uL }
        result = multiplyUInt256BySmall(result, pow5)
        remaining -= step
    }
    result
}
