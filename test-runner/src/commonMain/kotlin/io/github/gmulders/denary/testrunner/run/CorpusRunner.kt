package io.github.gmulders.denary.testrunner.run

import io.github.gmulders.denary.*
import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.comparison.*
import io.github.gmulders.denary.exp.*
import io.github.gmulders.denary.log.*
import io.github.gmulders.denary.power.*
import io.github.gmulders.denary.quantize.*
import io.github.gmulders.denary.trig.*
import io.github.gmulders.denary.string.*
import io.github.gmulders.denary.testrunner.model.Answer
import io.github.gmulders.denary.testrunner.model.Margin
import io.github.gmulders.denary.testrunner.model.Operation
import io.github.gmulders.denary.testrunner.model.TestOperand
import io.github.gmulders.denary.testrunner.model.TestCase
import io.github.gmulders.denary.testrunner.report.TestCaseResult
import io.github.gmulders.denary.testrunner.report.CorpusReport
import kotlin.math.sign

/**
 * Runs [TestCase]s against our [Decimal128] implementation.
 */
object CorpusRunner {

    fun run(testCases: List<TestCase>): CorpusReport =
        testCases
            .map { runOne(it) }
            .let(::CorpusReport)

    private fun runOne(tc: TestCase): TestCaseResult {
        if (tc.skipReason != null) return TestCaseResult.Skip(tc, tc.skipReason)

        val ctx = Decimal128Context(roundingMode = tc.roundingMode)
        val status = Decimal128Status()

        return try {
            val answer = execute(tc, ctx, status)

            val signalMsg = SignalComparator.compare(status.raised(), tc.expectedSignals, tc.signalPolicy)

            val matchResult = ResultComparator.compare(tc.expectedResult, answer)

            val mClass = marginClass(tc.margin)

            val resultMsg = when (matchResult) {
                is MatchResult.Exact -> null
                is MatchResult.QuantumDiff ->
                    if (tc.valueOnly) null else "Quantum difference not accepted for ${tc.operation}"
                is MatchResult.Mismatch -> matchResult.message
            }
            when {
                resultMsg != null -> TestCaseResult.Fail(tc, resultMsg, mClass)
                signalMsg != null -> TestCaseResult.Fail(tc, signalMsg, mClass)
                else -> TestCaseResult.Pass(tc, answer.text, matchResult)
            }
        } catch (e: CannotRunHere) {
            TestCaseResult.Skip(tc, e.reason)
        } catch (e: Exception) {
            TestCaseResult.Error(tc, "${e::class.simpleName}: ${e.message}")
        }
    }

    private fun execute(
        tc: TestCase,
        ctx: Decimal128Context,
        status: Decimal128Status,
    ): Answer {
        val ops = Operands(tc.operands)
        val mode = tc.modeArgument ?: ctx.roundingMode

        return when (tc.operation) {
            Operation.ADD -> binaryDecimal(ops) { x, y -> add(x, y, ctx, status) }
            Operation.SUBTRACT -> binaryDecimal(ops) { x, y -> subtract(x, y, ctx, status) }
            Operation.MULTIPLY -> binaryDecimal(ops) { x, y -> multiply(x, y, ctx, status) }
            Operation.DIVIDE -> binaryDecimal(ops) { x, y -> divide(x, y, ctx, status) }
            Operation.FMA -> Answer.Decimal(fma(ops[0], ops[1], ops[2], ctx, status))
            Operation.REMAINDER -> binaryDecimal(ops) { x, y -> remainder(x, y, ctx, status) }
            Operation.FMOD -> binaryDecimal(ops) { x, y -> fmod(x, y, ctx, status) }

            Operation.SUM -> Answer.Decimal(sum(ops.vector(0), ctx, status))
            Operation.DOT -> Answer.Decimal(dot(ops.vector(0), ops.vector(1), ctx, status))
            Operation.SUM_SQUARE -> Answer.Decimal(sumSquare(ops.vector(0), ctx, status))
            Operation.SUM_ABS -> Answer.Decimal(sumAbs(ops.vector(0), ctx, status))
            Operation.SCALED_PROD -> scaledProduct(scaledProd(ops.vector(0), ctx, status))
            Operation.SCALED_PROD_SUM -> scaledProduct(scaledProdSum(ops.vector(0), ops.vector(1), ctx, status))
            Operation.SCALED_PROD_DIFF -> scaledProduct(scaledProdDiff(ops.vector(0), ops.vector(1), ctx, status))

            Operation.ABS -> unaryDecimal(ops) { x -> x.abs() }
            Operation.NEGATE -> unaryDecimal(ops) { x -> x.negate() }
            Operation.COPY_SIGN -> binaryDecimal(ops) { x, y -> x.copySign(y) }

            Operation.SQRT -> unaryDecimal(ops) { x -> sqrt(x, ctx, status) }
            Operation.R_SQRT -> unaryDecimal(ops) { x -> rSqrt(x, ctx, status) }
            Operation.EXP -> unaryDecimal(ops) { x -> exp(x, ctx, status) }
            Operation.LN -> unaryDecimal(ops) { x -> ln(x, ctx, status) }
            Operation.LOG10 -> unaryDecimal(ops) { x -> log10(x, ctx, status) }
            Operation.LOG2 -> unaryDecimal(ops) { x -> log2(x, ctx, status) }
            Operation.LOGP1 -> unaryDecimal(ops) { x -> logp1(x, ctx, status) }
            Operation.LOG2P1 -> unaryDecimal(ops) { x -> log2p1(x, ctx, status) }
            Operation.LOG10P1 -> unaryDecimal(ops) { x -> log10p1(x, ctx, status) }
            Operation.EXPM1 -> unaryDecimal(ops) { x -> expm1(x, ctx, status) }
            Operation.EXP2M1 -> unaryDecimal(ops) { x -> exp2m1(x, ctx, status) }
            Operation.EXP10M1 -> unaryDecimal(ops) { x -> exp10m1(x, ctx, status) }
            Operation.EXP10 -> unaryDecimal(ops) { x -> exp10(x, ctx, status) }
            Operation.EXP2 -> unaryDecimal(ops) { x -> exp2(x, ctx, status) }
            Operation.CBRT -> unaryDecimal(ops) { x -> cbrt(x, ctx, status) }
            Operation.ROOTN -> binaryDecimalWithInt(ops) { x, n -> rootn(x, n, ctx, status) }
            Operation.COMPOUND -> binaryDecimalWithInt(ops) { x, n -> compound(x, n, ctx, status) }
            Operation.HYPOT -> binaryDecimal(ops) { x, y -> hypot(x, y, ctx, status) }
            Operation.SIN -> unaryDecimal(ops) { x -> sin(x, ctx, status) }
            Operation.COS -> unaryDecimal(ops) { x -> cos(x, ctx, status) }
            Operation.TAN -> unaryDecimal(ops) { x -> tan(x, ctx, status) }
            Operation.ASIN -> unaryDecimal(ops) { x -> asin(x, ctx, status) }
            Operation.ACOS -> unaryDecimal(ops) { x -> acos(x, ctx, status) }
            Operation.ATAN -> unaryDecimal(ops) { x -> atan(x, ctx, status) }
            Operation.ATAN2 -> binaryDecimal(ops) { y, x -> atan2(y, x, ctx, status) }
            Operation.SINH -> unaryDecimal(ops) { x -> sinh(x, ctx, status) }
            Operation.COSH -> unaryDecimal(ops) { x -> cosh(x, ctx, status) }
            Operation.TANH -> unaryDecimal(ops) { x -> tanh(x, ctx, status) }
            Operation.ASINH -> unaryDecimal(ops) { x -> asinh(x, ctx, status) }
            Operation.ACOSH -> unaryDecimal(ops) { x -> acosh(x, ctx, status) }
            Operation.ATANH -> unaryDecimal(ops) { x -> atanh(x, ctx, status) }
            Operation.SIN_PI -> unaryDecimal(ops) { x -> sinPi(x, ctx, status) }
            Operation.COS_PI -> unaryDecimal(ops) { x -> cosPi(x, ctx, status) }
            Operation.TAN_PI -> unaryDecimal(ops) { x -> tanPi(x, ctx, status) }
            Operation.ASIN_PI -> unaryDecimal(ops) { x -> asinPi(x, ctx, status) }
            Operation.ACOS_PI -> unaryDecimal(ops) { x -> acosPi(x, ctx, status) }
            Operation.ATAN_PI -> unaryDecimal(ops) { x -> atanPi(x, ctx, status) }
            Operation.ATAN2_PI -> binaryDecimal(ops) { y, x -> atan2Pi(y, x, ctx, status) }
            Operation.POW -> binaryDecimal(ops) { x, y -> pow(x, y, ctx, status) }
            Operation.POWR -> binaryDecimal(ops) { x, y -> powr(x, y, ctx, status) }
            Operation.POWN -> binaryDecimalWithInt(ops) { x, n -> pown(x, n, ctx, status) }

            Operation.COMPARE_TO -> Answer.WholeNumber(ops[0].compareTo(ops[1]).sign.toLong())
            Operation.IEEE_EQUALS -> binaryPredicate(ops, Decimal128::ieeeEquals)
            Operation.TOTAL_ORDER_COMPARE -> Answer.WholeNumber(Decimal128.TotalOrder.compare(ops[0], ops[1]).toLong())
            Operation.TOTAL_ORDER_MAG_COMPARE -> Answer.WholeNumber(Decimal128.TotalOrderMag.compare(ops[0], ops[1]).toLong())
            Operation.SAME_QUANTUM -> binaryPredicate(ops, Decimal128::sameQuantum)

            Operation.COMPARE_QUIET_EQUAL -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietEqual)
            Operation.COMPARE_QUIET_GREATER -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietGreater)
            Operation.COMPARE_QUIET_GREATER_EQUAL -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietGreaterEqual)
            Operation.COMPARE_QUIET_GREATER_UNORDERED -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietGreaterUnordered)
            Operation.COMPARE_QUIET_LESS -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietLess)
            Operation.COMPARE_QUIET_LESS_EQUAL -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietLessEqual)
            Operation.COMPARE_QUIET_LESS_UNORDERED -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietLessUnordered)
            Operation.COMPARE_QUIET_NOT_EQUAL -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietNotEqual)
            Operation.COMPARE_QUIET_NOT_GREATER -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietNotGreater)
            Operation.COMPARE_QUIET_NOT_LESS -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietNotLess)
            Operation.COMPARE_QUIET_ORDERED -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietOrdered)
            Operation.COMPARE_QUIET_UNORDERED -> binaryPredicate(ops, ctx, status, Decimal128::compareQuietUnordered)

            Operation.COMPARE_SIGNALING_EQUAL -> binaryPredicate(ops, ctx, status, Decimal128::compareSignalingEqual)
            Operation.COMPARE_SIGNALING_GREATER -> binaryPredicate(ops, ctx, status, Decimal128::compareSignalingGreater)
            Operation.COMPARE_SIGNALING_GREATER_EQUAL -> binaryPredicate(ops, ctx, status, Decimal128::compareSignalingGreaterEqual)
            Operation.COMPARE_SIGNALING_GREATER_UNORDERED -> binaryPredicate(ops, ctx, status, Decimal128::compareSignalingGreaterUnordered)
            Operation.COMPARE_SIGNALING_LESS -> binaryPredicate(ops, ctx, status, Decimal128::compareSignalingLess)
            Operation.COMPARE_SIGNALING_LESS_EQUAL -> binaryPredicate(ops, ctx, status, Decimal128::compareSignalingLessEqual)
            Operation.COMPARE_SIGNALING_LESS_UNORDERED -> binaryPredicate(ops, ctx, status, Decimal128::compareSignalingLessUnordered)
            Operation.COMPARE_SIGNALING_NOT_EQUAL -> binaryPredicate(ops, ctx, status, Decimal128::compareSignalingNotEqual)
            Operation.COMPARE_SIGNALING_NOT_GREATER -> binaryPredicate(ops, ctx, status, Decimal128::compareSignalingNotGreater)
            Operation.COMPARE_SIGNALING_NOT_LESS -> binaryPredicate(ops, ctx, status, Decimal128::compareSignalingNotLess)

            Operation.MAXIMUM_NUMBER -> binaryDecimal(ops) { x, y -> maximumNumber(x, y, ctx, status) }
            Operation.MINIMUM_NUMBER -> binaryDecimal(ops) { x, y -> minimumNumber(x, y, ctx, status) }
            Operation.MAXIMUM_MAGNITUDE_NUMBER -> binaryDecimal(ops) { x, y -> maximumMagnitudeNumber(x, y, ctx, status) }
            Operation.MINIMUM_MAGNITUDE_NUMBER -> binaryDecimal(ops) { x, y -> minimumMagnitudeNumber(x, y, ctx, status) }
            Operation.MAXIMUM -> binaryDecimal(ops) { x, y -> maximum(x, y, ctx, status) }
            Operation.MINIMUM -> binaryDecimal(ops) { x, y -> minimum(x, y, ctx, status) }
            Operation.MAXIMUM_MAGNITUDE -> binaryDecimal(ops) { x, y -> maximumMagnitude(x, y, ctx, status) }
            Operation.MINIMUM_MAGNITUDE -> binaryDecimal(ops) { x, y -> minimumMagnitude(x, y, ctx, status) }

            Operation.QUANTIZE -> binaryDecimal(ops) { x, y -> quantize(x, y, ctx, status) }
            Operation.TRIM -> unaryDecimal(ops) { x -> trim(x, ctx, status) }
            Operation.SCALE_B -> binaryDecimal(ops) { x, y -> scaleB(x, y, ctx, status) }
            Operation.SCALE_B_INT -> binaryDecimalWithInt(ops) { x, n -> scaleB(x, n, ctx, status) }
            Operation.LOG_B -> unaryDecimal(ops) { x -> logB(x, ctx, status) }

            Operation.ROUND_TO_INTEGRAL_EXACT -> unaryDecimal(ops) { x -> roundToIntegralExact(x, ctx, status) }
            Operation.ROUND_TO_INTEGRAL -> unaryDecimal(ops) { x -> roundToIntegral(x, mode, ctx, status) }

            Operation.NEXT_UP -> unaryDecimal(ops) { x -> nextUp(x, ctx, status) }
            Operation.NEXT_DOWN -> unaryDecimal(ops) { x -> nextDown(x, ctx, status) }

            Operation.CLASSIFY -> Answer.WholeNumber(ops[0].classify().ordinal.toLong())
            Operation.IS_NAN -> unaryPredicate(ops, Decimal128::isNaN)
            Operation.IS_INFINITE -> unaryPredicate(ops, Decimal128::isInfinite)
            Operation.IS_FINITE -> unaryPredicate(ops, Decimal128::isFinite)
            Operation.IS_NORMAL -> unaryPredicate(ops, Decimal128::isNormal)
            Operation.IS_SUBNORMAL -> unaryPredicate(ops, Decimal128::isSubnormal)
            Operation.IS_ZERO -> unaryPredicate(ops, Decimal128::isZero)
            Operation.IS_NEGATIVE -> unaryPredicate(ops, Decimal128::isNegative)
            Operation.IS_CANONICAL -> unaryPredicate(ops, Decimal128::isCanonical)
            Operation.IS_SIGNALING_NAN -> unaryPredicate(ops, Decimal128::isSignalingNaN)

            Operation.GET_PAYLOAD -> unaryDecimal(ops) { x -> getPayload(x) }
            Operation.SET_PAYLOAD -> unaryDecimal(ops) { x -> setPayload(x) }
            Operation.SET_PAYLOAD_SIGNALING -> unaryDecimal(ops) { x -> setPayloadSignaling(x) }
            Operation.QUIET_NAN -> unaryDecimal(ops) { x -> x.quietNaN() }

            Operation.TO_SCIENTIFIC_STRING -> Answer.Text(ops[0].toScientificString())
            Operation.TO_PLAIN_STRING -> Answer.Text(ops[0].toPlainString())
            Operation.PARSE_OR_NULL ->
                Decimal128.parseOrNull(ops.text(0), ctx, status)?.let { Answer.Decimal(it) } ?: Answer.Rejected
            Operation.FROM_DPD_BITS -> ops.encoding(0).let { Answer.Decimal(Decimal128.fromDpdBits(it.high, it.low)) }
            Operation.TO_DPD_BITS -> ops[0].toDpdBits().let { (high, low) -> Answer.Encoding(high, low) }
            Operation.FROM_BITS -> ops.encoding(0).let { Answer.Decimal(Decimal128.fromBits(it.high, it.low)) }
            Operation.TO_BITS -> ops[0].toBits().let { (high, low) -> Answer.Encoding(high, low) }

            Operation.TO_BYTE -> Answer.WholeNumber(ops[0].toByte(mode, signalInexact = false, ctx, status).toLong())
            Operation.TO_SHORT -> Answer.WholeNumber(ops[0].toShort(mode, signalInexact = false, ctx, status).toLong())
            Operation.TO_INT -> Answer.WholeNumber(ops[0].toInt(mode, signalInexact = false, ctx, status).toLong())
            Operation.TO_LONG -> Answer.WholeNumber(ops[0].toLong(mode, signalInexact = false, ctx, status))
            Operation.TO_UBYTE -> Answer.UnsignedWholeNumber(ops[0].toUByte(mode, signalInexact = false, ctx, status).toULong())
            Operation.TO_USHORT -> Answer.UnsignedWholeNumber(ops[0].toUShort(mode, signalInexact = false, ctx, status).toULong())
            Operation.TO_UINT -> Answer.UnsignedWholeNumber(ops[0].toUInt(mode, signalInexact = false, ctx, status).toULong())
            Operation.TO_ULONG -> Answer.UnsignedWholeNumber(ops[0].toULong(mode, signalInexact = false, ctx, status))
            Operation.TO_BYTE_EXACT -> Answer.WholeNumber(ops[0].toByte(mode, signalInexact = true, ctx, status).toLong())
            Operation.TO_SHORT_EXACT -> Answer.WholeNumber(ops[0].toShort(mode, signalInexact = true, ctx, status).toLong())
            Operation.TO_INT_EXACT -> Answer.WholeNumber(ops[0].toInt(mode, signalInexact = true, ctx, status).toLong())
            Operation.TO_LONG_EXACT -> Answer.WholeNumber(ops[0].toLong(mode, signalInexact = true, ctx, status))
            Operation.TO_UBYTE_EXACT -> Answer.UnsignedWholeNumber(ops[0].toUByte(mode, signalInexact = true, ctx, status).toULong())
            Operation.TO_USHORT_EXACT -> Answer.UnsignedWholeNumber(ops[0].toUShort(mode, signalInexact = true, ctx, status).toULong())
            Operation.TO_UINT_EXACT -> Answer.UnsignedWholeNumber(ops[0].toUInt(mode, signalInexact = true, ctx, status).toULong())
            Operation.TO_ULONG_EXACT -> Answer.UnsignedWholeNumber(ops[0].toULong(mode, signalInexact = true, ctx, status))
            Operation.TO_FLOAT -> Answer.Binary32(ops[0].toFloat(ctx, status).toRawBits())
            Operation.TO_DOUBLE -> Answer.Binary64(ops[0].toDouble(ctx, status).toRawBits())
            Operation.FROM_FLOAT -> Answer.Decimal(Decimal128.fromFloat(ops.binary32(0), ctx, status))
            Operation.FROM_DOUBLE -> Answer.Decimal(Decimal128.fromDouble(ops.binary64(0), ctx, status))
            Operation.FROM_INT -> Answer.Decimal(Decimal128.fromInt(ops.wholeNumber(0).toInt()))
            Operation.FROM_LONG -> Answer.Decimal(Decimal128.fromLong(ops.wholeNumber(0)))
            Operation.FROM_UINT -> Answer.Decimal(Decimal128.fromUInt(ops.unsignedWholeNumber(0).toUInt()))
            Operation.FROM_ULONG -> Answer.Decimal(Decimal128.fromULong(ops.unsignedWholeNumber(0)))

            Operation.QUANTUM -> unaryDecimal(ops) { x -> quantum(x, ctx, status) }
            Operation.TOTAL_ORDER -> binaryPredicate(ops, ::totalOrder)
            Operation.TOTAL_ORDER_MAG -> binaryPredicate(ops, ::totalOrderMag)
            Operation.RADIX -> Answer.WholeNumber(Decimal128.RADIX.toLong())
            Operation.IS_754_VERSION_1985 -> Answer.Bool(Decimal128.IS_754_VERSION_1985)
            Operation.IS_754_VERSION_2008 -> Answer.Bool(Decimal128.IS_754_VERSION_2008)
            Operation.IS_754_VERSION_2019 -> Answer.Bool(Decimal128.IS_754_VERSION_2019)

            null -> error("${tc.id} has no operation, so its parser should have skipped it")
        }
    }

    private fun scaledProduct(p: ScaledProduct): Answer = Answer.ScaledProduct(p.product, p.scale)

    private inline fun unaryDecimal(
        ops: Operands,
        op: (Decimal128) -> Decimal128,
    ): Answer = Answer.Decimal(op(ops[0]))

    private inline fun binaryDecimal(
        ops: Operands,
        op: (Decimal128, Decimal128) -> Decimal128,
    ): Answer = Answer.Decimal(op(ops[0], ops[1]))

    private inline fun binaryDecimalWithInt(
        ops: Operands,
        op: (Decimal128, Int) -> Decimal128,
    ): Answer {
        // Intel's scalbln takes a Long, but denary's scaleB takes an Int.
        // Clamping changes nothing, because an n that large overflows or
        // underflows anyway.
        val n = ops.wholeNumber(1).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
        return Answer.Decimal(op(ops[0], n))
    }

    private inline fun unaryPredicate(
        ops: Operands,
        pred: (Decimal128) -> Boolean,
    ): Answer = Answer.Bool(pred(ops[0]))

    private inline fun binaryPredicate(
        ops: Operands,
        pred: (Decimal128, Decimal128) -> Boolean,
    ): Answer = Answer.Bool(pred(ops[0], ops[1]))

    private inline fun binaryPredicate(
        ops: Operands,
        ctx: Decimal128Context,
        status: Decimal128Status,
        pred: Decimal128.(Decimal128, Decimal128Context, Decimal128Status?) -> Boolean,
    ): Answer = Answer.Bool(ops[0].pred(ops[1], ctx, status))

    private fun marginClass(margin: Margin?): String = when (margin) {
        null -> ""
        Margin.Exact -> "EXACT"
        Margin.Tie -> "TIE"
        is Margin.Ulps -> when {
            margin.value > 0.01 -> "EASY"
            margin.value > 1e-6 -> "MODERATE"
            margin.value > 1e-34 -> "HARD"
            else -> "TMD"
        }
    }
}

/** A case this platform can't run, which is skipped and not counted as an error. */
private class CannotRunHere(val reason: String) : Exception(reason)

/**
 * The operands of a case.
 */
private class Operands(private val operands: List<TestOperand>) {
    operator fun get(i: Int): Decimal128 = (operands[i] as TestOperand.Decimal).value

    fun vector(i: Int): List<Decimal128> = (operands[i] as TestOperand.Vector).values

    fun wholeNumber(i: Int): Long = (operands[i] as TestOperand.WholeNumber).value

    fun unsignedWholeNumber(i: Int): ULong = (operands[i] as TestOperand.UnsignedWholeNumber).value

    fun encoding(i: Int): TestOperand.Encoding = operands[i] as TestOperand.Encoding

    fun text(i: Int): String = (operands[i] as TestOperand.Text).rawText

    // Some platforms can't hold every bit pattern. On JS a Float is widened to
    // a double the moment it is read, and that turns a signaling NaN into a
    // quiet one. Such a case can't be run there, so we skip it.
    fun binary32(i: Int): Float {
        val operand = operands[i] as TestOperand.Binary32
        val f = Float.fromBits(operand.bits)
        if (f.toRawBits() != operand.bits) {
            throw CannotRunHere("This platform can't hold the Float ${operand.rawText}")
        }
        return f
    }

    fun binary64(i: Int): Double {
        val operand = operands[i] as TestOperand.Binary64
        val d = Double.fromBits(operand.bits)
        if (d.toRawBits() != operand.bits) {
            throw CannotRunHere("This platform can't hold the Double ${operand.rawText}")
        }
        return d
    }
}
