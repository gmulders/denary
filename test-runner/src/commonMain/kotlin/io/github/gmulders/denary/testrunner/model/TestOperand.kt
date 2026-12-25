package io.github.gmulders.denary.testrunner.model

import io.github.gmulders.denary.Decimal128

/** A single operand from a test case, already in the type the operation takes. */
sealed interface TestOperand {
    /** Original text from the corpus file, for the report. */
    val rawText: String

    /** A decimal. */
    data class Decimal(val value: Decimal128, override val rawText: String) : TestOperand

    /** The values of a vector operand such as `[1,2.5,-3]`. */
    data class Vector(val values: List<Decimal128>, override val rawText: String) : TestOperand

    /** A whole number, like the n of rootn or the input of a conversion from Long. */
    data class WholeNumber(val value: Long, override val rawText: String) : TestOperand

    /** A whole number without a sign, the input of a conversion from UInt or ULong. */
    data class UnsignedWholeNumber(val value: ULong, override val rawText: String) : TestOperand

    /** The bits of a Float. */
    data class Binary32(val bits: Int, override val rawText: String) : TestOperand

    /** The bits of a Double. */
    data class Binary64(val bits: Long, override val rawText: String) : TestOperand

    /** The 128 bits of a decimal in an interchange encoding, for an operation that decodes them. */
    data class Encoding(val high: ULong, val low: ULong, override val rawText: String) : TestOperand

    /** A string, for an operation that reads one, so reading it is part of the test. */
    data class Text(override val rawText: String) : TestOperand
}
