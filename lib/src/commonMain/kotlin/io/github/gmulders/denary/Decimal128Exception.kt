package io.github.gmulders.denary

/**
 * Thrown by a [Decimal128] operation when it raises one or more [Signal]
 * values that are listed in the active [Decimal128Context]'s trap set.
 *
 * Under the default context (empty trap set) signals are recorded as sticky
 * flags on a [Decimal128Status] and this exception is not thrown, this is the
 * IEEE 754 "default non-stop exception handling" (section 7.2).
 *
 * @property signals carries the complete set of signals raised by the single operation
 *   that caused the throw and that the context traps (e.g. `{OVERFLOW, INEXACT}`
 *   when both are trapped and a result overflows).
 */
class Decimal128Exception(
    @Ieee754("8.3")
    val signals: Set<Signal>,
    message: String? = null,
) : ArithmeticException(message ?: signals.joinToString()) {

    init {
        require(signals.isNotEmpty()) { "Decimal128Exception must carry at least one signal" }
    }

    /** Convenience constructor for the common single-signal case. */
    constructor(signal: Signal, message: String? = null) : this(setOf(signal), message)
}
