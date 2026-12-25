package io.github.gmulders.denary.codec

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

// A Decimal128 in DPD, from the top bit down:
//
//   Bit 127           : sign (S)
//   Bits 126-110      : combination field (G0..G16)
//   Bits 109-0        : trailing significand (T), 11 declets
//
// A declet packs three digits into 10 bits. G5..G16 are the low 12 bits of the
// exponent. How to read G0..G4:
//   G0..G4 = 11111    : NaN, signaling if G5 (bit 121) is 1. T is the payload.
//   G0..G4 = 11110    : infinity
//   G0G1 = 11         : exponent starts with G2G3, first digit is 8 + G4
//   else (G0G1 != 11) : exponent starts with G0G1, first digit is G2G3G4

/**
 * Decode a 10-bit DPD declet into a 3-digit value (0-999).
 *
 * The bits b3, b2b1 and b6b5 say which digits are 8 or 9. Such a digit needs
 * only one bit, so it's 8 plus that bit. d2 is the first digit, and b9b8b7 is
 * the digit those three bits form. This is Table 3.3 of the standard:
 *
 *   b3  b2b1  b6b5 : d2      d1      d0
 *   0   ..    ..   : b9b8b7  b6b5b4  b2b1b0
 *   1   00    ..   : b9b8b7  b6b5b4  8+b0
 *   1   01    ..   : b9b8b7  8+b4    b6b5b0
 *   1   10    ..   : 8+b7    b6b5b4  b9b8b0
 *   1   11    00   : 8+b7    8+b4    b9b8b0
 *   1   11    01   : 8+b7    b9b8b4  8+b0
 *   1   11    10   : b9b8b7  8+b4    8+b0
 *   1   11    11   : 8+b7    8+b4    8+b0
 */
private fun decodeDeclet(v: Int): Int {
    val b9 = (v shr 9) and 1
    val b8 = (v shr 8) and 1
    val b7 = (v shr 7) and 1
    val b6 = (v shr 6) and 1
    val b5 = (v shr 5) and 1
    val b4 = (v shr 4) and 1
    val b3 = (v shr 3) and 1
    val b2 = (v shr 2) and 1
    val b1 = (v shr 1) and 1
    val b0 = v and 1

    val d2: Int
    val d1: Int
    val d0: Int

    if (b3 == 0) {
        d2 = 4 * b9 + 2 * b8 + b7
        d1 = 4 * b6 + 2 * b5 + b4
        d0 = 4 * b2 + 2 * b1 + b0
    } else when (b2 * 2 + b1) {
        0 -> { d2 = 4 * b9 + 2 * b8 + b7; d1 = 4 * b6 + 2 * b5 + b4; d0 = 8 + b0 }
        1 -> { d2 = 4 * b9 + 2 * b8 + b7; d1 = 8 + b4; d0 = 4 * b6 + 2 * b5 + b0 }
        2 -> { d2 = 8 + b7; d1 = 4 * b6 + 2 * b5 + b4; d0 = 4 * b9 + 2 * b8 + b0 }
        else -> when (b6 * 2 + b5) {
            0 -> { d2 = 8 + b7; d1 = 8 + b4; d0 = 4 * b9 + 2 * b8 + b0 }
            1 -> { d2 = 8 + b7; d1 = 4 * b9 + 2 * b8 + b4; d0 = 8 + b0 }
            2 -> { d2 = 4 * b9 + 2 * b8 + b7; d1 = 8 + b4; d0 = 8 + b0 }
            else -> { d2 = 8 + b7; d1 = 8 + b4; d0 = 8 + b0 }
        }
    }

    return d2 * 100 + d1 * 10 + d0
}

// Decode table
private val DECLET_DECODE = IntArray(1024) { decodeDeclet(it) }

// There are eight values (those made of only 8s and 9s (888, 889, ..., 999))
// that have four declets each (because b9 and b8 aren't used in the last row
// of the table at decodeDeclet). Of these values, only the declets with
// b9b8 = 00 are canonical. That's the lowest, so we walk down and let the last
// write win.
private val DECLET_ENCODE = IntArray(1000).also { table ->
    for (declet in 1023 downTo 0) table[DECLET_DECODE[declet]] = declet
}

private val DPD_SIGN_BIT: ULong = 1uL shl 63             // bit 127
private const val DPD_COMBINATION_SHIFT = 58             // G0..G4 start at bit 122
private const val DPD_COMBINATION_MASK = 0x1FuL          // 5 bits
private const val DPD_EXP_CONT_SHIFT = 46                // G5..G16 start at bit 110
private const val DPD_EXP_CONT_MASK = 0xFFFuL            // 12 bits
private const val DPD_CONT_HI_MASK = 0x3FFF_FFFF_FFFFuL  // bits 109-64 (the part of T in hi)

/**
 * Decode a 128-bit DPD encoding into a [Decimal128].
 */
internal fun decodeDpd(hi: ULong, lo: ULong): Decimal128 {
    val sign = (hi and DPD_SIGN_BIT) != 0uL
    val combination = ((hi shr DPD_COMBINATION_SHIFT) and DPD_COMBINATION_MASK).toInt()
    val expCont = ((hi shr DPD_EXP_CONT_SHIFT) and DPD_EXP_CONT_MASK).toInt()

    val g01 = combination shr 3

    if (g01 == 3) {
        val g234 = combination and 0x7
        if (g234 >= 6) {
            // Infinity or NaN
            if (g234 == 6) {
                // An infinity is canonical only if G5..G16 and T are all zero.
                val canonical = (hi and TRAILING_58_MASK) == 0uL && lo == 0uL
                return Decimal128(Decimal128.Kind.INFINITY, sign, 0, UInt128.ZERO, canonical)
            }
            val quiet = (expCont and 0x800) == 0
            val kind = if (quiet) Decimal128.Kind.QNAN else Decimal128.Kind.SNAN
            val payload = decodeCoefficient(hi, lo, 0)
            // A NaN is canonical only if G6..G16 are zero and every declet in T is canonical.
            val canonical = (expCont and 0x7FF) == 0 && decletsAreCanonical(hi, lo)
            return Decimal128(kind, sign, 0, payload, canonical)
        }
        // First digit 8 or 9
        val expMsb = (g234 shr 1) and 3
        val lmd = 8 + (g234 and 1)
        val biasedExp = expMsb * 4096 + expCont
        val coefficient = decodeCoefficient(hi, lo, lmd)
        return Decimal128(Decimal128.Kind.FINITE, sign, biasedExp - Decimal128.BIAS, coefficient,
            decletsAreCanonical(hi, lo))
    }

    // First digit 0-7
    val expMsb = g01
    val lmd = combination and 0x7
    val biasedExp = expMsb * 4096 + expCont
    val coefficient = decodeCoefficient(hi, lo, lmd)
    return Decimal128(Decimal128.Kind.FINITE, sign, biasedExp - Decimal128.BIAS, coefficient,
        decletsAreCanonical(hi, lo))
}

/**
 * Return `true` if every declet in T is canonical.
 */
private fun decletsAreCanonical(hi: ULong, lo: ULong): Boolean {
    val contHi = hi and DPD_CONT_HI_MASK
    return canonicalDeclet(((contHi shr 36) and 0x3FFuL).toInt()) &&
        canonicalDeclet(((contHi shr 26) and 0x3FFuL).toInt()) &&
        canonicalDeclet(((contHi shr 16) and 0x3FFuL).toInt()) &&
        canonicalDeclet(((contHi shr 6) and 0x3FFuL).toInt()) &&
        canonicalDeclet((((contHi and 0x3FuL) shl 4) or ((lo shr 60) and 0xFuL)).toInt()) &&
        canonicalDeclet(((lo shr 50) and 0x3FFuL).toInt()) &&
        canonicalDeclet(((lo shr 40) and 0x3FFuL).toInt()) &&
        canonicalDeclet(((lo shr 30) and 0x3FFuL).toInt()) &&
        canonicalDeclet(((lo shr 20) and 0x3FFuL).toInt()) &&
        canonicalDeclet(((lo shr 10) and 0x3FFuL).toInt()) &&
        canonicalDeclet((lo and 0x3FFuL).toInt())
}

private fun canonicalDeclet(declet: Int): Boolean =
    DECLET_ENCODE[DECLET_DECODE[declet]] == declet

/** Decode the 11 declets of T, with [lmd] as the first digit in front. */
private fun decodeCoefficient(hi: ULong, lo: ULong, lmd: Int): UInt128 {
    val contHi = hi and DPD_CONT_HI_MASK

    var result = lmd.toLong()

    result = result * 1000 + DECLET_DECODE[((contHi shr 36) and 0x3FFuL).toInt()]
    result = result * 1000 + DECLET_DECODE[((contHi shr 26) and 0x3FFuL).toInt()]
    result = result * 1000 + DECLET_DECODE[((contHi shr 16) and 0x3FFuL).toInt()]
    result = result * 1000 + DECLET_DECODE[((contHi shr 6) and 0x3FFuL).toInt()]

    // Declet 6 is split over hi and lo: its top 6 bits are at the bottom of hi,
    // and its low 4 bits at the top of lo.
    val declet6 = (((contHi and 0x3FuL) shl 4) or ((lo shr 60) and 0xFuL)).toInt()
    var coeff = UInt128.of(result.toULong()) * UInt128.of(1000uL) + UInt128.of(DECLET_DECODE[declet6].toULong())

    coeff = coeff * UInt128.of(1000uL) + UInt128.of(DECLET_DECODE[((lo shr 50) and 0x3FFuL).toInt()].toULong())
    coeff = coeff * UInt128.of(1000uL) + UInt128.of(DECLET_DECODE[((lo shr 40) and 0x3FFuL).toInt()].toULong())
    coeff = coeff * UInt128.of(1000uL) + UInt128.of(DECLET_DECODE[((lo shr 30) and 0x3FFuL).toInt()].toULong())
    coeff = coeff * UInt128.of(1000uL) + UInt128.of(DECLET_DECODE[((lo shr 20) and 0x3FFuL).toInt()].toULong())
    coeff = coeff * UInt128.of(1000uL) + UInt128.of(DECLET_DECODE[((lo shr 10) and 0x3FFuL).toInt()].toULong())
    coeff = coeff * UInt128.of(1000uL) + UInt128.of(DECLET_DECODE[(lo and 0x3FFuL).toInt()].toULong())

    return coeff
}

/**
 * Encode a [Decimal128] into its 128-bit DPD representation.
 */
internal fun Decimal128.encodeDpdBits(): Pair<ULong, ULong> {
    val signBit = if (sign) DPD_SIGN_BIT else 0uL

    return when (kind) {
        Decimal128.Kind.INFINITY -> {
            signBit or (0x1EuL shl DPD_COMBINATION_SHIFT) to 0uL
        }
        Decimal128.Kind.QNAN -> {
            val (cHi, cLo) = encodeCoefficient(coefficientToDigits(internalCoefficient))
            (signBit or (0x1FuL shl DPD_COMBINATION_SHIFT) or cHi) to cLo
        }
        Decimal128.Kind.SNAN -> {
            val (cHi, cLo) = encodeCoefficient(coefficientToDigits(internalCoefficient))
            (signBit or (0x1FuL shl DPD_COMBINATION_SHIFT) or (1uL shl 57) or cHi) to cLo
        }
        Decimal128.Kind.FINITE -> {
            val biasedExp = exponent + Decimal128.BIAS
            val digits = coefficientToDigits(internalCoefficient)
            val lmd = digits[0]
            val expMsb = biasedExp / 4096
            val expCont = biasedExp % 4096

            val combination: Int = if (lmd < 8) {
                (expMsb shl 3) or lmd
            } else {
                0x18 or (expMsb shl 1) or (lmd - 8)
            }

            val (cHi, cLo) = encodeCoefficient(digits)

            val hi = signBit or
                (combination.toULong() shl DPD_COMBINATION_SHIFT) or
                (expCont.toULong() shl DPD_EXP_CONT_SHIFT) or
                cHi
            hi to cLo
        }
    }
}

/** Pack digits 1 to 33 into the 11 declets of T. Digit 0 isn't part of T. */
private fun encodeCoefficient(digits: IntArray): Pair<ULong, ULong> {
    var hi = 0uL
    var lo = 0uL

    hi = hi or (DECLET_ENCODE[digits[1] * 100 + digits[2] * 10 + digits[3]].toULong() shl 36)
    hi = hi or (DECLET_ENCODE[digits[4] * 100 + digits[5] * 10 + digits[6]].toULong() shl 26)
    hi = hi or (DECLET_ENCODE[digits[7] * 100 + digits[8] * 10 + digits[9]].toULong() shl 16)
    hi = hi or (DECLET_ENCODE[digits[10] * 100 + digits[11] * 10 + digits[12]].toULong() shl 6)
    // Declet 6 is split over hi and lo: its top 6 bits go to the bottom of hi,
    // and its low 4 bits to the top of lo.
    val d6 = DECLET_ENCODE[digits[13] * 100 + digits[14] * 10 + digits[15]].toULong()
    hi = hi or (d6 shr 4)
    lo = lo or ((d6 and 0xFuL) shl 60)
    lo = lo or (DECLET_ENCODE[digits[16] * 100 + digits[17] * 10 + digits[18]].toULong() shl 50)
    lo = lo or (DECLET_ENCODE[digits[19] * 100 + digits[20] * 10 + digits[21]].toULong() shl 40)
    lo = lo or (DECLET_ENCODE[digits[22] * 100 + digits[23] * 10 + digits[24]].toULong() shl 30)
    lo = lo or (DECLET_ENCODE[digits[25] * 100 + digits[26] * 10 + digits[27]].toULong() shl 20)
    lo = lo or (DECLET_ENCODE[digits[28] * 100 + digits[29] * 10 + digits[30]].toULong() shl 10)
    lo = lo or DECLET_ENCODE[digits[31] * 100 + digits[32] * 10 + digits[33]].toULong()

    return hi to lo
}

/** Convert a UInt128 coefficient to a 34-element digit array (MSD first). */
private fun coefficientToDigits(coefficient: UInt128): IntArray {
    val result = IntArray(34)
    var c = coefficient
    for (i in 33 downTo 0) {
        val (q, r) = c.divRem(10uL)
        result[i] = r.toInt()
        c = q
    }
    return result
}

/** Format the 128-bit DPD encoding as a 32-character lowercase hex string. */
internal fun Decimal128.encodeDpdHex(): String {
    val (h, l) = encodeDpdBits()
    return h.toString(16).padStart(16, '0') + l.toString(16).padStart(16, '0')
}

/**
 * Decode a 32-character hex string into a [Decimal128] through the DPD layout.
 */
internal fun decodeDpdHex(hex: String): Decimal128 {
    val (hi, lo) = hexToBits(hex)
    return decodeDpd(hi, lo)
}
