package io.github.gmulders.denary.testrunner.run

import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.testrunner.model.SignalPolicy

object SignalComparator {

    /**
     * Compare raised signals against expected.
     *
     * Returns null on match, or a diagnostic message on mismatch.
     */
    fun compare(
        raised: Set<Signal>,
        expected: Set<Signal>,
        policy: SignalPolicy,
    ): String? = when (policy) {
        SignalPolicy.STRICT -> {
            if (raised == expected) null
            else "Signal mismatch (STRICT): expected $expected, got $raised"
        }
        SignalPolicy.IEEE_SUBSET -> {
            val raisedIeee = raised.intersect(SignalPolicy.IEEE_SIGNALS)
            val expectedIeee = expected.intersect(SignalPolicy.IEEE_SIGNALS)
            if (raisedIeee == expectedIeee) null
            else "Signal mismatch (IEEE_SUBSET): expected $expectedIeee, got $raisedIeee (full raised: $raised)"
        }
    }
}
