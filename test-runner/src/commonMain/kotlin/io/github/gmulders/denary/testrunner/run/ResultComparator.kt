package io.github.gmulders.denary.testrunner.run

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.testrunner.model.Answer
import io.github.gmulders.denary.testrunner.model.TestResult

object ResultComparator {

    /**
     * Compare the answer we got with the answer a test case expects.
     */
    fun compare(expected: TestResult, actual: Answer): MatchResult {
        return when (val want = expected.answer) {
            is Answer.Decimal if actual is Answer.Decimal ->
                compareDecimals(want.value, actual.value, expected.rawText)
            is Answer.ScaledProduct if actual is Answer.ScaledProduct && want.scale == actual.scale ->
                compareDecimals(want.product, actual.product, expected.rawText)
            actual -> MatchResult.Exact
            else -> MatchResult.Mismatch("Expected ${expected.rawText}, got ${actual.text}")
        }
    }

    // The total order tells apart every member of a cohort, and every NaN by
    // its sign and payload, so it only gives 0 for the very same decimal.
    private fun compareDecimals(expected: Decimal128, actual: Decimal128, expectedText: String): MatchResult = when {
        Decimal128.TotalOrder.compare(expected, actual) == 0 -> MatchResult.Exact
        expected.isFinite && actual.isFinite && expected == actual &&
            expected.isNegative == actual.isNegative -> MatchResult.QuantumDiff
        else -> MatchResult.Mismatch("Expected '$expectedText' ($expected), got $actual")
    }
}
