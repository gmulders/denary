package io.github.gmulders.denary.internal

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

/**
 * Adds up decimal terms without intermediate rounding.
 *
 * The total lives in an array of limbs, where every limb holds nine decimal
 * digits. The i-th limb holds the digits from place `minExponent + 9 * i`, so
 * every digit of a term will affect exactly one limb. Because of this
 * approach, we don't need intermediate rounding. We round once at the end.
 */
internal class ExactSum(private val minExponent: Int) {
    // A limb is a signed double holding 9 digits. Every term is added without
    // carrying, so a limb can take values outside of the range 0..(10^9 - 1).
    // We can use normalize() to do the carrying, and bring the limbs back in
    // range.
    //
    // JavaScript has no 64-bit integer, so longs are slow there. That's why we
    // use doubles.

    private var limbs = DoubleArray(INITIAL_LIMBS)
    private var base = 0
    private var lowest = Int.MAX_VALUE
    private var highest = -1
    private var addsSinceNormalize = 0
    private var preferredExponent = Int.MAX_VALUE
    private var sawPositiveTerm = false
    private var sawNegativeTerm = false
    private var usedUp = false

    /** Add `±coefficient * 10^exponent`, where [exponent] is at least the minExponent of this sum. */
    fun add(negative: Boolean, coefficient: UInt256, exponent: Int) {
        check(!usedUp) { USED_UP_MESSAGE }
        if (negative) sawNegativeTerm = true else sawPositiveTerm = true
        if (exponent < preferredExponent) preferredExponent = exponent
        if (coefficient.isZero) return

        // Each term adds less than 10^9 to a limb, so under 2^30. A double
        // holds whole numbers exactly up to 2^53, so a limb can take 2^22
        // terms before we have to normalize.
        if (++addsSinceNormalize == NORMALIZE_EVERY) normalize()

        val offset = exponent - minExponent
        val index = offset / LIMB_DIGITS
        val shift = offset % LIMB_DIGITS
        // A term is not necessarily aligned to a limb. The first (least
        // significant) chunk must be cut and aligned. After that all the other
        // chunks are aligned.
        val cut = SMALL_POWERS[LIMB_DIGITS - shift].toULong()
        val lift = SMALL_POWERS[shift].toInt()
        if (coefficient.w3 == 0uL && coefficient.w2 == 0uL && coefficient.w1 == 0uL) {
            putWord(negative, coefficient.w0, index, cut, lift)
        } else {
            putWide(negative, coefficient, index, cut, lift)
        }
    }

    /** A coefficient that fits in a ULong can be split with ULong arithmetic. */
    private fun putWord(negative: Boolean, word: ULong, firstIndex: Int, firstCut: ULong, firstLift: Int) {
        var rest = word
        var index = firstIndex
        var cut = firstCut
        var lift = firstLift
        while (rest != 0uL) {
            put(index++, negative, (rest % cut).toInt() * lift)
            rest /= cut
            cut = LIMB_BASE.toULong()
            lift = 1
        }
    }

    /** A longer coefficient is divided by the cut word by word. */
    private fun putWide(negative: Boolean, coefficient: UInt256, firstIndex: Int, firstCut: ULong, firstLift: Int) {
        var w3 = coefficient.w3
        var w2 = coefficient.w2
        var w1 = coefficient.w1
        var w0 = coefficient.w0
        var index = firstIndex
        var cut = firstCut
        var lift = firstLift
        while (w3 != 0uL || w2 != 0uL || w1 != 0uL) {
            var chunk = 0uL
            w3 = divSmallChunk(chunk, w3, cut) { chunk = it }
            w2 = divSmallChunk(chunk, w2, cut) { chunk = it }
            w1 = divSmallChunk(chunk, w1, cut) { chunk = it }
            w0 = divSmallChunk(chunk, w0, cut) { chunk = it }
            put(index++, negative, chunk.toInt() * lift)
            cut = LIMB_BASE.toULong()
            lift = 1
        }
        putWord(negative, w0, index, cut, lift)
    }

    private fun put(index: Int, negative: Boolean, chunk: Int) {
        if (index !in lowest..highest) makeRoom(index, index)
        if (negative) limbs[index - base] -= chunk else limbs[index - base] += chunk
    }

    /**
     * Make room in the array so that it holds at least the limbs from [first] to [last].
     *
     * When the array needs to grow, it doubles in size in the direction needed.
     */
    private fun makeRoom(first: Int, last: Int) {
        if (highest < lowest) {
            if (last - first >= limbs.size) limbs = DoubleArray(last - first + 1 + INITIAL_LIMBS)
            base = first
        } else if (first < base || last >= base + limbs.size) {
            val newBase = if (first < base) maxOf(0, first - (highest - first + 1)) else base
            val newEnd = if (last >= base + limbs.size) last + (last - lowest + 1) else base + limbs.size - 1
            val grown = DoubleArray(newEnd - newBase + 1)
            limbs.copyInto(grown, lowest - newBase, lowest - base, highest - base + 1)
            limbs = grown
            base = newBase
        }
        if (first < lowest) lowest = first
        if (last > highest) highest = last
    }

    /**
     * Perform all carries (and borrows) so that all the limbs are back in the correct range.
     */
    private fun normalize() {
        addsSinceNormalize = 0
        var carry = 0.0
        for (i in lowest - base until highest - base) {
            val value = limbs[i] + carry
            // Check whether the limb is in range, if not, carry it over.
            when {
                value >= 0.0 && value < BASE -> carry = 0.0
                value < 0.0 && value >= -BASE -> { limbs[i] = value + BASE; carry = -1.0; continue }
                else -> {
                    val whole = value.toLong()
                    val carried = whole.floorDiv(LIMB_BASE)
                    limbs[i] = (whole - carried * LIMB_BASE).toDouble()
                    carry = carried.toDouble()
                    continue
                }
            }
            limbs[i] = value
        }
        if (highest < lowest) return
        var top = (limbs[highest - base] + carry).toLong()
        while (top >= LIMB_BASE || top <= -LIMB_BASE) {
            val carried = top.floorDiv(LIMB_BASE)
            limbs[highest - base] = (top - carried * LIMB_BASE).toDouble()
            makeRoom(lowest, highest + 1)
            top = carried
        }
        limbs[highest - base] = top.toDouble()
    }

    /** Transform the sum into its magnitude and return whether it was negative. */
    private fun toMagnitude(): Boolean {
        normalize()
        if (highest < lowest) return false
        val topLimb = highest
        var top = limbs[topLimb - base].toLong()
        val negative = top < 0
        if (negative) {
            // The limbs are in radix complement form, similar to two's
            // complement.
            var carry = 1.0
            for (i in lowest - base until topLimb - base) {
                val value = (BASE - 1.0 - limbs[i]) + carry
                if (value >= BASE) {
                    limbs[i] = value - BASE
                    carry = 1.0
                } else {
                    limbs[i] = value
                    carry = 0.0
                }
            }
            top = -top - 1 + carry.toLong()
        }
        limbs[topLimb - base] = top.toDouble()
        return negative
    }

    /**
     * Round the exact total under [mode].
     *
     * This method can only be called once. It turns the limbs into a magnitude
     * and sign. Only this method knows the sign, so it cannot be used
     * afterwards.
     */
    fun round(mode: RoundingMode, status: Decimal128Status?): Decimal128 {
        check(!usedUp) { USED_UP_MESSAGE }
        usedUp = true
        if (preferredExponent == Int.MAX_VALUE) return Decimal128.ZERO
        val negative = toMagnitude()

        var top = highest
        while (top >= lowest && limbs[top - base] == 0.0) top--
        if (top < lowest) return exactZero(mode, status)
        var bottom = lowest
        while (limbs[bottom - base] == 0.0) bottom++

        // Starting from the first non-zero limb, we take 8 limbs. These
        // contain 64 to 72 digits. This is more than the 35 the rounder needs,
        // and few enough to fit a UInt256. Below these, we only need to know
        // if there is a non-zero.
        val last = maxOf(bottom, top - (ROUNDING_LIMBS - 1))
        var value = UInt256.ZERO
        for (i in top downTo last) {
            value = multiplyUInt256BySmall(value, LIMB_BASE.toULong()) + UInt256(0uL, 0uL, 0uL, limbs[i - base].toULong())
        }
        var exponent = minExponent + last * LIMB_DIGITS
        val moreBelow = last > bottom

        // The result of the sum should get the smallest exponent of its terms.
        // For example sum(1, 2) is 3, not 3.00. But the lowest limb can
        // actually carry a few extra zeroes. We need to take these off.
        if (!moreBelow && exponent < preferredExponent) {
            value = value.divRemScalar(SMALL_POWERS[preferredExponent - exponent].toULong()).first
            exponent = preferredExponent
        }

        // It is also possible that the lowest limb misses some zeroes. In this
        // case we need to add. We do that before we round, so that the rounder
        // sees the exponent the result gets.
        val missesZeroes = !moreBelow && exponent > preferredExponent
        if (missesZeroes) {
            val zeroes = minOf(
                exponent - preferredExponent,
                exponent - Decimal128.MIN_EXPONENT,
                Decimal128.PRECISION - value.decimalDigits(),
            )
            if (zeroes > 0) {
                value = multiplyUInt256ByPow10(value, zeroes)
                exponent -= zeroes
            }
        }

        val rounded = roundToDecimal128From256(
            negative, value, exponent, mode, status,
            trueValue = if (moreBelow) JUST_ABOVE else EXACT,
        )
        if (missesZeroes && rounded.exponent > preferredExponent) raise(status, Signal.ROUNDED)
        return rounded
    }

    /** Return the zero for a total that is exactly zero, with the correct sign and exponent. */
    private fun exactZero(mode: RoundingMode, status: Decimal128Status?): Decimal128 {
        val negative = when {
            !sawPositiveTerm -> true
            !sawNegativeTerm -> false
            else -> mode == RoundingMode.TOWARD_NEGATIVE
        }
        return roundToDecimal128(negative, UInt128.ZERO, preferredExponent, mode = mode, status = status)
    }

    private companion object {
        const val LIMB_DIGITS = 9
        const val LIMB_BASE = 1_000_000_000L
        const val BASE = 1e9
        const val INITIAL_LIMBS = 12
        val SMALL_POWERS = longArrayOf(
            1L, 10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L, 10_000_000L, 100_000_000L, 1_000_000_000L,
        )
        const val ROUNDING_LIMBS = 8
        const val NORMALIZE_EVERY = 1 shl 22
        const val USED_UP_MESSAGE = "This ExactSum has already been rounded"
    }
}

/**
 * Divide the 128-bit number `rem * 2^64 + word` by [divisor].
 *
 * The new remainder is returned in [remOut].
 */
private inline fun divSmallChunk(rem: ULong, word: ULong, divisor: ULong, remOut: (ULong) -> Unit): ULong {
    if (rem == 0uL && word == 0uL) {
        remOut(0uL)
        return 0uL
    }
    val first = (rem shl 32) or (word shr 32)
    val q1 = first / divisor
    val second = ((first % divisor) shl 32) or (word and 0xFFFF_FFFFuL)
    val q0 = second / divisor
    remOut(second % divisor)
    return (q1 shl 32) or q0
}
