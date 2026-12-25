package io.github.gmulders.denary.quantize

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

private val EXPONENT_ZERO = Decimal128(Decimal128.Kind.FINITE, false, 0, UInt128.ONE)

/**
 * Round [x] to an integer using the active rounding mode.
 */
@Ieee754("5.3.1", "5.9")
fun roundToIntegralExact(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> roundToIntegralExactImpl(x, ctx.roundingMode, signals) }

internal fun roundToIntegralExactImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return x.toCanonical()
    if (x.exponent >= 0) return x.toCanonical()

    return quantizeImpl(x, EXPONENT_ZERO, mode, status)
}

/**
 * Round [x] to an integral value using the given [mode].
 *
 * Unlike [roundToIntegralExact], this doesn't raise INEXACT when the value
 * changes. The rounding mode of [ctx] is not used, only its traps.
 */
@Ieee754(
    "5.3.1", "5.9",
    operations = [
        "roundToIntegralTiesToEven", "roundToIntegralTiesToAway", "roundToIntegralTowardZero",
        "roundToIntegralTowardPositive", "roundToIntegralTowardNegative",
    ],
)
fun roundToIntegral(
    x: Decimal128,
    mode: RoundingMode,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> roundToIntegralImpl(x, mode, signals) }

internal fun roundToIntegralImpl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan
    if (x.isInfinite) return x.toCanonical()
    if (x.exponent >= 0) return x.toCanonical()

    return quantizeImpl(x, EXPONENT_ZERO, mode, null)
}
