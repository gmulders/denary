package io.github.gmulders.denary.codec

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

// A Decimal128 in BID, from the top bit down:
//
//   Bit 127           : sign (S)
//   Bits 126-110      : combination field (G0..G16)
//   Bits 109-0        : trailing significand (T)
//
// How to read G0..G16 depends on its first bits:
//   G0..G4 = 11111    : NaN, signaling if G5 (bit 121) is 1. T is the payload.
//   G0..G4 = 11110    : infinity
//   G0G1 = 11         : exponent in bits 124-111, and a coefficient of at
//                       least 2^113, which is too big, so it counts as zero
//   else (G0G1 != 11) : exponent in bits 126-113, coefficient in bits 112-0

internal val SIGN_BIT: ULong                   = 1uL shl 63                       // bit 127 in hi
internal val SPECIAL_ENCODING_MASK: ULong      = 3uL shl 61                       // bits 126-125 in hi
internal val SPECIAL_ENCODING_VALUE: ULong     = 3uL shl 61
internal val INF_MASK: ULong                   = 0x1FuL shl 58                    // bits 126-122 in hi
internal val INF_VALUE: ULong                  = 0x1EuL shl 58                    // 11110
internal val NAN_VALUE: ULong                  = 0x1FuL shl 58                    // 11111
internal val SIGNALING_NAN_BIT: ULong          = 1uL shl 57                       // bit 121 in hi (G5)
internal const val EXP_14BIT_MASK: ULong       = 0x3FFFuL                         // 14-bit exponent mask
internal const val EXP_SHIFT_NORMAL: Int       = 49                               // exponent bit offset (normal finite)
internal const val EXP_SHIFT_NONCANONICAL: Int = 47                               // exponent bit offset (non-canonical finite)
internal val COEFF_HI_MASK: ULong              = (1uL shl EXP_SHIFT_NORMAL) - 1uL // bits 112-64 in hi (49 bits)
internal val NAN_PAYLOAD_HI_MASK: ULong        = (1uL shl 46) - 1uL               // bits 109-64 (the part of T in hi)
internal val TRAILING_58_MASK: ULong           = (1uL shl 58) - 1uL               // bits 121-64 (everything below G0..G4)
internal val G6_TO_G16_MASK: ULong             = 0x7FFuL shl 46                   // bits 120-110 (G6..G16)

/**
 * Compute the high 64 bits of the BID encoding for a decomposed [Decimal128].
 *
 * [exponent] is unbiased.
 */
private fun encodeBidHi(
    kind: Decimal128.Kind,
    sign: Boolean,
    exponent: Int,
    coefficient: UInt128,
): ULong {
    val signBit = if (sign) SIGN_BIT else 0uL
    return when (kind) {
        Decimal128.Kind.FINITE -> {
            val biasedExp = (exponent + Decimal128.BIAS).toULong()
            val coeffHi49 = coefficient.high and COEFF_HI_MASK
            signBit or (biasedExp shl EXP_SHIFT_NORMAL) or coeffHi49
        }
        Decimal128.Kind.INFINITY -> signBit or INF_VALUE
        Decimal128.Kind.QNAN -> {
            val payloadHi = coefficient.high and NAN_PAYLOAD_HI_MASK
            signBit or NAN_VALUE or payloadHi
        }
        Decimal128.Kind.SNAN -> {
            val payloadHi = coefficient.high and NAN_PAYLOAD_HI_MASK
            signBit or NAN_VALUE or SIGNALING_NAN_BIT or payloadHi
        }
    }
}

/**
 * Compute the low 64 bits of the BID encoding for a decomposed [Decimal128].
 */
private fun encodeBidLo(kind: Decimal128.Kind, coefficient: UInt128): ULong =
    if (kind == Decimal128.Kind.INFINITY) 0uL else coefficient.low

/**
 * Decode a 128-bit BID encoding into a [Decimal128].
 */
internal fun decodeBid(hi: ULong, lo: ULong): Decimal128 {
    val sign = (hi and SIGN_BIT) != 0uL
    val masked = hi and INF_MASK

    return when {
        masked < INF_VALUE -> {
            // Finite
            val biasedExp: Int
            val coefficient: UInt128
            var isCanonical = true
            if ((hi and SPECIAL_ENCODING_MASK) != SPECIAL_ENCODING_VALUE) {
                biasedExp = ((hi shr EXP_SHIFT_NORMAL) and EXP_14BIT_MASK).toInt()
                val coeffHi49 = hi and COEFF_HI_MASK
                val c = UInt128(coeffHi49, lo)
                if (c >= UInt128.TEN_POW_34) {
                    coefficient = UInt128.ZERO
                    isCanonical = false
                } else {
                    coefficient = c
                }
            } else {
                biasedExp = ((hi shr EXP_SHIFT_NONCANONICAL) and EXP_14BIT_MASK).toInt()
                coefficient = UInt128.ZERO
                isCanonical = false
            }
            Decimal128(Decimal128.Kind.FINITE, sign, biasedExp - Decimal128.BIAS, coefficient, isCanonical)
        }
        masked == INF_VALUE -> {
            val allLowerBits = hi and TRAILING_58_MASK
            val trailingBits = allLowerBits != 0uL || lo != 0uL
            Decimal128(Decimal128.Kind.INFINITY, sign, 0, UInt128.ZERO, !trailingBits)
        }
        else -> {
            val signaling = (hi and SIGNALING_NAN_BIT) != 0uL
            val t = UInt128(hi and NAN_PAYLOAD_HI_MASK, lo)
            val fits = t < UInt128.POWERS_OF_TEN[Decimal128.PRECISION - 1]
            val g6ToG16Clear = (hi and G6_TO_G16_MASK) == 0uL
            val kind = if (signaling) Decimal128.Kind.SNAN else Decimal128.Kind.QNAN
            Decimal128(kind, sign, 0, if (fits) t else UInt128.ZERO, fits && g6ToG16Clear)
        }
    }
}

/** Return the 128-bit BID encoding as a pair of (hi, lo). */
internal fun Decimal128.encodeBidBits(): Pair<ULong, ULong> =
    encodeBidHi(kind, sign, exponent, internalCoefficient) to
        encodeBidLo(kind, internalCoefficient)

/**
 * Format the 128-bit BID encoding as a 32-character lowercase hex string.
 */
internal fun Decimal128.encodeBidHex(): String {
    val (h, l) = encodeBidBits()
    val hiStr = h.toString(16).padStart(16, '0')
    val loStr = l.toString(16).padStart(16, '0')
    return "$hiStr$loStr"
}

/**
 * Decode a 32-character hex string into a [Decimal128] through the BID layout.
 */
internal fun decodeBidHex(hex: String): Decimal128 {
    val (hi, lo) = hexToBits(hex)
    return decodeBid(hi, lo)
}

/**
 * Split a string of exactly 32 hex digits into its upper and lower 64 bits.
 */
internal fun hexToBits(hex: String): Pair<ULong, ULong> {
    // We check every character ourselves, because `String.toULong` would also
    // accept a leading `+`.
    if (hex.length != 32 || !hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
        val shown = if (hex.length <= 40) hex else hex.substring(0, 40) + "..."
        throw NumberFormatException("Not 32 hex digits: \"$shown\"")
    }
    return hex.substring(0, 16).toULong(16) to hex.substring(16).toULong(16)
}
