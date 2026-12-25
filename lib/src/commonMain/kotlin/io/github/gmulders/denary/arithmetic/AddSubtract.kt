package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import io.github.gmulders.denary.internal.TrueValue.JUST_BELOW

/**
 * Add two [Decimal128] values.
 */
@Ieee754("5.4.1", operations = ["addition"])
fun add(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> addImpl(x, y, ctx.roundingMode, signals) }

internal fun addImpl(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isNaN || y.isNaN) return propagateNaN(x, y, status)

    if (x.isInfinite && y.isInfinite) {
        if (x.isNegative == y.isNegative) return x.toCanonical()
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }
    if (x.isInfinite) return x.toCanonical()
    if (y.isInfinite) return y.toCanonical()

    val xSign = x.isNegative
    val ySign = y.isNegative
    var xCoeff = x.internalCoefficient
    var yCoeff = y.internalCoefficient
    var xExp = x.exponent
    val yExp = y.exponent

    // When two numbers with opposite signs cancel out exactly, the result is
    // +0, except under TOWARD_NEGATIVE, where it is -0
    // (IEEE 754-2019 section 6.3).
    val exactZeroSign = mode == RoundingMode.TOWARD_NEGATIVE

    // Align exponents: shift the larger-exponent operand's coefficient up.
    val diff = when {
        xExp > yExp -> xExp - yExp
        yExp > xExp -> yExp - xExp
        else -> 0
    }

    if (diff > 0) {
        // Determine if the smaller operand is truly negligible.
        val domCoeff = if (xExp > yExp) xCoeff else yCoeff
        val smallCoeff = if (xExp > yExp) yCoeff else xCoeff
        val domDigits = domCoeff.decimalDigits()
        val smallDigits = if (smallCoeff.isZero) 0 else smallCoeff.decimalDigits()
        val negligible = !domCoeff.isZero && (smallDigits == 0 ||
            smallDigits < domDigits + diff - Decimal128.PRECISION - 1)

        if (negligible) {
            val domSign = if (xExp > yExp) xSign else ySign
            val domExp = if (xExp > yExp) xExp else yExp
            val minExp = if (xExp > yExp) yExp else xExp
            val maxPad = domExp - minExp
            val precisionRoom = Decimal128.PRECISION - domDigits
            val pad = precisionRoom.coerceAtMost(maxPad)
            val padded = if (pad > 0) domCoeff.multiplyByPow10Safe(pad) else domCoeff
            val newExp = domExp - pad
            // The exact sum has the smaller of the two exponents. If the sum
            // would need more than 34 digits there, we drop digits, even if
            // they are only zeros, and that raises ROUNDED.
            val preShortened = precisionRoom < maxPad

            // The small operand is negligible, so if it is non-zero, the
            // result lies just above the large operand, or just below it when
            // the signs differ.
            val trueValue = when {
                smallCoeff.isZero -> EXACT
                xSign != ySign && !padded.isZero -> JUST_BELOW
                else -> JUST_ABOVE
            }
            return roundToDecimal128(domSign, padded, newExp, trueValue, preShortened,
                mode = mode, status = status)
        }

        // Check if alignment would overflow UInt128; if so, use UInt256.
        val shiftedDigits = domDigits + diff
        if (shiftedDigits > UInt128.MAX_DIGITS) {
            var xWide = xCoeff.toUInt256()
            var yWide = yCoeff.toUInt256()
            val resultExp: Int

            if (xExp > yExp) {
                xWide = multiplyUInt256ByPow10(xWide, diff)
                resultExp = yExp
            } else {
                yWide = multiplyUInt256ByPow10(yWide, diff)
                resultExp = xExp
            }

            val resultSign: Boolean
            val resultCoeff: UInt256

            if (xSign == ySign) {
                resultSign = xSign
                resultCoeff = xWide + yWide
            } else {
                val cmp = xWide.compareTo(yWide)
                when {
                    cmp > 0 -> { resultSign = xSign; resultCoeff = xWide - yWide }
                    cmp < 0 -> { resultSign = ySign; resultCoeff = yWide - xWide }
                    else -> return roundToDecimal128(exactZeroSign, UInt128.ZERO, resultExp,
                        mode = mode, status = status)
                }
            }

            return roundToDecimal128From256(resultSign, resultCoeff, resultExp,
                mode, status)
        }

        if (xExp > yExp) {
            xCoeff = xCoeff.multiplyByPow10Safe(diff)
            xExp = yExp
        } else {
            yCoeff = yCoeff.multiplyByPow10Safe(diff)
        }
    }

    val resultExp = xExp
    val resultSign: Boolean
    val resultCoeff: UInt128

    if (xSign == ySign) {
        resultSign = xSign
        resultCoeff = xCoeff + yCoeff
    } else {
        val cmp = xCoeff.compareTo(yCoeff)
        when {
            cmp > 0 -> { resultSign = xSign; resultCoeff = xCoeff - yCoeff }
            cmp < 0 -> { resultSign = ySign; resultCoeff = yCoeff - xCoeff }
            else -> return roundToDecimal128(exactZeroSign, UInt128.ZERO, resultExp,
                mode = mode, status = status)
        }
    }

    return roundToDecimal128(resultSign, resultCoeff, resultExp,
        mode = mode, status = status)
}

/** Subtract [y] from [x]. */
@Ieee754("5.4.1", operations = ["subtraction"])
fun subtract(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> subtractImpl(x, y, ctx.roundingMode, signals) }

internal fun subtractImpl(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // We check for NaN before we negate y, because negate flips the sign of a
    // NaN too.
    if (x.isNaN || y.isNaN) return propagateNaN(x, y, status)
    return addImpl(x, y.negate(), mode, status)
}
