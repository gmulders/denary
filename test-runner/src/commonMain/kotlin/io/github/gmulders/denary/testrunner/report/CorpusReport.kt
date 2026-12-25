package io.github.gmulders.denary.testrunner.report

import io.github.gmulders.denary.testrunner.model.Operation
import io.github.gmulders.denary.testrunner.model.TestSource
import io.github.gmulders.denary.testrunner.model.TestCase
import io.github.gmulders.denary.testrunner.run.MatchResult

sealed interface TestCaseResult {
    val testCase: TestCase
    val id: String get() = testCase.id
    val source: TestSource get() = testCase.source
    val operation: Operation? get() = testCase.operation

    data class Pass(
        override val testCase: TestCase,
        val actualResult: String,
        val matchResult: MatchResult,
    ) : TestCaseResult

    data class Fail(
        override val testCase: TestCase,
        val message: String,
        val marginClass: String,
    ) : TestCaseResult {
        val operands: String get() = testCase.operands.joinToString(", ") { it.rawText }
        val expectedResult: String get() = testCase.expectedResult.rawText
    }

    data class Skip(
        override val testCase: TestCase,
        val reason: String,
    ) : TestCaseResult

    data class Error(
        override val testCase: TestCase,
        val message: String,
    ) : TestCaseResult
}

/** Aggregated results from running a set of test cases. */
data class CorpusReport(
    val results: List<TestCaseResult>,
) {
    val passed get() = results.count { it is TestCaseResult.Pass }
    val failed get() = results.count { it is TestCaseResult.Fail }
    val skipped get() = results.count { it is TestCaseResult.Skip }
    val errors get() = results.count { it is TestCaseResult.Error }
    val total get() = results.size

    val exact get() = results.count {
        it is TestCaseResult.Pass && it.matchResult is MatchResult.Exact
    }
    val quantumDiff get() = results.count {
        it is TestCaseResult.Pass && it.matchResult is MatchResult.QuantumDiff
    }

    val failures: List<TestCaseResult>
        get() = results.filter { it is TestCaseResult.Fail || it is TestCaseResult.Error }

    /**
     * Return a summary of the run in Markdown.
     *
     * [maxFailures] caps how many failures are listed, and 0 lists them all.
     */
    fun summary(maxFailures: Int = 50): String = buildString {
        appendLine("# Corpus Test Results: " + results.map { it.source }.distinct().joinToString())
        appendLine("Total:   $total")
        appendLine("Passed:  $passed (exact: $exact, quantum-diff: $quantumDiff)")
        appendLine("Failed:  $failed")
        appendLine("Skipped: $skipped")
        appendLine("Errors:  $errors")

        val qDiffs = results.filterIsInstance<TestCaseResult.Pass>()
            .filter { it.matchResult is MatchResult.QuantumDiff }
        if (qDiffs.isNotEmpty()) {
            appendLine()
            appendLine("## Quantum-Diff Breakdown")
            for ((op, cases) in qDiffs.groupBy { it.operation }.entries.sortedByDescending { it.value.size }) {
                appendLine("  $op: ${cases.size}")
                for (c in cases) {
                    val tc = c.testCase
                    val operands = tc.operands.joinToString(", ") { it.rawText }
                    val expected = tc.expectedResult.answer.text
                    val rounding = tc.roundingMode.name
                    appendLine("    ${c.id}: $op($operands) $rounding -> expected=$expected actual=${c.actualResult}")
                }
            }
        }

        if (failures.isNotEmpty()) {
            appendLine()
            appendLine("## Failures")
            val limit = if (maxFailures <= 0) failures.size else maxFailures
            for (f in failures.take(limit)) {
                when (f) {
                    is TestCaseResult.Fail ->
                        appendLine("  FAIL ${f.id} [${f.operation}]: ${f.message}")
                    is TestCaseResult.Error ->
                        appendLine("  ERROR ${f.id} [${f.operation}]: ${f.message}")
                    else -> {}
                }
            }
            if (failures.size > limit) {
                appendLine("  ... and ${failures.size - limit} more")
            }
        }
    }
}