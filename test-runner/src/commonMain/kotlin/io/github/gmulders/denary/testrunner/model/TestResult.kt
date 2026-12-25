package io.github.gmulders.denary.testrunner.model

/** The answer a test case expects. */
data class TestResult(
    val answer: Answer,
    /** Raw text from the corpus file or from an override, for the report. */
    val rawText: String,
)
