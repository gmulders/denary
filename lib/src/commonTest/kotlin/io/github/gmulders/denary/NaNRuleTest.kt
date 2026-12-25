package io.github.gmulders.denary

import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.divide
import io.github.gmulders.denary.arithmetic.fma
import io.github.gmulders.denary.arithmetic.fmod
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.arithmetic.remainder
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.comparison.maximum
import io.github.gmulders.denary.comparison.maximumMagnitude
import io.github.gmulders.denary.comparison.minimum
import io.github.gmulders.denary.comparison.minimumMagnitude
import io.github.gmulders.denary.exp.*
import io.github.gmulders.denary.log.*
import io.github.gmulders.denary.power.*
import io.github.gmulders.denary.quantize.logB
import io.github.gmulders.denary.quantize.quantize
import io.github.gmulders.denary.quantize.quantum
import io.github.gmulders.denary.quantize.roundToIntegral
import io.github.gmulders.denary.quantize.roundToIntegralExact
import io.github.gmulders.denary.quantize.scaleB
import io.github.gmulders.denary.quantize.trim
import io.github.gmulders.denary.trig.*
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The operations that follow the NaN rule, by their number of operands.
 *
 * A new operation goes in one of the three lists, so that every test that
 * walks them checks it too.
 */
internal object EveryOperation {
    val binaryOps: Map<String, (Decimal128, Decimal128, Decimal128Context, Decimal128Status) -> Decimal128> =
        mapOf(
            "add" to ::add,
            "subtract" to ::subtract,
            "multiply" to ::multiply,
            "divide" to ::divide,
            "remainder" to ::remainder,
            "fmod" to ::fmod,
            "quantize" to ::quantize,
            "maximum" to ::maximum,
            "minimum" to ::minimum,
            "maximumMagnitude" to ::maximumMagnitude,
            "minimumMagnitude" to ::minimumMagnitude,
            "scaleB" to { x, y, ctx, status -> scaleB(x, y, ctx, status) },
            "atan2" to ::atan2,
            "atan2Pi" to ::atan2Pi,
            "powr" to ::powr,
        )

    val unaryOps: Map<String, (Decimal128, Decimal128Context, Decimal128Status) -> Decimal128> =
        mapOf(
            "sqrt" to ::sqrt,
            "rSqrt" to ::rSqrt,
            "roundToIntegralExact" to ::roundToIntegralExact,
            "roundToIntegral" to { x, _, status -> roundToIntegral(x, RoundingMode.HALF_EVEN, status = status) },
            "trim" to ::trim,
            "logB" to ::logB,
            "scaleB with an Int" to { x, ctx, status -> scaleB(x, 3, ctx, status) },
            "quantum" to { x, ctx, status -> quantum(x, ctx, status) },
            "exp" to ::exp,
            "expm1" to ::expm1,
            "exp2m1" to ::exp2m1,
            "exp10m1" to ::exp10m1,
            "exp2" to ::exp2,
            "exp10" to ::exp10,
            "ln" to ::ln,
            "log2" to ::log2,
            "log10" to ::log10,
            "logp1" to ::logp1,
            "log2p1" to ::log2p1,
            "log10p1" to ::log10p1,
            "cbrt" to ::cbrt,
            "sin" to ::sin,
            "cos" to ::cos,
            "tan" to ::tan,
            "asin" to ::asin,
            "acos" to ::acos,
            "atan" to ::atan,
            "sinPi" to ::sinPi,
            "cosPi" to ::cosPi,
            "tanPi" to ::tanPi,
            "asinPi" to ::asinPi,
            "acosPi" to ::acosPi,
            "atanPi" to ::atanPi,
            "sinh" to ::sinh,
            "cosh" to ::cosh,
            "tanh" to ::tanh,
            "asinh" to ::asinh,
            "acosh" to ::acosh,
            "atanh" to ::atanh,
            "rootn" to { x, ctx, status -> rootn(x, 3, ctx, status) },
            "pown" to { x, ctx, status -> pown(x, 3, ctx, status) },
            "compound" to { x, ctx, status -> compound(x, 3, ctx, status) },
        )

    val ternaryOps:
        Map<String, (Decimal128, Decimal128, Decimal128, Decimal128Context, Decimal128Status) -> Decimal128> =
        mapOf(
            "fma" to ::fma,
        )
}

/**
 * Check the one NaN rule that every operation with a NaN result follows.
 *
 * A signaling NaN wins over a quiet one. Otherwise the first NaN in operand
 * order wins. The winner comes out quiet, with its sign and payload kept, and
 * INVALID_OPERATION is raised only when some operand was signaling.
 *
 * The operations are those of [EveryOperation], so that the rule is checked
 * the same way everywhere.
 */
class NaNRuleTest {
    private val operands = listOf(
        "NaN", "-NaN", "NaN12", "-NaN345", "sNaN", "-sNaN", "sNaN67", "-sNaN890",
        "0", "-0", "1", "-2.50", "1E-6176", "9.99E+6144", "Infinity", "-Infinity",
    ).map(Decimal128::parse)

    private fun expected(vararg operands: Decimal128): Decimal128 =
        operands.firstOrNull { it.isSignalingNaN } ?: operands.first { it.isNaN }

    private fun check(label: String, operands: List<Decimal128>, result: Decimal128, status: Decimal128Status) {
        val winner = expected(*operands.toTypedArray())

        assertEquals(Decimal128Class.QUIET_NAN, result.classify(), label)
        assertEquals(winner.isNegative, result.isNegative, "$label sign")
        assertEquals(winner.coefficientLow, result.coefficientLow, "$label payload")
        assertEquals(winner.coefficientHigh, result.coefficientHigh, "$label payload")

        val wanted = if (operands.any { it.isSignalingNaN }) setOf(Signal.INVALID_OPERATION) else emptySet()
        assertEquals(wanted, status.raised(), "$label signals")
    }

    @Test fun everyUnaryOperationFollowsTheRule() {
        for ((name, op) in EveryOperation.unaryOps) {
            for (x in operands) {
                if (!x.isNaN) continue
                val status = Decimal128Status()
                check("$name($x)", listOf(x), op(x, Decimal128Context.DEFAULT, status), status)
            }
        }
    }

    @Test fun everyTernaryOperationFollowsTheRule() {
        for ((name, op) in EveryOperation.ternaryOps) {
            for (x in operands) for (y in operands) for (z in operands) {
                if (!x.isNaN && !y.isNaN && !z.isNaN) continue
                val status = Decimal128Status()
                check("$name($x, $y, $z)", listOf(x, y, z), op(x, y, z, Decimal128Context.DEFAULT, status), status)
            }
        }
    }

    @Test fun everyBinaryOperationFollowsTheRule() {
        for ((name, op) in EveryOperation.binaryOps) {
            for (x in operands) for (y in operands) {
                if (!x.isNaN && !y.isNaN) continue
                val status = Decimal128Status()
                check("$name($x, $y)", listOf(x, y), op(x, y, Decimal128Context.DEFAULT, status), status)
            }
        }
    }
}
