package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/** Return 2^[x]. */
@Ieee754("9.2")
fun exp2(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> exp2Impl(x, ctx.roundingMode, signals) }

private fun exp2Impl(
    x: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // For a whole x, 2^x is often exact, and then we can build it directly.
    // That gives the same result as the general power computation, but faster.
    val n = asExactInteger(x)
    if (n != null) {
        val result = exactPow2(n)
        if (result != null) return result
    }
    return powImpl(TWO_D128, x, mode, status)
}

// 2^n has at most 34 digits up to n = 112. For a negative n we write
// 2^-k = 5^k / 10^k, which is 5^k at exponent -k, and 5^k has at most 34
// digits up to k = 48.
private fun exactPow2(n: Long): Decimal128? {
    if (n > 112 || n < -48) return null
    val ni = n.toInt()
    if (ni >= 0) {
        return Decimal128(Decimal128.Kind.FINITE, false, 0, UInt128.TWO.pow(ni))
    }
    val absN = -ni
    return Decimal128(Decimal128.Kind.FINITE, false, ni, UInt128.FIVE.pow(absN))
}
