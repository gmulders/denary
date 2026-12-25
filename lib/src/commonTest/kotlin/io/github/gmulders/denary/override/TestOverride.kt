package io.github.gmulders.denary.override

import io.github.gmulders.denary.Signal

/**
 * Override for a single test case where our result intentionally differs
 * from the corpus expectation.
 */
data class TestOverride(
    /** Corrected expected result, or null to keep the corpus result. */
    val result: String? = null,
    /** Corrected expected signals, or null to keep the corpus signals. */
    val signals: Set<Signal>? = null,
    /** Why we override this test case. */
    val reason: String,
)
