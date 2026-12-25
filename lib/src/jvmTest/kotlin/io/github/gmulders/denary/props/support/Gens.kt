package io.github.gmulders.denary.props.support

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.comparison.nextDown
import io.github.gmulders.denary.comparison.nextUp
import io.github.gmulders.denary.internal.UInt128
import io.github.gmulders.denary.internal.padToFullPrecision
import io.github.gmulders.denary.quantize.setPayload
import io.github.gmulders.denary.quantize.setPayloadSignaling
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.next
import io.kotest.property.arbitrary.of
import kotlin.random.Random

private const val MIN_ADJ_EXP = Decimal128.MIN_EXPONENT
private const val MAX_ADJ_EXP = Decimal128.EMAX

/** The rounding modes, uniformly. */
val arbRoundingMode: Arb<RoundingMode> = Arb.enum<RoundingMode>()

/**
 * Nonzero finite values, from MIN_VALUE to MAX_VALUE unless the range is
 * narrowed, as in `arbFinite(minAdjExp = -30, maxAdjExp = 3)`.
 *
 * Drawing evenly over the values would put nearly every sample in the top
 * decade, and drawing evenly over the encodings would nearly always give 34
 * digits. So the digit count, the adjusted exponent and the digits are drawn
 * one by one. The exponent favours the decades near zero and the two ends of
 * the range, and the digits favour powers of ten, all nines and trailing
 * zeros.
 */
fun arbFinite(
    minAdjExp: Int = MIN_ADJ_EXP,
    maxAdjExp: Int = MAX_ADJ_EXP,
    maxDigits: Int = Decimal128.PRECISION,
): Arb<Decimal128> {
    require(minAdjExp in MIN_ADJ_EXP..MAX_ADJ_EXP && minAdjExp <= maxAdjExp && maxAdjExp <= MAX_ADJ_EXP) {
        "Bad adjusted-exponent range [$minAdjExp, $maxAdjExp]"
    }
    val edges = finiteEdgeCases.filter {
        it.adjustedExponent in minAdjExp..maxAdjExp && it.coefficientDigits() <= maxDigits
    }
    return arbitrary(edgecases = edges) { rs ->
        val r = rs.random
        // One draw in eight lands next to a landmark instead.
        if (r.nextInt(8) == 0) {
            val near = landmarkNeighbour(r, minAdjExp, maxAdjExp, maxDigits)
            if (near != null) return@arbitrary near
        }
        val adjExp = sampleAdjustedExponent(r, minAdjExp, maxAdjExp)
        // The digit count must keep the raw exponent adjExp - d + 1 inside
        // [MIN_EXPONENT, MAX_EXPONENT], so the valid range shrinks at both
        // ends of the exponent spectrum.
        val dMin = maxOf(1, adjExp - Decimal128.MAX_EXPONENT + 1)
        val dMax = minOf(maxDigits, adjExp - Decimal128.MIN_EXPONENT + 1)
        val d = if (dMin >= dMax) dMin else dMin + r.nextInt(dMax - dMin + 1)
        val coeff = randomCoefficient(r, d)
        Decimal128.of(r.nextBoolean(), adjExp - d + 1, coeff.high, coeff.low)
    }
}

/**
 * A value just next to a landmark: one, a half, a small integer or
 * half-integer, or a power of ten. Many functions are hardest to get right
 * there, and sampling by exponent and digit count almost never lands there.
 *
 * Return null when the value falls outside the caller's range, and the
 * ordinary sampling takes over.
 */
private fun landmarkNeighbour(r: Random, minAdjExp: Int, maxAdjExp: Int, maxDigits: Int): Decimal128? {
    val landmark = when (r.nextInt(5)) {
        0 -> Decimal128.ONE
        1 -> HALF_LANDMARK
        2 -> Decimal128.fromInt(1 + r.nextInt(9))
        3 -> add(Decimal128.fromInt(r.nextInt(10)), HALF_LANDMARK)
        else -> Decimal128.of(false, r.nextInt(13) - 6, 0uL, 1uL)
    }
    // The offset is 10^-k for k from 1 to 34, so the values come at every
    // distance from the landmark, and not just the closest.
    val k = 1 + r.nextInt(maxOf(1, minOf(maxDigits, 34)))
    val delta = Decimal128.of(false, -k, 0uL, 1uL)
    val value = if (r.nextBoolean()) add(landmark, delta) else subtract(landmark, delta)
    if (value.isZero || !value.isFinite) return null
    if (value.adjustedExponent !in minAdjExp..maxAdjExp) return null
    if (value.coefficientDigits() > maxDigits) return null
    return if (r.nextBoolean()) value else value.negate()
}

private val HALF_LANDMARK = Decimal128.of(false, -1, 0uL, 5uL)

private fun sampleAdjustedExponent(r: Random, min: Int, max: Int): Int {
    fun uniform(lo: Int, hi: Int): Int {
        val cLo = maxOf(lo, min)
        val cHi = minOf(hi, max)
        return if (cLo > cHi) min + r.nextInt(max - min + 1) else cLo + r.nextInt(cHi - cLo + 1)
    }
    return when (r.nextInt(4)) {
        // Half the draws cover the whole range, evenly over the decades.
        0, 1 -> uniform(min, max)
        // A quarter go to the decades around zero, where the functions switch
        // from one method to another.
        2 -> uniform(-40, 40)
        // The rest go to the two ends of the range: the subnormals at the
        // bottom and overflow at the top.
        else -> if (r.nextBoolean()) uniform(MIN_ADJ_EXP, MIN_ADJ_EXP + 74) else uniform(MAX_ADJ_EXP - 40, MAX_ADJ_EXP)
    }
}

private fun randomCoefficient(r: Random, digits: Int): UInt128 {
    if (digits == 1) return UInt128.of((1 + r.nextInt(9)).toULong())
    // Random digits almost never give a power of ten, all nines or trailing
    // zeros, so these come up on purpose.
    return when (r.nextInt(10)) {
        0 -> UInt128.POWERS_OF_TEN[digits - 1]
        1 -> UInt128.POWERS_OF_TEN[digits] - UInt128.ONE
        2 -> UInt128.POWERS_OF_TEN[digits - 1] + UInt128.ONE
        3 -> {
            val zeros = 1 + r.nextInt(digits - 1)
            randomDigits(r, digits - zeros) * UInt128.POWERS_OF_TEN[zeros]
        }
        else -> randomDigits(r, digits)
    }
}

private fun randomDigits(r: Random, digits: Int): UInt128 {
    var c = UInt128.of((1 + r.nextInt(9)).toULong())
    repeat(digits - 1) { c = c * UInt128.TEN + UInt128.of(r.nextInt(10).toULong()) }
    return c
}

private val finiteEdgeCases: List<Decimal128> = listOf(
    Decimal128.ONE,
    Decimal128.NEGATIVE_ONE,
    Decimal128.ONE.padToFullPrecision(),
    Decimal128.TEN,
    Decimal128.parse("2"),
    Decimal128.parse("0.5"),
    Decimal128.parse("-0.5"),
    Decimal128.parse("9.999999999999999999999999999999999E-1"),
    Decimal128.MIN_VALUE,
    Decimal128.MIN_VALUE.negate(),
    Decimal128.MIN_NORMAL,
    Decimal128.MIN_NORMAL.negate(),
    Decimal128.MAX_VALUE,
    Decimal128.NEGATIVE_MAX_VALUE,
)

/** Zeros of both signs, with any exponent. */
val arbZero: Arb<Decimal128> = arbitrary(
    edgecases = listOf(
        Decimal128.ZERO,
        Decimal128.NEGATIVE_ZERO,
        Decimal128.TINY_ZERO,
        Decimal128.NEGATIVE_TINY_ZERO,
    ),
) { rs ->
    val r = rs.random
    Decimal128.pack(r.nextBoolean(), r.nextInt(Decimal128.MAX_BIASED_EXP + 1), UInt128.ZERO)
}

/** Zeros, the ends of the range, infinities and NaNs, with and without a payload. */
val specialValues: List<Decimal128> = listOf(
    Decimal128.ZERO,
    Decimal128.NEGATIVE_ZERO,
    Decimal128.TINY_ZERO,
    Decimal128.NEGATIVE_TINY_ZERO,
    Decimal128.pack(false, Decimal128.MAX_BIASED_EXP, UInt128.ZERO),
    Decimal128.pack(true, Decimal128.MAX_BIASED_EXP, UInt128.ZERO),
    Decimal128.MIN_VALUE,
    Decimal128.MIN_VALUE.negate(),
    Decimal128.MIN_NORMAL,
    Decimal128.MIN_NORMAL.negate(),
    Decimal128.MAX_VALUE,
    Decimal128.NEGATIVE_MAX_VALUE,
    Decimal128.POSITIVE_INFINITY,
    Decimal128.NEGATIVE_INFINITY,
    Decimal128.NaN,
    Decimal128.NaN.negate(),
    setPayload(Decimal128.fromInt(42)),
    Decimal128.SIGNALING_NAN,
    Decimal128.SIGNALING_NAN.negate(),
    setPayloadSignaling(Decimal128.fromInt(7)),
)

val arbSpecial: Arb<Decimal128> = Arb.of(specialValues)

/** Signaling NaNs, with and without a payload and sign. */
val arbSNaN: Arb<Decimal128> = Arb.of(
    Decimal128.SIGNALING_NAN,
    Decimal128.SIGNALING_NAN.negate(),
    setPayloadSignaling(Decimal128.fromInt(7)),
)

/** The operands for the universal properties: mostly finite values, and some zeros and special values. */
val arbAnyOperand: Arb<Decimal128> = Arb.choose(
    17 to arbFinite(),
    2 to arbZero,
    1 to arbSpecial,
)

/**
 * All the ways to write the same finite value: the value itself plus every
 * cohort member reachable by padding or trimming trailing zeros.
 */
fun cohortVariants(x: Decimal128): List<Decimal128> {
    if (!x.isFinite) return listOf(x)
    if (x.isZero) {
        return listOf(
            x,
            Decimal128.pack(x.isNegative, 0, UInt128.ZERO),
            Decimal128.pack(x.isNegative, Decimal128.BIAS, UInt128.ZERO),
            Decimal128.pack(x.isNegative, Decimal128.MAX_BIASED_EXP, UInt128.ZERO),
        )
    }
    val variants = mutableListOf(x)
    var c = x.internalCoefficient
    var e = x.exponent
    while (c.decimalDigits() < Decimal128.PRECISION && e - 1 >= Decimal128.MIN_EXPONENT) {
        c *= UInt128.TEN
        e -= 1
        variants += Decimal128.of(x.isNegative, e, c.high, c.low)
    }
    c = x.internalCoefficient
    e = x.exponent
    while (e + 1 <= Decimal128.MAX_EXPONENT) {
        val trimmed = c.divExact10() ?: break
        c = trimmed
        e += 1
        variants += Decimal128.of(x.isNegative, e, c.high, c.low)
    }
    return variants
}

/**
 * Pairs of a value and a random cohort variant of it, for cohort-invariance
 * properties. The variant equals the value numerically but can carry a
 * different quantum.
 */
fun arbCohortPair(base: Arb<Decimal128>): Arb<Pair<Decimal128, Decimal128>> = arbitrary { rs ->
    val x = base.next(rs)
    val variants = cohortVariants(x)
    x to variants[rs.random.nextInt(variants.size)]
}

/**
 * Adjusted exponents where an operation switches from one method to another.
 * Values around them test both sides of the switch.
 */
val dispatchCutoffs: Map<String, List<Int>> = mapOf(
    "exp" to listOf(-36, -13, 5),
    "expm1" to listOf(-13),
    "exp2m1" to listOf(-14, -13, -1, 0),
    "exp10m1" to listOf(-14, -13, -1, 0),
    "logp1" to listOf(-13),
    "log2p1" to listOf(-13),
    "log10p1" to listOf(-13, 34),
    "sin" to listOf(-17, -12, -1, 36),
)

/** Values whose adjusted exponent is one of [cutoffs] or next to one, moved up to four steps up or down. */
fun arbNearCutoff(cutoffs: List<Int>): Arb<Decimal128> = arbitrary { rs ->
    val r = rs.random
    val adj = cutoffs[r.nextInt(cutoffs.size)] + r.nextInt(-1, 2)
    var x = arbFinite(minAdjExp = adj, maxAdjExp = adj).next(rs)
    val steps = r.nextInt(5)
    val up = r.nextBoolean()
    repeat(steps) { x = if (up) nextUp(x) else nextDown(x) }
    x
}

fun arbNearCutoff(op: String): Arb<Decimal128> = arbNearCutoff(dispatchCutoffs.getValue(op))

/** Return the four values below [line], [line] itself and the four values above it, in rising order. */
fun aroundLine(line: Decimal128): List<Decimal128> = (-4..4).map { stepped(line, it) }

/** Return [x] moved [steps] representable values up, or down when [steps] is negative. */
fun stepped(x: Decimal128, steps: Int): Decimal128 {
    var v = x
    repeat(kotlin.math.abs(steps)) { v = if (steps > 0) nextUp(v) else nextDown(v) }
    return v
}
