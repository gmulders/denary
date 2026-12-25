package io.github.gmulders.denary.internal

/**
 * Whole numbers of any size.
 *
 * We only use this where a UInt256 can't hold enough digits.
 *
 * A number is an array of limbs holding nine decimal digits each, the lowest
 * limb first, and we don't keep a zero limb on top (except when the value is
 * 0 itself).
 */
internal object BigNat {
    private const val LIMB_DIGITS = 9
    private const val LIMB_BASE = 1_000_000_000L

    val ZERO: LongArray = longArrayOf(0L)
    val ONE: LongArray = longArrayOf(1L)

    fun of(value: UInt256): LongArray {
        val limbs = LongArray(UInt256.MAX_DIGITS / LIMB_DIGITS + 1)
        var rest = value
        var size = 0
        while (!rest.isZero) {
            val (quotient, limb) = rest.divRemScalar(LIMB_BASE.toULong())
            limbs[size++] = limb.toLong()
            rest = quotient
        }
        return limbs.copyOf(maxOf(size, 1))
    }

    fun multiply(a: LongArray, b: LongArray): LongArray {
        val result = LongArray(a.size + b.size)
        for (i in a.indices) {
            var carry = 0L
            val ai = a[i]
            if (ai == 0L) continue
            for (j in b.indices) {
                // Two limbs multiply to under 10^18, which leaves a Long room
                // for the limb already there and the carry.
                val total = result[i + j] + ai * b[j] + carry
                result[i + j] = total % LIMB_BASE
                carry = total / LIMB_BASE
            }
            result[i + b.size] += carry
        }
        return trimmed(result)
    }

    /** [a] times 10^[n]. */
    fun timesPow10(a: LongArray, n: Int): LongArray {
        val small = UInt128.POWERS_OF_TEN[n % LIMB_DIGITS].low.toLong()
        val shift = n / LIMB_DIGITS
        val result = LongArray(a.size + shift + 1)
        var carry = 0L
        for (i in a.indices) {
            val total = a[i] * small + carry
            result[i + shift] = total % LIMB_BASE
            carry = total / LIMB_BASE
        }
        result[a.size + shift] = carry
        return trimmed(result)
    }

    /** [a] divided by [d], rounded down, for a [d] below 10^9. */
    fun divideBySmall(a: LongArray, d: Long): LongArray {
        val result = LongArray(a.size)
        var rest = 0L
        for (i in a.indices.reversed()) {
            // rest is below d, so this stays under 10^18.
            val current = rest * LIMB_BASE + a[i]
            result[i] = current / d
            rest = current % d
        }
        return trimmed(result)
    }

    /**
     * Divide [a] by [d] for as long as that leaves no remainder. Return what
     * is left of [a] and how many times we divided.
     *
     * [a] must not be zero, and [d] must divide 10^9, so that the lowest limb
     * alone says whether [d] divides [a].
     */
    fun divideOut(a: LongArray, d: Long): Pair<LongArray, Int> {
        var rest = a
        var count = 0
        while (rest[0] % d == 0L) {
            rest = divideBySmall(rest, d)
            count++
        }
        return rest to count
    }

    /**
     * Return [a] divided by [d], rounded down, and whether that was exact.
     * [d] must stay below 10^68.
     */
    fun divide(a: LongArray, d: UInt256): Pair<LongArray, Boolean> {
        val result = LongArray(a.size)
        var rest = UInt256.ZERO
        for (i in a.indices.reversed()) {
            // rest is below d, so this stays under 10^77 and fits a UInt256.
            val current = multiplyUInt256BySmall(rest, LIMB_BASE.toULong()) + UInt256(0uL, 0uL, 0uL, a[i].toULong())
            val (quotient, remainder) = current.divRem(d)
            result[i] = quotient.w0.toLong()
            rest = remainder
        }
        return trimmed(result) to rest.isZero
    }

    /** [a] divided by 10^[n], rounded down. */
    fun divideByPow10(a: LongArray, n: Int): LongArray {
        val shift = n / LIMB_DIGITS
        if (shift >= a.size) return ZERO
        val small = UInt128.POWERS_OF_TEN[n % LIMB_DIGITS].low.toLong()
        return divideBySmall(a.copyOfRange(shift, a.size), small)
    }

    /** Return the number of decimal digits of [a], or 1 for zero. */
    fun digits(a: LongArray): Int {
        var top = a[a.size - 1]
        var count = (a.size - 1) * LIMB_DIGITS + 1
        while (top >= 10L) {
            top /= 10L
            count++
        }
        return count
    }

    fun compare(a: LongArray, b: LongArray): Int {
        if (a.size != b.size) return a.size.compareTo(b.size)
        for (i in a.indices.reversed()) {
            if (a[i] != b[i]) return a[i].compareTo(b[i])
        }
        return 0
    }

    fun add(a: LongArray, b: LongArray): LongArray {
        val result = LongArray(maxOf(a.size, b.size) + 1)
        var carry = 0L
        for (i in result.indices) {
            val total = (if (i < a.size) a[i] else 0L) + (if (i < b.size) b[i] else 0L) + carry
            result[i] = total % LIMB_BASE
            carry = total / LIMB_BASE
        }
        return trimmed(result)
    }

    /** [a] minus [b], where [a] should not be smaller than [b]. */
    fun subtract(a: LongArray, b: LongArray): LongArray {
        val result = LongArray(a.size)
        var borrow = 0L
        for (i in a.indices) {
            var total = a[i] - (if (i < b.size) b[i] else 0L) - borrow
            borrow = 0L
            if (total < 0) {
                total += LIMB_BASE
                borrow = 1L
            }
            result[i] = total
        }
        return trimmed(result)
    }

    /**
     * Return the top digits of [a] as a UInt256, how many were left out and
     * whether any of these left out digits were not zero.
     */
    fun leadingDigits(a: LongArray): Triple<UInt256, Int, Boolean> {
        val last = maxOf(0, a.size - 8)
        var value = UInt256.ZERO
        for (i in a.size - 1 downTo last) {
            value = multiplyUInt256BySmall(value, LIMB_BASE.toULong()) + UInt256(0uL, 0uL, 0uL, a[i].toULong())
        }
        var moreBelow = false
        for (i in 0 until last) {
            if (a[i] != 0L) {
                moreBelow = true
                break
            }
        }
        return Triple(value, last * LIMB_DIGITS, moreBelow)
    }

    private fun trimmed(limbs: LongArray): LongArray {
        var size = limbs.size
        while (size > 1 && limbs[size - 1] == 0L) size--
        return if (size == limbs.size) limbs else limbs.copyOf(size)
    }
}
