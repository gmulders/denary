package io.github.gmulders.denary

import io.github.gmulders.denary.arithmetic.dot
import io.github.gmulders.denary.arithmetic.scaledProd
import io.github.gmulders.denary.arithmetic.scaledProdDiff
import io.github.gmulders.denary.arithmetic.scaledProdSum
import io.github.gmulders.denary.arithmetic.sum
import io.github.gmulders.denary.arithmetic.sumAbs
import io.github.gmulders.denary.arithmetic.sumSquare
import io.github.gmulders.denary.comparison.maximumMagnitudeNumber
import io.github.gmulders.denary.comparison.maximumNumber
import io.github.gmulders.denary.comparison.minimumMagnitudeNumber
import io.github.gmulders.denary.comparison.minimumNumber
import io.github.gmulders.denary.comparison.nextDown
import io.github.gmulders.denary.comparison.nextUp
import io.github.gmulders.denary.power.compound
import io.github.gmulders.denary.power.hypot
import io.github.gmulders.denary.power.pow
import io.github.gmulders.denary.power.pown
import io.github.gmulders.denary.power.rootn
import io.github.gmulders.denary.quantize.roundToIntegral
import io.github.gmulders.denary.quantize.scaleB
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Check that a result is canonical, also when an operand is not.
 *
 * A value that was read from bits remembers when those bits were not
 * canonical. Many operations hand an operand back as their result, such as
 * `x + 1` for an infinite x, and that result must not remember it.
 */
class CanonicalResultTest {
    private val default = Decimal128Context.DEFAULT

    // In this order: Infinity, -Infinity, NaN5, sNaN5 and a zero, each with a
    // bit set that should be clear. Then 999, 9.99 and 999E+3, with a declet
    // for 999 that is not the canonical one.
    private val notCanonical = listOf(
        "78000000000000000000000000000001",
        "f8000000000000000000000000000001",
        "7c100000000000000000000000000005",
        "7e100000000000000000000000000005",
        "60000000000000000000000000000000",
    ).map(Decimal128::fromHexString) + listOf(
        Decimal128.fromDpdBits(0x2208000000000000uL, 0x00000000000003ffuL),
        Decimal128.fromDpdBits(0x2207800000000000uL, 0x00000000000003ffuL),
        Decimal128.fromDpdBits(0x2208c00000000000uL, 0x00000000000003ffuL),
    )

    private val ordinary = listOf(
        "0", "-0", "1", "3", "-2.50", "999", "9.99", "0.01", "1E+3", "1E-6176", "9.99E+6144",
        "Infinity", "-Infinity", "NaN",
    ).map(Decimal128::parse)

    private val unaryOps = EveryOperation.unaryOps + mapOf(
        "nextUp" to ::nextUp,
        "nextDown" to ::nextDown,
        "roundToIntegral toward zero" to { x, _, status -> roundToIntegral(x, RoundingMode.TOWARD_ZERO, status = status) },
        "quietNaN" to { x, _, _ -> if (x.isNaN) x.quietNaN() else Decimal128.ZERO },
        "scaleB by nothing" to { x, ctx, status -> scaleB(x, 0, ctx, status) },
        "rootn with 1" to { x, ctx, status -> rootn(x, 1, ctx, status) },
        "pown with 1" to { x, ctx, status -> pown(x, 1, ctx, status) },
        "compound with 1" to { x, ctx, status -> compound(x, 1, ctx, status) },
        "sum" to { x, ctx, status -> sum(listOf(x), ctx, status) },
        "sumAbs" to { x, ctx, status -> sumAbs(listOf(x), ctx, status) },
        "sumSquare" to { x, ctx, status -> sumSquare(listOf(x), ctx, status) },
        "scaledProd" to { x, ctx, status -> scaledProd(listOf(x), ctx, status).product },
        "maximum of a list" to { x, _, _ -> listOf(x).max() },
        "minimum of a list" to { x, _, _ -> listOf(x).min() },
    )

    private val binaryOps = EveryOperation.binaryOps + mapOf(
        "pow" to ::pow,
        "hypot" to ::hypot,
        "maximumNumber" to ::maximumNumber,
        "minimumNumber" to ::minimumNumber,
        "maximumMagnitudeNumber" to ::maximumMagnitudeNumber,
        "minimumMagnitudeNumber" to ::minimumMagnitudeNumber,
        "sum" to { x, y, ctx, status -> sum(listOf(x, y), ctx, status) },
        "sumAbs" to { x, y, ctx, status -> sumAbs(listOf(x, y), ctx, status) },
        "sumSquare" to { x, y, ctx, status -> sumSquare(listOf(x, y), ctx, status) },
        "dot" to { x, y, ctx, status -> dot(listOf(x), listOf(y), ctx, status) },
        "scaledProd" to { x, y, ctx, status -> scaledProd(listOf(x, y), ctx, status).product },
        "scaledProdSum" to { x, y, ctx, status -> scaledProdSum(listOf(x), listOf(y), ctx, status).product },
        "scaledProdDiff" to { x, y, ctx, status -> scaledProdDiff(listOf(x), listOf(y), ctx, status).product },
        "maximum of a list" to { x, y, _, _ -> listOf(x, y).max() },
        "minimum of a list" to { x, y, _, _ -> listOf(x, y).min() },
    )

    @Test fun theOperandsAreNotCanonical() {
        for (x in notCanonical) assertFalse(x.isCanonical, "$x")
        for (x in ordinary) assertTrue(x.isCanonical, "$x")
    }

    @Test fun everyUnaryResultIsCanonical() {
        val failures = mutableListOf<String>()
        for ((name, op) in unaryOps) for (x in notCanonical) {
            if (!op(x, default, Decimal128Status()).isCanonical) failures += "$name($x)"
        }
        assertTrue(failures.isEmpty(), failures.joinToString())
    }

    @Test fun everyBinaryResultIsCanonical() {
        val failures = mutableListOf<String>()
        for ((name, op) in binaryOps) for (x in notCanonical) for (y in ordinary + notCanonical) {
            if (!op(x, y, default, Decimal128Status()).isCanonical) failures += "$name($x, $y)"
            if (!op(y, x, default, Decimal128Status()).isCanonical) failures += "$name($y, $x)"
        }
        assertTrue(failures.isEmpty(), failures.joinToString())
    }

    @Test fun everyTernaryResultIsCanonical() {
        val failures = mutableListOf<String>()
        val all = ordinary + notCanonical
        for ((name, op) in EveryOperation.ternaryOps) for (x in all) for (y in all) for (z in all) {
            if (x.isCanonical && y.isCanonical && z.isCanonical) continue
            if (!op(x, y, z, default, Decimal128Status()).isCanonical) failures += "$name($x, $y, $z)"
        }
        assertTrue(failures.isEmpty(), failures.joinToString())
    }
}
