package io.github.gmulders.denary.comparison

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/** Return the smallest representable value strictly greater than [x]. */
@Ieee754("5.3.1")
fun nextUp(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals ->
        when {
            x.isSignalingNaN -> {
                raise(signals, Signal.INVALID_OPERATION)
                x.quietNaN()
            }
            x.isQuietNaN -> x.quietNaN()
            x.isNegative && x.isInfinite -> Decimal128.NEGATIVE_MAX_VALUE
            x.isInfinite -> Decimal128.POSITIVE_INFINITY
            x.isZero -> Decimal128.pack(false, 0, UInt128.ONE)
            x.isNegative -> stepDown(x)
            else -> stepUp(x)
        }
    }

/**
 * Return the largest representable value strictly less than [x].
 *
 * Equivalent to -nextUp(-[x]).
 */
@Ieee754("5.3.1")
fun nextDown(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals ->
        when {
            x.isSignalingNaN -> {
                raise(signals, Signal.INVALID_OPERATION)
                x.quietNaN()
            }
            x.isQuietNaN -> x.quietNaN()
            x.isNegative && x.isInfinite -> Decimal128.NEGATIVE_INFINITY
            x.isInfinite -> Decimal128.MAX_VALUE
            x.isZero -> Decimal128.pack(true, 0, UInt128.ONE)
            x.isNegative -> stepUp(x)
            else -> stepDown(x)
        }
    }

/** Increment the magnitude of a finite non-zero value by 1 ULP. */
private fun stepUp(x: Decimal128): Decimal128 {
    val c = x.internalCoefficient
    val e = x.exponent
    val d = c.decimalDigits()

    val pad = minOf(Decimal128.PRECISION - d, e - Decimal128.MIN_EXPONENT)
    val cExp = if (pad > 0) c.multiplyByPow10Safe(pad) else c
    val eExp = e - pad

    val cNext = cExp + UInt128.ONE
    return if (cNext >= UInt128.TEN_POW_34) {
        val eNext = eExp + 1
        if (eNext > Decimal128.MAX_EXPONENT) {
            if (x.isNegative) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
        } else {
            Decimal128.pack(x.sign, eNext + Decimal128.BIAS, UInt128.POWERS_OF_TEN[Decimal128.PRECISION - 1])
        }
    } else {
        Decimal128.pack(x.sign, eExp + Decimal128.BIAS, cNext)
    }
}

/** Decrement the magnitude of a finite non-zero value by 1 ULP. */
private fun stepDown(x: Decimal128): Decimal128 {
    val c = x.internalCoefficient
    val e = x.exponent
    val d = c.decimalDigits()

    val pad = minOf(Decimal128.PRECISION - d, e - Decimal128.MIN_EXPONENT)
    val cExp = if (pad > 0) c.multiplyByPow10Safe(pad) else c
    val eExp = e - pad

    val cNext = cExp - UInt128.ONE
    if (cNext.isZero) {
        return Decimal128.pack(x.sign, 0, UInt128.ZERO)
    }
    val dNext = cNext.decimalDigits()
    return if (dNext < Decimal128.PRECISION && eExp > Decimal128.MIN_EXPONENT) {
        Decimal128.pack(x.sign, eExp - 1 + Decimal128.BIAS, UInt128.MAX_COEFFICIENT)
    } else {
        Decimal128.pack(x.sign, eExp + Decimal128.BIAS, cNext)
    }
}
