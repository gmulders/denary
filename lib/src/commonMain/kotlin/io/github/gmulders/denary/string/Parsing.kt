package io.github.gmulders.denary.string

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.internal.TrueValue.EXACT
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE

private const val MAX_SAFE_EXP = 100_000L

/** Parse [s], or return `null` if it isn't a number. */
internal fun parseImpl(
    s: String,
    mode: RoundingMode = RoundingMode.HALF_EVEN,
    status: Decimal128Status? = null,
): Decimal128? {
    if (s.isEmpty()) return null

    var idx = 0
    val sign = when {
        s[idx] == '-' -> { idx++; true }
        s[idx] == '+' -> { idx++; false }
        else -> false
    }
    if (idx >= s.length) return null

    val rest = s.length - idx
    if ((rest == 8 && s.hasWordAt(idx, "infinity")) || (rest == 3 && s.hasWordAt(idx, "inf"))) {
        return if (sign) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
    }
    if (s.hasWordAt(idx, "snan")) {
        return parseNaN(sign, signaling = true, s.substring(idx + 4))
    }
    if (s.hasWordAt(idx, "nan")) {
        return parseNaN(sign, signaling = false, s.substring(idx + 3))
    }

    // We keep at most 38 significant digits, because that's what always fits in
    // a UInt128. Past that we only count the digits and note whether one of them
    // wasn't zero, because we need it for the rounding.
    val digits = StringBuilder()
    var dotSeen = false
    var anyDigit = false
    var fracCount = 0L     // digits after the dot (significant or not)
    var droppedCount = 0L  // significant digits dropped past the cap
    var dropped = false
    var i = idx
    while (i < s.length) {
        val c = s[i]
        if (c == '.') {
            if (dotSeen) return null // Multiple decimal points
            dotSeen = true
            i++
            continue
        }
        if (c !in '0'..'9') break
        anyDigit = true
        if (dotSeen) fracCount++
        if (c == '0' && digits.isEmpty()) { i++; continue }
        if (digits.length < UInt128.MAX_DIGITS) {
            digits.append(c)
        } else {
            droppedCount++
            if (c != '0') dropped = true
        }
        i++
    }

    if (!anyDigit) return null

    // Parse exponent
    var expLong = 0L
    if (i < s.length && (s[i] == 'E' || s[i] == 'e')) {
        i++
        if (i >= s.length) return null // Empty exponent
        // Parse exponent sign
        val expNeg = when {
            s[i] == '-' -> { i++; true }
            s[i] == '+' -> { i++; false }
            else -> false
        }
        // Parse exponent digits
        var expVal = 0L
        val expStart = i
        while (i < s.length && s[i] in '0'..'9') {
            expVal = expVal * 10 + (s[i] - '0')
            // We cap the exponent so the Long can't overflow. The cap is far
            // above the length of any string, so the digit counts we add below
            // can't bring a huge exponent back into range.
            if (expVal > 100_000_000_000_000_000L) expVal = 100_000_000_000_000_000L
            i++
        }
        if (i == expStart) return null // No exponent digits after sign
        expLong = if (expNeg) -expVal else expVal
    }

    // Reject trailing characters
    if (i != s.length) return null

    // Each digit after the point lowers the exponent by one, and each digit we
    // dropped raises it by one, wherever it was.
    expLong -= fracCount
    expLong += droppedCount

    val coefficient = if (digits.isEmpty()) UInt128.ZERO else UInt128.fromDecimalString(digits.toString())
    val exp = expLong.coerceIn(-MAX_SAFE_EXP, MAX_SAFE_EXP).toInt()

    return roundToDecimal128(
        sign = sign,
        coefficient = coefficient,
        exponent = exp,
        trueValue = if (dropped) JUST_ABOVE else EXACT,
        preShortened = droppedCount > 0,
        mode = mode,
        status = status,
    )
}

/**
 * `true` if this string has [word] at [start], with each letter in lowercase
 * or uppercase. Only ASCII letters count. [word] itself is in lowercase.
 */
private fun String.hasWordAt(start: Int, word: String): Boolean {
    if (length - start < word.length) return false
    for (i in word.indices) {
        val c = this[start + i]
        if (c != word[i] && c != word[i].uppercaseChar()) return false
    }
    return true
}

/** Make a NaN with payload [payloadStr], or return `null` if it isn't a valid payload. */
private fun parseNaN(sign: Boolean, signaling: Boolean, payloadStr: String): Decimal128? {
    if (!payloadStr.all { it in '0'..'9' }) return null
    val digits = payloadStr.trimStart('0')
    if (digits.length > Decimal128.PRECISION - 1) return null
    val payload = if (digits.isEmpty()) UInt128.ZERO else UInt128.fromDecimalString(digits)
    val kind = if (signaling) Decimal128.Kind.SNAN else Decimal128.Kind.QNAN
    return Decimal128(kind, sign, 0, payload)
}
