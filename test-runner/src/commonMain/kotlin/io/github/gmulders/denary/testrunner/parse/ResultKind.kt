package io.github.gmulders.denary.testrunner.parse

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.testrunner.model.Answer
import io.github.gmulders.denary.testrunner.model.Operation

/** The kind of answer an operation gives. */
internal enum class ResultKind {
    DECIMAL, WHOLE_NUMBER, UNSIGNED_WHOLE_NUMBER, BOOL, BINARY32, BINARY64, ENCODING, TEXT, SCALED_PRODUCT,
}

/** Return the kind of answer [operation] gives, so that a parser knows how to read the expected result. */
internal fun resultKind(operation: Operation?): ResultKind = when (operation) {
    null -> ResultKind.TEXT

    Operation.SCALED_PROD, Operation.SCALED_PROD_SUM, Operation.SCALED_PROD_DIFF -> ResultKind.SCALED_PRODUCT

    Operation.TO_BYTE, Operation.TO_SHORT, Operation.TO_INT, Operation.TO_LONG,
    Operation.TO_BYTE_EXACT, Operation.TO_SHORT_EXACT, Operation.TO_INT_EXACT, Operation.TO_LONG_EXACT,
    Operation.CLASSIFY, Operation.COMPARE_TO, Operation.TOTAL_ORDER_COMPARE, Operation.TOTAL_ORDER_MAG_COMPARE,
    Operation.RADIX -> ResultKind.WHOLE_NUMBER

    Operation.TO_UBYTE, Operation.TO_USHORT, Operation.TO_UINT, Operation.TO_ULONG,
    Operation.TO_UBYTE_EXACT, Operation.TO_USHORT_EXACT, Operation.TO_UINT_EXACT, Operation.TO_ULONG_EXACT ->
        ResultKind.UNSIGNED_WHOLE_NUMBER

    Operation.COMPARE_QUIET_EQUAL, Operation.COMPARE_QUIET_GREATER, Operation.COMPARE_QUIET_GREATER_EQUAL,
    Operation.COMPARE_QUIET_GREATER_UNORDERED, Operation.COMPARE_QUIET_LESS, Operation.COMPARE_QUIET_LESS_EQUAL,
    Operation.COMPARE_QUIET_LESS_UNORDERED, Operation.COMPARE_QUIET_NOT_EQUAL, Operation.COMPARE_QUIET_NOT_GREATER,
    Operation.COMPARE_QUIET_NOT_LESS, Operation.COMPARE_QUIET_ORDERED, Operation.COMPARE_QUIET_UNORDERED,
    Operation.COMPARE_SIGNALING_EQUAL, Operation.COMPARE_SIGNALING_GREATER, Operation.COMPARE_SIGNALING_GREATER_EQUAL,
    Operation.COMPARE_SIGNALING_GREATER_UNORDERED, Operation.COMPARE_SIGNALING_LESS, Operation.COMPARE_SIGNALING_LESS_EQUAL,
    Operation.COMPARE_SIGNALING_LESS_UNORDERED, Operation.COMPARE_SIGNALING_NOT_EQUAL, Operation.COMPARE_SIGNALING_NOT_GREATER,
    Operation.COMPARE_SIGNALING_NOT_LESS,
    Operation.IEEE_EQUALS, Operation.SAME_QUANTUM, Operation.TOTAL_ORDER, Operation.TOTAL_ORDER_MAG,
    Operation.IS_754_VERSION_1985, Operation.IS_754_VERSION_2008, Operation.IS_754_VERSION_2019,
    Operation.IS_NAN, Operation.IS_INFINITE, Operation.IS_FINITE, Operation.IS_NORMAL, Operation.IS_SUBNORMAL,
    Operation.IS_ZERO, Operation.IS_NEGATIVE, Operation.IS_CANONICAL, Operation.IS_SIGNALING_NAN -> ResultKind.BOOL

    Operation.TO_FLOAT -> ResultKind.BINARY32
    Operation.TO_DOUBLE -> ResultKind.BINARY64
    Operation.TO_DPD_BITS, Operation.TO_BITS -> ResultKind.ENCODING

    Operation.TO_SCIENTIFIC_STRING, Operation.TO_PLAIN_STRING -> ResultKind.TEXT

    else -> ResultKind.DECIMAL
}

/** Read the expected result of [operation] from [text]. */
fun readAnswer(operation: Operation?, text: String): Answer = when {
    text == Answer.Rejected.text -> Answer.Rejected
    else -> readAnswerOfKind(resultKind(operation), text)
}

private fun readAnswerOfKind(kind: ResultKind, text: String): Answer = when (kind) {
    ResultKind.DECIMAL -> Answer.Decimal(Decimal128.parse(text))
    ResultKind.WHOLE_NUMBER -> Answer.WholeNumber(text.toLong())
    ResultKind.UNSIGNED_WHOLE_NUMBER -> Answer.UnsignedWholeNumber(text.toULong())
    ResultKind.BOOL -> when (text) {
        "1" -> Answer.Bool(true)
        "0" -> Answer.Bool(false)
        else -> throw IllegalArgumentException("Not 1 or 0: $text")
    }
    ResultKind.TEXT -> Answer.Text(text)
    ResultKind.SCALED_PRODUCT -> {
        val (product, scale) = text.split("*10^")
        Answer.ScaledProduct(Decimal128.parse(product), scale.toLong())
    }
    ResultKind.BINARY32, ResultKind.BINARY64, ResultKind.ENCODING ->
        throw IllegalArgumentException("Only Intel gives bits as a result, and it writes them its own way")
}
