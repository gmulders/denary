package io.github.gmulders.denary.testrunner.model

/** How far the exact result lies from the nearest point where its rounding would change. */
sealed interface Margin {
    /** The result is exact, so there is nothing to round. */
    data object Exact : Margin

    /** The exact result lies halfway between two neighbours. */
    data object Tie : Margin

    /** The distance, in units in the last place. */
    data class Ulps(val value: Double) : Margin
}
