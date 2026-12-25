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
 * Parse IBM FPgen `.fptest` files. Only `d128` lines are kept.
 *
 * Format: `d128+ =0 [<traps>] <operand>... -> <result> [<flags>]`
 */
object FpTestParser {

    fun parse(lines: List<String>, fileName: String): List<TestCase> {
        val results = mutableListOf<TestCase>()
        for ((index, line) in lines.withIndex()) {
            val lineNumber = index + 1
            val trimmed = line.trim()
            if (trimmed.isEmpty() || !trimmed.startsWith("d128")) continue

            results.add(parseLine(trimmed, fileName, lineNumber))
        }
        return results
    }

    private fun parseLine(line: String, fileName: String, lineNumber: Int): TestCase {
        val tokens = line.split("\\s+".toRegex())
        val opChar = tokens[0].removePrefix("d128")
        val operation = requireNotNull(OP_MAP[opChar]) { "$fileName:$lineNumber: unknown operation ${tokens[0]}" }
        require(tokens.size >= 5) { "$fileName:$lineNumber is too short: $line" }

        val roundingMode = requireNotNull(parseRoundingMode(tokens[1])) { "$fileName:$lineNumber has no rounding: $line" }

        // A column of letters before the operands, like the i in
        // d128+ =0 i +0e-6176 +0e-6176 -> +0e-6176, lists the exceptions whose
        // traps are enabled. We keep such a line, but don't run it.
        val traps = tokens[2].takeIf { column -> column.all { it in "xuozi" } }
        var idx = if (traps != null) 3 else 2

        // Parse operands until ->
        val operandTexts = mutableListOf<String>()
        while (idx < tokens.size && tokens[idx] != "->") {
            operandTexts.add(tokens[idx])
            idx++
        }
        idx++ // skip ->
        require(idx < tokens.size) { "$fileName:$lineNumber has no result: $line" }
        val expectedText = tokens[idx]
        idx++

        // The flags after the result are letters, written together, like xu.
        val flags = tokens.drop(idx).joinToString("").map {
            requireNotNull(mapExceptionChar(it)) { "$fileName:$lineNumber has an unknown flag $it: $line" }
        }.toSet()

        val operands = operandTexts.map { parseFpTestOperand(it) }
        val expectedResult = parseFpTestResult(expectedText)

        val label = fileName.removeSuffix(".fptest")
        val id = "fpgen:$label:$lineNumber"

        return TestCase(
            id = id,
            source = TestSource.FPTEST,
            operation = operation,
            operands = operands,
            expectedResult = expectedResult,
            expectedSignals = flags,
            roundingMode = roundingMode,
            signalPolicy = SignalPolicy.IEEE_SUBSET,
            label = label,
            lineNumber = lineNumber,
            rawOperation = "d128$opChar",
            skipReason = traps?.let { "FPgen runs this line with traps enabled ($it)" },
        )
    }

    private fun parseRoundingMode(token: String): RoundingMode? = when (token) {
        "=0" -> RoundingMode.HALF_EVEN
        "=^" -> RoundingMode.HALF_AWAY
        "0" -> RoundingMode.TOWARD_ZERO
        ">" -> RoundingMode.TOWARD_POSITIVE
        "<" -> RoundingMode.TOWARD_NEGATIVE
        else -> null
    }

    private fun mapExceptionChar(ch: Char): Signal? = when (ch) {
        'x' -> Signal.INEXACT
        'u' -> Signal.UNDERFLOW
        'o' -> Signal.OVERFLOW
        'z' -> Signal.DIVISION_BY_ZERO
        'i' -> Signal.INVALID_OPERATION
        else -> null
    }

    // FPgen writes a quiet NaN as Q and a signaling NaN as S.
    private fun fpValue(text: String): Decimal128 = when (text) {
        "Q" -> Decimal128.NaN
        "S" -> Decimal128.SIGNALING_NAN
        else -> Decimal128.parse(text)
    }

    private fun parseFpTestOperand(text: String): TestOperand = TestOperand.Decimal(fpValue(text), text)

    // A # result means the trap fired and there is no result. That only
    // happens on a line with traps enabled, which is never run.
    private fun parseFpTestResult(text: String): TestResult =
        TestResult(Answer.Decimal(if (text == "#") Decimal128.NaN else fpValue(text)), text)

    private val OP_MAP: Map<String, Operation> = mapOf(
        "+" to Operation.ADD,
        "-" to Operation.SUBTRACT,
        "*" to Operation.MULTIPLY,
        "/" to Operation.DIVIDE,
    )
}
