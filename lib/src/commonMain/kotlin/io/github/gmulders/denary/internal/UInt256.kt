@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.gmulders.denary.internal

/**
 * 256-bit unsigned integer for internal coefficient arithmetic.
 *
 * value = [w3] << 192 | [w2] << 128 | [w1] << 64 | [w0].
 */
internal class UInt256(val w3: ULong, val w2: ULong, val w1: ULong, val w0: ULong) {
    val isZero get() = w3 == 0uL && w2 == 0uL && w1 == 0uL && w0 == 0uL

    /** Divide by a ULong scalar, returning (quotient, remainder). */
    fun divRemScalar(divisor: ULong): Pair<UInt256, ULong> {
        val (q3, r3) = scalarDivStep(0uL, w3, divisor)
        val (q2, r2) = scalarDivStep(r3, w2, divisor)
        val (q1, r1) = scalarDivStep(r2, w1, divisor)
        val (q0, r0) = scalarDivStep(r1, w0, divisor)
        return UInt256(q3, q2, q1, q0) to r0
    }

    /**
     * Quotient of dividing by ten, or null when the value is not a multiple of
     * ten.
     *
     * This is what the trailing-zero strip loops want, because it skips the
     * pair that [divRemScalar] would create on every step.
     */
    fun divExact10(): UInt256? {
        var r = 0uL
        val q3 = div10Chunk(0uL, w3) { r = it }
        val q2 = div10Chunk(r, w2) { r = it }
        val q1 = div10Chunk(r, w1) { r = it }
        val q0 = div10Chunk(r, w0) { r = it }
        return if (r == 0uL) UInt256(q3, q2, q1, q0) else null
    }

    /**
     * Divide by ten, returning the quotient and handing the remainder digit
     * to [remOut].
     *
     * Unlike [divExact10], this hands back the dropped digit, that the
     * rounding loops need, via the lambda.
     */
    inline fun divRem10(remOut: (ULong) -> Unit): UInt256 {
        var r = 0uL
        val q3 = div10Chunk(0uL, w3) { r = it }
        val q2 = div10Chunk(r, w2) { r = it }
        val q1 = div10Chunk(r, w1) { r = it }
        val q0 = div10Chunk(r, w0) { r = it }
        remOut(r)
        return UInt256(q3, q2, q1, q0)
    }

    /**
     * Number of decimal digits. O(1) via bit-length estimate + one table
     * comparison.
     *
     * Also see decimalDigits in UInt128.kt
     */
    fun decimalDigits(): Int {
        val bits = bitLength()
        if (bits == 0) return 1
        val estimate = ((bits.toLong() * 1233) shr 12).toInt() + 1
        return if (estimate > 1 && this < POWERS_OF_TEN_256[estimate - 1]) estimate - 1 else estimate
    }

    operator fun plus(other: UInt256): UInt256 {
        val s0 = w0 + other.w0
        val c0 = if (s0 < w0) 1uL else 0uL
        val s1 = w1 + other.w1 + c0
        val c1 = if (s1 < w1 || (c0 == 1uL && s1 == w1)) 1uL else 0uL
        val s2 = w2 + other.w2 + c1
        val c2 = if (s2 < w2 || (c1 == 1uL && s2 == w2)) 1uL else 0uL
        val s3 = w3 + other.w3 + c2
        return UInt256(s3, s2, s1, s0)
    }

    operator fun minus(other: UInt256): UInt256 {
        val d0 = w0 - other.w0
        val b0 = if (w0 < other.w0) 1uL else 0uL
        val d1 = w1 - other.w1 - b0
        val b1 = if (w1 < other.w1 + b0 || (other.w1 == ULong.MAX_VALUE && b0 == 1uL)) 1uL else 0uL
        val d2 = w2 - other.w2 - b1
        val b2 = if (w2 < other.w2 + b1 || (other.w2 == ULong.MAX_VALUE && b1 == 1uL)) 1uL else 0uL
        val d3 = w3 - other.w3 - b2
        return UInt256(d3, d2, d1, d0)
    }

    operator fun compareTo(other: UInt256): Int {
        if (w3 != other.w3) return w3.compareTo(other.w3)
        if (w2 != other.w2) return w2.compareTo(other.w2)
        if (w1 != other.w1) return w1.compareTo(other.w1)
        return w0.compareTo(other.w0)
    }

    override fun equals(other: Any?): Boolean =
        other is UInt256 && w3 == other.w3 && w2 == other.w2 && w1 == other.w1 && w0 == other.w0

    override fun hashCode(): Int = (w3 xor w2 xor w1 xor w0).hashCode()

    /** Divide by a UInt256, returning (quotient, remainder). */
    fun divRem(divisor: UInt256): Pair<UInt256, UInt256> {
        require(!divisor.isZero) { "Division by zero" }
        if (this < divisor) return ZERO to this
        if (this == divisor) return ONE to ZERO

        return when {
            divisor.w3 != 0uL -> knuthDivide4by4(this, divisor)
            divisor.w2 != 0uL -> knuthDivide4by3(this, divisor.w0, divisor.w1, divisor.w2)
            divisor.w1 != 0uL -> {
                val (q, r) = knuthDivide4by2(this, divisor.w0, divisor.w1)
                q to UInt256(0uL, 0uL, r.high, r.low)
            }
            else -> {
                val (q, r) = divRemScalar(divisor.w0)
                q to UInt256(0uL, 0uL, 0uL, r)
            }
        }
    }

    /** Divide by a UInt128, returning (quotient, remainder). */
    fun divRem(divisor: UInt128): Pair<UInt256, UInt128> {
        require(!divisor.isZero) { "Division by zero" }
        if (divisor.high == 0uL) {
            val (q, r) = divRemScalar(divisor.low)
            return q to UInt128(0uL, r)
        }
        val d = divisor.toUInt256()
        if (this < d) return ZERO to UInt128(w1, w0)
        return knuthDivide4by2(this, divisor.low, divisor.high)
    }

    fun bitLength(): Int = when {
        w3 != 0uL -> 192 + (64 - w3.countLeadingZeroBits())
        w2 != 0uL -> 128 + (64 - w2.countLeadingZeroBits())
        w1 != 0uL -> 64 + (64 - w1.countLeadingZeroBits())
        w0 != 0uL -> 64 - w0.countLeadingZeroBits()
        else -> 0
    }

    /** Divide by 10^n (integer truncation). */
    fun divPow10(n: Int): UInt256 {
        require(n >= 0) { "divPow10 requires n >= 0, got $n" }
        if (n == 0) return this
        var result = this
        var remaining = n
        while (remaining > 0) {
            val step = minOf(remaining, 19)
            result = result.divBySmallPow10(step)
            remaining -= step
        }
        return result
    }

    /** Divide by 10^[k], where [k] is 1 to 19, and hand the remainder to [remOut]. */
    inline fun divBySmallPow10(k: Int, remOut: (ULong) -> Unit = {}): UInt256 {
        var r = 0uL
        val q3 = divPow10Chunk(0uL, w3, k) { r = it }
        val q2 = divPow10Chunk(r, w2, k) { r = it }
        val q1 = divPow10Chunk(r, w1, k) { r = it }
        val q0 = divPow10Chunk(r, w0, k) { r = it }
        remOut(r)
        return UInt256(q3, q2, q1, q0)
    }

    /** Extract the low 128 bits. */
    fun toUInt128(): UInt128 = UInt128(w1, w0)

    fun toDecimalString(): String {
        if (isZero) return "0"
        // Same trick as UInt128: peel off 19 digits at a time (10^19 is the
        // widest power of ten that fits a ULong) so a full-width value takes a
        // few divisions rather than one per digit. Chunks come out
        // lowest-first and joinDecimalChunks pads each one back to its full
        // 19 digits.
        val chunks = ArrayList<ULong>(5)
        var remaining = this
        while (!remaining.isZero) {
            val (q, r) = remaining.divRemScalar(TEN_POW_19)
            chunks.add(r)
            remaining = q
        }
        return joinDecimalChunks(chunks)
    }

    override fun toString(): String = toDecimalString()

    companion object {
        val ZERO = UInt256(0uL, 0uL, 0uL, 0uL)
        val ONE = UInt256(0uL, 0uL, 0uL, 1uL)
        val FIVE = UInt256(0uL, 0uL, 0uL, 5uL)

        /** The most decimal digits that always fit a UInt256; a 78-digit value can overflow. */
        const val MAX_DIGITS = 77

        // 10^0 .. 10^77, the largest power of ten that fits a UInt256 (2^256
        // is about 1.16e77). decimalDigits estimates at most 78 digits and
        // indexes [estimate - 1], so 10^77 is the highest entry it ever needs.
        val POWERS_OF_TEN_256: Array<UInt256> = Array(78) { i -> multiplyUInt256ByPow10(ONE, i) }
    }
}

/** Single word division step: divide (rem:word) by divisor -> (quotient, remainder). */
private fun scalarDivStep(rem: ULong, word: ULong, divisor: ULong): DivRem {
    if (rem == 0uL) return DivRem(word / divisor, word % divisor)
    return divRem128by64Full(rem, word, divisor)
}

/** Convert UInt128 to UInt256. */
internal fun UInt128.toUInt256(): UInt256 = UInt256(0uL, 0uL, high, low)

/** Multiply a UInt256 by a small ULong value, returning UInt256. */
internal fun multiplyUInt256BySmall(value: UInt256, factor: ULong): UInt256 {
    val lo0 = value.w0 * factor; val hi0 = mulHigh64(value.w0, factor)
    val lo1 = value.w1 * factor; val hi1 = mulHigh64(value.w1, factor)
    val lo2 = value.w2 * factor; val hi2 = mulHigh64(value.w2, factor)
    val lo3 = value.w3 * factor

    val w0 = lo0
    val w1 = hi0 + lo1
    var c = if (w1 < hi0) 1uL else 0uL
    val w2 = hi1 + lo2 + c
    c = if (w2 < hi1 || (c == 1uL && w2 == hi1)) 1uL else 0uL
    val w3 = hi2 + lo3 + c
    return UInt256(w3, w2, w1, w0)
}

/**
 * Return 10^[n] as a UInt256.
 *
 * Most callers ask for a power we already have sitting in
 * [UInt256.POWERS_OF_TEN_256], so we just read it straight out of the table.
 * Outside that range the result is meaningless: a negative value returns 1,
 * and above 77 it wraps around.
 */
internal fun pow10UInt256(n: Int): UInt256 =
    if (n in 0..UInt256.MAX_DIGITS) UInt256.POWERS_OF_TEN_256[n]
    else multiplyUInt256ByPow10(UInt256.ONE, n)

/** Multiply a UInt256 by 10^n. */
internal fun multiplyUInt256ByPow10(value: UInt256, n: Int): UInt256 {
    require(n >= 0) { "multiplyUInt256ByPow10 requires n >= 0, got $n" }
    if (n == 0) return value
    var result = value
    var remaining = n
    while (remaining > 0) {
        val step = minOf(remaining, 19)
        val factor = UInt128.POWERS_OF_TEN[step].low
        result = multiplyUInt256BySmall(result, factor)
        remaining -= step
    }
    return result
}

/** Full 256*256 -> 512-bit product, returned as (high256, low256). */
internal fun mul256x256Full(a: UInt256, b: UInt256): Pair<UInt256, UInt256> =
    mul256x256Words(a, b) { r7, r6, r5, r4, r3, r2, r1, r0 ->
        UInt256(r7, r6, r5, r4) to UInt256(r3, r2, r1, r0)
    }

/**
 * Compute the full 512-bit product of [a] and [b] and hand its eight words to
 * [use], from the top word down.
 *
 * This multiplication runs in a hot path, so we don't create an array on the
 * heap. Instead, we spell the schoolbook multiply out into a few locals, so it
 * all stays in registers. A caller that needs only part of the product can
 * take it from the words, without building the two halves first.
 */
internal inline fun <R> mul256x256Words(
    a: UInt256,
    b: UInt256,
    use: (ULong, ULong, ULong, ULong, ULong, ULong, ULong, ULong) -> R,
): R {
    val a0 = a.w0; val a1 = a.w1; val a2 = a.w2; val a3 = a.w3
    val b0 = b.w0; val b1 = b.w1; val b2 = b.w2; val b3 = b.w3

    // The running total lives in three words. t0 is the word we are adding up
    // right now, and t1 and t2 hold what carries into the words above it. Every
    // product adds its low half to t0 and its high half to t1. Once t0 is done
    // it becomes the next output word, and we shift the total down a word.
    var t0 = 0uL; var t1 = 0uL; var t2 = 0uL
    var lo: ULong; var hi: ULong

    // column 0
    lo = a0 * b0; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a0, b0); t1 += hi; if (t1 < hi) t2++
    val r0 = t0; t0 = t1; t1 = t2; t2 = 0uL

    // column 1
    lo = a0 * b1; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a0, b1); t1 += hi; if (t1 < hi) t2++
    lo = a1 * b0; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a1, b0); t1 += hi; if (t1 < hi) t2++
    val r1 = t0; t0 = t1; t1 = t2; t2 = 0uL

    // column 2
    lo = a0 * b2; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a0, b2); t1 += hi; if (t1 < hi) t2++
    lo = a1 * b1; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a1, b1); t1 += hi; if (t1 < hi) t2++
    lo = a2 * b0; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a2, b0); t1 += hi; if (t1 < hi) t2++
    val r2 = t0; t0 = t1; t1 = t2; t2 = 0uL

    // column 3
    lo = a0 * b3; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a0, b3); t1 += hi; if (t1 < hi) t2++
    lo = a1 * b2; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a1, b2); t1 += hi; if (t1 < hi) t2++
    lo = a2 * b1; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a2, b1); t1 += hi; if (t1 < hi) t2++
    lo = a3 * b0; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a3, b0); t1 += hi; if (t1 < hi) t2++
    val r3 = t0; t0 = t1; t1 = t2; t2 = 0uL

    // column 4
    lo = a1 * b3; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a1, b3); t1 += hi; if (t1 < hi) t2++
    lo = a2 * b2; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a2, b2); t1 += hi; if (t1 < hi) t2++
    lo = a3 * b1; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a3, b1); t1 += hi; if (t1 < hi) t2++
    val r4 = t0; t0 = t1; t1 = t2; t2 = 0uL

    // column 5
    lo = a2 * b3; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a2, b3); t1 += hi; if (t1 < hi) t2++
    lo = a3 * b2; t0 += lo; if (t0 < lo) { t1++; if (t1 == 0uL) t2++ }
    hi = mulHigh64(a3, b2); t1 += hi; if (t1 < hi) t2++
    val r5 = t0; t0 = t1; t1 = t2

    // column 6: this is the top word, so nothing carries past t1 and we skip t2.
    lo = a3 * b3; t0 += lo; if (t0 < lo) t1++
    hi = mulHigh64(a3, b3); t1 += hi
    val r6 = t0
    val r7 = t1

    return use(r7, r6, r5, r4, r3, r2, r1, r0)
}

/**
 * Multiply two UInt256 values and trim the result to EXTENDED_SCALE digits.
 * Returns the coefficient, the number of digits removed, and whether one of
 * those digits was not 0.
 */
internal fun mul256Trimmed(a: UInt256, b: UInt256): Triple<UInt256, Int, Boolean> {
    val (hi, lo) = mul256x256Full(a, b)
    val hiDigits = hi.decimalDigits()
    val trim = hiDigits + UInt256.MAX_DIGITS - EXTENDED_SCALE
    var (result, cut) = divRem512byPow10WithCut(hi, lo, trim.coerceAtLeast(1))
    val d = result.decimalDigits()
    val extra = (d - EXTENDED_SCALE).coerceAtLeast(0)
    if (extra > 0) result = result.divBySmallPow10(extra) { if (it != 0uL) cut = true }
    return Triple(result, trim.coerceAtLeast(1) + extra, cut)
}

/**
 * Compute (a * b) / 10^n using a 512-bit intermediate.
 *
 * The result must fit in 256 bits after the division, which [divRem512byPow10]
 * checks.
 */
internal fun mulDivPow10(a: UInt256, b: UInt256, n: Int): UInt256 {
    val (hi, lo) = mul256x256Full(a, b)
    return divRem512byPow10(hi, lo, n)
}

/**
 * Divide a 512-bit value (hi:lo) by 10^[n] and return the quotient, which must
 * fit in 256 bits.
 *
 * Making sure it fits is the caller's job, but when it does not, the top
 * half would be dropped without a word and the result would be badly
 * wrong. So we check, and the check costs next to nothing beside the
 * division loop.
 */
internal fun divRem512byPow10(hi: UInt256, lo: UInt256, n: Int): UInt256 =
    divRem512byPow10WithCut(hi, lo, n).first

/**
 * Divide as [divRem512byPow10] does, and also return whether one of the
 * digits that were cut off was not 0.
 */
internal fun divRem512byPow10WithCut(hi: UInt256, lo: UInt256, n: Int): Pair<UInt256, Boolean> {
    var rHi = hi
    var rLo = lo
    var remaining = n
    var cut = false
    while (remaining > 0) {
        val step = minOf(remaining, 19)
        val (newHi, newLo, stepCut) = divBySmallPow10(rHi, rLo, step)
        rHi = newHi
        rLo = newLo
        if (stepCut) cut = true
        remaining -= step
    }
    require(rHi.isZero) { "Quotient overflow: a 512-bit value over 10^$n needs more than 256 bits" }
    return rLo to cut
}

/**
 * Divide the 512-bit value (hi:lo) by 10^[k], where [k] is 1 to 19. Returns
 * the two halves of the quotient, and whether there was a remainder.
 */
private fun divBySmallPow10(hi: UInt256, lo: UInt256, k: Int): Triple<UInt256, UInt256, Boolean> {
    var r = 0uL
    val q7 = divPow10Chunk(0uL, hi.w3, k) { r = it }
    val q6 = divPow10Chunk(r, hi.w2, k) { r = it }
    val q5 = divPow10Chunk(r, hi.w1, k) { r = it }
    val q4 = divPow10Chunk(r, hi.w0, k) { r = it }
    val q3 = divPow10Chunk(r, lo.w3, k) { r = it }
    val q2 = divPow10Chunk(r, lo.w2, k) { r = it }
    val q1 = divPow10Chunk(r, lo.w1, k) { r = it }
    val q0 = divPow10Chunk(r, lo.w0, k) { r = it }
    return Triple(UInt256(q7, q6, q5, q4), UInt256(q3, q2, q1, q0), r != 0uL)
}

/** Divide a 512-bit value (hi:lo) by a 256-bit divisor. */
internal fun divRem512by256(hi: UInt256, lo: UInt256, divisor: UInt256): Pair<UInt256, UInt256> {
    require(!divisor.isZero) { "Division by zero" }
    if (hi.isZero) return lo.divRem(divisor)

    return when {
        divisor.w3 != 0uL -> knuthDivide8by4(lo, hi, divisor)
        divisor.w2 != 0uL -> knuthDivide8by3(lo, hi, divisor.w0, divisor.w1, divisor.w2)
        divisor.w1 != 0uL -> knuthDivide8by2(lo, hi, divisor.w0, divisor.w1)
        else -> {
            // Single-word divisor: chain scalar divisions high-to-low.
            // Requires hi < divisor so that the quotient fits in 256 bits.
            val d = divisor.w0
            require(hi.w3 == 0uL && hi.w2 == 0uL && hi.w1 == 0uL && hi.w0 < d) {
                "Quotient overflow: hi >= divisor"
            }
            // The check above leaves only hi.w0, and it is already below d.
            var rem = hi.w0
            val (q3, r3) = divRem128by64Full(rem, lo.w3, d); rem = r3
            val (q2, r2) = divRem128by64Full(rem, lo.w2, d); rem = r2
            val (q1, r1) = divRem128by64Full(rem, lo.w1, d); rem = r1
            val (q0, r0) = divRem128by64Full(rem, lo.w0, d); rem = r0
            UInt256(q3, q2, q1, q0) to UInt256(0uL, 0uL, 0uL, rem)
        }
    }
}

/** Parse a decimal digit string into a UInt256. */
internal fun uint256FromDecimalString(s: String): UInt256 {
    var result = UInt256.ZERO
    var i = 0
    while (i < s.length) {
        val chunkLen = minOf(19, s.length - i)
        val chunk = s.substring(i, i + chunkLen).toULong()
        result = multiplyUInt256ByPow10(result, chunkLen)
        result = result + UInt256(0uL, 0uL, 0uL, chunk)
        i += chunkLen
    }
    return result
}

/** Multiply two UInt128s -> UInt256. */
internal fun multiply256(a: UInt128, b: UInt128): UInt256 {
    val lo00 = a.low * b.low;   val hi00 = mulHigh64(a.low, b.low)
    val lo01 = a.low * b.high;  val hi01 = mulHigh64(a.low, b.high)
    val lo10 = a.high * b.low;  val hi10 = mulHigh64(a.high, b.low)
    val lo11 = a.high * b.high; val hi11 = mulHigh64(a.high, b.high)

    // result = (hi11:lo11) << 128 + ((hi01:lo01) + (hi10:lo10)) << 64 + (hi00:lo00)
    var w0 = lo00
    var w1 = hi00
    var w2 = 0uL
    var w3 = 0uL

    val s1a = w1 + lo01
    val c1a = if (s1a < w1) 1uL else 0uL
    w1 = s1a

    val s2a = hi01 + c1a
    val c2a = if (s2a < hi01) 1uL else 0uL
    w2 = s2a
    w3 = c2a

    val s1b = w1 + lo10
    val c1b = if (s1b < w1) 1uL else 0uL
    w1 = s1b

    val s2b_1 = w2 + hi10
    val c2b_1 = if (s2b_1 < w2) 1uL else 0uL
    val s2b = s2b_1 + c1b
    val c2b = c2b_1 + (if (s2b < s2b_1) 1uL else 0uL)
    w2 = s2b
    w3 += c2b

    val s2c = w2 + lo11
    val c2c = if (s2c < w2) 1uL else 0uL
    w2 = s2c

    w3 += hi11 + c2c

    return UInt256(w3, w2, w1, w0)
}

internal fun shlUInt256(v: UInt256, n: Int): UInt256 {
    if (n == 0) return v
    if (n >= 256) return UInt256.ZERO
    if (n >= 192) {
        val s = n - 192
        return UInt256(v.w0 shl s, 0uL, 0uL, 0uL)
    }
    if (n >= 128) {
        val s = n - 128
        return if (s == 0) UInt256(v.w1, v.w0, 0uL, 0uL)
        else UInt256((v.w1 shl s) or (v.w0 shr (64 - s)), v.w0 shl s, 0uL, 0uL)
    }
    if (n >= 64) {
        val s = n - 64
        return if (s == 0) UInt256(v.w2, v.w1, v.w0, 0uL)
        else UInt256(
            (v.w2 shl s) or (v.w1 shr (64 - s)),
            (v.w1 shl s) or (v.w0 shr (64 - s)),
            v.w0 shl s,
            0uL,
        )
    }
    return UInt256(
        (v.w3 shl n) or (v.w2 shr (64 - n)),
        (v.w2 shl n) or (v.w1 shr (64 - n)),
        (v.w1 shl n) or (v.w0 shr (64 - n)),
        v.w0 shl n,
    )
}

internal fun shrUInt256(v: UInt256, n: Int): UInt256 {
    if (n == 0) return v
    if (n >= 256) return UInt256.ZERO
    if (n >= 192) {
        val s = n - 192
        return UInt256(0uL, 0uL, 0uL, v.w3 shr s)
    }
    if (n >= 128) {
        val s = n - 128
        return if (s == 0) UInt256(0uL, 0uL, v.w3, v.w2)
        else UInt256(0uL, 0uL, (v.w3 shr s), (v.w2 shr s) or (v.w3 shl (64 - s)))
    }
    if (n >= 64) {
        val s = n - 64
        return if (s == 0) UInt256(0uL, v.w3, v.w2, v.w1)
        else UInt256(
            0uL,
            v.w3 shr s,
            (v.w2 shr s) or (v.w3 shl (64 - s)),
            (v.w1 shr s) or (v.w2 shl (64 - s)),
        )
    }
    return UInt256(
        v.w3 shr n,
        (v.w2 shr n) or (v.w3 shl (64 - n)),
        (v.w1 shr n) or (v.w2 shl (64 - n)),
        (v.w0 shr n) or (v.w1 shl (64 - n)),
    )
}

internal fun add512(
    aHi: UInt256, aLo: UInt256, bHi: UInt256, bLo: UInt256,
): Pair<UInt256, UInt256> {
    val lo = aLo + bLo
    val carry = if (lo < aLo) UInt256.ONE else UInt256.ZERO
    val hi = aHi + bHi + carry
    return hi to lo
}

internal fun sub256WithBorrow(a: UInt256, b: UInt256): Pair<UInt256, Boolean> {
    val result = a - b
    return result to (result > a)
}

internal fun compare512(aHi: UInt256, aLo: UInt256, bHi: UInt256, bLo: UInt256): Int {
    val hiCmp = aHi.compareTo(bHi)
    if (hiCmp != 0) return hiCmp
    return aLo.compareTo(bLo)
}

internal fun shl512(v: UInt256, n: Int): Pair<UInt256, UInt256> {
    val lo = shlUInt256(v, n)
    val hi = shrUInt256(v, 256 - n)
    return hi to lo
}

internal fun shr512(hi: UInt256, lo: UInt256, n: Int): UInt256 {
    val loShifted = shrUInt256(lo, n)
    val hiCarry = shlUInt256(hi, 256 - n)
    return loShifted or hiCarry
}

internal infix fun UInt256.and(other: UInt256): UInt256 =
    UInt256(w3 and other.w3, w2 and other.w2, w1 and other.w1, w0 and other.w0)

internal infix fun UInt256.or(other: UInt256): UInt256 =
    UInt256(w3 or other.w3, w2 or other.w2, w1 or other.w1, w0 or other.w0)
