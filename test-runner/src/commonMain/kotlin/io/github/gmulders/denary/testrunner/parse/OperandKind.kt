package io.github.gmulders.denary.testrunner.parse

import io.github.gmulders.denary.testrunner.model.Operation

/** The kinds of [io.github.gmulders.denary.testrunner.model.TestOperand]. */
internal enum class OperandKind { DECIMAL, VECTOR, WHOLE_NUMBER, UNSIGNED_WHOLE_NUMBER, BINARY32, BINARY64, ENCODING, TEXT }

/**
 * Return the kind of operand that [operation] takes at [index].
 *
 * That follows from the operation, not from the corpus, so it lives here and
 * not in each parser. How a corpus writes the operand is still up to its parser.
 */
internal fun operandKind(operation: Operation?, index: Int): OperandKind = when (operation) {
    // An operation denary does not have is never run, so its operands are
    // only kept as text.
    null -> OperandKind.TEXT

    Operation.SUM, Operation.DOT, Operation.SUM_SQUARE, Operation.SUM_ABS,
    Operation.SCALED_PROD, Operation.SCALED_PROD_SUM, Operation.SCALED_PROD_DIFF -> OperandKind.VECTOR

    Operation.SCALE_B_INT, Operation.ROOTN, Operation.COMPOUND, Operation.POWN ->
        if (index == 1) OperandKind.WHOLE_NUMBER else OperandKind.DECIMAL

    Operation.FROM_INT, Operation.FROM_LONG -> OperandKind.WHOLE_NUMBER
    Operation.FROM_UINT, Operation.FROM_ULONG -> OperandKind.UNSIGNED_WHOLE_NUMBER
    Operation.FROM_FLOAT -> OperandKind.BINARY32
    Operation.FROM_DOUBLE -> OperandKind.BINARY64
    Operation.FROM_DPD_BITS, Operation.FROM_BITS -> OperandKind.ENCODING

    Operation.PARSE_OR_NULL -> OperandKind.TEXT

    else -> OperandKind.DECIMAL
}

/** Return how many operands [operation] takes. */
internal fun operandCount(operation: Operation): Int = when (operation) {
    Operation.IS_754_VERSION_1985, Operation.IS_754_VERSION_2008, Operation.IS_754_VERSION_2019 -> 0

    Operation.FMA -> 3

    Operation.ADD, Operation.SUBTRACT, Operation.MULTIPLY, Operation.DIVIDE,
    Operation.REMAINDER, Operation.FMOD,
    Operation.DOT, Operation.SCALED_PROD_SUM, Operation.SCALED_PROD_DIFF,
    Operation.COPY_SIGN, Operation.HYPOT, Operation.ATAN2, Operation.ATAN2_PI,
    Operation.POW, Operation.POWR, Operation.POWN, Operation.ROOTN, Operation.COMPOUND,
    Operation.COMPARE_TO, Operation.IEEE_EQUALS,
    Operation.TOTAL_ORDER_COMPARE, Operation.TOTAL_ORDER_MAG_COMPARE,
    Operation.TOTAL_ORDER, Operation.TOTAL_ORDER_MAG, Operation.SAME_QUANTUM,
    Operation.COMPARE_QUIET_EQUAL, Operation.COMPARE_QUIET_GREATER, Operation.COMPARE_QUIET_GREATER_EQUAL,
    Operation.COMPARE_QUIET_GREATER_UNORDERED, Operation.COMPARE_QUIET_LESS, Operation.COMPARE_QUIET_LESS_EQUAL,
    Operation.COMPARE_QUIET_LESS_UNORDERED, Operation.COMPARE_QUIET_NOT_EQUAL, Operation.COMPARE_QUIET_NOT_GREATER,
    Operation.COMPARE_QUIET_NOT_LESS, Operation.COMPARE_QUIET_ORDERED, Operation.COMPARE_QUIET_UNORDERED,
    Operation.COMPARE_SIGNALING_EQUAL, Operation.COMPARE_SIGNALING_GREATER, Operation.COMPARE_SIGNALING_GREATER_EQUAL,
    Operation.COMPARE_SIGNALING_GREATER_UNORDERED, Operation.COMPARE_SIGNALING_LESS, Operation.COMPARE_SIGNALING_LESS_EQUAL,
    Operation.COMPARE_SIGNALING_LESS_UNORDERED, Operation.COMPARE_SIGNALING_NOT_EQUAL, Operation.COMPARE_SIGNALING_NOT_GREATER,
    Operation.COMPARE_SIGNALING_NOT_LESS,
    Operation.MAXIMUM_NUMBER, Operation.MINIMUM_NUMBER,
    Operation.MAXIMUM_MAGNITUDE_NUMBER, Operation.MINIMUM_MAGNITUDE_NUMBER,
    Operation.MAXIMUM, Operation.MINIMUM, Operation.MAXIMUM_MAGNITUDE, Operation.MINIMUM_MAGNITUDE,
    Operation.QUANTIZE, Operation.SCALE_B, Operation.SCALE_B_INT -> 2

    else -> 1
}
