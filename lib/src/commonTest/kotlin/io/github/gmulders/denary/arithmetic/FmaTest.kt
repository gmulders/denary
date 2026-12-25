package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertEquals

class FmaTest {

    @Test
    fun fmaWithDefaultContextAndStatus() {
        val result = fma(
            Decimal128.parse("2"),
            Decimal128.parse("3"),
            Decimal128.parse("4"),
        )
        assertEquals("10", result.toString())
    }

    @Test
    fun fmaZeroProductAtMaxExponentDoesNotClamp() {
        // 0E+6111 has the largest exponent, not one above it, so nothing is
        // clamped, neither when it is parsed nor in fma.
        val status = Decimal128Status()
        val result = fma(
            Decimal128.parse("0E+6111"),
            Decimal128.ONE,
            Decimal128.parse("0E+6111"),
            Decimal128Context.DEFAULT,
            status,
        )
        assertEquals(true, result.isZero)
        assertEquals(false, status.isRaised(Signal.CLAMPED))
    }

    @Test
    fun fmaDropsAnAddendBelowAWideProduct() {
        // The product 10^38 has 39 digits, one more than is sure to fit in a
        // UInt128, and 0.6 lies below even the last of them. Both have to be
        // dropped, and the result is just 1E+38.
        val result = fma(
            Decimal128.parse("10000000000000000000"),
            Decimal128.parse("10000000000000000000"),
            Decimal128.parse("6E-1"),
        )
        assertEquals("1.000000000000000000000000000000000E+38", result.toString())
    }

    @Test
    fun fmaOperandClampedAtParseNotOperation() {
        // 1E+6144 is above the largest exponent, so parsing it clamps it and
        // raises CLAMPED. That signal stays in the status after fma.
        val status = Decimal128Status()
        val x = Decimal128.parse("1E+6144", Decimal128Context.DEFAULT, status)
        val z = Decimal128.parse("1E+6144", Decimal128Context.DEFAULT, status)
        val result = fma(x, Decimal128.ONE, z, Decimal128Context.DEFAULT, status)
        assertEquals("2.000000000000000000000000000000000E+6144", result.toString())
        assertEquals(true, status.isRaised(Signal.CLAMPED))
    }

    @Test
    fun fmaNoSpuriousClampForSignificantTrailingZero() {
        // The operands have exponent 6111, the largest one, and the exact result
        // lands at its preferred exponent, 6111, so there is no CLAMPED.
        val status = Decimal128Status()
        val result = fma(
            Decimal128.parse("2.0E+6112"),
            Decimal128.ONE,
            Decimal128.parse("-1.0E+6112"),
            Decimal128Context.DEFAULT,
            status,
        )
        assertEquals("1.0E+6112", result.toString())
        assertEquals(false, status.isRaised(Signal.CLAMPED))
    }

    @Test
    fun residueFlipCoversAllBranches() {
        assertEquals(Residue.GT_HALF, Residue.LT_HALF.flip())
        assertEquals(Residue.LT_HALF, Residue.GT_HALF.flip())
        assertEquals(Residue.HALF, Residue.HALF.flip())
        assertEquals(Residue.EXACT, Residue.EXACT.flip())
    }

    // On its own the product would be clamped at the top of the range. But the
    // preferred exponent of fma is at most the exponent of the zero addend, so
    // padding toward it is not clamping. A zero at exponent 6111 makes the
    // preferred exponent 6111, and the padding stops there.
    @Test
    fun zeroAddendDoesNotInheritTheProductsClamp() {
        val status = Decimal128Status()
        val r = fma(Decimal128.parse("1E+6111"), Decimal128.parse("6.02214076E+23"), Decimal128.ZERO,
            Decimal128Context.DEFAULT, status)
        assertEquals("6.022140760000000000000000000000000E+6134", r.toString())
        assertFalse(status.isRaised(Signal.CLAMPED), "fma raised CLAMPED for an ideal exponent of 0")
        val atTop = Decimal128Status()
        val t = fma(Decimal128.parse("1E+6111"), Decimal128.parse("6.02214076E+23"), Decimal128.parse("0E+6111"),
            Decimal128Context.DEFAULT, atTop)
        assertEquals("6.02214076000000000000000E+6134", t.toString())
        assertFalse(atTop.isRaised(Signal.CLAMPED), "the ideal exponent 6111 is attainable")
        assertTrue(fma(Decimal128.parse("1E-6143"), Decimal128.parse("1E-6143"), Decimal128.ZERO).isZero)
    }
}
