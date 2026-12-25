package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/** Multiply [x] by [y]. */
@Ieee754("5.4.1", operations = ["multiplication"])
fun multiply(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> multiplyImpl(x, y, ctx.roundingMode, signals) }

private fun multiplyImpl(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isNaN || y.isNaN) return propagateNaN(x, y, status)

    val resultSign = x.isNegative xor y.isNegative

    if (x.isInfinite || y.isInfinite) {
        if (x.isZero || y.isZero) {
            raise(status, Signal.INVALID_OPERATION)
            return Decimal128.NaN
        }
        return if (resultSign) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
    }

    if (x.coefficientIsZero || y.coefficientIsZero) {
        return roundToDecimal128(resultSign, UInt128.ZERO, x.exponent + y.exponent,
            mode = mode, status = status)
    }

    val xCoeff = x.internalCoefficient
    val yCoeff = y.internalCoefficient
    val product = multiply256(xCoeff, yCoeff)
    val productExp = x.exponent + y.exponent

    return roundToDecimal128From256(resultSign, product, productExp,
        mode, status)
}
