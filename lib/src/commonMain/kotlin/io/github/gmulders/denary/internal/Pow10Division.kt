@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.gmulders.denary.internal

// divPow10Chunk divides by 10^k by multiplying by a reciprocal. That only
// works when the divisor has its top bit set, so we shift 10^k left until it
// has. For each k from 1 to 19 we keep the shift, the shifted value d and its
// reciprocal, floor((2^128 - 1) / d) - 2^64.
internal val POW10_SHIFT = IntArray(20) { k -> UInt128.POWERS_OF_TEN[k].low.countLeadingZeroBits() }
internal val POW10_SHIFTED = ULongArray(20) { k -> UInt128.POWERS_OF_TEN[k].low shl POW10_SHIFT[k] }
internal val POW10_RECIPROCAL = ULongArray(20) { k ->
    val d = POW10_SHIFTED[k]
    knuthDivide2by1(d.inv(), ULong.MAX_VALUE, d).quotient
}

/**
 * Divide `(rem:word)` by 10^[k], where [k] is 1 to 19 and `rem` is a running
 * remainder below 10^k.
 *
 * Like [div10Chunk], this can be chained across the words of a wider value:
 * the quotient comes back as the return value and the new remainder through
 * [remOut].
 */
internal inline fun divPow10Chunk(rem: ULong, word: ULong, k: Int, remOut: (ULong) -> Unit): ULong {
    // This is the method of Moller and Granlund, "Improved division by
    // invariant integers" (2011).
    val shift = POW10_SHIFT[k]
    val d = POW10_SHIFTED[k]
    val v = POW10_RECIPROCAL[k]
    // For k = 19 the shift is 0, because 10^19 already has its top bit set.
    // Kotlin takes a shift count modulo 64, so word shr 64 would give word
    // itself instead of 0. That's why we shift in two steps.
    val u1 = (rem shl shift) or ((word shr (63 - shift)) shr 1)
    val u0 = word shl shift

    // The top word of v * u1 + (u1 + 1):u0 is the quotient, or one off either
    // way. The remainder that goes with it tells which, and we put it right.
    val productLow = v * u1
    val q0 = productLow + u0
    val carry = if (q0 < u0) 1uL else 0uL
    var q1 = mulHigh64(v, u1) + u1 + 1uL + carry
    var r = u0 - q1 * d
    if (r > q0) {
        q1--
        r += d
    }
    if (r >= d) {
        q1++
        r -= d
    }
    remOut(r shr shift)
    return q1
}
