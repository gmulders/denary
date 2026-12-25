package io.github.gmulders.denary

/**
 * Classification of a [Decimal128] value into one of ten categories.
 *
 * These are the classes of IEEE 754-2019's `class` operation (section 5.7.2).
 */
@Ieee754("5.7.2", operations = ["class"])
enum class Decimal128Class {
    SIGNALING_NAN,
    QUIET_NAN,
    NEGATIVE_INFINITY,
    NEGATIVE_NORMAL,
    NEGATIVE_SUBNORMAL,
    NEGATIVE_ZERO,
    POSITIVE_ZERO,
    POSITIVE_SUBNORMAL,
    POSITIVE_NORMAL,
    POSITIVE_INFINITY,
}
