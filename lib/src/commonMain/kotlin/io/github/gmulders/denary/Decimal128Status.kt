package io.github.gmulders.denary

/**
 * Sticky IEEE 754 exception flags.
 *
 * Signals raised by operations accumulate here until [clear] is called. Flags
 * are "sticky": once raised, they stay set across further operations.
 *
 * This class is NOT thread safe, so give each computation its own status and
 * combine afterwards.
 */
class Decimal128Status {
    private var bits: Int = 0

    /**
     * `true` if no signal has been raised since construction or last [clear].
     */
    @Extension
    val isClean: Boolean get() = bits == 0

    /**
     * `true` if the given signal has been raised since construction or last [clear].
     */
    @Ieee754("5.7.4", operations = ["testFlags"])
    fun isRaised(signal: Signal): Boolean = (bits and signal.bit) != 0

    /**
     * Raise the given signal.
     */
    @Ieee754("5.7.4", operations = ["raiseFlags"])
    fun raise(signal: Signal) {
        bits = bits or signal.bit
    }

    /**
     * Raise every signal in the given mask at once.
     *
     * The mask uses the same bit layout as [Signal.bit].
     */
    internal fun raiseBits(mask: Int) {
        bits = bits or mask
    }

    /**
     * Clear all flags.
     */
    @Ieee754("5.7.4", operations = ["lowerFlags"])
    fun clear() {
        bits = 0
    }

    /**
     * The flags currently raised, as a set (copy).
     */
    @Ieee754("5.7.4", operations = ["saveAllFlags"])
    fun raised(): Set<Signal> =
        Signal.entries.filterTo(HashSet()) { isRaised(it) }

    /**
     * `true` if at least one of the given signals has been raised.
     */
    @Ieee754("5.7.4", operations = ["testFlags"])
    fun isAnyRaised(signals: Set<Signal>): Boolean = (bits and maskOf(signals)) != 0

    /**
     * Raise every signal in the given set.
     */
    @Ieee754("5.7.4", operations = ["raiseFlags"])
    fun raise(signals: Set<Signal>) {
        bits = bits or maskOf(signals)
    }

    /**
     * Clear the given signals and leave the others as they are.
     */
    @Ieee754("5.7.4", operations = ["lowerFlags"])
    fun clear(signals: Set<Signal>) {
        bits = bits and maskOf(signals).inv()
    }

    /**
     * Put the given signals back to how they were in [saved].
     *
     * [saved] is a set you got from [raised] earlier. Each signal in [signals]
     * ends up raised if it is in [saved] and cleared if it is not. Signals
     * outside [signals] keep their current state, and by default [signals] is
     * all of them, so the whole status goes back.
     */
    @Ieee754("5.7.4", operations = ["restoreFlags"])
    fun restore(saved: Set<Signal>, signals: Set<Signal> = ALL_SIGNALS) {
        val group = maskOf(signals)
        bits = (bits and group.inv()) or (maskOf(saved) and group)
    }

    private fun maskOf(signals: Set<Signal>): Int = signals.fold(0) { mask, signal -> mask or signal.bit }

    /** Snapshot the raw flag bits, for save/restore within a composite operation. */
    internal fun snapshot(): Int = bits

    /** Restore flag bits from a previous [snapshot]. */
    internal fun restore(snapshot: Int) { bits = snapshot }

    @Extension
    override fun toString(): String =
        if (isClean) "Status{clean}" else "Status{${raised().joinToString()}}"

    private companion object {
        val ALL_SIGNALS: Set<Signal> = Signal.entries.toSet()
    }
}

/**
 * `true` if at least one of the given signals is in this saved set.
 *
 * The receiver is a set you got from [Decimal128Status.raised] earlier. This
 * asks the same question as [Decimal128Status.isAnyRaised], but of the saved
 * flags and not of the live ones.
 */
@Ieee754("5.7.4", operations = ["testSavedFlags"])
fun Set<Signal>.isAnyRaised(signals: Set<Signal>): Boolean = signals.any { it in this }
