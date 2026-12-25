package io.github.gmulders.denary.power

import io.github.gmulders.denary.*

/** Return 10^[x]. */
@Ieee754("9.2")
fun exp10(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> exp10Impl(x, ctx.roundingMode, signals) }

private fun exp10Impl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // For a whole x, 10^x is a power of ten we can write down directly, with
    // the exponent nearest to 0.
    val n = asExactInteger(x) ?: return powImpl(Decimal128.TEN, x, mode, status)
    val result = powerOfTenExact(n, 0L, false, mode, status)
    raiseRoundedAbovePreferred(result, 0L, status)
    return result
}
