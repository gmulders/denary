package io.github.gmulders.denary.testrunner.model

import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal

/** A single test case from any corpus, in a common format. */
data class TestCase(
    /** The name of the case in a failure and in the overrides, like `intel:bid128_add:1234`. */
    val id: String,
    val source: TestSource,
    /** `null` when denary has no such operation. */
    val operation: Operation?,
    val operands: List<TestOperand>,
    val expectedResult: TestResult,
    val expectedSignals: Set<Signal>,
    /** The rounding mode of the context. */
    val roundingMode: RoundingMode,
    /** The mode the operation gets as an argument. */
    val modeArgument: RoundingMode? = null,
    val signalPolicy: SignalPolicy,
    /** The name of the file the case comes from. */
    val label: String,
    val lineNumber: Int,
    /** The operation as the corpus writes it, like `bid128_add` or `d128+`. */
    val rawOperation: String,
    val margin: Margin? = null,
    /** Why this case is not run, or null when it is. */
    val skipReason: String? = null,
    /** `true` if only the value of the result has to match, and not its quantum. */
    val valueOnly: Boolean = false,
)
