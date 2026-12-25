package io.github.gmulders.denary.testrunner.parse

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.testrunner.model.Operation
import io.github.gmulders.denary.testrunner.model.SignalPolicy
import io.github.gmulders.denary.testrunner.model.TestOperand
import io.github.gmulders.denary.testrunner.model.Answer
import io.github.gmulders.denary.testrunner.model.TestResult
import io.github.gmulders.denary.testrunner.model.TestSource
import io.github.gmulders.denary.testrunner.model.TestCase

/**
 * Parse Intel DFP Math Library `readtest.in`.
 *
 * The file tests Intel's C library in every format at once. Only the lines for
 * decimal128 are kept: the `bid128_*` lines, the conversions to bid128 from a
 * Float or Double, the ones to and from DPD bits, and the ones from a string
 * with C's strtod.
 *
 * Format: `<op> <rounding> <operand>... <result> <flags> [<notes>] [-- <comment>]`
 */
object IntelParser {

    fun parse(lines: List<String>, fileName: String = "readtest.in"): List<TestCase> =
        lines.mapIndexedNotNull { index, line -> parseLine(line, fileName, index + 1) }

    private fun parseLine(line: String, fileName: String, lineNumber: Int): TestCase? {
        val (notes, tokens) = line.substringBefore("--").replace(STRING_PREFIX, "").trim().split(WHITESPACE)
            .partition { '=' in it || it == "underflow_before_only" || it == "undefrlow_before_only" }
        val rawOp = tokens[0]
        val fixedRounding = FIXED_ROUNDING[rawOp]
        val operation = fixedRounding?.first ?: OP_MAP[rawOp]
        if (operation == null && rawOp !in NOT_IN_DENARY) return null

        require(tokens.size >= 4) { "$fileName:$lineNumber is too short: $line" }
        val columnMode = requireNotNull(ROUNDINGS[tokens[1]]) { "$fileName:$lineNumber has no rounding: $line" }
        val flags = requireNotNull(tokens.last().removePrefix("0x").toIntOrNull(16)) {
            "$fileName:$lineNumber has no flags: $line"
        }
        val operandTokens = tokens.subList(2, tokens.size - 2)
        val resultToken = tokens[tokens.size - 2]

        val operands = operandTokens.mapIndexed { i, token -> readOperand(token, operandKind(operation, i)) }
        val answer = readResult(resultToken, operation)

        val skipReason = when {
            operation == null -> "denary has no $rawOp"
            "longintsize=32" in notes -> "Intel runs this line with a 32-bit long"
            operandTokens.size < operandCount(operation) ->
                "$rawOp takes ${operandCount(operation)} operands, and the line has ${operandTokens.size}"
            null in operands || answer == null -> "A value on this line does not have 128 bits"
            operation == Operation.PARSE_OR_NULL && operandTokens[0] == "NULL" ->
                "NULL stands for a null pointer, which a Kotlin string cannot be"
            else -> null
        }

        return TestCase(
            id = "intel:$rawOp:$lineNumber",
            source = TestSource.INTEL,
            operation = operation,
            // A value that does not have 128 bits is kept as its text. The line
            // is skipped, so the text is only there for the report.
            operands = operands.mapIndexed { i, operand -> operand ?: TestOperand.Text(operandTokens[i]) },
            expectedResult = TestResult(answer ?: Answer.Text(resultToken), resultToken),
            expectedSignals = signalsOf(flags),
            roundingMode = columnMode,
            modeArgument = fixedRounding?.second,
            signalPolicy = SignalPolicy.IEEE_SUBSET,
            label = fileName,
            lineNumber = lineNumber,
            rawOperation = rawOp,
            skipReason = skipReason,
        ).withNumberForLoneSignalingNaN().withNearestIntLimit().withEitherQuantum()
    }

    private fun TestCase.withNearestIntLimit(): TestCase {
        // For an integer conversion out of range, IEEE raises INVALID but
        // leaves the value to the implementation. Intel answers with its
        // integer indefinite, and denary with the nearest limit, as Kotlin's
        // Double.toInt does. So we expect the nearest limit. It is worked out
        // here and not taken from denary, so the case still checks denary's
        // answer.
        if (Signal.INVALID_OPERATION !in expectedSignals) return this
        val input = (operands.firstOrNull() as? TestOperand.Decimal)?.value ?: return this
        val limit = nearestIntLimit(operation, input) ?: return this
        return copy(expectedResult = TestResult(readAnswer(operation, limit), limit))
    }

    private fun nearestIntLimit(operation: Operation?, input: Decimal128): String? {
        val (min, max) = when (operation) {
            Operation.TO_BYTE, Operation.TO_BYTE_EXACT -> Byte.MIN_VALUE.toString() to Byte.MAX_VALUE.toString()
            Operation.TO_SHORT, Operation.TO_SHORT_EXACT -> Short.MIN_VALUE.toString() to Short.MAX_VALUE.toString()
            Operation.TO_INT, Operation.TO_INT_EXACT -> Int.MIN_VALUE.toString() to Int.MAX_VALUE.toString()
            Operation.TO_LONG, Operation.TO_LONG_EXACT -> Long.MIN_VALUE.toString() to Long.MAX_VALUE.toString()
            Operation.TO_UBYTE, Operation.TO_UBYTE_EXACT -> "0" to UByte.MAX_VALUE.toString()
            Operation.TO_USHORT, Operation.TO_USHORT_EXACT -> "0" to UShort.MAX_VALUE.toString()
            Operation.TO_UINT, Operation.TO_UINT_EXACT -> "0" to UInt.MAX_VALUE.toString()
            Operation.TO_ULONG, Operation.TO_ULONG_EXACT -> "0" to ULong.MAX_VALUE.toString()
            else -> return null
        }
        return when {
            input.isNaN -> "0"
            input.isNegative -> min
            else -> max
        }
    }

    // When x and y are equal in value and have the same sign, min and max may
    // return either of them (IEEE 754-2019 section 9.6), and so either quantum.
    // Intel doesn't always pick the one we pick, so only the value has to match.
    private fun TestCase.withEitherQuantum(): TestCase {
        val (x, y) = minMaxOperands() ?: return this
        return copy(valueOnly = x.isFinite && y.isFinite && x == y && x.isNegative == y.isNegative)
    }

    private fun signalsOf(flags: Int): Set<Signal> = buildSet {
        if (flags and 0x01 != 0) add(Signal.INVALID_OPERATION)
        // 0x02 says that an operand was subnormal. Our SUBNORMAL is about the
        // result, so it does not match, and the bit is left out.
        if (flags and 0x04 != 0) add(Signal.DIVISION_BY_ZERO)
        if (flags and 0x08 != 0) add(Signal.OVERFLOW)
        if (flags and 0x10 != 0) add(Signal.UNDERFLOW)
        if (flags and 0x20 != 0) add(Signal.INEXACT)
    }

    private fun readOperand(token: String, kind: OperandKind): TestOperand? = when (kind) {
        OperandKind.DECIMAL -> readDecimal(token)?.let { TestOperand.Decimal(it, token) }
        OperandKind.WHOLE_NUMBER -> TestOperand.WholeNumber(token.toLong(), token)
        OperandKind.UNSIGNED_WHOLE_NUMBER -> TestOperand.UnsignedWholeNumber(token.toULong(), token)
        OperandKind.BINARY32 -> TestOperand.Binary32(binary32Bits(token), token)
        OperandKind.BINARY64 -> TestOperand.Binary64(binary64Bits(token), token)
        OperandKind.ENCODING -> readBits(token)?.let { (high, low) -> TestOperand.Encoding(high, low, token) }
        OperandKind.TEXT -> TestOperand.Text(if (token == "EMPTY") "" else token)
        OperandKind.VECTOR -> throw IllegalArgumentException("Intel has no vector operands")
    }

    private fun readResult(token: String, operation: Operation?): Answer? = when (resultKind(operation)) {
        ResultKind.DECIMAL -> readDecimal(token)?.let { Answer.Decimal(it) }
        ResultKind.BINARY32 -> Answer.Binary32(binary32Bits(token))
        ResultKind.BINARY64 -> Answer.Binary64(binary64Bits(token))
        ResultKind.ENCODING -> readBits(token)?.let { (high, low) -> Answer.Encoding(high, low) }
        ResultKind.WHOLE_NUMBER -> Answer.WholeNumber(
            if (token.startsWith("[")) token.removeSurrounding("[", "]").toUInt(16).toInt().toLong()
            else token.toLong()
        )
        // Intel prints an unsigned result as the signed number with the same
        // bits, so a uint32 of 2^31 or more comes out negative, and so does a
        // uint64 of 2^63 or more.
        ResultKind.UNSIGNED_WHOLE_NUMBER -> Answer.UnsignedWholeNumber(
            when {
                !token.startsWith("-") -> token.toULong()
                operation == Operation.TO_ULONG || operation == Operation.TO_ULONG_EXACT -> token.toLong().toULong()
                else -> token.toInt().toUInt().toULong()
            }
        )
        ResultKind.TEXT -> Answer.Text(
            when (val text = token.removePrefix("+")) {
                "Inf" -> "Infinity"
                "-Inf" -> "-Infinity"
                "SNaN" -> "sNaN"
                "-SNaN" -> "-sNaN"
                else -> text
            }
        )
        else -> readAnswer(operation, token)
    }

    private fun readDecimal(token: String): Decimal128? = when {
        token.startsWith("[") -> readBits(token)?.let { (high, low) -> Decimal128.fromBits(high, low) }
        token == "QNaN" -> Decimal128.NaN
        else -> Decimal128.parse(token)
    }

    // The bits of a value in brackets, or null when there are not 128 of them.
    private fun readBits(token: String): Pair<ULong, ULong>? {
        val hex = token.removeSurrounding("[", "]").replace(",", "")
        if (hex.length != 32) return null
        return hex.substring(0, 16).toULong(16) to hex.substring(16).toULong(16)
    }

    private fun binary32Bits(token: String): Int =
        if (token.startsWith("[")) token.removeSurrounding("[", "]").toUInt(16).toInt()
        else token.toFloat().toRawBits()

    private fun binary64Bits(token: String): Long =
        if (token.startsWith("[")) token.removeSurrounding("[", "]").toULong(16).toLong()
        else token.toDouble().toRawBits()

    private val WHITESPACE = Regex("\\s+")
    private val STRING_PREFIX = Regex("str_prefix=\\|[^|]*\\|")

    private val ROUNDINGS = mapOf(
        "0" to RoundingMode.HALF_EVEN,
        "1" to RoundingMode.TOWARD_NEGATIVE,
        "2" to RoundingMode.TOWARD_POSITIVE,
        "3" to RoundingMode.TOWARD_ZERO,
        "4" to RoundingMode.HALF_AWAY,
    )

    private val OP_MAP: Map<String, Operation> = buildMap {
        put("bid128_add", Operation.ADD)
        put("bid128_sub", Operation.SUBTRACT)
        put("bid128_mul", Operation.MULTIPLY)
        put("bid128_div", Operation.DIVIDE)
        put("bid128_fma", Operation.FMA)
        put("bid128_rem", Operation.REMAINDER)
        put("bid128_sqrt", Operation.SQRT)
        put("bid128_exp", Operation.EXP)
        put("bid128_log", Operation.LN)
        put("bid128_log10", Operation.LOG10)
        put("bid128_log2", Operation.LOG2)
        put("bid128_log1p", Operation.LOGP1)
        put("bid128_expm1", Operation.EXPM1)
        put("bid128_exp10", Operation.EXP10)
        put("bid128_exp2", Operation.EXP2)
        put("bid128_cbrt", Operation.CBRT)
        put("bid128_hypot", Operation.HYPOT)
        put("bid128_sin", Operation.SIN)
        put("bid128_cos", Operation.COS)
        put("bid128_tan", Operation.TAN)
        put("bid128_asin", Operation.ASIN)
        put("bid128_acos", Operation.ACOS)
        put("bid128_atan", Operation.ATAN)
        put("bid128_atan2", Operation.ATAN2)
        put("bid128_sinh", Operation.SINH)
        put("bid128_cosh", Operation.COSH)
        put("bid128_tanh", Operation.TANH)
        put("bid128_asinh", Operation.ASINH)
        put("bid128_acosh", Operation.ACOSH)
        put("bid128_atanh", Operation.ATANH)
        put("bid128_pow", Operation.POW)

        // Intel's abs and negate only change the sign bit and raise nothing,
        // which makes them the quiet abs and negate of section 5.5.1 and not
        // the arithmetic GDA ones.
        put("bid128_abs", Operation.ABS)
        put("bid128_negate", Operation.NEGATE)
        put("bid128_copySign", Operation.COPY_SIGN)

        put("bid128_quiet_equal", Operation.COMPARE_QUIET_EQUAL)
        put("bid128_quiet_greater", Operation.COMPARE_QUIET_GREATER)
        put("bid128_quiet_greater_equal", Operation.COMPARE_QUIET_GREATER_EQUAL)
        put("bid128_quiet_greater_unordered", Operation.COMPARE_QUIET_GREATER_UNORDERED)
        put("bid128_quiet_less", Operation.COMPARE_QUIET_LESS)
        put("bid128_quiet_less_equal", Operation.COMPARE_QUIET_LESS_EQUAL)
        put("bid128_quiet_less_unordered", Operation.COMPARE_QUIET_LESS_UNORDERED)
        put("bid128_quiet_not_equal", Operation.COMPARE_QUIET_NOT_EQUAL)
        put("bid128_quiet_not_greater", Operation.COMPARE_QUIET_NOT_GREATER)
        put("bid128_quiet_not_less", Operation.COMPARE_QUIET_NOT_LESS)
        put("bid128_quiet_ordered", Operation.COMPARE_QUIET_ORDERED)
        put("bid128_quiet_unordered", Operation.COMPARE_QUIET_UNORDERED)

        put("bid128_signaling_greater", Operation.COMPARE_SIGNALING_GREATER)
        put("bid128_signaling_greater_equal", Operation.COMPARE_SIGNALING_GREATER_EQUAL)
        put("bid128_signaling_greater_unordered", Operation.COMPARE_SIGNALING_GREATER_UNORDERED)
        put("bid128_signaling_less", Operation.COMPARE_SIGNALING_LESS)
        put("bid128_signaling_less_equal", Operation.COMPARE_SIGNALING_LESS_EQUAL)
        put("bid128_signaling_less_unordered", Operation.COMPARE_SIGNALING_LESS_UNORDERED)
        put("bid128_signaling_not_greater", Operation.COMPARE_SIGNALING_NOT_GREATER)
        put("bid128_signaling_not_less", Operation.COMPARE_SIGNALING_NOT_LESS)

        put("bid128_totalOrder", Operation.TOTAL_ORDER)
        put("bid128_totalOrderMag", Operation.TOTAL_ORDER_MAG)
        put("bid128_sameQuantum", Operation.SAME_QUANTUM)

        put("bid128_quantize", Operation.QUANTIZE)
        put("bid128_quantum", Operation.QUANTUM)
        put("bid128_scalbn", Operation.SCALE_B_INT)
        put("bid128_scalbln", Operation.SCALE_B_INT)
        put("bid128_ldexp", Operation.SCALE_B_INT)
        put("bid128_logb", Operation.LOG_B)

        put("bid128_round_integral_exact", Operation.ROUND_TO_INTEGRAL_EXACT)
        put("bid128_nearbyint", Operation.ROUND_TO_INTEGRAL)

        put("bid128_lrint", Operation.TO_LONG_EXACT)
        put("bid128_llrint", Operation.TO_LONG_EXACT)

        put("bid128_nextup", Operation.NEXT_UP)
        put("bid128_nextdown", Operation.NEXT_DOWN)

        put("bid128_maxnum", Operation.MAXIMUM_NUMBER)
        put("bid128_minnum", Operation.MINIMUM_NUMBER)
        put("bid128_maxnum_mag", Operation.MAXIMUM_MAGNITUDE_NUMBER)
        put("bid128_minnum_mag", Operation.MINIMUM_MAGNITUDE_NUMBER)

        put("bid128_fmod", Operation.FMOD)
        put("bid128_radix", Operation.RADIX)
        put("bid128_class", Operation.CLASSIFY)
        put("bid128_isNaN", Operation.IS_NAN)
        put("bid128_isInf", Operation.IS_INFINITE)
        put("bid128_isFinite", Operation.IS_FINITE)
        put("bid128_isNormal", Operation.IS_NORMAL)
        put("bid128_isSubnormal", Operation.IS_SUBNORMAL)
        put("bid128_isZero", Operation.IS_ZERO)
        put("bid128_isSigned", Operation.IS_NEGATIVE)
        put("bid128_isCanonical", Operation.IS_CANONICAL)
        put("bid128_isSignaling", Operation.IS_SIGNALING_NAN)

        put("bid128_to_string", Operation.TO_SCIENTIFIC_STRING)
        put("bid128_from_string", Operation.PARSE_OR_NULL)
        put("bid_strtod128", Operation.PARSE_OR_NULL)
        put("bid_wcstod128", Operation.PARSE_OR_NULL)
        put("bid_dpd_to_bid128", Operation.FROM_DPD_BITS)
        put("bid_to_dpd128", Operation.TO_DPD_BITS)

        put("bid128_to_binary32", Operation.TO_FLOAT)
        put("bid128_to_binary64", Operation.TO_DOUBLE)
        put("binary32_to_bid128", Operation.FROM_FLOAT)
        put("binary64_to_bid128", Operation.FROM_DOUBLE)

        put("bid128_from_int32", Operation.FROM_INT)
        put("bid128_from_int64", Operation.FROM_LONG)
        put("bid128_from_uint32", Operation.FROM_UINT)
        put("bid128_from_uint64", Operation.FROM_ULONG)
    }

    private val NOT_IN_DENARY = setOf(
        "bid128_copy", "bid128_quantexp", "bid128_llquantexp", "bid128_ilogb", "bid128_nextafter", "bid128_nexttoward",
        "bid128_fdim", "bid128_frexp", "bid128_modf", "bid128_inf", "bid128_nan",
        "bid128_erf", "bid128_erfc", "bid128_tgamma", "bid128_lgamma",
    )

    private val FIXED_ROUNDING: Map<String, Pair<Operation, RoundingMode>> = buildMap {
        put("bid128_round_integral_nearest_even", Operation.ROUND_TO_INTEGRAL to RoundingMode.HALF_EVEN)
        put("bid128_round_integral_nearest_away", Operation.ROUND_TO_INTEGRAL to RoundingMode.HALF_AWAY)
        put("bid128_round_integral_zero", Operation.ROUND_TO_INTEGRAL to RoundingMode.TOWARD_ZERO)
        put("bid128_round_integral_positive", Operation.ROUND_TO_INTEGRAL to RoundingMode.TOWARD_POSITIVE)
        put("bid128_round_integral_negative", Operation.ROUND_TO_INTEGRAL to RoundingMode.TOWARD_NEGATIVE)
        put("bid128_lround", Operation.TO_LONG to RoundingMode.HALF_AWAY)
        put("bid128_llround", Operation.TO_LONG to RoundingMode.HALF_AWAY)

        val widths = listOf(
            "int8" to (Operation.TO_BYTE to Operation.TO_BYTE_EXACT),
            "int16" to (Operation.TO_SHORT to Operation.TO_SHORT_EXACT),
            "int32" to (Operation.TO_INT to Operation.TO_INT_EXACT),
            "int64" to (Operation.TO_LONG to Operation.TO_LONG_EXACT),
            "uint8" to (Operation.TO_UBYTE to Operation.TO_UBYTE_EXACT),
            "uint16" to (Operation.TO_USHORT to Operation.TO_USHORT_EXACT),
            "uint32" to (Operation.TO_UINT to Operation.TO_UINT_EXACT),
            "uint64" to (Operation.TO_ULONG to Operation.TO_ULONG_EXACT),
        )
        val roundings = listOf(
            "rnint" to RoundingMode.HALF_EVEN,
            "rninta" to RoundingMode.HALF_AWAY,
            "int" to RoundingMode.TOWARD_ZERO,
            "ceil" to RoundingMode.TOWARD_POSITIVE,
            "floor" to RoundingMode.TOWARD_NEGATIVE,
        )
        for ((width, operations) in widths) {
            for ((suffix, mode) in roundings) {
                put("bid128_to_${width}_$suffix", operations.first to mode)
                put("bid128_to_${width}_x$suffix", operations.second to mode)
            }
        }
    }
}
