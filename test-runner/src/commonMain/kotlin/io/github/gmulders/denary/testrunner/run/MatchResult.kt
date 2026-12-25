package io.github.gmulders.denary.testrunner.run

/** Classification of how an actual result compares to the expected result. */
sealed interface MatchResult {
    data object Exact : MatchResult
    data object QuantumDiff : MatchResult
    data class Mismatch(val message: String) : MatchResult
}
