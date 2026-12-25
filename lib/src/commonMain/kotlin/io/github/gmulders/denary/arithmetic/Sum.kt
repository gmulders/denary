package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

/**
 * Add up all elements of [p], or return [Decimal128.ZERO] when there are none.
 *
 * The exact sum is rounded only once, at the end. So the order doesn't matter,
 * and nothing is lost on the way: `sum(listOf(1E40, 1, -1E40))` is 1, where
 * adding them one by one gives 0. A partial sum can't overflow either.
 */
@Ieee754("9.4")
fun sum(
    p: Iterable<Decimal128>,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> sumImpl(p, ctx.roundingMode, signals) }

private fun sumImpl(
    p: Iterable<Decimal128>,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val total = ExactSum(Decimal128.MIN_EXPONENT)
    val specials = SumSpecials()
    for (v in p) {
        if (v.isFinite) total.add(v.isNegative, v.internalCoefficient.toUInt256(), v.exponent) else specials.see(v)
    }
    return specials.resultOrNull(status) ?: total.round(mode, status)
}

/**
 * Compute the dot product of [p] and [q], the sum of `p[i] * q[i]`.
 *
 * Each product is exact, and the exact sum is rounded only once, at the end.
 *
 * @throws IllegalArgumentException when [p] and [q] differ in length.
 */
@Ieee754("9.4")
fun dot(
    p: Iterable<Decimal128>,
    q: Iterable<Decimal128>,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> dotImpl(p, q, ctx.roundingMode, signals) }

private fun dotImpl(
    p: Iterable<Decimal128>,
    q: Iterable<Decimal128>,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val total = ExactSum(2 * Decimal128.MIN_EXPONENT)
    val specials = SumSpecials()
    forEachPair(p, q, "dot") { x, y ->
        val negative = x.isNegative != y.isNegative
        when {
            x.isNaN || y.isNaN -> {
                if (x.isNaN) specials.see(x)
                if (y.isNaN) specials.see(y)
            }
            x.isInfinite || y.isInfinite ->
                if (x.isZero || y.isZero) specials.invalid = true
                else specials.see(if (negative) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY)
            else -> total.add(negative, multiply256(x.internalCoefficient, y.internalCoefficient), x.exponent + y.exponent)
        }
    }
    return specials.resultOrNull(status) ?: total.round(mode, status)
}

/**
 * Add up the squares of all elements of [p], or return [Decimal128.ZERO] when
 * there are none.
 *
 * Each square is exact, and the exact sum is rounded only once, at the end.
 *
 * Special cases:
 * - any sNaN -> qNaN
 * - otherwise any infinity -> +Inf, even next to a quiet NaN
 * - otherwise any NaN -> qNaN
 */
@Ieee754("9.4")
fun sumSquare(
    p: Iterable<Decimal128>,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> sumSquareImpl(p, ctx.roundingMode, signals) }

private fun sumSquareImpl(
    p: Iterable<Decimal128>,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val total = ExactSum(2 * Decimal128.MIN_EXPONENT)
    val specials = SumSpecials(infinityBeatsQuietNaN = true)
    for (v in p) {
        if (v.isFinite) {
            total.add(false, multiply256(v.internalCoefficient, v.internalCoefficient), 2 * v.exponent)
        } else {
            specials.see(if (v.isInfinite) Decimal128.POSITIVE_INFINITY else v)
        }
    }
    return specials.resultOrNull(status) ?: total.round(mode, status)
}

/**
 * Add up the absolute values of all elements of [p], or return [Decimal128.ZERO]
 * when there are none.
 *
 * The exact sum is rounded only once, at the end.
 *
 * Special cases:
 * - any sNaN -> qNaN
 * - otherwise any infinity -> +Inf, even next to a quiet NaN
 * - otherwise any NaN -> qNaN
 */
@Ieee754("9.4")
fun sumAbs(
    p: Iterable<Decimal128>,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> sumAbsImpl(p, ctx.roundingMode, signals) }

private fun sumAbsImpl(
    p: Iterable<Decimal128>,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val total = ExactSum(Decimal128.MIN_EXPONENT)
    val specials = SumSpecials(infinityBeatsQuietNaN = true)
    for (v in p) {
        if (v.isFinite) {
            total.add(false, v.internalCoefficient.toUInt256(), v.exponent)
        } else {
            specials.see(if (v.isInfinite) Decimal128.POSITIVE_INFINITY else v)
        }
    }
    return specials.resultOrNull(status) ?: total.round(mode, status)
}

/** Walk [p] and [q] side by side, and refuse two vectors of different length. */
internal inline fun forEachPair(
    p: Iterable<Decimal128>,
    q: Iterable<Decimal128>,
    operation: String,
    action: (Decimal128, Decimal128) -> Unit,
) {
    val first = p.iterator()
    val second = q.iterator()
    while (first.hasNext() && second.hasNext()) action(first.next(), second.next())
    require(!first.hasNext() && !second.hasNext()) { "$operation needs two vectors of the same length" }
}

/**
 * Remembers the NaNs and infinities a sum meets, and works out the result
 * they force once every term has been seen.
 *
 * A signaling NaN always wins. After that, a quiet NaN wins over an infinity,
 * unless [infinityBeatsQuietNaN] is set.
 */
internal class SumSpecials(private val infinityBeatsQuietNaN: Boolean = false) {
    private var signalingNaN: Decimal128? = null
    private var quietNaN: Decimal128? = null
    private var positiveInfinity = false
    private var negativeInfinity = false
    var invalid = false

    fun see(v: Decimal128) {
        when {
            v.isSignalingNaN -> if (signalingNaN == null) signalingNaN = v
            v.isNaN -> if (quietNaN == null) quietNaN = v.quietNaN()
            v.isNegative -> negativeInfinity = true
            else -> positiveInfinity = true
        }
    }

    /** The result the special values force, or `null` when there were none. */
    fun resultOrNull(status: Decimal128Status?): Decimal128? {
        val signaling = signalingNaN
        if (signaling != null) {
            raise(status, Signal.INVALID_OPERATION)
            return signaling.quietNaN()
        }
        val anyInfinity = positiveInfinity || negativeInfinity
        if (infinityBeatsQuietNaN && anyInfinity) return Decimal128.POSITIVE_INFINITY
        if (invalid || (positiveInfinity && negativeInfinity)) {
            raise(status, Signal.INVALID_OPERATION)
            return quietNaN ?: Decimal128.NaN
        }
        quietNaN?.let { return it }
        if (anyInfinity) return if (negativeInfinity) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
        return null
    }
}
