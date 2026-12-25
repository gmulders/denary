package io.github.gmulders.denary.internal

import io.github.gmulders.denary.*

internal fun Decimal128.quietNaNOrNull(status: Decimal128Status?): Decimal128? {
    if (isSignalingNaN) {
        raise(status, Signal.INVALID_OPERATION)
        return quietNaN()
    }
    if (isQuietNaN) return quietNaN()
    return null
}

internal fun propagateNaN(
    x: Decimal128,
    y: Decimal128,
    status: Decimal128Status?,
): Decimal128 {
    // first sNaN wins, else first qNaN
    val xSig = x.isSignalingNaN
    val ySig = y.isSignalingNaN
    if (xSig || ySig) raise(status, Signal.INVALID_OPERATION)
    val winner = when {
        xSig -> x
        ySig -> y
        x.isNaN -> x
        else -> y
    }
    return winner.quietNaN()
}

internal fun propagateNaN3(
    x: Decimal128,
    y: Decimal128,
    z: Decimal128,
    status: Decimal128Status?,
): Decimal128 {
    // first sNaN wins, else first qNaN
    val hasSNaN = x.isSignalingNaN || y.isSignalingNaN || z.isSignalingNaN
    if (hasSNaN) raise(status, Signal.INVALID_OPERATION)
    val winner = when {
        x.isSignalingNaN -> x
        y.isSignalingNaN -> y
        z.isSignalingNaN -> z
        x.isNaN -> x
        y.isNaN -> y
        else -> z
    }
    return winner.quietNaN()
}
