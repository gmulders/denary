package io.github.gmulders.denary

import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.comparison.*

/**
 * Parse [this] as a [Decimal128].
 *
 * This is [Decimal128.parse], so a value too large or too small for the format
 * is rounded like any other result. Use [toDecimal128OrNull] to get `null` for
 * a bad string.
 *
 * @throws NumberFormatException when [this] is not a number.
 */
@Ieee754("5.4.2", "5.12", "5.12.2", operations = ["convertFromDecimalCharacter"])
fun String.toDecimal128(): Decimal128 = Decimal128.parse(this)

/** Parse [this] as a [Decimal128], or `null` if it is not a valid number. */
@Extension
fun String.toDecimal128OrNull(): Decimal128? = Decimal128.parseOrNull(this)

/** Convert [this] to a [Decimal128]. */
@Ieee754("5.4.1", operations = ["convertFromInt"])
fun Int.toDecimal128(): Decimal128 = Decimal128.fromInt(this)

/** Convert [this] to a [Decimal128]. */
@Ieee754("5.4.1", operations = ["convertFromInt"])
fun Long.toDecimal128(): Decimal128 = Decimal128.fromLong(this)

/** Convert [this] to a [Decimal128]. */
@Ieee754("5.4.1", operations = ["convertFromInt"])
fun UInt.toDecimal128(): Decimal128 = Decimal128.fromUInt(this)

/** Convert [this] to a [Decimal128]. */
@Ieee754("5.4.1", operations = ["convertFromInt"])
fun ULong.toDecimal128(): Decimal128 = Decimal128.fromULong(this)

/** Convert [this] to a [Decimal128]. */
@Ieee754("5.4.2", operations = ["convertFormat"])
fun Double.toDecimal128(): Decimal128 = Decimal128.fromDouble(this)

/** Convert [this] to a [Decimal128]. */
@Ieee754("5.4.2", operations = ["convertFormat"])
fun Float.toDecimal128(): Decimal128 = Decimal128.fromFloat(this)


/** Add other [Decimal128] to [this]. */
@Ieee754("5.4.1", operations = ["addition"])
operator fun Decimal128.plus(other: Decimal128): Decimal128 = add(this, other)

/** Subtract other [Decimal128] from [this]. */
@Ieee754("5.4.1", operations = ["subtraction"])
operator fun Decimal128.minus(other: Decimal128): Decimal128 = subtract(this, other)

/** Multiply [this] by other [Decimal128]. */
@Ieee754("5.4.1", operations = ["multiplication"])
operator fun Decimal128.times(other: Decimal128): Decimal128 = multiply(this, other)

/** Divide [this] by other [Decimal128]. */
@Ieee754("5.4.1", operations = ["division"])
operator fun Decimal128.div(other: Decimal128): Decimal128 = divide(this, other)

/**
 * Divide [this] by other [Decimal128] and return the remainder. The quotient
 * is truncated, so the result has the sign of [this].
 */
@Extension
operator fun Decimal128.rem(other: Decimal128): Decimal128 = fmod(this, other)

/**
 * Flip the sign of [this], without signaling. Unlike `0 - x`, this also flips
 * a zero and a NaN.
 */
@Ieee754("5.5.1", operations = ["negate"])
operator fun Decimal128.unaryMinus(): Decimal128 = negate()

/** Return [this] unchanged. */
@Extension
operator fun Decimal128.unaryPlus(): Decimal128 = this


/** Add other [Int] to [this]. */
@Ieee754("5.4.1", operations = ["addition"])
operator fun Decimal128.plus(other: Int): Decimal128 = add(this, Decimal128.fromInt(other))

/** Subtract other [Int] from [this]. */
@Ieee754("5.4.1", operations = ["subtraction"])
operator fun Decimal128.minus(other: Int): Decimal128 = subtract(this, Decimal128.fromInt(other))

/** Multiply [this] by other [Int]. */
@Ieee754("5.4.1", operations = ["multiplication"])
operator fun Decimal128.times(other: Int): Decimal128 = multiply(this, Decimal128.fromInt(other))

/** Divide [this] by other [Int]. */
@Ieee754("5.4.1", operations = ["division"])
operator fun Decimal128.div(other: Int): Decimal128 = divide(this, Decimal128.fromInt(other))

/**
 * Divide [this] by other [Int] and return the remainder. The quotient is
 * truncated, so the result has the sign of [this].
 */
@Extension
operator fun Decimal128.rem(other: Int): Decimal128 = fmod(this, Decimal128.fromInt(other))


/** Add other [Decimal128] to [this]. */
@Ieee754("5.4.1", operations = ["addition"])
operator fun Int.plus(other: Decimal128): Decimal128 = add(Decimal128.fromInt(this), other)

/** Subtract other [Decimal128] from [this]. */
@Ieee754("5.4.1", operations = ["subtraction"])
operator fun Int.minus(other: Decimal128): Decimal128 = subtract(Decimal128.fromInt(this), other)

/** Multiply [this] by other [Decimal128]. */
@Ieee754("5.4.1", operations = ["multiplication"])
operator fun Int.times(other: Decimal128): Decimal128 = multiply(Decimal128.fromInt(this), other)

/** Divide [this] by other [Decimal128]. */
@Ieee754("5.4.1", operations = ["division"])
operator fun Int.div(other: Decimal128): Decimal128 = divide(Decimal128.fromInt(this), other)

/**
 * Divide [this] by other [Decimal128] and return the remainder. The quotient
 * is truncated, so the result has the sign of [this].
 */
@Extension
operator fun Int.rem(other: Decimal128): Decimal128 = fmod(Decimal128.fromInt(this), other)


/** Add other [Long] to [this]. */
@Ieee754("5.4.1", operations = ["addition"])
operator fun Decimal128.plus(other: Long): Decimal128 = add(this, Decimal128.fromLong(other))

/** Subtract other [Long] from [this]. */
@Ieee754("5.4.1", operations = ["subtraction"])
operator fun Decimal128.minus(other: Long): Decimal128 = subtract(this, Decimal128.fromLong(other))

/** Multiply [this] by other [Long]. */
@Ieee754("5.4.1", operations = ["multiplication"])
operator fun Decimal128.times(other: Long): Decimal128 = multiply(this, Decimal128.fromLong(other))

/** Divide [this] by other [Long]. */
@Ieee754("5.4.1", operations = ["division"])
operator fun Decimal128.div(other: Long): Decimal128 = divide(this, Decimal128.fromLong(other))

/**
 * Divide [this] by other [Long] and return the remainder. The quotient is
 * truncated, so the result has the sign of [this].
 */
@Extension
operator fun Decimal128.rem(other: Long): Decimal128 = fmod(this, Decimal128.fromLong(other))


/** Add other [Decimal128] to [this]. */
@Ieee754("5.4.1", operations = ["addition"])
operator fun Long.plus(other: Decimal128): Decimal128 = add(Decimal128.fromLong(this), other)

/** Subtract other [Decimal128] from [this]. */
@Ieee754("5.4.1", operations = ["subtraction"])
operator fun Long.minus(other: Decimal128): Decimal128 = subtract(Decimal128.fromLong(this), other)

/** Multiply [this] by other [Decimal128]. */
@Ieee754("5.4.1", operations = ["multiplication"])
operator fun Long.times(other: Decimal128): Decimal128 = multiply(Decimal128.fromLong(this), other)

/** Divide [this] by other [Decimal128]. */
@Ieee754("5.4.1", operations = ["division"])
operator fun Long.div(other: Decimal128): Decimal128 = divide(Decimal128.fromLong(this), other)

/**
 * Divide [this] by other [Decimal128] and return the remainder. The quotient
 * is truncated, so the result has the sign of [this].
 */
@Extension
operator fun Long.rem(other: Decimal128): Decimal128 = fmod(Decimal128.fromLong(this), other)

/**
 * Sum all elements, or [Decimal128.ZERO] when there are none.
 *
 * This uses the default context and does not record signals. Use
 * `sum(p, ctx, status)` when you want to see them.
 */
@Ieee754("9.4")
fun Iterable<Decimal128>.sum(): Decimal128 = sum(this)

/**
 * Returns the smallest element, or `null` if the iterable is empty.
 *
 * If any element is NaN the result is NaN, the same way Kotlin's
 * `List<Double>.minOrNull()` lets a NaN carry through. This uses the default
 * context and does not record signals.
 */
@Extension
fun Iterable<Decimal128>.minOrNull(): Decimal128? = minimumOf(this, Decimal128Context.DEFAULT, null)

/**
 * Returns the smallest element.
 *
 * Same NaN handling as [minOrNull]. Throws [NoSuchElementException] on an empty
 * iterable, matching Kotlin's own `min()`.
 */
@Extension
fun Iterable<Decimal128>.min(): Decimal128 =
    minOrNull() ?: throw NoSuchElementException("Empty iterable has no minimum.")

/**
 * Returns the largest element, or `null` if the iterable is empty.
 *
 * If any element is NaN the result is NaN, the same way Kotlin's
 * `List<Double>.maxOrNull()` lets a NaN carry through. This uses the default
 * context and does not record signals.
 */
@Extension
fun Iterable<Decimal128>.maxOrNull(): Decimal128? = maximumOf(this, Decimal128Context.DEFAULT, null)

/**
 * Returns the largest element.
 *
 * Same NaN handling as [maxOrNull]. Throws [NoSuchElementException] on an empty
 * iterable, matching Kotlin's own `max()`.
 */
@Extension
fun Iterable<Decimal128>.max(): Decimal128 =
    maxOrNull() ?: throw NoSuchElementException("Empty iterable has no maximum.")
