package io.github.gmulders.denary.comparison

import io.github.gmulders.denary.*

/**
 * `true` if [x] comes before [y] in the total order, or is the very same.
 *
 * The total order places every value in a fixed order. So `1.0` comes before
 * `1`, `-0` before `+0`, and NaNs get a place as well.
 *
 * -qNaN < -sNaN < -Inf < -finite < -0 < +0 < +finite < +Inf < +sNaN < +qNaN
 *
 * Two finite values that are equal in value are ranked by exponent, the lower
 * exponent first when they are positive. NaNs are ranked by payload.
 *
 * For sorting, use the comparator [Decimal128.TotalOrder].
 */
@Ieee754("5.7.2", "5.10")
fun totalOrder(x: Decimal128, y: Decimal128): Boolean = compareTotal(x, y) <= 0

/** `true` if |x| comes before |y| in the total order, or is the very same. */
@Ieee754("5.7.2", "5.10")
fun totalOrderMag(x: Decimal128, y: Decimal128): Boolean = compareTotalMag(x, y) <= 0

/** Compare [x] and [y] in the total order. See [totalOrder]. */
internal fun compareTotal(x: Decimal128, y: Decimal128): Int =
    when {
        x.isNegative && !y.isNegative -> -1
        !x.isNegative && y.isNegative -> 1
        x.isNegative -> -compareTotalMag(x, y)
        else -> compareTotalMag(x, y)
    }

/** Compare |x| and |y| in the total order. */
internal fun compareTotalMag(x: Decimal128, y: Decimal128): Int {
    val xRank = kindRank(x.kind)
    val yRank = kindRank(y.kind)
    if (xRank != yRank) return xRank.compareTo(yRank)

    return when (x.kind) {
        Decimal128.Kind.INFINITY -> 0
        Decimal128.Kind.QNAN, Decimal128.Kind.SNAN ->
            x.internalCoefficient.compareTo(y.internalCoefficient)
        Decimal128.Kind.FINITE -> {
            val cmp = compareAbsolute(x, y)
            if (cmp != 0) return cmp
            x.exponent.compareTo(y.exponent)
        }
    }
}

private fun kindRank(kind: Decimal128.Kind): Int =
    when (kind) {
        Decimal128.Kind.FINITE   -> 0
        Decimal128.Kind.INFINITY -> 1
        Decimal128.Kind.SNAN     -> 2
        Decimal128.Kind.QNAN     -> 3
    }
