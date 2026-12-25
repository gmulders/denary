package io.github.gmulders.denary.quantize

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/**
 * Return the NaN payload of [x] as a non-negative [Decimal128], or -1 if [x]
 * is not a NaN.
 */
@Ieee754("9.7")
fun getPayload(x: Decimal128): Decimal128 {
    if (!x.isNaN) return Decimal128.NEGATIVE_ONE
    return Decimal128(Decimal128.Kind.FINITE, false, 0, x.coeffHi, x.coeffLo)
}

/**
 * Create a quiet NaN with payload [x].
 *
 * If [x] isn't a whole number from 0 up to 10^33 - 1, the result is +0.
 */
@Ieee754("9.7")
fun setPayload(x: Decimal128): Decimal128 {
    val payload = validPayloadOrNull(x) ?: return Decimal128.ZERO
    return Decimal128(Decimal128.Kind.QNAN, false, 0, payload)
}

/**
 * Create a signaling NaN with payload [x].
 *
 * If [x] isn't a whole number from 0 up to 10^33 - 1, the result is +0.
 */
@Ieee754("9.7")
fun setPayloadSignaling(x: Decimal128): Decimal128 {
    val payload = validPayloadOrNull(x) ?: return Decimal128.ZERO
    return Decimal128(Decimal128.Kind.SNAN, false, 0, payload)
}

/**
 * Check if [x] is a legal NaN payload, returning it or `null`.
 */
private fun validPayloadOrNull(x: Decimal128): UInt128? {
    if (!x.isFinite || x.isNegative) return null
    if (x.isZero) return UInt128.ZERO

    val exp = x.exponent
    if (exp < -34 || exp > 33) return null

    val coeff = x.internalCoefficient

    // We convert x to an integer and reject x if it has a fractional part.
    return if (exp >= 0) {
        // We check that the result would fit in 33 digits.
        if (coeff.decimalDigits() + exp > 33) null
        else coeff * UInt128.POWERS_OF_TEN[exp]
    } else {
        val (q, r) = coeff.divRem(UInt128.POWERS_OF_TEN[-exp])
        if (r.isZero) q else null
    }
}
