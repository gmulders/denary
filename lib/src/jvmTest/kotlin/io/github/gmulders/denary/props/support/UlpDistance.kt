package io.github.gmulders.denary.props.support

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.comparison.nextUp
import io.github.gmulders.denary.internal.padToFullPrecision
import io.github.gmulders.denary.quantize.quantum
import kotlin.test.fail

/**
 * Count the representable numbers you have to step through to get from one
 * value to the other.
 *
 * This walks [nextUp] from the smaller value, so it stays right across a
 * power of ten and in the subnormal range. Return 0 when the values are equal,
 * also when only their exponents differ, and `maxUlps + 1` when the distance
 * is more than [maxUlps] or when only one of the two is NaN.
 */
fun ulpDistance(x: Decimal128, y: Decimal128, maxUlps: Int = 16): Int {
    if (x.isNaN || y.isNaN) return if (x.isNaN && y.isNaN) 0 else maxUlps + 1
    val cmp = x.compareTo(y)
    if (cmp == 0) return 0
    var lo = if (cmp < 0) x else y
    val hi = if (cmp < 0) y else x
    for (steps in 1..maxUlps) {
        lo = nextUp(lo)
        val c = lo.compareTo(hi)
        if (c == 0) return steps
        // nextUp lands on every number, so this only happens when nextUp is
        // broken.
        if (c > 0) return maxUlps + 1
    }
    return maxUlps + 1
}

/** Fail unless [actual] is within [k] representable steps of [expected]. */
fun assertWithinUlps(k: Int, expected: Decimal128, actual: Decimal128, message: () -> String) {
    val d = ulpDistance(expected, actual, k)
    if (d > k) {
        fail("${message()}: expected within $k ulp of $expected but got $actual")
    }
}

/**
 * Fail unless |value| is at most k units in the last place of [ref], with
 * [ref] written in 34 digits.
 *
 * This is the check for identities such as f(x) + g(x) = 0. The sum should
 * be zero, and how close it comes is measured against the terms that
 * cancelled, not against the sum itself.
 */
fun assertSmallRelativeTo(k: Int, value: Decimal128, ref: Decimal128, message: () -> String) {
    if (ref.isZero) {
        if (!value.isZero) fail("${message()}: expected exactly zero but got $value")
        return
    }
    val ulp = quantum(ref.abs().padToFullPrecision())
    val bound = multiply(Decimal128.fromInt(k), ulp)
    if (value.isNaN || value.abs().compareTo(bound) > 0) {
        fail("${message()}: expected |value| <= $k ulp of $ref (bound $bound) but got $value")
    }
}
