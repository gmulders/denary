package io.github.gmulders.denary.testrunner.model

import io.github.gmulders.denary.Signal

/**
 * Controls how raised signals are compared against expected signals.
 */
enum class SignalPolicy {
    /** All signals must match */
    STRICT,

    /** Only the 5 IEEE 754 signals must match. */
    IEEE_SUBSET;

    companion object {
        val IEEE_SIGNALS: Set<Signal> = setOf(
            Signal.INVALID_OPERATION,
            Signal.DIVISION_BY_ZERO,
            Signal.OVERFLOW,
            Signal.UNDERFLOW,
            Signal.INEXACT,
        )
    }
}
