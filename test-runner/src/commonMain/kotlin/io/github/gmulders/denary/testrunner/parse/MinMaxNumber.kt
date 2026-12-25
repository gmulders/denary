package io.github.gmulders.denary.testrunner.parse

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.testrunner.model.Answer
import io.github.gmulders.denary.testrunner.model.Operation
import io.github.gmulders.denary.testrunner.model.TestCase
import io.github.gmulders.denary.testrunner.model.TestOperand
import io.github.gmulders.denary.testrunner.model.TestResult

internal val MIN_MAX_NUMBER_OPS = setOf(
    Operation.MAXIMUM_NUMBER, Operation.MINIMUM_NUMBER,
    Operation.MAXIMUM_MAGNITUDE_NUMBER, Operation.MINIMUM_MAGNITUDE_NUMBER,
)

internal fun TestCase.minMaxOperands(): Pair<Decimal128, Decimal128>? {
    if (operation !in MIN_MAX_NUMBER_OPS || operands.size != 2) return null
    val x = (operands[0] as? TestOperand.Decimal)?.value ?: return null
    val y = (operands[1] as? TestOperand.Decimal)?.value ?: return null
    return x to y
}

internal fun TestCase.withNumberForLoneSignalingNaN(): TestCase {
    // Given a signaling NaN and a number, dectest and Intel follow older
    // standards and expect NaN. denary returns the number and raises INVALID,
    // and also SUBNORMAL when the number is subnormal.
    val (x, y) = minMaxOperands() ?: return this
    val number = when {
        x.isSignalingNaN && !y.isNaN -> y
        y.isSignalingNaN && !x.isNaN -> x
        else -> return this
    }
    return copy(
        expectedResult = TestResult(Answer.Decimal(number), number.toString()),
        expectedSignals = expectedSignals + Signal.INVALID_OPERATION +
            (if (number.isSubnormal) setOf(Signal.SUBNORMAL) else emptySet()),
    )
}
