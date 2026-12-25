package io.github.gmulders.denary.internal

private val HAS_UNSIGNED_MULTIPLY_HIGH: Boolean = try {
    Math::class.java.getMethod("unsignedMultiplyHigh", Long::class.java, Long::class.java)
    true
} catch (_: NoSuchMethodException) {
    false
}

/** Upper 64 bits of a 64 * 64 unsigned product. Uses Math.unsignedMultiplyHigh (JVM 18+) when available. */
internal actual fun mulHigh64(a: ULong, b: ULong): ULong {
    val aLong = a.toLong()
    val bLong = b.toLong()
    return if (HAS_UNSIGNED_MULTIPLY_HIGH) {
        Math.unsignedMultiplyHigh(aLong, bLong).toULong()
    } else {
        mulHigh64Fallback(aLong, bLong)
    }
}

internal fun mulHigh64Fallback(aLong: Long, bLong: Long): ULong {
    val signed = Math.multiplyHigh(aLong, bLong)
    return (signed + (aLong and (bLong shr 63)) + (bLong and (aLong shr 63))).toULong()
}
