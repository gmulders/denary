package io.github.gmulders.denary

import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.comparison.*
import io.github.gmulders.denary.exp.*
import io.github.gmulders.denary.log.*
import io.github.gmulders.denary.power.*
import io.github.gmulders.denary.quantize.*
import io.github.gmulders.denary.trig.*

/**
 * Receiver scope for a block of decimal128 arithmetic that shares one
 * [Decimal128Context] and one [Decimal128Status].
 *
 * Inside a `decimal { }` block, the operator overloads on this scope take the
 * place of the default ones on [Decimal128], so arithmetic automatically
 * honours the scope's rounding mode and accumulates signals into [status].
 *
 * Pass a [Decimal128Status] to [decimal] to inspect the accumulated signals
 * after the block completes.
 *
 * Two things do not follow the scope. A call with the class name, such as
 * `Decimal128.parse(s)`, uses the default context, so leave the class name
 * off and write `parse(s)`. And the operators `<`, `>` and `==` compare as
 * [Decimal128.compareTo] and [Decimal128.equals] do and never signal. For a
 * comparison by the IEEE rules use the named ones, such as
 * `x.compareSignalingLess(y)`.
 */
@Extension
class Decimal128Scope(
    val context: Decimal128Context,
    val status: Decimal128Status = Decimal128Status(),
) {
    /** Add other [Decimal128] to [this]. */
    operator fun Decimal128.plus(other: Decimal128): Decimal128 =
        add(this, other, context, status)

    /** Subtract other [Decimal128] from [this]. */
    operator fun Decimal128.minus(other: Decimal128): Decimal128 =
        subtract(this, other, context, status)

    /** Multiply [this] by other [Decimal128]. */
    operator fun Decimal128.times(other: Decimal128): Decimal128 =
        multiply(this, other, context, status)

    /** Divide [this] by other [Decimal128]. */
    operator fun Decimal128.div(other: Decimal128): Decimal128 =
        divide(this, other, context, status)

    /**
     * Divide [this] by other [Decimal128] and return the remainder.
     * The quotient is truncated, so the result has the sign of [this].
     */
    operator fun Decimal128.rem(other: Decimal128): Decimal128 =
        fmod(this, other, context, status)


    /** Add other [Int] to [this]. */
    operator fun Decimal128.plus(other: Int): Decimal128 =
        add(this, Decimal128.fromInt(other), context, status)

    /** Subtract other [Int] from [this]. */
    operator fun Decimal128.minus(other: Int): Decimal128 =
        subtract(this, Decimal128.fromInt(other), context, status)

    /** Multiply [this] by other [Int]. */
    operator fun Decimal128.times(other: Int): Decimal128 =
        multiply(this, Decimal128.fromInt(other), context, status)

    /** Divide [this] by other [Int]. */
    operator fun Decimal128.div(other: Int): Decimal128 =
        divide(this, Decimal128.fromInt(other), context, status)

    /**
     * Divide [this] by other [Int] and return the remainder.
     * The quotient is truncated, so the result has the sign of [this].
     */
    operator fun Decimal128.rem(other: Int): Decimal128 =
        fmod(this, Decimal128.fromInt(other), context, status)


    /** Add other [Decimal128] to [this]. */
    operator fun Int.plus(other: Decimal128): Decimal128 =
        add(Decimal128.fromInt(this), other, context, status)

    /** Subtract other [Decimal128] from [this]. */
    operator fun Int.minus(other: Decimal128): Decimal128 =
        subtract(Decimal128.fromInt(this), other, context, status)

    /** Multiply [this] by other [Decimal128]. */
    operator fun Int.times(other: Decimal128): Decimal128 =
        multiply(Decimal128.fromInt(this), other, context, status)

    /** Divide [this] by other [Decimal128]. */
    operator fun Int.div(other: Decimal128): Decimal128 =
        divide(Decimal128.fromInt(this), other, context, status)

    /**
     * Divide [this] by other [Decimal128] and return the remainder.
     * The quotient is truncated, so the result has the sign of [this].
     */
    operator fun Int.rem(other: Decimal128): Decimal128 =
        fmod(Decimal128.fromInt(this), other, context, status)


    /** Add other [Long] to [this]. */
    operator fun Decimal128.plus(other: Long): Decimal128 =
        add(this, Decimal128.fromLong(other), context, status)

    /** Subtract other [Long] from [this]. */
    operator fun Decimal128.minus(other: Long): Decimal128 =
        subtract(this, Decimal128.fromLong(other), context, status)

    /** Multiply [this] by other [Long]. */
    operator fun Decimal128.times(other: Long): Decimal128 =
        multiply(this, Decimal128.fromLong(other), context, status)

    /** Divide [this] by other [Long]. */
    operator fun Decimal128.div(other: Long): Decimal128 =
        divide(this, Decimal128.fromLong(other), context, status)

    /**
     * Divide [this] by other [Long] and return the remainder.
     * The quotient is truncated, so the result has the sign of [this].
     */
    operator fun Decimal128.rem(other: Long): Decimal128 =
        fmod(this, Decimal128.fromLong(other), context, status)


    /** Add other [Decimal128] to [this]. */
    operator fun Long.plus(other: Decimal128): Decimal128 =
        add(Decimal128.fromLong(this), other, context, status)

    /** Subtract other [Decimal128] from [this]. */
    operator fun Long.minus(other: Decimal128): Decimal128 =
        subtract(Decimal128.fromLong(this), other, context, status)

    /** Multiply [this] by other [Decimal128]. */
    operator fun Long.times(other: Decimal128): Decimal128 =
        multiply(Decimal128.fromLong(this), other, context, status)

    /** Divide [this] by other [Decimal128]. */
    operator fun Long.div(other: Decimal128): Decimal128 =
        divide(Decimal128.fromLong(this), other, context, status)

    /**
     * Divide [this] by other [Decimal128] and return the remainder.
     * The quotient is truncated, so the result has the sign of [this].
     */
    operator fun Long.rem(other: Decimal128): Decimal128 =
        fmod(Decimal128.fromLong(this), other, context, status)

    // Arithmetic

    /** Add [x] and [y]. */
    fun add(x: Decimal128, y: Decimal128): Decimal128 = add(x, y, context, status)

    /** Subtract [y] from [x]. */
    fun subtract(x: Decimal128, y: Decimal128): Decimal128 = subtract(x, y, context, status)

    /** Multiply [x] by [y]. */
    fun multiply(x: Decimal128, y: Decimal128): Decimal128 = multiply(x, y, context, status)

    /** Fused multiply-add: [x] * [y] + [z] with a single rounding. */
    fun fma(x: Decimal128, y: Decimal128, z: Decimal128): Decimal128 = fma(x, y, z, context, status)

    /** Divide [x] by [y]. */
    fun divide(x: Decimal128, y: Decimal128): Decimal128 = divide(x, y, context, status)

    /** Return the IEEE remainder of [x] / [y], where the quotient is rounded to the nearest integer. */
    fun remainder(x: Decimal128, y: Decimal128): Decimal128 = remainder(x, y, context, status)

    /** Return the remainder of [x] / [y] with the quotient truncated, so the result has the sign of [x]. */
    fun fmod(x: Decimal128, y: Decimal128): Decimal128 = fmod(x, y, context, status)

    // Roots

    /** Return the square root of [x]. */
    fun sqrt(x: Decimal128): Decimal128 = sqrt(x, context, status)

    /** Return the reciprocal square root of [x], 1 / sqrt(x). */
    fun rSqrt(x: Decimal128): Decimal128 = rSqrt(x, context, status)

    /** Return the cube root of [x]. */
    fun cbrt(x: Decimal128): Decimal128 = cbrt(x, context, status)

    /** Return the [n]-th root of [x]. */
    fun rootn(x: Decimal128, n: Int): Decimal128 = rootn(x, n, context, status)

    // Logarithms

    /** Return the natural logarithm of [x]. */
    fun ln(x: Decimal128): Decimal128 = ln(x, context, status)

    /** Return the base-10 logarithm of [x]. */
    fun log10(x: Decimal128): Decimal128 = log10(x, context, status)

    /** Return the base-2 logarithm of [x]. */
    fun log2(x: Decimal128): Decimal128 = log2(x, context, status)

    /** Return ln(1 + [x]). */
    fun logp1(x: Decimal128): Decimal128 = logp1(x, context, status)

    /** Return the base-2 logarithm of 1 + [x]. */
    fun log2p1(x: Decimal128): Decimal128 = log2p1(x, context, status)

    /** Return the base-10 logarithm of 1 + [x]. */
    fun log10p1(x: Decimal128): Decimal128 = log10p1(x, context, status)

    // Exponentials

    /** Return e raised to the power [x]. */
    fun exp(x: Decimal128): Decimal128 = exp(x, context, status)

    /** Return e^[x] - 1. */
    fun expm1(x: Decimal128): Decimal128 = expm1(x, context, status)

    /** Return 2^[x] - 1. */
    fun exp2m1(x: Decimal128): Decimal128 = exp2m1(x, context, status)

    /** Return 10^[x] - 1. */
    fun exp10m1(x: Decimal128): Decimal128 = exp10m1(x, context, status)

    /** Return 10^[x]. */
    fun exp10(x: Decimal128): Decimal128 = exp10(x, context, status)

    /** Return 2^[x]. */
    fun exp2(x: Decimal128): Decimal128 = exp2(x, context, status)

    /** Return (1 + [x])^[n]. */
    fun compound(x: Decimal128, n: Int): Decimal128 = compound(x, n, context, status)

    // Power

    /** Raise [x] to the power [y] (IEEE `pow`). */
    fun pow(x: Decimal128, y: Decimal128): Decimal128 = pow(x, y, context, status)

    /** Return [x] raised to the power [y] as `exp(y * ln(x))`, so a negative [x] gives NaN. */
    fun powr(x: Decimal128, y: Decimal128): Decimal128 = powr(x, y, context, status)

    /** Raise [x] to the integer power [n]. */
    fun pown(x: Decimal128, n: Int): Decimal128 = pown(x, n, context, status)

    // Trigonometric

    /** Return the sine of [x] (radians). */
    fun sin(x: Decimal128): Decimal128 = sin(x, context, status)

    /** Return the cosine of [x] (radians). */
    fun cos(x: Decimal128): Decimal128 = cos(x, context, status)

    /** Return the tangent of [x] (radians). */
    fun tan(x: Decimal128): Decimal128 = tan(x, context, status)

    /** Return the arc sine of [x]. */
    fun asin(x: Decimal128): Decimal128 = asin(x, context, status)

    /** Return the arc cosine of [x]. */
    fun acos(x: Decimal128): Decimal128 = acos(x, context, status)

    /** Return the arc tangent of [x]. */
    fun atan(x: Decimal128): Decimal128 = atan(x, context, status)

    /** Return the arc tangent of [y]/[x]. */
    fun atan2(y: Decimal128, x: Decimal128): Decimal128 = atan2(y, x, context, status)

    /** Return the hyperbolic sine of [x]. */
    fun sinh(x: Decimal128): Decimal128 = sinh(x, context, status)

    /** Return the hyperbolic cosine of [x]. */
    fun cosh(x: Decimal128): Decimal128 = cosh(x, context, status)

    /** Return the hyperbolic tangent of [x]. */
    fun tanh(x: Decimal128): Decimal128 = tanh(x, context, status)

    /** Return the inverse hyperbolic sine of [x]. */
    fun asinh(x: Decimal128): Decimal128 = asinh(x, context, status)

    /** Return the inverse hyperbolic cosine of [x]. */
    fun acosh(x: Decimal128): Decimal128 = acosh(x, context, status)

    /** Return the inverse hyperbolic tangent of [x]. */
    fun atanh(x: Decimal128): Decimal128 = atanh(x, context, status)

    /** Return sin([x] * pi). */
    fun sinPi(x: Decimal128): Decimal128 = sinPi(x, context, status)

    /** Return cos([x] * pi). */
    fun cosPi(x: Decimal128): Decimal128 = cosPi(x, context, status)

    /** Return tan([x] * pi). */
    fun tanPi(x: Decimal128): Decimal128 = tanPi(x, context, status)

    /** Return asin([x]) / pi. */
    fun asinPi(x: Decimal128): Decimal128 = asinPi(x, context, status)

    /** Return acos([x]) / pi. */
    fun acosPi(x: Decimal128): Decimal128 = acosPi(x, context, status)

    /** Return atan([x]) / pi. */
    fun atanPi(x: Decimal128): Decimal128 = atanPi(x, context, status)

    /** Return atan2([y], [x]) / pi. */
    fun atan2Pi(y: Decimal128, x: Decimal128): Decimal128 = atan2Pi(y, x, context, status)

    // Misc math

    /** Return the hypotenuse sqrt([x]^2 + [y]^2). */
    fun hypot(x: Decimal128, y: Decimal128): Decimal128 = hypot(x, y, context, status)

    // Scale / logB

    /** Return the adjusted exponent of [x] (floor of log10(|x|)) as a Decimal128 integer. */
    fun logB(x: Decimal128): Decimal128 = logB(x, context, status)

    /** Scale [x] by 10^[y]. */
    fun scaleB(x: Decimal128, y: Decimal128): Decimal128 = scaleB(x, y, context, status)

    /** Scale [x] by 10^[n]. */
    fun scaleB(x: Decimal128, n: Int): Decimal128 = scaleB(x, n, context, status)

    // Min / Max

    /** Return the larger of [x] and [y], propagating NaN. */
    fun maximum(x: Decimal128, y: Decimal128): Decimal128 = maximum(x, y, context, status)

    /** Return the smaller of [x] and [y], propagating NaN. */
    fun minimum(x: Decimal128, y: Decimal128): Decimal128 = minimum(x, y, context, status)

    /** Return the larger of [x] and [y], dropping a lone NaN. */
    fun maximumNumber(x: Decimal128, y: Decimal128): Decimal128 = maximumNumber(x, y, context, status)

    /** Return the smaller of [x] and [y], dropping a lone NaN. */
    fun minimumNumber(x: Decimal128, y: Decimal128): Decimal128 = minimumNumber(x, y, context, status)

    /** Return the value with the larger magnitude, propagating NaN. */
    fun maximumMagnitude(x: Decimal128, y: Decimal128): Decimal128 = maximumMagnitude(x, y, context, status)

    /** Return the value with the smaller magnitude, propagating NaN. */
    fun minimumMagnitude(x: Decimal128, y: Decimal128): Decimal128 = minimumMagnitude(x, y, context, status)

    /** Return the value with the larger magnitude, dropping a lone NaN. */
    fun maximumMagnitudeNumber(x: Decimal128, y: Decimal128): Decimal128 = maximumMagnitudeNumber(x, y, context, status)

    /** Return the value with the smaller magnitude, dropping a lone NaN. */
    fun minimumMagnitudeNumber(x: Decimal128, y: Decimal128): Decimal128 = minimumMagnitudeNumber(x, y, context, status)

    // Collections

    /** Sum all elements, or [Decimal128.ZERO] when there are none. */
    fun Iterable<Decimal128>.sum(): Decimal128 =
        sum(this, context, status)

    /** Sum the squares of all elements, or [Decimal128.ZERO] when there are none. */
    fun Iterable<Decimal128>.sumSquare(): Decimal128 = sumSquare(this, context, status)

    /** Sum the absolute values of all elements, or [Decimal128.ZERO] when there are none. */
    fun Iterable<Decimal128>.sumAbs(): Decimal128 = sumAbs(this, context, status)

    /** Return the dot product of [p] and [q], which must have the same length. */
    fun dot(p: Iterable<Decimal128>, q: Iterable<Decimal128>): Decimal128 = dot(p, q, context, status)

    /** Multiply all elements together, with the power of ten kept apart. */
    fun Iterable<Decimal128>.scaledProd(): ScaledProduct = scaledProd(this, context, status)

    /** Multiply the sums `p[i] + q[i]` together, with the power of ten kept apart. */
    fun scaledProdSum(p: Iterable<Decimal128>, q: Iterable<Decimal128>): ScaledProduct =
        scaledProdSum(p, q, context, status)

    /** Multiply the differences `p[i] - q[i]` together, with the power of ten kept apart. */
    fun scaledProdDiff(p: Iterable<Decimal128>, q: Iterable<Decimal128>): ScaledProduct =
        scaledProdDiff(p, q, context, status)

    /** Put the product and the scale of [this] back together as one value. */
    fun ScaledProduct.toDecimal128(): Decimal128 = toDecimal128(context, status)

    /** Return the smallest element, NaN if any element is NaN, or `null` when empty. */
    fun Iterable<Decimal128>.minOrNull(): Decimal128? = minimumOf(this, context, status)

    /** Return the smallest element, NaN if any element is NaN; throws when empty. */
    fun Iterable<Decimal128>.min(): Decimal128 =
        minOrNull() ?: throw NoSuchElementException("Empty iterable has no minimum.")

    /** Return the largest element, NaN if any element is NaN, or `null` when empty. */
    fun Iterable<Decimal128>.maxOrNull(): Decimal128? = maximumOf(this, context, status)

    /** Return the largest element, NaN if any element is NaN; throws when empty. */
    fun Iterable<Decimal128>.max(): Decimal128 =
        maxOrNull() ?: throw NoSuchElementException("Empty iterable has no maximum.")

    // Quantize

    /** Quantize [x] to the exponent of [y]. */
    fun quantize(x: Decimal128, y: Decimal128): Decimal128 = quantize(x, y, context, status)

    /** Return the quantum of [x], the value of one unit in its last place. */
    fun quantum(x: Decimal128): Decimal128 = quantum(x, context, status)

    /** Trim trailing zeros from [x] without changing the value. */
    fun trim(x: Decimal128): Decimal128 = trim(x, context, status)

    // Rounding to integral

    /** Round [x] to an integer, signaling inexact if not already integral. */
    fun roundToIntegralExact(x: Decimal128): Decimal128 = roundToIntegralExact(x, context, status)

    /** Round [x] to an integer using [mode], without signaling inexact. */
    fun roundToIntegral(x: Decimal128, mode: RoundingMode): Decimal128 = roundToIntegral(x, mode, context, status)

    // Adjacent values

    /** Return the smallest value greater than [x]. */
    fun nextUp(x: Decimal128): Decimal128 = nextUp(x, context, status)

    /** Return the largest value less than [x]. */
    fun nextDown(x: Decimal128): Decimal128 = nextDown(x, context, status)

    // Comparisons

    /** Return true if [this] == [other] (quiet comparison). */
    fun Decimal128.compareQuietEqual(other: Decimal128): Boolean =
        compareQuietEqual(other, context, status)

    /** Return true if [this] != [other] (quiet comparison). */
    fun Decimal128.compareQuietNotEqual(other: Decimal128): Boolean =
        compareQuietNotEqual(other, context, status)

    /** Return true if [this] > [other] (quiet comparison). */
    fun Decimal128.compareQuietGreater(other: Decimal128): Boolean =
        compareQuietGreater(other, context, status)

    /** Return true if [this] >= [other] (quiet comparison). */
    fun Decimal128.compareQuietGreaterEqual(other: Decimal128): Boolean =
        compareQuietGreaterEqual(other, context, status)

    /** Return true if [this] < [other] (quiet comparison). */
    fun Decimal128.compareQuietLess(other: Decimal128): Boolean =
        compareQuietLess(other, context, status)

    /** Return true if [this] <= [other] (quiet comparison). */
    fun Decimal128.compareQuietLessEqual(other: Decimal128): Boolean =
        compareQuietLessEqual(other, context, status)

    /** Return true if [this] and [other] are unordered (quiet comparison). */
    fun Decimal128.compareQuietUnordered(other: Decimal128): Boolean =
        compareQuietUnordered(other, context, status)

    /** Return true if [this] and [other] are ordered (quiet comparison). */
    fun Decimal128.compareQuietOrdered(other: Decimal128): Boolean =
        compareQuietOrdered(other, context, status)

    /** Return true if [this] > [other] or either is NaN (quiet comparison). */
    fun Decimal128.compareQuietGreaterUnordered(other: Decimal128): Boolean =
        compareQuietGreaterUnordered(other, context, status)

    /** Return true if [this] < [other] or either is NaN (quiet comparison). */
    fun Decimal128.compareQuietLessUnordered(other: Decimal128): Boolean =
        compareQuietLessUnordered(other, context, status)

    /** Return true if [this] is not less than [other] (quiet comparison). */
    fun Decimal128.compareQuietNotLess(other: Decimal128): Boolean =
        compareQuietNotLess(other, context, status)

    /** Return true if [this] is not greater than [other] (quiet comparison). */
    fun Decimal128.compareQuietNotGreater(other: Decimal128): Boolean =
        compareQuietNotGreater(other, context, status)

    /** Return true if [this] == [other] (signaling comparison). */
    fun Decimal128.compareSignalingEqual(other: Decimal128): Boolean =
        compareSignalingEqual(other, context, status)

    /** Return true if [this] != [other] (signaling comparison). */
    fun Decimal128.compareSignalingNotEqual(other: Decimal128): Boolean =
        compareSignalingNotEqual(other, context, status)

    /** Return true if [this] > [other] (signaling comparison). */
    fun Decimal128.compareSignalingGreater(other: Decimal128): Boolean =
        compareSignalingGreater(other, context, status)

    /** Return true if [this] >= [other] (signaling comparison). */
    fun Decimal128.compareSignalingGreaterEqual(other: Decimal128): Boolean =
        compareSignalingGreaterEqual(other, context, status)

    /** Return true if [this] < [other] (signaling comparison). */
    fun Decimal128.compareSignalingLess(other: Decimal128): Boolean =
        compareSignalingLess(other, context, status)

    /** Return true if [this] <= [other] (signaling comparison). */
    fun Decimal128.compareSignalingLessEqual(other: Decimal128): Boolean =
        compareSignalingLessEqual(other, context, status)

    /** Return true if [this] > [other] or either is NaN (signaling comparison). */
    fun Decimal128.compareSignalingGreaterUnordered(other: Decimal128): Boolean =
        compareSignalingGreaterUnordered(other, context, status)

    /** Return true if [this] < [other] or either is NaN (signaling comparison). */
    fun Decimal128.compareSignalingLessUnordered(other: Decimal128): Boolean =
        compareSignalingLessUnordered(other, context, status)

    /** Return true if [this] is not less than [other] (signaling comparison). */
    fun Decimal128.compareSignalingNotLess(other: Decimal128): Boolean =
        compareSignalingNotLess(other, context, status)

    /** Return true if [this] is not greater than [other] (signaling comparison). */
    fun Decimal128.compareSignalingNotGreater(other: Decimal128): Boolean =
        compareSignalingNotGreater(other, context, status)

    // Conversions

    /** Convert [this] to [Long], rounding with [mode] if given, else the scope context's mode. */
    fun Decimal128.toLong(mode: RoundingMode? = null, signalInexact: Boolean = true): Long =
        toLong(mode, signalInexact, context, status)

    /** Convert [this] to [Int], rounding with [mode] if given, else the scope context's mode. */
    fun Decimal128.toInt(mode: RoundingMode? = null, signalInexact: Boolean = true): Int =
        toInt(mode, signalInexact, context, status)

    /** Convert [this] to [ULong], rounding with [mode] if given, else the scope context's mode. */
    fun Decimal128.toULong(mode: RoundingMode? = null, signalInexact: Boolean = true): ULong =
        toULong(mode, signalInexact, context, status)

    /** Convert [this] to [UInt], rounding with [mode] if given, else the scope context's mode. */
    fun Decimal128.toUInt(mode: RoundingMode? = null, signalInexact: Boolean = true): UInt =
        toUInt(mode, signalInexact, context, status)

    /** Convert [this] to [Byte], rounding with [mode] if given, else the scope context's mode. */
    fun Decimal128.toByte(mode: RoundingMode? = null, signalInexact: Boolean = true): Byte =
        toByte(mode, signalInexact, context, status)

    /** Convert [this] to [Short], rounding with [mode] if given, else the scope context's mode. */
    fun Decimal128.toShort(mode: RoundingMode? = null, signalInexact: Boolean = true): Short =
        toShort(mode, signalInexact, context, status)

    /** Convert [this] to [UByte], rounding with [mode] if given, else the scope context's mode. */
    fun Decimal128.toUByte(mode: RoundingMode? = null, signalInexact: Boolean = true): UByte =
        toUByte(mode, signalInexact, context, status)

    /** Convert [this] to [UShort], rounding with [mode] if given, else the scope context's mode. */
    fun Decimal128.toUShort(mode: RoundingMode? = null, signalInexact: Boolean = true): UShort =
        toUShort(mode, signalInexact, context, status)

    /** Convert [this] to [Double]. */
    fun Decimal128.toDouble(): Double =
        toDouble(context, status)

    /** Convert [this] to [Float]. */
    fun Decimal128.toFloat(): Float =
        toFloat(context, status)

    /** Create a [Decimal128] from [d]. */
    fun fromDouble(d: Double): Decimal128 =
        Decimal128.fromDouble(d, context, status)

    /** Create a [Decimal128] from [f]. */
    fun fromFloat(f: Float): Decimal128 =
        Decimal128.fromFloat(f, context, status)

    /**
     * Parse [s] under the scope's context and status.
     *
     * A string that is not a number throws [NumberFormatException].
     */
    fun parse(s: String): Decimal128 =
        Decimal128.parse(s, context, status)

    /** Parse [s], or return `null` when it is not a number. */
    fun parseOrNull(s: String): Decimal128? =
        Decimal128.parseOrNull(s, context, status)

    /** Parse [this] as a [Decimal128]. */
    fun String.toDecimal128(): Decimal128 = parse(this)

    /** Parse [this] as a [Decimal128], or return `null` when it is not a number. */
    fun String.toDecimal128OrNull(): Decimal128? = parseOrNull(this)

    /** Convert [this] to a [Decimal128]. */
    fun Double.toDecimal128(): Decimal128 = fromDouble(this)

    /** Convert [this] to a [Decimal128]. */
    fun Float.toDecimal128(): Decimal128 = fromFloat(this)

    /**
     * Run [block] in a scope of its own inside this one, with this scope's
     * context and status unless you pass others.
     */
    inline fun <R> decimal(
        context: Decimal128Context = this.context,
        status: Decimal128Status = this.status,
        block: Decimal128Scope.() -> R,
    ): R = Decimal128Scope(context, status).block()
}

/**
 * Run [block] in a [Decimal128Scope] whose operators and math functions use
 * the given [context]. The returned value is whatever [block] produces.
 *
 * To inspect which signals were raised, pass a [Decimal128Status]:
 * ```
 * val status = Decimal128Status()
 * val third = decimal(status = status) {
 *     parse("1") / parse("3")
 * }
 * status.isRaised(Signal.INEXACT)  // true
 * ```
 *
 * A block inside another block takes the context and the status of the outer
 * one, unless it names its own. A function that opens a block cannot see the
 * block it is called from. So write a helper that should follow its caller
 * as an extension of the scope:
 * ```
 * fun Decimal128Scope.half(x: Decimal128) = x / 2
 *
 * val result = decimal(context, status) { half(price) }
 * ```
 */
@Extension
inline fun <R> decimal(
    context: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status = Decimal128Status(),
    block: Decimal128Scope.() -> R,
): R = Decimal128Scope(context, status).block()
