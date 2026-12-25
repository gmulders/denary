package io.github.gmulders.denary

/**
 * The five IEEE 754-2019 exceptions, plus three extra.
 *
 * The five are [INVALID_OPERATION], [DIVISION_BY_ZERO], [OVERFLOW],
 * [UNDERFLOW] and [INEXACT]. IEEE decides when each one is raised. The three
 * extras are [SUBNORMAL], [ROUNDED] and [CLAMPED]. They never change a result
 * and they never change the five. They only tell you something about how the
 * result is stored that IEEE has no flag for.
 *
 * A signal is raised when an operation produces a result that falls into one
 * of these categories. By default, all signals are sticky flags set on a
 * [Decimal128Status]; if a [Decimal128Context] lists the signal in its trap
 * set, the operation throws [Decimal128Exception] instead.
 */
enum class Signal {
    /**
     * Mathematically undefined: sNaN input, Inf-Inf, 0*Inf, 0/0, Inf/Inf,
     * sqrt(-x), ln(-x), ...
     */
    @Ieee754("7.2", operations = ["invalid"])
    INVALID_OPERATION,

    /**
     * Exact infinite result from finite operands: finite / 0, ln(±0).
     */
    @Ieee754("7.3", operations = ["divideByZero"])
    DIVISION_BY_ZERO,

    /**
     * Rounded result exceeds the representable range.
     *
     * Always accompanied by [INEXACT] and [ROUNDED].
     */
    @Ieee754("7.4", operations = ["overflow"])
    OVERFLOW,

    /**
     * Tiny, inexact result (subnormal or rounded to ±0).
     *
     * Always accompanied by [INEXACT], [ROUNDED], and [SUBNORMAL].
     *
     * A tiny result that is exact raises [SUBNORMAL] and not this one. So a
     * trap on UNDERFLOW lets it pass, and a trap on [SUBNORMAL] catches it.
     */
    @Ieee754("7.5", operations = ["underflow"])
    UNDERFLOW,

    /**
     * The exact result, before rounding, was non-zero and smaller in magnitude
     * than [Decimal128.MIN_NORMAL].
     *
     * `quantize` goes by the result it returns, so a tiny value that it rounds
     * to zero does not raise this.
     */
    @Extension
    SUBNORMAL,

    /**
     * The rounded result differs from the exact result.
     *
     * Always accompanied by [ROUNDED].
     */
    @Ieee754("7.6", operations = ["inexact"])
    INEXACT,

    /**
     * A rounding step shortened the coefficient. Does not imply loss of value:
     * parsing 35 digits that end in 0 raises this without [INEXACT].
     */
    @Extension
    ROUNDED,

    /**
     * The exponent was out of range (-6176 .. 6111), so it was moved into
     * range without changing the value: `0E-6200` becomes `0E-6176`, and
     * `1E+6144` is stored with exponent 6111 and 33 zeros added to its
     * coefficient.
     */
    @Extension
    CLAMPED,
}

/** Record [signal] on [status]. */
internal fun raise(status: Decimal128Status?, signal: Signal) {
    status?.raise(signal)
}

/** The bit this signal occupies in a signal mask and in [Decimal128Status]. */
internal val Signal.bit: Int get() = 1 shl ordinal

/** Combine two signals into a mask. */
internal infix fun Signal.or(other: Signal): Int = bit or other.bit

/** Add a signal to an existing mask. */
internal infix fun Int.or(other: Signal): Int = this or other.bit

/** Record every signal in the [signals] mask on [status]. */
internal fun raiseAll(status: Decimal128Status?, signals: Int) {
    status?.raiseBits(signals)
}

/**
 * Forward every signal raised in [from] to [to].
 */
internal fun raiseAllFrom(
    from: Decimal128Status,
    to: Decimal128Status?,
) {
    raiseAll(to, from.snapshot())
}

/**
 * Forward every signal raised in [from] to [to], except those in [exclude].
 */
internal fun raiseAllExcept(
    from: Decimal128Status,
    to: Decimal128Status?,
    vararg exclude: Signal,
) {
    var keep = from.snapshot()
    for (s in exclude) keep = keep and s.bit.inv()
    raiseAll(to, keep)
}

/**
 * Run [operation], and throw once it is done if it raised a signal that
 * [ctx] traps.
 */
internal inline fun <T> withTraps(
    ctx: Decimal128Context,
    status: Decimal128Status?,
    operation: (signals: Decimal128Status?) -> T,
): T {
    if (ctx.trapBits == 0) return operation(status)
    // The operation gets a status of its own, because [status] can still hold
    // signals from earlier operations, and those must not throw again.
    val collected = Decimal128Status()
    val result = operation(collected)
    throwIfTrapped(collected.snapshot(), ctx, status)
    return result
}

/**
 * Record the [signals] mask on [status]. If [ctx] traps any of them, throw one
 * exception that names every trapped one.
 */
internal fun throwIfTrapped(signals: Int, ctx: Decimal128Context, status: Decimal128Status?) {
    status?.raiseBits(signals)
    val trapped = Signal.entries.filterTo(HashSet()) { (signals and it.bit) != 0 && ctx.shouldTrap(it) }
    if (trapped.isNotEmpty()) throw Decimal128Exception(trapped)
}
