package io.github.gmulders.denary

/**
 * The rounding mode and the traps that an operation works with.
 *
 * An operation takes a [Decimal128Context] that selects the [roundingMode] and
 * the set of signals that should *trap* (throw [Decimal128Exception]) rather
 * than simply being recorded as sticky flags on a [Decimal128Status].
 *
 * The default context uses [RoundingMode.HALF_EVEN] and an empty trap set,
 * matching the IEEE 754 "default non-stop" exception handling.
 */
class Decimal128Context(
    @Ieee754("9.3.1", "4.3.3", operations = ["getDecimalRoundingDirection"])
    val roundingMode: RoundingMode = RoundingMode.HALF_EVEN,
    traps: Set<Signal> = emptySet(),
) {
    internal val trapBits: Int = traps.fold(0) { bits, signal -> bits or signal.bit }

    /** The signals that throw a [Decimal128Exception] when an operation raises them. */
    @Ieee754("8.3")
    val traps: Set<Signal>
        get() = Signal.entries.filterTo(LinkedHashSet()) { shouldTrap(it) }

    internal fun shouldTrap(signal: Signal): Boolean = (trapBits and signal.bit) != 0

    /**
     * Return a copy with any given properties replaced.
     *
     * A context never changes, so this is how the rounding direction is set:
     * make a copy with the new one and pass that copy along.
     */
    @Ieee754("9.3.1", "4.3.3", operations = ["setDecimalRoundingDirection"])
    fun with(
        roundingMode: RoundingMode = this.roundingMode,
        traps: Set<Signal> = this.traps,
    ): Decimal128Context = Decimal128Context(roundingMode, traps)

    companion object {
        /** The IEEE 754 default: half-even rounding, no traps. */
        @Ieee754("9.3.2", "4.3.3", "7.1", operations = ["defaultModes"])
        val DEFAULT: Decimal128Context = Decimal128Context()

        /**
         * Traps the four serious IEEE 754-2019 exceptions: invalid operation,
         * division by zero, overflow, and underflow.
         *
         * INEXACT is left as a sticky flag rather than a trap, since nearly
         * every rounded operation raises it and trapping it would throw almost
         * constantly.
         */
        @Extension
        val STRICT: Decimal128Context = Decimal128Context(
            traps = setOf(
                Signal.INVALID_OPERATION,
                Signal.DIVISION_BY_ZERO,
                Signal.OVERFLOW,
                Signal.UNDERFLOW,
            )
        )
    }
}
