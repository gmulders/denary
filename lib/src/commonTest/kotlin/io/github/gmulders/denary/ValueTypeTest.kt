package io.github.gmulders.denary

import io.github.gmulders.denary.comparison.ieeeEquals
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Check the value type itself: its two encodings, the sign operations,
 * equality, order and the format constants.
 */
class ValueTypeTest {
    private fun dec(coefficient: ULong, exponent: Int, negative: Boolean = false) =
        Decimal128.of(negative, exponent, 0uL, coefficient)

    private val subnormal = Decimal128.MIN_VALUE
    private val signalingNaN = Decimal128.SIGNALING_NAN

    @Test
    fun oneEncodesToItsKnownBidAndDpdBits() {
        assertEquals(0x3040000000000000uL to 1uL, Decimal128.ONE.toBits())
        assertEquals(0x2208000000000000uL to 1uL, Decimal128.ONE.toDpdBits())
    }

    @Test
    fun bothEncodingsRoundTrip() {
        val values = listOf(
            Decimal128.ZERO, Decimal128.NEGATIVE_ZERO, Decimal128.ONE, Decimal128.TEN,
            Decimal128.MAX_VALUE, Decimal128.NEGATIVE_MAX_VALUE, Decimal128.MIN_VALUE,
            Decimal128.MIN_NORMAL, Decimal128.POSITIVE_INFINITY, Decimal128.NEGATIVE_INFINITY,
            dec(12345u, -3), dec(100u, -2, negative = true),
        )
        for (v in values) {
            val (bidHi, bidLo) = v.toBits()
            val fromBid = Decimal128.fromBits(bidHi, bidLo)
            assertEquals(v.classify(), fromBid.classify())
            assertEquals(v.exponent, fromBid.exponent)
            assertEquals(v.coefficientHigh, fromBid.coefficientHigh)
            assertEquals(v.coefficientLow, fromBid.coefficientLow)

            val (dpdHi, dpdLo) = v.toDpdBits()
            val fromDpd = Decimal128.fromDpdBits(dpdHi, dpdLo)
            assertEquals(v.toBits(), fromDpd.toBits())
        }
    }

    @Test
    fun negateOnlyFlipsTheSign() {
        val x = dec(15u, -1)
        assertTrue(x.negate().isNegative)
        assertEquals(x.toBits(), x.negate().negate().toBits())
        assertEquals(x.exponent, x.negate().exponent)
        assertEquals(x.coefficientLow, x.negate().coefficientLow)
        assertTrue(Decimal128.ZERO.negate().isNegative)
        assertTrue(Decimal128.ZERO.negate().isZero)
    }

    @Test
    fun theSignOperationsLeaveASignalingNaNSignaling() {
        assertTrue(signalingNaN.negate().isSignalingNaN)
        assertTrue(signalingNaN.negate().isNegative)
        assertTrue(signalingNaN.negate().abs().isSignalingNaN)
        assertFalse(signalingNaN.negate().abs().isNegative)
        assertTrue(signalingNaN.copySign(Decimal128.NEGATIVE_ONE).isSignalingNaN)
        assertTrue(signalingNaN.copySign(Decimal128.NEGATIVE_ONE).isNegative)
    }

    @Test
    fun absAndCopySignKeepASubnormalAsItIs() {
        val negative = subnormal.negate()
        assertEquals(subnormal.toBits(), negative.abs().toBits())
        assertEquals(negative.toBits(), subnormal.copySign(Decimal128.NEGATIVE_ONE).toBits())
        assertEquals(subnormal.toBits(), negative.copySign(Decimal128.ONE).toBits())
    }

    @Test
    fun equalsLooksAtTheValueNotTheQuantum() {
        val one = dec(1u, 0)
        val oneWithTwoZeros = dec(100u, -2)
        assertEquals(one, oneWithTwoZeros)
        assertEquals(one.hashCode(), oneWithTwoZeros.hashCode())
        assertEquals(0, one.compareTo(oneWithTwoZeros))
        assertNotEquals(one.toBits(), oneWithTwoZeros.toBits())
    }

    @Test
    fun theZerosAreEqualAndAllNaNsAreEqual() {
        assertEquals(Decimal128.ZERO, Decimal128.NEGATIVE_ZERO)
        assertEquals(Decimal128.ZERO.hashCode(), Decimal128.NEGATIVE_ZERO.hashCode())
        assertEquals(Decimal128.NaN, Decimal128.NaN.negate())
        assertEquals(Decimal128.NaN, signalingNaN)
        assertEquals(Decimal128.NaN.hashCode(), signalingNaN.hashCode())
    }

    @Test
    fun compareToPutsNaNHighestWhereIeeeLeavesItUnordered() {
        assertTrue(Decimal128.ONE < Decimal128.NaN)
        assertTrue(Decimal128.POSITIVE_INFINITY < Decimal128.NaN)
        assertFalse(Decimal128.NaN < Decimal128.ONE)
        assertFalse(Decimal128.NaN.ieeeEquals(Decimal128.NaN))
        assertTrue(Decimal128.ONE.ieeeEquals(dec(10u, -1)))
    }

    @Test
    fun compareToOrdersTheFiniteValuesAndInfinities() {
        val ascending = listOf(
            Decimal128.NEGATIVE_INFINITY, Decimal128.NEGATIVE_MAX_VALUE, Decimal128.NEGATIVE_ONE,
            Decimal128.ZERO, Decimal128.MIN_VALUE, Decimal128.MIN_NORMAL, Decimal128.ONE,
            dec(15u, -1), Decimal128.TEN, Decimal128.MAX_VALUE, Decimal128.POSITIVE_INFINITY,
        )
        assertEquals(ascending, ascending.shuffled(kotlin.random.Random(1)).sorted())
        for (i in 1 until ascending.size) {
            assertTrue(ascending[i - 1] < ascending[i], "position $i")
        }
    }

    @Test
    fun adjustedExponentIsTheExponentOfTheLeadingDigit() {
        assertEquals(3, dec(1234u, 0).adjustedExponent)
        assertEquals(0, dec(1234u, -3).adjustedExponent)
        assertEquals(Decimal128.EMIN, Decimal128.MIN_NORMAL.adjustedExponent)
        assertEquals(Decimal128.EMAX, Decimal128.MAX_VALUE.adjustedExponent)
    }

    @Test
    fun sameQuantumComparesExponents() {
        assertTrue(dec(1u, -2).sameQuantum(dec(999u, -2)))
        assertFalse(dec(1u, -2).sameQuantum(dec(1u, -3)))
        assertTrue(Decimal128.NaN.sameQuantum(signalingNaN))
        assertTrue(Decimal128.POSITIVE_INFINITY.sameQuantum(Decimal128.NEGATIVE_INFINITY))
        assertFalse(Decimal128.POSITIVE_INFINITY.sameQuantum(Decimal128.ONE))
    }

    @Test
    fun theFormatSaysWhichRadixAndWhichEditionItFollows() {
        assertEquals(10, Decimal128.RADIX)
        assertFalse(Decimal128.IS_754_VERSION_1985)
        assertFalse(Decimal128.IS_754_VERSION_2008)
        assertTrue(Decimal128.IS_754_VERSION_2019)
    }

    @Test
    fun fromLongHandlesTheMostNegativeLong() {
        val v = Decimal128.fromLong(Long.MIN_VALUE)
        assertTrue(v.isNegative)
        assertEquals(0, v.exponent)
        assertEquals(1uL shl 63, v.coefficientLow)
        assertEquals(0uL, v.coefficientHigh)
    }
}
