package io.github.gmulders.denary.testrunner.parse

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.quantize.roundToIntegral
import io.github.gmulders.denary.testrunner.model.Operation
import io.github.gmulders.denary.testrunner.model.SignalPolicy
import io.github.gmulders.denary.testrunner.model.TestOperand
import io.github.gmulders.denary.testrunner.model.Answer
import io.github.gmulders.denary.testrunner.model.TestResult
import io.github.gmulders.denary.testrunner.model.TestSource
import io.github.gmulders.denary.testrunner.model.TestCase

/**
 * Parse the Cowlishaw dectest corpus.
 *
 * A file can pull in other files with a `dectest:` line, and those are read
 * too. Only the cases in the decimal128 context are kept, where the
 * precision, the exponent range and clamping all match decimal128.
 */
object DecTestCorpusParser {

    fun parse(
        rootFileName: String,
        fileProvider: (String) -> String?,
    ): List<TestCase> {
        val visited = mutableSetOf<String>()
        val allCases = mutableListOf<TestCase>()

        fun process(fileName: String) {
            if (!visited.add(fileName)) return
            val content = requireNotNull(fileProvider(fileName)) { "dectest file $fileName is missing" }
            val parser = FileParser()
            val cases = parser.parse(content, fileName)
            allCases.addAll(cases)
            for (include in parser.includes) process(include)
        }

        process(rootFileName)
        return allCases
    }

    private class FileParser {
        var context = Context()
        val includes = mutableListOf<String>()

        fun parse(content: String, fileName: String): List<TestCase> =
            content.lines().flatMapIndexed { index, rawLine ->
                val line = stripComment(rawLine).trim()
                when {
                    line.isEmpty() -> emptyList()
                    tryParseDirective(line) -> emptyList()
                    else -> parseTestLine(line, fileName, index + 1)
                }
            }

        private fun stripComment(line: String): String {
            var inQuote = false
            var quoteChar = ' '
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                if (inQuote) {
                    if (ch == quoteChar) {
                        if (i + 1 < line.length && line[i + 1] == quoteChar) { i += 2; continue }
                        inQuote = false
                    }
                } else {
                    if (ch == '\'' || ch == '"') { inQuote = true; quoteChar = ch }
                    else if (ch == '-' && i + 1 < line.length && line[i + 1] == '-') return line.substring(0, i)
                }
                i++
            }
            return line
        }

        private fun tokenize(line: String): List<String> {
            val tokens = mutableListOf<String>()
            var i = 0
            val len = line.length
            while (i < len) {
                while (i < len && line[i] == ' ') i++
                if (i >= len) break
                val ch = line[i]
                if (ch == '\'' || ch == '"') {
                    i++
                    val sb = StringBuilder()
                    while (i < len) {
                        val c = line[i]
                        if (c == ch) {
                            if (i + 1 < len && line[i + 1] == ch) { sb.append(ch); i += 2; continue }
                            i++; break
                        }
                        sb.append(c); i++
                    }
                    tokens.add(sb.toString())
                } else {
                    val start = i
                    while (i < len && line[i] != ' ') i++
                    tokens.add(line.substring(start, i))
                }
            }
            return tokens
        }

        private fun tryParseDirective(line: String): Boolean {
            val tokens = tokenize(line)
            if (tokens.size < 2) return false
            val keyword = tokens[0].lowercase()
            if (!keyword.endsWith(':')) return false
            val value = tokens[1]
            when (keyword.dropLast(1)) {
                "precision" -> context = context.copy(precision = value.toInt())
                "rounding" -> context = context.copy(rounding = value.lowercase())
                "maxexponent" -> context = context.copy(maxExponent = value.toInt())
                "minexponent" -> context = context.copy(minExponent = value.toInt())
                "clamp" -> context = context.copy(clamp = value == "1")
                "dectest" -> includes.add(value)
                "version", "extended" -> {}
                else -> throw IllegalArgumentException("Unknown context line: $line")
            }
            return true
        }

        private fun parseTestLine(line: String, fileName: String, lineNum: Int): List<TestCase> {
            val tokens = tokenize(line)
            val arrowIdx = tokens.indexOf("->")
            require(arrowIdx >= 3 && arrowIdx < tokens.size - 1) { "$fileName:$lineNum is not a test: $line" }
            val resultAndConditions = tokens.subList(arrowIdx + 1, tokens.size)

            if (!context.isDecimal128) return emptyList()

            val id = tokens[0]
            val rawOp = tokens[1].lowercase()
            val operandTokens = tokens.subList(2, arrowIdx)
            val operation = when (rawOp) {
                in NOT_IN_DENARY -> null
                "apply" -> if (operandTokens[0].startsWith('#')) Operation.FROM_DPD_BITS else Operation.PARSE_OR_NULL
                "compare" -> if (anyNaN(operandTokens)) Operation.COMPARE_QUIET_UNORDERED else Operation.COMPARE_TO
                "comparesig" -> if (anyNaN(operandTokens)) Operation.COMPARE_SIGNALING_NOT_EQUAL else Operation.COMPARE_TO
                else -> OP_MAP[rawOp] ?: throw IllegalArgumentException("$fileName:$lineNum: unknown operation $rawOp")
            }
            val roundingMode = mapRounding(context.rounding)

            val operands = operandTokens.mapIndexed { i, token ->
                decTestOperand(token, operandKind(operation, i))
            }
            val expectedRaw = resultAndConditions[0]
            val conditions = resultAndConditions.drop(1).map { it.lowercase().replace('-', '_') }.toSet()

            // GDA turns a string that is not a number into NaN and raises
            // conversion_syntax. The denary parser rejects it instead and
            // raises nothing, so that is what we check.
            val rejected = "conversion_syntax" in conditions

            val skipReason = when {
                operation == null -> "denary does not have GDA's $rawOp"
                roundingMode == null -> "Rounding mode ${context.rounding} is not in IEEE 754-2019"
                // GDA's remainder gives up when the quotient has more than 34
                // digits. We run these cases through fmod, which has no such
                // limit, so the ones that expect GDA to give up do not apply.
                rawOp == "remainder" && "division_impossible" in conditions ->
                    "GDA's remainder gives up on a quotient of more than 34 digits"
                // GDA's scaleb only takes a whole N of at most 12356, and calls
                // any other invalid. IEEE has no such limit, so dectest has no
                // answer for us here.
                operation == Operation.SCALE_B && "invalid_operation" in conditions && gdaRejectsN(operands) ->
                    "GDA's scaleb only takes an N with exponent 0 and a magnitude of at most 12356"
                else -> null
            }

            val expectedAnswer = when {
                rejected -> Answer.Rejected
                operation == Operation.CLASSIFY -> Answer.WholeNumber(CLASS_STRING_TO_INT.getValue(expectedRaw).toLong())
                operation == Operation.COMPARE_QUIET_UNORDERED || operation == Operation.COMPARE_SIGNALING_NOT_EQUAL ->
                    Answer.Bool(true)
                expectedRaw.startsWith('#') -> readAnswer(operation, dpdValue(expectedRaw).toString())
                // GDA now and then answers NaN where IEEE gives a whole number,
                // like comparetotal with a missing operand. We keep such an
                // answer as text. It never matches, so the case fails unless an
                // override gives the IEEE answer.
                else -> runCatching { readAnswer(operation, expectedRaw) }.getOrElse { Answer.Text(expectedRaw) }
            }
            val expectedResult = TestResult(expectedAnswer, expectedRaw)

            val case = TestCase(
                id = "dectest:$id",
                source = TestSource.DECTEST,
                operation = operation,
                operands = operands,
                expectedResult = expectedResult,
                // GDA's apply also signals a subnormal value. fromDpdBits is a
                // quiet operation (section 5.5), so it signals nothing.
                expectedSignals = if (rejected || operation == Operation.FROM_DPD_BITS) emptySet()
                else conditions.mapTo(HashSet()) {
                    requireNotNull(SIGNAL_MAP[it]) { "$fileName:$lineNum: unknown condition $it" }
                },
                // A case in a rounding mode IEEE does not have is never run, so
                // the mode it carries here does not matter.
                roundingMode = roundingMode ?: RoundingMode.HALF_EVEN,
                signalPolicy = SignalPolicy.STRICT,
                label = fileName,
                lineNumber = lineNum,
                rawOperation = rawOp,
                skipReason = skipReason,
            ).withNumberForLoneSignalingNaN()

            // tosci reads a string and writes the value back. Writing it is a
            // case of its own.
            if (rawOp != "tosci" || rejected || skipReason != null) return listOf(case)
            val written = case.copy(
                id = "dectest:$id:write",
                operation = Operation.TO_SCIENTIFIC_STRING,
                operands = listOf(TestOperand.Decimal(Decimal128.parse(expectedRaw), expectedRaw)),
                expectedResult = TestResult(Answer.Text(expectedRaw), expectedRaw),
                expectedSignals = emptySet(),
            )
            return listOf(case, written)
        }
    }

    private fun anyNaN(tokens: List<String>): Boolean =
        tokens.any { (decTestOperand(it, OperandKind.DECIMAL) as TestOperand.Decimal).value.isNaN }

    private fun gdaRejectsN(operands: List<TestOperand>): Boolean {
        val x = (operands.getOrNull(0) as? TestOperand.Decimal)?.value ?: return false
        val n = (operands.getOrNull(1) as? TestOperand.Decimal)?.value ?: return false
        return !x.isNaN && n.isFinite && roundToIntegral(n, RoundingMode.TOWARD_ZERO).compareTo(n) == 0
    }

    private data class Context(
        val precision: Int = 9,
        val rounding: String = "half_even",
        val maxExponent: Int = 999,
        val minExponent: Int = -999,
        val clamp: Boolean = false,
    ) {
        val isDecimal128: Boolean
            get() = precision == 34 && maxExponent == 6144 && minExponent == -6143 && clamp
    }

    private fun mapRounding(keyword: String): RoundingMode? = when (keyword) {
        "half_even" -> RoundingMode.HALF_EVEN
        "half_up" -> RoundingMode.HALF_AWAY
        "down" -> RoundingMode.TOWARD_ZERO
        "ceiling" -> RoundingMode.TOWARD_POSITIVE
        "floor" -> RoundingMode.TOWARD_NEGATIVE
        else -> null
    }

    // dectest writes a value as its raw bits, # and 32 hex digits, in an
    // operand as well as in a result.
    private fun dpdBits(token: String): Pair<ULong, ULong> {
        val hex = token.substring(1)
        require(hex.length == 32) { "Hex with ${hex.length} digits not supported" }
        return hex.substring(0, 16).toULong(16) to hex.substring(16).toULong(16)
    }

    private fun dpdValue(token: String): Decimal128 = dpdBits(token).let { (high, low) -> Decimal128.fromDpdBits(high, low) }

    private fun decTestOperand(token: String, kind: OperandKind): TestOperand {
        // A # on its own stands for a missing operand. dectest expects NaN and
        // Invalid_operation for it, and a signaling NaN gives exactly that.
        if (token == "#") return TestOperand.Decimal(Decimal128.SIGNALING_NAN, token)
        // A # with hex digits is a decimal written as its bits. Only
        // fromDpdBits takes the bits themselves.
        if (token.startsWith('#')) {
            if (kind == OperandKind.ENCODING) return dpdBits(token).let { (high, low) -> TestOperand.Encoding(high, low, token) }
            return TestOperand.Decimal(dpdValue(token), token)
        }
        return when (kind) {
            OperandKind.DECIMAL -> TestOperand.Decimal(Decimal128.parse(token), token)
            OperandKind.WHOLE_NUMBER -> TestOperand.WholeNumber(token.toLong(), token)
            OperandKind.TEXT -> TestOperand.Text(token)
            else -> throw IllegalArgumentException("dectest has no $kind operands")
        }
    }

    private val SIGNAL_MAP = mapOf(
        "division_by_zero" to Signal.DIVISION_BY_ZERO,
        "division_impossible" to Signal.INVALID_OPERATION,
        "division_undefined" to Signal.INVALID_OPERATION,
        "inexact" to Signal.INEXACT,
        "invalid_operation" to Signal.INVALID_OPERATION,
        "overflow" to Signal.OVERFLOW,
        "rounded" to Signal.ROUNDED,
        "subnormal" to Signal.SUBNORMAL,
        "underflow" to Signal.UNDERFLOW,
        "clamped" to Signal.CLAMPED,
    )

    // dectest names the class, and Intel numbers it, in the order IEEE lists
    // the ten classes. The runner answers with the number.
    private val CLASS_STRING_TO_INT = mapOf(
        "sNaN" to 0, "NaN" to 1, "-Infinity" to 2, "-Normal" to 3,
        "-Subnormal" to 4, "-Zero" to 5, "+Zero" to 6, "+Subnormal" to 7,
        "+Normal" to 8, "+Infinity" to 9,
    )

    private val NOT_IN_DENARY = setOf(
        "divideint", "plus", "minus", "abs", "copy", "reduce", "nexttoward", "toeng",
        "and", "or", "xor", "invert", "rotate", "shift", "canonical",
    )

    private val OP_MAP: Map<String, Operation> = mapOf(
        "add" to Operation.ADD,
        "subtract" to Operation.SUBTRACT,
        "multiply" to Operation.MULTIPLY,
        "divide" to Operation.DIVIDE,
        "fma" to Operation.FMA,
        // GDA's remainder truncates the quotient, like fmod, and the two
        // agree wherever GDA gives an answer at all.
        "remainder" to Operation.FMOD,
        "remaindernear" to Operation.REMAINDER,
        // GDA's abs and minus round and signal like arithmetic. denary's abs and
        // negate are the quiet ones of section 5.5.1, which GDA calls copyabs
        // and copynegate.
        "copyabs" to Operation.ABS,
        "copynegate" to Operation.NEGATE,
        "copysign" to Operation.COPY_SIGN,
        "comparetotal" to Operation.TOTAL_ORDER_COMPARE,
        "comparetotmag" to Operation.TOTAL_ORDER_MAG_COMPARE,
        "samequantum" to Operation.SAME_QUANTUM,
        "max" to Operation.MAXIMUM_NUMBER,
        "min" to Operation.MINIMUM_NUMBER,
        "maxmag" to Operation.MAXIMUM_MAGNITUDE_NUMBER,
        "minmag" to Operation.MINIMUM_MAGNITUDE_NUMBER,
        "quantize" to Operation.QUANTIZE,
        "scaleb" to Operation.SCALE_B,
        "logb" to Operation.LOG_B,
        "tointegralx" to Operation.ROUND_TO_INTEGRAL_EXACT,
        "nextplus" to Operation.NEXT_UP,
        "nextminus" to Operation.NEXT_DOWN,
        "class" to Operation.CLASSIFY,
        "tosci" to Operation.PARSE_OR_NULL,
    )
}
