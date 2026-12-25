package io.github.gmulders.denary.comparison

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/**
 * Return the larger operand.
 *
 * If either operand is a NaN, a quiet NaN is returned. When both are
 * numerically equal, the one that sorts higher in [totalOrder] wins.
 *
 * @see maximumNumber for the NaN-dropping variant
 */
@Ieee754("9.6")
fun maximum(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> minMax(x, y, dropNaN = false, signals, ::larger) }

/**
 * Return the smaller operand.
 *
 * If either operand is a NaN, a quiet NaN is returned. When both are
 * numerically equal, the one that sorts lower in [totalOrder] wins.
 *
 * @see minimumNumber for the NaN-dropping variant
 */
@Ieee754("9.6")
fun minimum(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> minMax(x, y, dropNaN = false, signals, ::smaller) }

/**
 * Return the larger operand, or the number if the other one is NaN.
 *
 * A signaling NaN raises INVALID_OPERATION, even though it is dropped. When
 * both are numerically equal, the one that sorts higher in [totalOrder] wins.
 *
 * @see maximum for the NaN-propagating variant
 */
@Ieee754("9.6")
fun maximumNumber(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> minMax(x, y, dropNaN = true, signals, ::larger) }

/**
 * Return the smaller operand, or the number if the other one is NaN.
 *
 * A signaling NaN raises INVALID_OPERATION, even though it is dropped. When
 * both are numerically equal, the one that sorts lower in [totalOrder] wins.
 *
 * @see minimum for the NaN-propagating variant
 */
@Ieee754("9.6")
fun minimumNumber(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> minMax(x, y, dropNaN = true, signals, ::smaller) }

/**
 * Return the operand with the larger absolute value.
 *
 * If either operand is a NaN, a quiet NaN is returned. When the two are the
 * same size, it works like [maximum], so `maximumMagnitude(-3, 3)` is 3.
 *
 * @see maximumMagnitudeNumber for the NaN-dropping variant
 */
@Ieee754("9.6")
fun maximumMagnitude(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> minMax(x, y, dropNaN = false, signals, ::largerMagnitude) }

/**
 * Return the operand with the smaller absolute value.
 *
 * If either operand is a NaN, a quiet NaN is returned. When the two are the
 * same size, it works like [minimum], so `minimumMagnitude(-3, 3)` is -3.
 *
 * @see minimumMagnitudeNumber for the NaN-dropping variant
 */
@Ieee754("9.6")
fun minimumMagnitude(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> minMax(x, y, dropNaN = false, signals, ::smallerMagnitude) }

/**
 * Return the operand with the larger absolute value, or the number if the
 * other one is NaN.
 *
 * A signaling NaN raises INVALID_OPERATION, even though it is dropped. When
 * the two are the same size, it works like [maximumNumber], so
 * `maximumMagnitudeNumber(-3, 3)` is 3.
 *
 * @see maximumMagnitude for the NaN-propagating variant
 */
@Ieee754("9.6")
fun maximumMagnitudeNumber(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> minMax(x, y, dropNaN = true, signals, ::largerMagnitude) }

/**
 * Return the operand with the smaller absolute value, or the number if the
 * other one is NaN.
 *
 * A signaling NaN raises INVALID_OPERATION, even though it is dropped. When
 * the two are the same size, it works like [minimumNumber], so
 * `minimumMagnitudeNumber(-3, 3)` is -3.
 *
 * @see minimumMagnitude for the NaN-propagating variant
 */
@Ieee754("9.6")
fun minimumMagnitudeNumber(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> minMax(x, y, dropNaN = true, signals, ::smallerMagnitude) }

/** Return the smallest of [values], or null when there are none. */
internal fun minimumOf(values: Iterable<Decimal128>, ctx: Decimal128Context, status: Decimal128Status?): Decimal128? =
    extremeOf(values, ctx, status, ::smaller)

/** Return the largest of [values], or null when there are none. */
internal fun maximumOf(values: Iterable<Decimal128>, ctx: Decimal128Context, status: Decimal128Status?): Decimal128? =
    extremeOf(values, ctx, status, ::larger)

/**
 * Return the element of [values] that [pick] chooses over all the others, or
 * null when there are none. A NaN gives a quiet NaN: the first signaling one,
 * or else the first quiet one, as in the sums.
 */
private inline fun extremeOf(
    values: Iterable<Decimal128>,
    ctx: Decimal128Context,
    status: Decimal128Status?,
    pick: (Decimal128, Decimal128) -> Decimal128,
): Decimal128? {
    // The standard has minimum and maximum for two values only. Just like the
    // standard requires of the sums, we signal once for the entire list
    // instead of per pair.
    val iter = values.iterator()
    if (!iter.hasNext()) return null
    var result = iter.next()
    var firstSignaling = if (result.isSignalingNaN) result else null
    while (iter.hasNext()) {
        val next = iter.next()
        if (firstSignaling == null && next.isSignalingNaN) firstSignaling = next
        result = minMax(result, next, dropNaN = false, status = null, pick)
    }
    return withTraps(ctx, status) { signals ->
        if (firstSignaling != null) {
            raise(signals, Signal.INVALID_OPERATION)
            firstSignaling.quietNaN()
        } else {
            raiseIfSubnormal(result, signals)
        }
    }
}

/**
 * Return the operand that [pick] chooses. A NaN gives a quiet NaN, unless
 * [dropNaN] is set and the other operand is a number: then that number is
 * returned.
 */
private inline fun minMax(
    x: Decimal128,
    y: Decimal128,
    dropNaN: Boolean,
    status: Decimal128Status?,
    pick: (Decimal128, Decimal128) -> Decimal128,
): Decimal128 {
    if (x.isNaN || y.isNaN) {
        if (!dropNaN || (x.isNaN && y.isNaN)) return propagateNaN(x, y, status)
        // We drop the NaN, but a signaling one raises INVALID_OPERATION even
        // so, as the standard asks.
        if (x.isSignalingNaN || y.isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
        return raiseIfSubnormal(if (x.isNaN) y else x, status)
    }
    return raiseIfSubnormal(pick(x, y), status)
}

// compareTotal is the numeric order, and it also settles a tie between equal
// values, such as -0 and +0 or 1.0 and 1.00.
private fun larger(x: Decimal128, y: Decimal128): Decimal128 = if (compareTotal(x, y) >= 0) x else y

private fun smaller(x: Decimal128, y: Decimal128): Decimal128 = if (compareTotal(x, y) <= 0) x else y

private fun largerMagnitude(x: Decimal128, y: Decimal128): Decimal128 {
    val cmp = compareMagnitude(x, y)
    return when {
        cmp > 0 -> x
        cmp < 0 -> y
        else -> larger(x, y)
    }
}

private fun smallerMagnitude(x: Decimal128, y: Decimal128): Decimal128 {
    val cmp = compareMagnitude(x, y)
    return when {
        cmp < 0 -> x
        cmp > 0 -> y
        else -> smaller(x, y)
    }
}

private fun compareMagnitude(x: Decimal128, y: Decimal128): Int =
    when {
        x.isInfinite && y.isInfinite -> 0
        x.isInfinite -> 1
        y.isInfinite -> -1
        else -> compareAbsolute(x, y)
    }

private fun raiseIfSubnormal(
    value: Decimal128,
    status: Decimal128Status?,
): Decimal128 {
    if (value.isSubnormal) raise(status, Signal.SUBNORMAL)
    return value.toCanonical()
}
