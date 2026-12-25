package io.github.gmulders.denary.testrunner.parse

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.testrunner.model.Margin
import io.github.gmulders.denary.testrunner.model.Operation
import io.github.gmulders.denary.testrunner.model.SignalPolicy
import io.github.gmulders.denary.testrunner.model.TestOperand
import io.github.gmulders.denary.testrunner.model.TestResult
import io.github.gmulders.denary.testrunner.model.TestSource
import io.github.gmulders.denary.testrunner.model.TestCase

/**
 * Parse the `.d128test` files that our own generators in `tools/` write.
 *
 * Format: `<id> <op> <rounding> <operand>... -> <result> [<signals>]  @ <key>=<value>...`
 *
 * The notes after the `@` say which oracle gave the result, whether it is
 * exact, and how close it lies to a rounding boundary.
 *
 * The reductions take whole lists, so an operand can also be a vector: the
 * values between square brackets with commas and no spaces, as in
 * `[1,2.5,-3]`, or `[]` for an empty one. A scaled product is written as its
 * two parts, `<product>*10^<scale>`.
 */
object D128TestParser {

    fun parse(lines: List<String>, fileName: String): List<TestCase> {
        val results = mutableListOf<TestCase>()
        for ((index, rawLine) in lines.withIndex()) {
            val lineNumber = index + 1
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            results.add(parseLine(line, fileName, lineNumber))
        }
        return results
    }

    private fun parseLine(line: String, fileName: String, lineNumber: Int): TestCase {
        val contentLine = line.substringBefore("  @ ")
        val annotations = line.substringAfter("  @ ", "").split("\\s+".toRegex())
            .filter { '=' in it }
            .associate { it.substringBefore('=') to it.substringAfter('=') }

        val arrowIdx = contentLine.indexOf(" -> ")
        require(arrowIdx >= 0) { "$fileName:$lineNumber has no arrow: $line" }

        val lhs = contentLine.substring(0, arrowIdx).trim()
        val rhs = contentLine.substring(arrowIdx + 4).trim()

        val lhsTokens = lhs.split("\\s+".toRegex())
        require(lhsTokens.size >= 4) { "$fileName:$lineNumber is too short: $line" }

        val id = lhsTokens[0]
        val opName = lhsTokens[1]
        val roundingName = lhsTokens[2]
        val operandTexts = lhsTokens.subList(3, lhsTokens.size)

        val operation = requireNotNull(OP_MAP[opName]) { "$fileName:$lineNumber: unknown operation $opName" }
        val roundingMode = requireNotNull(ROUNDING_MAP[roundingName]) { "$fileName:$lineNumber: unknown rounding $roundingName" }

        val rhsTokens = rhs.split("\\s+".toRegex())

        val resultText = rhsTokens[0]
        val signalTexts = rhsTokens.subList(1, rhsTokens.size)

        val operands = operandTexts.mapIndexed { i, text -> parseOperand(text, operandKind(operation, i)) }
        val expectedResult = TestResult(readAnswer(operation, resultText), resultText)
        val expectedSignals = signalTexts.map {
            requireNotNull(SIGNAL_MAP[it]) { "$fileName:$lineNumber: unknown signal $it" }
        }.toSet()

        val margin = when {
            annotations["exact"] == "true" -> Margin.Exact
            annotations["tie"] == "true" -> Margin.Tie
            else -> annotations["margin"]?.toDoubleOrNull()?.let { Margin.Ulps(it) }
        }

        return TestCase(
            id = "d128test:$id",
            source = TestSource.D128TEST,
            operation = operation,
            operands = operands,
            expectedResult = expectedResult,
            expectedSignals = expectedSignals,
            roundingMode = roundingMode,
            signalPolicy = SignalPolicy.STRICT,
            label = fileName,
            lineNumber = lineNumber,
            rawOperation = opName,
            margin = margin,
        )
    }

    private fun parseOperand(text: String, kind: OperandKind): TestOperand = when (kind) {
        OperandKind.DECIMAL -> TestOperand.Decimal(Decimal128.parse(text), text)
        OperandKind.VECTOR -> {
            require(text.startsWith("[") && text.endsWith("]")) { "Not a vector: $text" }
            val inner = text.substring(1, text.length - 1)
            val values = if (inner.isEmpty()) emptyList() else inner.split(",").map { Decimal128.parse(it) }
            TestOperand.Vector(values, text)
        }
        OperandKind.WHOLE_NUMBER -> TestOperand.WholeNumber(text.toLong(), text)
        else -> throw IllegalArgumentException("d128test has no $kind operands")
    }

    private val ROUNDING_MAP = mapOf(
        "tiesToEven" to RoundingMode.HALF_EVEN,
        "tiesToAway" to RoundingMode.HALF_AWAY,
        "towardPositive" to RoundingMode.TOWARD_POSITIVE,
        "towardNegative" to RoundingMode.TOWARD_NEGATIVE,
        "towardZero" to RoundingMode.TOWARD_ZERO,
    )

    // A d128test file names each operation as denary does, so the name is the
    // entry's name in camelCase, like maximumNumber for MAXIMUM_NUMBER.
    private val OP_MAP: Map<String, Operation> = Operation.entries.associateBy { operation ->
        val words = operation.name.lowercase().split('_')
        words.first() + words.drop(1).joinToString("") { word -> word.replaceFirstChar { it.uppercaseChar() } }
    }

    private val SIGNAL_MAP = mapOf(
        "invalid" to Signal.INVALID_OPERATION,
        "divisionByZero" to Signal.DIVISION_BY_ZERO,
        "overflow" to Signal.OVERFLOW,
        "underflow" to Signal.UNDERFLOW,
        "inexact" to Signal.INEXACT,
        "rounded" to Signal.ROUNDED,
        "clamped" to Signal.CLAMPED,
        "subnormal" to Signal.SUBNORMAL,
        "divisionUndefined" to Signal.INVALID_OPERATION,
    )
}
