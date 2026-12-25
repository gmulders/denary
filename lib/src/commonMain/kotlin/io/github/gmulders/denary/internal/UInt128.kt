@file:Suppress("NOTHING_TO_INLINE")
package io.github.gmulders.denary.internal

/**
 * 128-bit unsigned integer for internal coefficient arithmetic.
 *
 * value = [high] << 64 | [low].
 */
internal class UInt128(val high: ULong, val low: ULong) {

    companion object {
        val ZERO = UInt128(0uL, 0uL)
        val ONE  = UInt128(0uL, 1uL)
        val TWO  = UInt128(0uL, 2uL)
        val FIVE = UInt128(0uL, 5uL)
        val TEN  = UInt128(0uL, 10uL)

        fun of(value: ULong): UInt128 = UInt128(0uL, value)

        /** The most decimal digits that always fit a UInt128; a 39-digit value can overflow. */
        const val MAX_DIGITS = 38

        /** The maximum valid decimal128 coefficient: 10^34 - 1. */
        val MAX_COEFFICIENT: UInt128 = fromDecimalString("9999999999999999999999999999999999")

        /** 10^34 */
        val TEN_POW_34: UInt128 = fromDecimalString("10000000000000000000000000000000000")

        /** Precomputed powers of ten from 10^0 .. 10^38 (enough for decimal128). */
        val POWERS_OF_TEN: Array<UInt128> = Array(39) { i ->
            var acc = ONE
            repeat(i) { acc *= TEN }
            acc
        }

        fun fromDecimalString(s: String): UInt128 {
            var result = ZERO
            for (ch in s) {
                require(ch in '0'..'9') { "Invalid digit: $ch" }
                result = result * TEN + of((ch - '0').toULong())
            }
            return result
        }
    }

    inline val isZero get() = high == 0uL && low == 0uL

    /** Number of significant bits (0 for zero). */
    fun bitLength(): Int = when {
        high != 0uL -> 128 - high.countLeadingZeroBits()
        low  != 0uL -> 64 - low.countLeadingZeroBits()
        else -> 0
    }

    operator fun compareTo(other: UInt128): Int {
        val hc = high.compareTo(other.high)
        return if (hc != 0) hc else low.compareTo(other.low)
    }

    override fun equals(other: Any?): Boolean =
        other is UInt128 && high == other.high && low == other.low

    override fun hashCode(): Int = (high xor low).hashCode()

    infix fun shl(n: Int): UInt128 = when {
        n == 0  -> this
        n >= 128 -> ZERO
        n >= 64 -> UInt128(low shl (n - 64), 0uL)
        else    -> UInt128((high shl n) or (low shr (64 - n)), low shl n)
    }

    infix fun shr(n: Int): UInt128 = when {
        n == 0  -> this
        n >= 128 -> ZERO
        n >= 64 -> UInt128(0uL, high shr (n - 64))
        else    -> UInt128(high shr n, (low shr n) or (high shl (64 - n)))
    }

    operator fun plus(other: UInt128): UInt128 {
        val lo = low + other.low
        val carry = if (lo < low) 1uL else 0uL
        return UInt128(high + other.high + carry, lo)
    }

    operator fun minus(other: UInt128): UInt128 {
        val borrow = if (low < other.low) 1uL else 0uL
        return UInt128(high - other.high - borrow, low - other.low)
    }

    /**
     * 128 x 128 multiply, keeping only the lower 128 bits.
     *
     * (aHi*2^64 + aLo) * (bHi*2^64 + bLo) expands to three terms:
     * aHi*bHi*2^128 (above bit 127, discarded), cross terms at 2^64
     * (only lower 64 bits kept), and aLo*bLo (full 128-bit contribution).
     */
    operator fun times(other: UInt128): UInt128 {
        val p0 = mul64Full(low, other.low)
        val crossLo = low * other.high + high * other.low
        return UInt128(p0.high + crossLo, p0.low)
    }

    /** Divide by a ULong, returning (quotient, remainder). */
    fun divRem(divisor: ULong): Pair<UInt128, ULong> {
        require(divisor != 0uL) { "Division by zero" }

        if (high == 0uL) {
            return UInt128(0uL, low / divisor) to (low % divisor)
        }

        val qHi = high / divisor
        val rem = high % divisor
        val (qLo, finalRem) = divRem128by64Full(rem, low, divisor)
        return UInt128(qHi, qLo) to finalRem
    }

    /**
     * Quotient of dividing by ten, or null when the value is not a multiple of
     * ten.
     *
     * The loops that peel off trailing zeros want just this, so we hand back the
     * quotient on its own and skip the Pair and the boxed remainder that divRem
     * would build on every step.
     */
    fun divExact10(): UInt128? {
        if (high == 0uL) {
            return if (low % 10uL == 0uL) UInt128(0uL, low / 10uL) else null
        }
        var r = 0uL
        val qHi = div10Chunk(0uL, high) { r = it }
        val qLo = div10Chunk(r, low) { r = it }
        return if (r == 0uL) UInt128(qHi, qLo) else null
    }

    /**
     * Divide by ten, returning the quotient and handing the remainder digit
     * to [remOut].
     *
     * The rounding loops need the dropped digit for their round and sticky
     * decisions, so [divExact10] doesn't fit them. This is its inline
     * sibling: the lambda inlines away, and so the Pair and boxed remainder
     * that [divRem] would build on every step never exist.
     */
    inline fun divRem10(remOut: (ULong) -> Unit): UInt128 {
        if (high == 0uL) {
            remOut(low % 10uL)
            return UInt128(0uL, low / 10uL)
        }
        var r = 0uL
        val qHi = div10Chunk(0uL, high) { r = it }
        val qLo = div10Chunk(r, low) { r = it }
        remOut(r)
        return UInt128(qHi, qLo)
    }

    /** Divide by a UInt128, returning (quotient, remainder). */
    fun divRem(divisor: UInt128): Pair<UInt128, UInt128> {
        require(!divisor.isZero) { "Division by zero" }
        if (this < divisor) return ZERO to this
        if (divisor.high == 0uL) {
            val (q, r) = divRem(divisor.low)
            return q to UInt128(0uL, r)
        }
        val (q256, rem) = knuthDivide4by2(
            UInt256(0uL, 0uL, high, low), divisor.low, divisor.high,
        )
        return UInt128(q256.w1, q256.w0) to rem
    }

    fun toDecimalString(): String {
        if (isZero) return "0"
        // Peel off 19 digits at a time. 10^19 is the biggest power of ten that
        // still fits a ULong, so even a full-width value is done in only three
        // divisions instead of one digit at a time. The chunks come out
        // lowest-first, so the top one prints as-is and the rest get padded
        // back to their full 19 digits.
        val chunks = ArrayList<ULong>(3)
        var remaining = this
        while (!remaining.isZero) {
            val (q, r) = remaining.divRem(TEN_POW_19)
            chunks.add(r)
            remaining = q
        }
        return joinDecimalChunks(chunks)
    }

    /** Number of decimal digits. */
    fun decimalDigits(): Int = decimalDigits(high, low)

    fun pow(n: Int): UInt128 {
        var result = ONE
        var base = this
        var exp = n
        while (exp > 0) {
            if (exp and 1 == 1) result *= base
            base *= base
            exp = exp shr 1
        }
        return result
    }

    override fun toString(): String = toDecimalString()
}

/** Number of decimal digits in the 128-bit value (high, low). */
internal fun decimalDigits(high: ULong, low: ULong): Int {
    val bits = if (high != 0uL) 128 - high.countLeadingZeroBits()
               else 64 - low.countLeadingZeroBits()
    if (bits == 0) return 1
    // Estimate the digit count from the bit length: multiply by log10(2) ~=
    // 1233/4096 and round up. That gets us within one (correct or one too
    // high), so a single comparison against the powers-of-ten table nails it
    // exactly.
    val estimate = ((bits.toLong() * 1233) shr 12).toInt() + 1
    if (estimate <= 1) return estimate
    val p = UInt128.POWERS_OF_TEN[estimate - 1]
    val below = high < p.high || (high == p.high && low < p.low)
    return if (below) estimate - 1 else estimate
}

/** 10^19, the largest power of ten that fits in a ULong. */
internal const val TEN_POW_19 = 10_000_000_000_000_000_000uL

/**
 * Join base-10^19 chunks (lowest first) into a decimal string.
 *
 * The top chunk prints as-is, then every chunk below it gets padded back out to
 * its full 19 digits so the leading zeros that the division dropped come back.
 */
internal fun joinDecimalChunks(chunks: List<ULong>): String {
    val sb = StringBuilder(chunks.size * 19)
    sb.append(chunks[chunks.lastIndex])
    for (i in chunks.lastIndex - 1 downTo 0) {
        val chunk = chunks[i].toString()
        repeat(19 - chunk.length) { sb.append('0') }
        sb.append(chunk)
    }
    return sb.toString()
}

internal fun UInt128.multiplyByPow10Safe(n: Int): UInt128 {
    if (n == 0) return this
    var result = this
    var remaining = n
    while (remaining > 0) {
        val step = minOf(remaining, 38)
        result *= UInt128.POWERS_OF_TEN[step]
        remaining -= step
    }
    return result
}

/** Upper 64 bits of a 64x64 unsigned product. */
internal expect fun mulHigh64(a: ULong, b: ULong): ULong

/**
 * Upper 64 bits of a 64x64 unsigned product via 32-bit half-word schoolbook.
 *
 * Portable fallback shared by the non-JVM targets, which have no intrinsic.
 */
internal fun mulHigh64Portable(a: ULong, b: ULong): ULong {
    val aLo = a and 0xFFFF_FFFFuL
    val aHi = a shr 32
    val bLo = b and 0xFFFF_FFFFuL
    val bHi = b shr 32

    val p00 = aLo * bLo
    val p01 = aLo * bHi
    val p10 = aHi * bLo
    val p11 = aHi * bHi

    val mid = p01 + (p00 shr 32)
    val midCarry = if (mid < p01) 1uL else 0uL
    val mid2 = mid + p10
    val mid2Carry = if (mid2 < p10) 1uL else 0uL

    return p11 + (mid2 shr 32) + (midCarry shl 32) + (mid2Carry shl 32)
}

internal fun mul64Full(a: ULong, b: ULong): UInt128 = UInt128(mulHigh64(a, b), a * b)

/**
 * The quotient and remainder from a 64-bit division.
 *
 * We use this instead of a `Pair<ULong, ULong>` because a Pair would box both
 * ULongs and allocate three objects every call. This class keeps them as plain
 * longs, so it is a single allocation, and that adds up in the innermost
 * division loops.
 */
internal data class DivRem(val quotient: ULong, val remainder: ULong)

/**
 * Divide the 128-bit value (hi:lo) by divisor, returning (quotient, remainder).
 *
 * Requires divisor != 0 and hi < divisor so the quotient fits in 64 bits.
 */
internal fun divRem128by64Full(hi: ULong, lo: ULong, divisor: ULong): DivRem {
    if (hi == 0uL) return DivRem(lo / divisor, lo % divisor)

    // When the divisor fits in 32 bits we can just split the dividend
    // into two 64-bit halves and divide each one natively.
    if (divisor shr 32 == 0uL) {
        val first = (hi shl 32) or (lo shr 32)
        val q1 = first / divisor
        val r1 = first % divisor
        val second = (r1 shl 32) or (lo and 0xFFFF_FFFFuL)
        val q0 = second / divisor
        val r0 = second % divisor
        return DivRem((q1 shl 32) or q0, r0)
    }

    return knuthDivide2by1(hi, lo, divisor)
}

/**
 * Divide `(rem:word)` by ten, where `rem` is a running remainder below ten.
 *
 * Ten fits in 32 bits, so we split the word into two halves and divide each one
 * natively. Because the incoming remainder is below ten, `(rem shl 32) or half`
 * never overflows a ULong, so we can chain this across the words of a wider
 * value with no 128-bit step and no holder object. The quotient comes back as
 * the return value and the new remainder through [remOut].
 */
internal inline fun div10Chunk(rem: ULong, word: ULong, remOut: (ULong) -> Unit): ULong {
    val first = (rem shl 32) or (word shr 32)
    val q1 = first / 10uL
    val second = ((first % 10uL) shl 32) or (word and 0xFFFF_FFFFuL)
    val q0 = second / 10uL
    remOut(second % 10uL)
    return (q1 shl 32) or q0
}
