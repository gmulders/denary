@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.gmulders.denary.quantize

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

// The default context for integer conversion. It rounds toward zero, just like
// Kotlin's Double.toInt().
private val TO_INTEGER_CTX = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)

/**
 * Round to a [Byte], toward zero unless [mode] or [ctx] says otherwise.
 *
 * NaN gives 0, and a value that doesn't fit gives [Byte.MIN_VALUE] or
 * [Byte.MAX_VALUE], much like `Double.toInt()`. If you'd rather get an
 * exception, use [toByteOrThrow].
 */
@Ieee754("5.4.1", "5.8", operations = ["convertToInteger", "convertToIntegerExact"])
fun Decimal128.toByte(
    mode: RoundingMode? = null,
    signalInexact: Boolean = true,
    ctx: Decimal128Context = TO_INTEGER_CTX,
    status: Decimal128Status? = null,
): Byte = withTraps(ctx, status) { signals ->
    roundToSignedInt(mode ?: ctx.roundingMode, signalInexact, signals,
        Byte.MIN_VALUE.toLong(), Byte.MAX_VALUE.toLong()) { it.toByte() }
}

/**
 * Round to a [UByte], toward zero unless [mode] or [ctx] says otherwise.
 *
 * NaN and negative values give 0, and a value that's too large gives
 * [UByte.MAX_VALUE], much like `Double.toUInt()`. If you'd rather get an
 * exception, use [toUByteOrThrow].
 */
@Ieee754("5.4.1", "5.8", operations = ["convertToInteger", "convertToIntegerExact"])
fun Decimal128.toUByte(
    mode: RoundingMode? = null,
    signalInexact: Boolean = true,
    ctx: Decimal128Context = TO_INTEGER_CTX,
    status: Decimal128Status? = null,
): UByte = withTraps(ctx, status) { signals ->
    roundToUnsignedInt(mode ?: ctx.roundingMode, signalInexact, signals,
        UByte.MAX_VALUE.toULong()) { it.toUByte() }
}

/**
 * Round to a [Short], toward zero unless [mode] or [ctx] says otherwise.
 *
 * NaN gives 0, and a value that doesn't fit gives [Short.MIN_VALUE] or
 * [Short.MAX_VALUE], much like `Double.toInt()`. If you'd rather get an
 * exception, use [toShortOrThrow].
 */
@Ieee754("5.4.1", "5.8", operations = ["convertToInteger", "convertToIntegerExact"])
fun Decimal128.toShort(
    mode: RoundingMode? = null,
    signalInexact: Boolean = true,
    ctx: Decimal128Context = TO_INTEGER_CTX,
    status: Decimal128Status? = null,
): Short = withTraps(ctx, status) { signals ->
    roundToSignedInt(mode ?: ctx.roundingMode, signalInexact, signals,
        Short.MIN_VALUE.toLong(), Short.MAX_VALUE.toLong()) { it.toShort() }
}

/**
 * Round to a [UShort], toward zero unless [mode] or [ctx] says otherwise.
 *
 * NaN and negative values give 0, and a value that's too large gives
 * [UShort.MAX_VALUE], much like `Double.toUInt()`. If you'd rather get an
 * exception, use [toUShortOrThrow].
 */
@Ieee754("5.4.1", "5.8", operations = ["convertToInteger", "convertToIntegerExact"])
fun Decimal128.toUShort(
    mode: RoundingMode? = null,
    signalInexact: Boolean = true,
    ctx: Decimal128Context = TO_INTEGER_CTX,
    status: Decimal128Status? = null,
): UShort = withTraps(ctx, status) { signals ->
    roundToUnsignedInt(mode ?: ctx.roundingMode, signalInexact, signals,
        UShort.MAX_VALUE.toULong()) { it.toUShort() }
}

/**
 * Round to an [Int], toward zero unless [mode] or [ctx] says otherwise.
 *
 * NaN gives 0, and a value that doesn't fit gives [Int.MIN_VALUE] or
 * [Int.MAX_VALUE], much like `Double.toInt()`. If you'd rather get an
 * exception, use [toIntOrThrow].
 */
@Ieee754("5.4.1", "5.8", operations = ["convertToInteger", "convertToIntegerExact"])
fun Decimal128.toInt(
    mode: RoundingMode? = null,
    signalInexact: Boolean = true,
    ctx: Decimal128Context = TO_INTEGER_CTX,
    status: Decimal128Status? = null,
): Int = withTraps(ctx, status) { signals ->
    roundToSignedInt(mode ?: ctx.roundingMode, signalInexact, signals,
        Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()) { it.toInt() }
}

/**
 * Round to a [UInt], toward zero unless [mode] or [ctx] says otherwise.
 *
 * NaN and negative values give 0, and a value that's too large gives
 * [UInt.MAX_VALUE], much like `Double.toUInt()`. If you'd rather get an
 * exception, use [toUIntOrThrow].
 */
@Ieee754("5.4.1", "5.8", operations = ["convertToInteger", "convertToIntegerExact"])
fun Decimal128.toUInt(
    mode: RoundingMode? = null,
    signalInexact: Boolean = true,
    ctx: Decimal128Context = TO_INTEGER_CTX,
    status: Decimal128Status? = null,
): UInt = withTraps(ctx, status) { signals ->
    roundToUnsignedInt(mode ?: ctx.roundingMode, signalInexact, signals,
        UInt.MAX_VALUE.toULong()) { it.toUInt() }
}

/**
 * Round to a [Long], toward zero unless [mode] or [ctx] says otherwise.
 *
 * NaN gives 0, and a value that doesn't fit gives [Long.MIN_VALUE] or
 * [Long.MAX_VALUE], much like `Double.toLong()`. If you'd rather get an
 * exception, use [toLongOrThrow].
 */
@Ieee754("5.4.1", "5.8", operations = ["convertToInteger", "convertToIntegerExact"])
fun Decimal128.toLong(
    mode: RoundingMode? = null,
    signalInexact: Boolean = true,
    ctx: Decimal128Context = TO_INTEGER_CTX,
    status: Decimal128Status? = null,
): Long = withTraps(ctx, status) { signals ->
    roundToSignedInt(mode ?: ctx.roundingMode, signalInexact, signals,
        Long.MIN_VALUE, Long.MAX_VALUE) { it }
}

/**
 * Round to a [ULong], toward zero unless [mode] or [ctx] says otherwise.
 *
 * NaN and negative values give 0, and a value that's too large gives
 * [ULong.MAX_VALUE], much like `Double.toULong()`. If you'd rather get an
 * exception, use [toULongOrThrow].
 */
@Ieee754("5.4.1", "5.8", operations = ["convertToInteger", "convertToIntegerExact"])
fun Decimal128.toULong(
    mode: RoundingMode? = null,
    signalInexact: Boolean = true,
    ctx: Decimal128Context = TO_INTEGER_CTX,
    status: Decimal128Status? = null,
): ULong = withTraps(ctx, status) { signals ->
    roundToUnsignedInt(mode ?: ctx.roundingMode, signalInexact, signals,
        ULong.MAX_VALUE) { it }
}

private inline fun <T> Decimal128.roundToSignedInt(
    mode: RoundingMode,
    signalInexact: Boolean,
    status: Decimal128Status?,
    minValue: Long,
    maxValue: Long,
    convert: (Long) -> T,
): T {
    if (isNaN) {
        raise(status, Signal.INVALID_OPERATION)
        return convert(0L)
    }
    if (isInfinite) {
        raise(status, Signal.INVALID_OPERATION)
        return convert(if (isNegative) minValue else maxValue)
    }

    // We round into a temporary status first, so that we can drop INEXACT if
    // we need to.
    val tempStatus = Decimal128Status()
    val rounded = roundToIntegralExactImpl(this, mode, tempStatus)

    var value = rounded.internalCoefficient
    val exp = rounded.exponent
    if (exp > 0 && !value.isZero) {
        // With more than 38 digits the value might not fit in a UInt128, and
        // multiplyByPow10Safe wraps mod 2^128. So we stop here. Such a value
        // is far too large for the result anyway.
        if (value.decimalDigits() + exp > UInt128.MAX_DIGITS) {
            raise(status, Signal.INVALID_OPERATION)
            return convert(if (rounded.isNegative) minValue else maxValue)
        }
        value = value.multiplyByPow10Safe(exp)
    }

    if (value.high != 0uL) {
        raise(status, Signal.INVALID_OPERATION)
        return convert(if (rounded.isNegative) minValue else maxValue)
    }

    // Check the magnitude against the min- and max-values.
    val magnitudeLimit = if (rounded.isNegative) (-minValue).toULong() else maxValue.toULong()
    if (value.low > magnitudeLimit) {
        raise(status, Signal.INVALID_OPERATION)
        return convert(if (rounded.isNegative) minValue else maxValue)
    }

    val longVal = if (rounded.isNegative) {
        if (value.low == (-minValue).toULong()) minValue
        else -(value.low.toLong())
    } else {
        value.low.toLong()
    }

    if (signalInexact && tempStatus.isRaised(Signal.INEXACT)) raise(status, Signal.INEXACT)
    return convert(longVal)
}

private inline fun <T> Decimal128.roundToUnsignedInt(
    mode: RoundingMode, signalInexact: Boolean,
    status: Decimal128Status?,
    maxValue: ULong,
    convert: (ULong) -> T,
): T {
    if (isNaN) {
        raise(status, Signal.INVALID_OPERATION)
        return convert(0uL)
    }
    if (isInfinite) {
        raise(status, Signal.INVALID_OPERATION)
        return convert(if (isNegative) 0uL else maxValue)
    }

    // We round into a temporary status first, so that we can drop INEXACT if
    // we need to.
    val tempStatus = Decimal128Status()
    val rounded = roundToIntegralExactImpl(this, mode, tempStatus)

    if (rounded.isNegative && !rounded.coefficientIsZero) {
        raise(status, Signal.INVALID_OPERATION)
        return convert(0uL)
    }

    var value = rounded.internalCoefficient
    val exp = rounded.exponent
    if (exp > 0 && !value.isZero) {
        // With more than 38 digits the value might not fit in a UInt128, and
        // multiplyByPow10Safe wraps mod 2^128. So we stop here. Such a value
        // is far too large for the result anyway.
        if (value.decimalDigits() + exp > UInt128.MAX_DIGITS) {
            raise(status, Signal.INVALID_OPERATION)
            return convert(maxValue)
        }
        value = value.multiplyByPow10Safe(exp)
    }

    if (value.high != 0uL || value.low > maxValue) {
        raise(status, Signal.INVALID_OPERATION)
        return convert(maxValue)
    }

    if (signalInexact && tempStatus.isRaised(Signal.INEXACT)) raise(status, Signal.INEXACT)
    return convert(value.low)
}

private val EXACT_CTX = Decimal128Context(traps = setOf(Signal.INVALID_OPERATION, Signal.INEXACT))

/**
 * Convert to [Byte] exactly.
 *
 * Throws if the value is not an integer or doesn't fit.
 */
@Extension
fun Decimal128.toByteOrThrow(): Byte = toByte(mode = RoundingMode.TOWARD_ZERO, ctx = EXACT_CTX)

/**
 * Convert to [UByte] exactly.
 *
 * Throws if the value is not an integer or doesn't fit.
 */
@Extension
fun Decimal128.toUByteOrThrow(): UByte = toUByte(mode = RoundingMode.TOWARD_ZERO, ctx = EXACT_CTX)

/**
 * Convert to [Short] exactly.
 *
 * Throws if the value is not an integer or doesn't fit.
 */
@Extension
fun Decimal128.toShortOrThrow(): Short = toShort(mode = RoundingMode.TOWARD_ZERO, ctx = EXACT_CTX)

/**
 * Convert to [UShort] exactly.
 *
 * Throws if the value is not an integer or doesn't fit.
 */
@Extension
fun Decimal128.toUShortOrThrow(): UShort = toUShort(mode = RoundingMode.TOWARD_ZERO, ctx = EXACT_CTX)

/**
 * Convert to [Int] exactly.
 *
 * Throws if the value is not an integer or doesn't fit.
 */
@Extension
fun Decimal128.toIntOrThrow(): Int = toInt(mode = RoundingMode.TOWARD_ZERO, ctx = EXACT_CTX)

/**
 * Convert to [UInt] exactly.
 *
 * Throws if the value is not an integer or doesn't fit.
 */
@Extension
fun Decimal128.toUIntOrThrow(): UInt = toUInt(mode = RoundingMode.TOWARD_ZERO, ctx = EXACT_CTX)

/**
 * Convert to [Long] exactly.
 *
 * Throws if the value is not an integer or doesn't fit.
 */
@Extension
fun Decimal128.toLongOrThrow(): Long = toLong(mode = RoundingMode.TOWARD_ZERO, ctx = EXACT_CTX)

/**
 * Convert to [ULong] exactly.
 *
 * Throws if the value is not an integer or doesn't fit.
 */
@Extension
fun Decimal128.toULongOrThrow(): ULong = toULong(mode = RoundingMode.TOWARD_ZERO, ctx = EXACT_CTX)

/**
 * Convert to [Double], rounding in the direction the context asks for.
 */
@Ieee754("5.4.2", operations = ["convertFormat"])
fun Decimal128.toDouble(
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Double =
    withTraps(ctx, status) { signals -> toDoubleImpl(ctx.roundingMode, signals) }

private fun Decimal128.toDoubleImpl(
    mode: RoundingMode,
    status: Decimal128Status?,
): Double {
    if (isNaN) {
        if (isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
        val signBit = if (isNegative) (1L shl 63) else 0L
        val quietBit = 1L shl 51
        val c = internalCoefficient
        val payload = ((c.high shl (64 - DOUBLE_PAYLOAD_SHIFT)) or (c.low shr DOUBLE_PAYLOAD_SHIFT)).toLong()
        return Double.fromBits(signBit or 0x7FF0000000000000L or quietBit or payload)
    }
    if (isPositiveInfinity) return Double.POSITIVE_INFINITY
    if (isNegativeInfinity) return Double.NEGATIVE_INFINITY
    if (isZero) return if (isNegative) -0.0 else 0.0

    val (d, signals) = decimalToDouble(isNegative, internalCoefficient, exponent, mode)
    raiseAll(status, signals)
    return d
}

/**
 * Convert to [Float], rounding in the direction the context asks for.
 */
@Ieee754("5.4.2", operations = ["convertFormat"])
fun Decimal128.toFloat(
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Float =
    withTraps(ctx, status) { signals -> toFloatImpl(ctx.roundingMode, signals) }

private fun Decimal128.toFloatImpl(
    mode: RoundingMode,
    status: Decimal128Status?,
): Float {
    if (isNaN) {
        if (isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
        val signBit = if (isNegative) (1 shl 31) else 0
        val quietBit = 1 shl 22
        val payload = (internalCoefficient.high shr (FLOAT_PAYLOAD_SHIFT - 64)).toInt()
        return Float.fromBits(signBit or 0x7F800000 or quietBit or payload)
    }
    if (isPositiveInfinity) return Float.POSITIVE_INFINITY
    if (isNegativeInfinity) return Float.NEGATIVE_INFINITY
    if (isZero) return if (isNegative) -0.0f else 0.0f

    val (f, signals) = decimalToFloat(isNegative, internalCoefficient, exponent, mode)
    raiseAll(status, signals)
    return f
}

// log2(5), times 1000 so that we can stay in integers. This way
// exp * LOG2_5_MILLI / 1000 is roughly the number of bits in 5^exp.
private const val LOG2_5_MILLI = 2322

/**
 * The value as `mantissa * 2^binExp`.
 *
 * A mantissa of 0 means the value lies below even the smallest subnormal, and
 * [overflowed] means it is far too large.
 */
private class BinaryScale(val mantissa: ULong, val binExp: Int, val overflowed: Boolean)

/**
 * Scale a decimal `coeff * 10^exp` into a binary mantissa and exponent.
 *
 * The trick is that 10^exp = 5^exp * 2^exp. 2^exp costs nothing in binary, so
 * we only need to do some work for 5^exp.
 *
 * At the end we cut the result down to [targetBits] bits. If anything nonzero
 * falls off, we set the lowest bit, so that the rounding later on still knows
 * the value was a little larger. That bit is the sticky bit.
 */
private fun scaleDecimalToBinary(
    coeff: UInt128, exp: Int, targetBits: Int, overflowBitBudget: Int,
): BinaryScale {
    if (exp >= 0) {
        // If the value is clearly too large, we stop here. That also keeps the
        // product small enough for the buffer below.
        val pow5bits = (exp.toLong() * LOG2_5_MILLI / 1000).toInt()
        if (pow5bits + coeff.bitLength() > overflowBitBudget) {
            return BinaryScale(0uL, 0, true)
        }

        val words = ULongArray(overflowBitBudget / 64 + 4)
        words[0] = coeff.low
        words[1] = coeff.high
        var len = if (coeff.high != 0uL) 2 else 1
        var pow5rem = exp
        while (pow5rem > 0) {
            val step = minOf(pow5rem, 27)
            len = mulSmallInPlace(words, len, POW5_SMALL[step])
            pow5rem -= step
        }

        // Keep the top targetBits and fold everything below into a sticky LSB.
        val totalBits = bignumBitLength(words, len)
        return if (totalBits > targetBits) {
            val shiftAmt = totalBits - targetBits
            var mantissa = bignumTopBits(words, shiftAmt, targetBits)
            if (bignumAnyBitBelow(words, shiftAmt)) mantissa = mantissa or 1uL
            BinaryScale(mantissa, exp + shiftAmt, false)
        } else {
            BinaryScale(words[0] shl (targetBits - totalBits), exp - (targetBits - totalBits), false)
        }
    }

    // Negative exp. Instead of multiplying by 5^exp, we divide by 5^-exp. The
    // factor 2^exp gets folded into the binary exponent, just like above.
    val negExp = -exp

    // A value below 2^-overflowBitBudget is less than half the smallest
    // subnormal. So it rounds to zero (or to that subnormal in a directed
    // mode), and thus we stop here. That also keeps 5^negExp small enough for
    // the buffers below. 3321/1000 is a little below log2(10), so we never
    // stop on a larger value.
    if (negExp.toLong() * 3321L / 1000L - coeff.bitLength() > overflowBitBudget) {
        return BinaryScale(0uL, exp, false)
    }

    val cap = overflowBitBudget / 64 + 6
    val dWords = ULongArray(cap)
    dWords[0] = 1uL
    var dLen = 1
    var pow5rem = negExp
    while (pow5rem > 0) {
        val step = minOf(pow5rem, 27)
        dLen = mulSmallInPlace(dWords, dLen, POW5_SMALL[step])
        pow5rem -= step
    }
    val dBits = bignumBitLength(dWords, dLen)

    // Shift coeff up so the quotient carries targetBits plus a few guard bits.
    val shiftK = dBits + targetBits + 3
    val nWords = ULongArray(cap)
    val wordShift = shiftK ushr 6
    val bitShift = shiftK and 63
    if (bitShift == 0) {
        nWords[wordShift] = coeff.low
        nWords[wordShift + 1] = coeff.high
    } else {
        nWords[wordShift] = coeff.low shl bitShift
        nWords[wordShift + 1] = (coeff.high shl bitShift) or (coeff.low shr (64 - bitShift))
        nWords[wordShift + 2] = coeff.high shr (64 - bitShift)
    }

    val remainderNonzero = bignumDivideByPow5(nWords, negExp)
    var m = UInt256(nWords[3], nWords[2], nWords[1], nWords[0])
    if (remainderNonzero) m = m or UInt256.ONE

    // Normalize m down to exactly targetBits, we keep a sticky bit for anything
    // shifted off the bottom.
    val shiftAmt = m.bitLength() - targetBits
    val mask = shlUInt256(UInt256.ONE, shiftAmt) - UInt256.ONE
    val lost = (m and mask) != UInt256.ZERO
    m = shrUInt256(m, shiftAmt)
    if (lost) m = m or UInt256.ONE

    return BinaryScale(m.w0, exp - shiftK + shiftAmt, false)
}

/**
 * Multiply the number in [words] by [factor], in place.
 *
 * The number is stored in the lowest [len] words (ULongs). The product might
 * need one more word, so the [words] array must have room for this extra word
 * at index [len]. The function returns the new length.
 */
private fun mulSmallInPlace(words: ULongArray, len: Int, factor: ULong): Int {
    var carry = 0uL
    for (i in 0 until len) {
        val lo = words[i] * factor
        val hi = mulHigh64(words[i], factor)
        val sum = lo + carry
        carry = hi + if (sum < lo) 1uL else 0uL
        words[i] = sum
    }
    if (carry != 0uL) {
        words[len] = carry
        return len + 1
    }
    return len
}

/** Count the bits of the number in the first [len] words of [words]. */
private fun bignumBitLength(words: ULongArray, len: Int): Int {
    var top = len - 1
    while (top >= 0 && words[top] == 0uL) top--
    if (top < 0) return 0
    return top * 64 + (64 - words[top].countLeadingZeroBits())
}

/**
 * Return [targetBits] bits of the number in [words], starting at bit [shiftAmt].
 *
 * Those bits can lie across two words, and we glue them together into one
 * ULong. That only works for [targetBits] below 64 (for Double we use 55).
 */
private fun bignumTopBits(words: ULongArray, shiftAmt: Int, targetBits: Int): ULong {
    val wordIdx = shiftAmt ushr 6
    val bitOff = shiftAmt and 63
    var result = words[wordIdx] shr bitOff
    if (bitOff != 0) result = result or (words[wordIdx + 1] shl (64 - bitOff))
    return result and ((1uL shl targetBits) - 1uL)
}

/** `true` if any of the lowest [bits] bits of the number in [words] is set. */
private fun bignumAnyBitBelow(words: ULongArray, bits: Int): Boolean {
    val fullWords = bits ushr 6
    for (i in 0 until fullWords) if (words[i] != 0uL) return true
    val bitOff = bits and 63
    if (bitOff != 0) {
        val mask = (1uL shl bitOff) - 1uL
        if ((words[fullWords] and mask) != 0uL) return true
    }
    return false
}

/**
 * Divide the number in [n] by 5^[k], in place, rounded down. Return `true` if
 * something was left over.
 */
private fun bignumDivideByPow5(n: ULongArray, k: Int): Boolean {
    // We divide by 5^13 at a time, because that is the largest power of five
    // that fits in 32 bits, and then each word takes two native divisions.
    // Dividing step by step gives the same quotient as dividing at once, and
    // the whole division leaves a remainder exactly when one of the steps does.
    var leftOver = false
    var rest = k
    var top = n.indexOfLast { it != 0uL }
    while (rest > 0 && top >= 0) {
        val step = minOf(rest, 13)
        var rem = 0uL
        for (i in top downTo 0) {
            val (q, r) = divRem128by64Full(rem, n[i], POW5_SMALL[step])
            n[i] = q
            rem = r
        }
        if (rem != 0uL) leftOver = true
        if (n[top] == 0uL) top--
        rest -= step
    }
    return leftOver
}

/** Decide whether the kept bits round up by one, away from zero. */
private fun roundsAwayFromZero(
    mode: RoundingMode,
    negative: Boolean,
    roundBit: Int,
    sticky: Boolean,
    lsbOdd: Boolean,
): Boolean {
    if (roundBit == 0 && !sticky) return false
    return when (mode) {
        RoundingMode.HALF_EVEN -> roundBit == 1 && (sticky || lsbOdd)
        RoundingMode.HALF_AWAY -> roundBit == 1
        RoundingMode.TOWARD_ZERO -> false
        RoundingMode.TOWARD_POSITIVE -> !negative
        RoundingMode.TOWARD_NEGATIVE -> negative
    }
}

private fun doubleOverflow(negative: Boolean, mode: RoundingMode): Double = when (mode) {
    RoundingMode.TOWARD_ZERO -> if (negative) -Double.MAX_VALUE else Double.MAX_VALUE
    RoundingMode.TOWARD_POSITIVE -> if (negative) -Double.MAX_VALUE else Double.POSITIVE_INFINITY
    RoundingMode.TOWARD_NEGATIVE -> if (negative) Double.NEGATIVE_INFINITY else Double.MAX_VALUE
    else -> if (negative) Double.NEGATIVE_INFINITY else Double.POSITIVE_INFINITY
}

private fun floatOverflow(negative: Boolean, mode: RoundingMode): Float = when (mode) {
    RoundingMode.TOWARD_ZERO -> if (negative) -Float.MAX_VALUE else Float.MAX_VALUE
    RoundingMode.TOWARD_POSITIVE -> if (negative) -Float.MAX_VALUE else Float.POSITIVE_INFINITY
    RoundingMode.TOWARD_NEGATIVE -> if (negative) Float.NEGATIVE_INFINITY else Float.MAX_VALUE
    else -> if (negative) Float.NEGATIVE_INFINITY else Float.POSITIVE_INFINITY
}

/**
 * Return the Double that a value less than half the smallest subnormal rounds to.
 *
 * This is zero, unless the rounding mode rounds this value away from zero.
 * Then it's the smallest subnormal.
 */
private fun flushDouble(negative: Boolean, mode: RoundingMode): Double {
    val signBit = if (negative) 1L shl 63 else 0L
    val up = roundsAwayFromZero(mode, negative, roundBit = 0, sticky = true, lsbOdd = false)
    return Double.fromBits(if (up) signBit or 1L else signBit)
}

/**
 * Return the Float that a value less than half the smallest subnormal rounds to.
 *
 * This is zero, unless the rounding mode rounds this value away from zero.
 * Then it's the smallest subnormal.
 */
private fun flushFloat(negative: Boolean, mode: RoundingMode): Float {
    val signBit = if (negative) 1 shl 31 else 0
    val up = roundsAwayFromZero(mode, negative, roundBit = 0, sticky = true, lsbOdd = false)
    return Float.fromBits(if (up) signBit or 1 else signBit)
}

private val OVERFLOWED = Signal.OVERFLOW or Signal.INEXACT
private val UNDERFLOWED = Signal.UNDERFLOW or Signal.INEXACT

/**
 * Convert a decimal value to a correctly rounded IEEE 754 binary64 using
 * integer arithmetic only, so the result is identical on every platform.
 *
 * Returns the value and the signals it raises.
 */
private fun decimalToDouble(
    negative: Boolean, coeff: UInt128, exp: Int, mode: RoundingMode,
): Pair<Double, Int> {
    if (coeff.isZero) return Pair(if (negative) -0.0 else 0.0, 0)

    val signBit = if (negative) 1L shl 63 else 0L

    // 53 mantissa bits + 1 round bit + 1 sticky bit = 55 bits.
    val scale = scaleDecimalToBinary(coeff, exp, targetBits = 55, overflowBitBudget = 1024 + 53)
    if (scale.overflowed) return Pair(doubleOverflow(negative, mode), OVERFLOWED)
    if (scale.mantissa == 0uL) return Pair(flushDouble(negative, mode), UNDERFLOWED)

    // Bit layout of mLong: [54] implicit | [53..2] stored | [1] round | [0] sticky.
    val mLong = scale.mantissa

    // Bit 54 represents 2^(binExp+54), so that's the IEEE exponent.
    val ieee754Exp = scale.binExp + 54

    if (ieee754Exp > 1023) {
        return Pair(doubleOverflow(negative, mode), OVERFLOWED)
    }

    if (ieee754Exp >= -1022) {
        // Normal range.
        var mantissa = ((mLong shr 2) and ((1uL shl 52) - 1uL)).toLong()
        val roundBit = ((mLong shr 1) and 1uL).toInt()
        val sticky = (mLong and 1uL) != 0uL
        // Inexact whenever any bit below the mantissa was nonzero.
        val signals = if (roundBit == 1 || sticky) Signal.INEXACT.bit else 0
        val biasedExp = (ieee754Exp + 1023).toLong()

        if (roundsAwayFromZero(mode, negative, roundBit, sticky, (mantissa and 1L) == 1L)) {
            mantissa++
            if (mantissa == 1L shl 52) {
                val newBiased = biasedExp + 1
                if (newBiased >= 0x7FFL) {
                    return Pair(doubleOverflow(negative, mode), OVERFLOWED)
                }
                return Pair(Double.fromBits(signBit or (newBiased shl 52)), signals)
            }
        }
        return Pair(Double.fromBits(signBit or (biasedExp shl 52) or mantissa), signals)
    } else {
        // Subnormal range. Shift the mantissa right to fit.
        val subnormalShift = -1022 - ieee754Exp
        if (subnormalShift >= 55) {
            return Pair(flushDouble(negative, mode), UNDERFLOWED)
        }

        // Shift right by subnormalShift, preserving round and sticky.
        val totalShift = subnormalShift + 2
        val stickyMask = (1uL shl (totalShift - 1)) - 1uL
        val sticky = (mLong and stickyMask) != 0uL
        val roundBit = ((mLong shr (totalShift - 1)) and 1uL).toInt()
        var mantissa = (mLong shr totalShift).toLong()
        // The value lies below the smallest normal double, so an inexact result
        // underflows. That holds even when the rounding lifts it up to that
        // normal, because we look at the value before rounding.
        val signals = if (roundBit == 1 || sticky) UNDERFLOWED else 0

        // If the mantissa rounds up to 2^52, that bit lands in the exponent
        // field, and so we get the smallest normal double.
        if (roundsAwayFromZero(mode, negative, roundBit, sticky, (mantissa and 1L) == 1L)) mantissa++
        return Pair(Double.fromBits(signBit or mantissa), signals)
    }
}

/**
 * Convert a decimal value to a correctly rounded IEEE 754 binary32 using
 * integer arithmetic only, so the result is identical on every platform.
 *
 * Returns the value and the signals it raises.
 */
private fun decimalToFloat(
    negative: Boolean, coeff: UInt128, exp: Int, mode: RoundingMode,
): Pair<Float, Int> {
    // Same as decimalToDouble but for binary32: 24-bit mantissa, exponent
    // range -126..127, 26 target bits (24 + round + sticky).
    if (coeff.isZero) return Pair(if (negative) -0.0f else 0.0f, 0)
    val signBit = if (negative) 1 shl 31 else 0

    val scale = scaleDecimalToBinary(coeff, exp, targetBits = 26, overflowBitBudget = 128 + 24)
    if (scale.overflowed) return Pair(floatOverflow(negative, mode), OVERFLOWED)
    if (scale.mantissa == 0uL) return Pair(flushFloat(negative, mode), UNDERFLOWED)

    val mInt = scale.mantissa.toInt()
    val ieee754Exp = scale.binExp + 25 // bit 25 of mInt represents 2^(binExp+25)

    if (ieee754Exp > 127) {
        return Pair(floatOverflow(negative, mode), OVERFLOWED)
    }

    if (ieee754Exp >= -126) {
        var mantissa = (mInt ushr 2) and ((1 shl 23) - 1)
        val roundBit = (mInt ushr 1) and 1
        val sticky = (mInt and 1) != 0
        // Inexact whenever any bit below the mantissa was nonzero.
        val signals = if (roundBit == 1 || sticky) Signal.INEXACT.bit else 0
        val biasedExp = ieee754Exp + 127

        if (roundsAwayFromZero(mode, negative, roundBit, sticky, (mantissa and 1) == 1)) {
            mantissa++
            if (mantissa == 1 shl 23) {
                val newBiased = biasedExp + 1
                if (newBiased >= 0xFF) return Pair(floatOverflow(negative, mode), OVERFLOWED)
                return Pair(Float.fromBits(signBit or (newBiased shl 23)), signals)
            }
        }
        return Pair(Float.fromBits(signBit or (biasedExp shl 23) or mantissa), signals)
    } else {
        val subnormalShift = -126 - ieee754Exp
        if (subnormalShift >= 26) return Pair(flushFloat(negative, mode), UNDERFLOWED)

        val totalShift = subnormalShift + 2
        val stickyMask = (1 shl (totalShift - 1)) - 1
        val sticky = (mInt and stickyMask) != 0
        val roundBit = (mInt ushr (totalShift - 1)) and 1
        var mantissa = mInt ushr totalShift
        val signals = if (roundBit == 1 || sticky) UNDERFLOWED else 0

        if (roundsAwayFromZero(mode, negative, roundBit, sticky, (mantissa and 1) == 1)) mantissa++
        return Pair(Float.fromBits(signBit or mantissa), signals)
    }
}

// 5^i for i in [0..27]. 5^27 is about 7.45E18, fits in a ULong.
private val POW5_SMALL = ULongArray(28).also { arr ->
    arr[0] = 1uL
    for (i in 1..27) arr[i] = arr[i - 1] * 5uL
}

// A NaN payload moves between binary and decimal the way Intel's library does
// it: the decimal payload is the binary one times 2^59 for a Double, and times
// 2^88 for a Float. So a binary payload survives the round trip, as long as
// the decimal one stays below 10^33.
private const val DOUBLE_PAYLOAD_SHIFT = 59
private const val FLOAT_PAYLOAD_SHIFT = 88

/**
 * Return the quiet NaN for a binary NaN with the given sign and payload. A
 * payload of 10^33 or more doesn't fit in a decimal NaN, so it becomes 0.
 */
private fun nanFromBinary(
    negative: Boolean,
    signaling: Boolean,
    payload: UInt128,
    status: Decimal128Status?,
): Decimal128 {
    if (signaling) raise(status, Signal.INVALID_OPERATION)
    val fits = payload < UInt128.POWERS_OF_TEN[33]
    return Decimal128(Decimal128.Kind.QNAN, negative, 0, if (fits) payload else UInt128.ZERO)
}

/** Create a [Decimal128] from a [Float][f]. */
internal fun fromFloatImpl(
    f: Float,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // We read a NaN from the Float's own bits, because widening it to a Double
    // can turn a signaling NaN into a quiet one.
    if (f.isNaN()) {
        val bits = f.toRawBits()
        val payload = (bits and ((1 shl 22) - 1)).toULong()
        val signaling = (bits and (1 shl 22)) == 0
        return nanFromBinary(bits < 0, signaling, UInt128(payload shl (FLOAT_PAYLOAD_SHIFT - 64), 0uL), status)
    }
    return fromDoubleImpl(f.toDouble(), mode, status)
}

/** Create a [Decimal128] from a [Double][d]. */
internal fun fromDoubleImpl(
    d: Double,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (d.isNaN()) {
        val bits = d.toRawBits()
        val payload = (bits and ((1L shl 51) - 1)).toULong()
        val signaling = (bits and (1L shl 51)) == 0L
        val coefficient = UInt128(payload shr (64 - DOUBLE_PAYLOAD_SHIFT), payload shl DOUBLE_PAYLOAD_SHIFT)
        return nanFromBinary(bits < 0, signaling, coefficient, status)
    }
    if (d == Double.POSITIVE_INFINITY) return Decimal128.POSITIVE_INFINITY
    if (d == Double.NEGATIVE_INFINITY) return Decimal128.NEGATIVE_INFINITY

    val bits = d.toBits()
    val sign = (bits ushr 63) != 0L
    val rawExp = ((bits ushr 52) and 0x7FFL).toInt()
    val rawMantissa = bits and 0x000F_FFFF_FFFF_FFFFL

    if (rawExp == 0 && rawMantissa == 0L) {
        return if (sign) Decimal128.NEGATIVE_ZERO else Decimal128.ZERO
    }

    val mantissa: Long
    val binaryExp: Int
    if (rawExp == 0) {
        mantissa = rawMantissa
        binaryExp = 1 - 1023 - 52
    } else {
        mantissa = rawMantissa or (1L shl 52)
        binaryExp = rawExp - 1023 - 52
    }

    val tz = mantissa.countTrailingZeroBits()
    val stripped = mantissa ushr tz
    val adjExp = binaryExp + tz

    return if (adjExp >= 0) {
        fromDoublePositiveExp(sign, stripped.toULong(), adjExp, mode, status)
    } else {
        fromDoubleNegativeExp(sign, stripped.toULong(), -adjExp, mode, status)
    }
}

/**
 * How wide we let the working coefficient grow before trimming low digits.
 */
private const val MAX_WORKING_BITS = 256

/**
 * Convert mantissa * 2^exp to decimal when exp >= 0.
 *
 * The value is a whole number, but it can have about 300 digits. So we shift
 * left in big steps, but each time the value gets too wide we drop its lowest
 * 19 digits.
 */
private fun fromDoublePositiveExp(
    sign: Boolean,
    mantissa: ULong,
    exp: Int,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    var value = UInt256(0uL, 0uL, 0uL, mantissa)
    var decExp = 0
    var dropped = false
    var remaining = exp

    while (remaining > 0) {
        val step = minOf(remaining, MAX_WORKING_BITS - value.bitLength())
        value = shlUInt256(value, step)
        remaining -= step

        // 10^19 is the widest power of ten that fits a ULong
        if (remaining > 0) {
            val (q, rem) = value.divRemScalar(TEN_POW_19)
            if (rem != 0uL) dropped = true
            value = q
            decExp += 19
        }
    }

    return roundToDecimal128From256(sign, value, decExp, mode, status,
        if (dropped) JUST_ABOVE else EXACT)
}

/**
 * Convert mantissa * 2^(-absExp) to decimal.
 *
 * Dividing by 2^n is the same as multiplying by 5^n and dividing by 10^n, and
 * dividing by 10^n only changes the exponent. So we multiply by 5 in big
 * steps, and each time the value gets too wide we drop its lowest digits.
 */
private fun fromDoubleNegativeExp(
    sign: Boolean,
    mantissa: ULong,
    absExp: Int,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    var coeff = UInt256(0uL, 0uL, 0uL, mantissa)
    var decExp = -absExp
    var remaining = absExp
    var dropped = false

    while (remaining > 0) {
        val step = minOf(remaining, 27) // 5^27 fits in ULong
        val pow5 = POW5_SMALL[step]

        // Before we multiply, we make sure the product will fit. If it won't,
        // we divide by a power of 10 and move that to the exponent. We divide
        // by 10 once for every 3 bits too many.
        val excessBits = coeff.bitLength() + (64 - pow5.countLeadingZeroBits()) - MAX_WORKING_BITS
        var drop = if (excessBits > 0) (excessBits + 2) / 3 else 0
        while (drop > 0) {
            val digits = minOf(drop, 19)
            val (q, rem) = coeff.divRemScalar(UInt128.POWERS_OF_TEN[digits].low)
            if (rem != 0uL) dropped = true
            coeff = q
            decExp += digits
            drop -= digits
        }

        coeff = multiplyUInt256BySmall(coeff, pow5)
        remaining -= step
    }

    return roundToDecimal128From256(sign, coeff, decExp, mode, status,
        if (dropped) JUST_ABOVE else EXACT)
}
