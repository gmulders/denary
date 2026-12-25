package io.github.gmulders.denary.comparison

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/**
 * Compare two [Decimal128] values numerically.
 *
 * This is the rule behind [Decimal128.compareTo] and [Decimal128.equals]. This
 * means that NaNs need a place in the order. NaNs are considered high, so that
 * sorted collections stay deterministic. All NaN values are considered equal.
 */
internal fun Decimal128.compareByValue(other: Decimal128): Int {
    if (this.isNaN && other.isNaN) return 0
    if (this.isNaN) return 1
    if (other.isNaN) return -1

    if (this.isPositiveInfinity) return if (other.isPositiveInfinity) 0 else 1
    if (this.isNegativeInfinity) return if (other.isNegativeInfinity) 0 else -1
    if (other.isPositiveInfinity) return -1
    if (other.isNegativeInfinity) return 1

    if (this.isZero && other.isZero) return 0

    val thisNegative = this.isNegative
    val otherNegative = other.isNegative
    if (thisNegative != otherNegative) return if (thisNegative) -1 else 1

    val result = compareAbsolute(this, other)
    return if (thisNegative) -result else result
}

/**
 * `true` if the two values are numerically equal, where NaN != NaN.
 *
 * This differs from the Kotlin `==` and `compareTo`.
 *
 * This is the IEEE answer without the signal; a signaling NaN just gives
 * `false`. Use [compareQuietEqual] when the signal matters.
 */
@Extension
fun Decimal128.ieeeEquals(other: Decimal128): Boolean {
    if (this.isNaN || other.isNaN) return false
    return compareByValue(other) == 0
}

internal fun compareAbsolute(x: Decimal128, y: Decimal128): Int {
    val xZero = x.coefficientIsZero
    val yZero = y.coefficientIsZero
    if (xZero && yZero) return 0
    if (xZero) return -1
    if (yZero) return 1

    val xCoeff = x.internalCoefficient
    val yCoeff = y.internalCoefficient
    val xDigits = xCoeff.decimalDigits()
    val yDigits = yCoeff.decimalDigits()

    val xAdj = x.exponent + xDigits - 1
    val yAdj = y.exponent + yDigits - 1
    if (xAdj != yAdj) return if (xAdj > yAdj) 1 else -1

    val digitDiff = xDigits - yDigits
    return when {
        digitDiff == 0 -> xCoeff.compareTo(yCoeff)
        digitDiff > 0 -> xCoeff.compareTo(yCoeff.multiplyByPow10Safe(digitDiff))
        else -> xCoeff.multiplyByPow10Safe(-digitDiff).compareTo(yCoeff)
    }
}
