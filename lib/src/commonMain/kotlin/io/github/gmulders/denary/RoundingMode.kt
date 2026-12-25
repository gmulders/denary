package io.github.gmulders.denary

/**
 * The ways to round a result that does not fit.
 *
 * [HALF_EVEN] is the default.
 */
enum class RoundingMode {
    /**
     * Round to nearest, and a tie to an even last digit: 2.5 -> 2, 3.5 -> 4.
     *
     * IEEE 754 calls this roundTiesToEven.
     */
    @Ieee754("4.3.1", operations = ["roundTiesToEven"])
    HALF_EVEN,

    /**
     * Round to nearest, and a tie away from zero: 2.5 -> 3, -2.5 -> -3.
     *
     * IEEE 754 calls this roundTiesToAway.
     */
    @Ieee754("4.3.1", operations = ["roundTiesToAway"])
    HALF_AWAY,

    /**
     * Round toward zero: 2.7 -> 2, -2.7 -> -2.
     *
     * IEEE 754 calls this roundTowardZero.
     */
    @Ieee754("4.3.2", operations = ["roundTowardZero"])
    TOWARD_ZERO,

    /**
     * Round toward +Inf: 2.1 -> 3, -2.7 -> -2.
     *
     * IEEE 754 calls this roundTowardPositive.
     */
    @Ieee754("4.3.2", operations = ["roundTowardPositive"])
    TOWARD_POSITIVE,

    /**
     * Round toward -Inf: 2.7 -> 2, -2.1 -> -3.
     *
     * IEEE 754 calls this roundTowardNegative.
     */
    @Ieee754("4.3.2", operations = ["roundTowardNegative"])
    TOWARD_NEGATIVE,
}

/**
 * Swap [RoundingMode.TOWARD_POSITIVE] and [RoundingMode.TOWARD_NEGATIVE].
 * Rounding -x in this mode is the same as rounding x in the flipped mode and
 * negating the result.
 */
internal fun RoundingMode.flipped(): RoundingMode = when (this) {
    RoundingMode.TOWARD_POSITIVE -> RoundingMode.TOWARD_NEGATIVE
    RoundingMode.TOWARD_NEGATIVE -> RoundingMode.TOWARD_POSITIVE
    else -> this
}
