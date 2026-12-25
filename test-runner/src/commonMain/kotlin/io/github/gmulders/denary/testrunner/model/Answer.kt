package io.github.gmulders.denary.testrunner.model

import io.github.gmulders.denary.Decimal128

/**
 * An answer to a test case, in the type its operation gives: what the
 * library gave back, or what a corpus expects.
 */
sealed interface Answer {
    /** How the answer reads in a report. */
    val text: String

    /** A decimal. */
    data class Decimal(val value: Decimal128) : Answer {
        override val text get() = value.toString()
    }

    /** A whole number, like the result of a conversion to Int or Long. */
    data class WholeNumber(val value: Long) : Answer {
        override val text get() = value.toString()
    }

    /** A whole number without a sign, the result of a conversion to UInt or ULong. */
    data class UnsignedWholeNumber(val value: ULong) : Answer {
        override val text get() = value.toString()
    }

    /** The answer of a predicate, written 1 or 0 as the corpora do. */
    data class Bool(val value: Boolean) : Answer {
        override val text get() = if (value) "1" else "0"
    }

    /** The bits of a Float. */
    data class Binary32(val bits: Int) : Answer {
        override val text get() = "[" + bits.toUInt().toString(16).uppercase().padStart(8, '0') + "]"
    }

    /** The bits of a Double. */
    data class Binary64(val bits: Long) : Answer {
        override val text get() = "[" + bits.toULong().toString(16).uppercase().padStart(16, '0') + "]"
    }

    /** The 128 bits of a decimal in an interchange encoding. */
    data class Encoding(val high: ULong, val low: ULong) : Answer {
        override val text get() =
            "[" + high.toString(16).uppercase().padStart(16, '0') + low.toString(16).uppercase().padStart(16, '0') + "]"
    }

    /** A string, from an operation that writes one. */
    data class Text(val value: String) : Answer {
        override val text get() = value
    }

    /** A product kept apart from its power of ten. */
    data class ScaledProduct(val product: Decimal128, val scale: Long) : Answer {
        override val text get() = "$product*10^$scale"
    }

    /** The string is not a number, so the conversion from a string turns it down. */
    data object Rejected : Answer {
        override val text get() = "rejected"
    }
}
