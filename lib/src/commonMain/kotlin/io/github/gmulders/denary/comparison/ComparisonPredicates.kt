package io.github.gmulders.denary.comparison

import io.github.gmulders.denary.*

/** `true` if the two values are numerically equal, and `false` when either is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietEqual(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareQuietEqualImpl(other, signals) }

private fun Decimal128.compareQuietEqualImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isSignalingNaN || other.isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
    if (this.isNaN || other.isNaN) return false
    return compareByValue(other) == 0
}

/** `true` unless the two values are numerically equal, so also when either is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietNotEqual(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean = !compareQuietEqual(other, ctx, status)

/** `true` if this > other, and `false` when either is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietGreater(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareQuietGreaterImpl(other, signals) }

private fun Decimal128.compareQuietGreaterImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isSignalingNaN || other.isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
    if (this.isNaN || other.isNaN) return false
    return compareByValue(other) > 0
}

/** `true` if this >= other, and `false` when either is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietGreaterEqual(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareQuietGreaterEqualImpl(other, signals) }

private fun Decimal128.compareQuietGreaterEqualImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isSignalingNaN || other.isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
    if (this.isNaN || other.isNaN) return false
    return compareByValue(other) >= 0
}

/** `true` if this < other, and `false` when either is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietLess(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareQuietLessImpl(other, signals) }

private fun Decimal128.compareQuietLessImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isSignalingNaN || other.isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
    if (this.isNaN || other.isNaN) return false
    return compareByValue(other) < 0
}

/** `true` if this <= other, and `false` when either is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietLessEqual(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareQuietLessEqualImpl(other, signals) }

private fun Decimal128.compareQuietLessEqualImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isSignalingNaN || other.isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
    if (this.isNaN || other.isNaN) return false
    return compareByValue(other) <= 0
}

/** `true` if either operand is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietUnordered(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareQuietUnorderedImpl(other, signals) }

private fun Decimal128.compareQuietUnorderedImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isSignalingNaN || other.isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
    return this.isNaN || other.isNaN
}

/** `true` if neither operand is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietOrdered(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean = !compareQuietUnordered(other, ctx, status)

/** `true` if this > other or either is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietGreaterUnordered(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareQuietGreaterUnorderedImpl(other, signals) }

private fun Decimal128.compareQuietGreaterUnorderedImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isSignalingNaN || other.isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
    if (this.isNaN || other.isNaN) return true
    return compareByValue(other) > 0
}

/** `true` if this < other or either is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietLessUnordered(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareQuietLessUnorderedImpl(other, signals) }

private fun Decimal128.compareQuietLessUnorderedImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isSignalingNaN || other.isSignalingNaN) raise(status, Signal.INVALID_OPERATION)
    if (this.isNaN || other.isNaN) return true
    return compareByValue(other) < 0
}

/** `true` unless this < other, so also when either is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietNotLess(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean = !compareQuietLess(other, ctx, status)

/** `true` unless this > other, so also when either is NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareQuietNotGreater(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean = !compareQuietGreater(other, ctx, status)

/** `true` if the two values are numerically equal, and `false` when either is NaN. Signals on any NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareSignalingEqual(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareSignalingEqualImpl(other, signals) }

private fun Decimal128.compareSignalingEqualImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isNaN || other.isNaN) { raise(status, Signal.INVALID_OPERATION); return false }
    return compareByValue(other) == 0
}

/** `true` unless the two values are numerically equal, so also when either is NaN. Signals on any NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareSignalingNotEqual(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean = !compareSignalingEqual(other, ctx, status)

/** `true` if this > other, and `false` when either is NaN. Signals on any NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareSignalingGreater(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareSignalingGreaterImpl(other, signals) }

private fun Decimal128.compareSignalingGreaterImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isNaN || other.isNaN) { raise(status, Signal.INVALID_OPERATION); return false }
    return compareByValue(other) > 0
}

/** `true` if this >= other, and `false` when either is NaN. Signals on any NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareSignalingGreaterEqual(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareSignalingGreaterEqualImpl(other, signals) }

private fun Decimal128.compareSignalingGreaterEqualImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isNaN || other.isNaN) { raise(status, Signal.INVALID_OPERATION); return false }
    return compareByValue(other) >= 0
}

/** `true` if this < other, and `false` when either is NaN. Signals on any NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareSignalingLess(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareSignalingLessImpl(other, signals) }

private fun Decimal128.compareSignalingLessImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isNaN || other.isNaN) { raise(status, Signal.INVALID_OPERATION); return false }
    return compareByValue(other) < 0
}

/** `true` if this <= other, and `false` when either is NaN. Signals on any NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareSignalingLessEqual(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean =
    withTraps(ctx, status) { signals -> compareSignalingLessEqualImpl(other, signals) }

private fun Decimal128.compareSignalingLessEqualImpl(
    other: Decimal128,
    status: Decimal128Status?,
): Boolean {
    if (this.isNaN || other.isNaN) { raise(status, Signal.INVALID_OPERATION); return false }
    return compareByValue(other) <= 0
}

/** `true` if this > other or either is NaN. Signals on any NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareSignalingGreaterUnordered(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean = !compareSignalingLessEqual(other, ctx, status)

/** `true` if this < other or either is NaN. Signals on any NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareSignalingLessUnordered(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean = !compareSignalingGreaterEqual(other, ctx, status)

/** `true` unless this < other, so also when either is NaN. Signals on any NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareSignalingNotLess(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean = !compareSignalingLess(other, ctx, status)

/** `true` unless this > other, so also when either is NaN. Signals on any NaN. */
@Ieee754("5.6.1", "5.11")
fun Decimal128.compareSignalingNotGreater(
    other: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Boolean = !compareSignalingGreater(other, ctx, status)
