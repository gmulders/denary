package io.github.gmulders.denary.internal

import kotlin.test.Test
import kotlin.test.assertEquals

class MulHigh64FallbackTest {

    @Test
    fun smallValues() {
        assertEquals(0uL, mulHigh64Fallback(3L, 5L))
    }

    @Test
    fun largeUnsigned() {
        // -1L is 0xFFFFFFFFFFFFFFFF, and its square is
        // 0xFFFFFFFFFFFFFFFE_0000000000000001.
        val a = -1L
        val b = -1L
        assertEquals(0xFFFFFFFFFFFFFFFEuL, mulHigh64Fallback(a, b))
    }

    @Test
    fun mixedSignBits() {
        // Long.MIN_VALUE is 0x8000000000000000, and twice that is
        // 0x1_0000000000000000.
        val a = Long.MIN_VALUE
        val b = 2L
        assertEquals(1uL, mulHigh64Fallback(a, b))
    }

    @Test
    fun agreesWithMulHigh64() {
        val pairs = listOf(
            0uL to 0uL,
            1uL to 1uL,
            ULong.MAX_VALUE to ULong.MAX_VALUE,
            ULong.MAX_VALUE to 1uL,
            0x8000000000000000uL to 0x8000000000000000uL,
            0x123456789ABCDEF0uL to 0xFEDCBA9876543210uL,
        )
        for ((a, b) in pairs) {
            assertEquals(
                mulHigh64(a, b),
                mulHigh64Fallback(a.toLong(), b.toLong()),
                "mismatch for $a * $b"
            )
        }
    }
}
