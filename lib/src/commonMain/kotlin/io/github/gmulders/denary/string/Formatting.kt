package io.github.gmulders.denary.string

import io.github.gmulders.denary.*

/**
 * Convert to a scientific-notation string.
 *
 * Uses scientific notation like `1.2E+20` when the exponent is positive or the
 * adjusted exponent is below -6, and plain notation like `0.0012` otherwise.
 * [toString] returns this same string.
 *
 * The name comes from to-scientific-string in the General Decimal Arithmetic
 * spec, which defines this layout.
 */
@Ieee754("5.4.2", "5.12", "5.12.2", operations = ["convertToDecimalCharacter"])
fun Decimal128.toScientificString(): String {
    if (!isFinite) return nonFiniteString()

    val digits = internalCoefficient.toDecimalString()
    val adjustedExp = exponent + digits.length - 1
    if (exponent <= 0 && adjustedExp >= -6) return toPlainString()

    return buildString {
        if (isNegative) append('-')
        append(digits[0])
        if (digits.length > 1) {
            append('.')
            append(digits, 1, digits.length)
        }
        append('E')
        if (adjustedExp >= 0) append('+')
        append(adjustedExp)
    }
}

/**
 * Convert to a string without an exponent, such as `1200` for `1.2E+3`.
 *
 * A large exponent spells out as a long run of zeros, so `1E-6176` becomes a
 * string of over 6,000 characters.
 */
@Extension
fun Decimal128.toPlainString(): String {
    if (!isFinite) return nonFiniteString()

    val sign = if (isNegative) "-" else ""
    val coeff = internalCoefficient
    val exp = exponent

    if (coeff.isZero && exp >= 0) return "${sign}0"

    val digits = coeff.toDecimalString()

    return when {
        exp >= 0 -> sign + digits + "0".repeat(exp)
        -exp < digits.length -> {
            val intPart = digits.length + exp
            sign + digits.substring(0, intPart) + "." + digits.substring(intPart)
        }
        else -> {
            sign + "0." + "0".repeat(-exp - digits.length) + digits
        }
    }
}

private fun Decimal128.nonFiniteString(): String = buildString {
    if (isNegative) append('-')
    append(if (isInfinite) "Infinity" else if (isQuietNaN) "NaN" else "sNaN")
    if (isNaN && !internalCoefficient.isZero) append(internalCoefficient.toDecimalString())
}
