package io.github.gmulders.denary.internal

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.RoundingMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ExactSumRoundOnceTest {

    private val mode = RoundingMode.HALF_EVEN

    // round() leaves the magnitude in the limbs, so a second round of a
    // negative total would come out positive. It has to refuse instead.
    @Test
    fun roundTwiceFails() {
        val total = ExactSum(Decimal128.MIN_EXPONENT)
        total.add(true, UInt256(0uL, 0uL, 0uL, 5uL), 0)
        assertEquals(Decimal128.parse("-5"), total.round(mode, null))
        assertFailsWith<IllegalStateException> { total.round(mode, null) }
    }

    @Test
    fun addAfterRoundFails() {
        val total = ExactSum(Decimal128.MIN_EXPONENT)
        total.add(false, UInt256(0uL, 0uL, 0uL, 5uL), 0)
        total.round(mode, null)
        assertFailsWith<IllegalStateException> { total.add(false, UInt256(0uL, 0uL, 0uL, 1uL), 0) }
    }

    @Test
    fun roundTwiceFailsWithoutTerms() {
        val total = ExactSum(Decimal128.MIN_EXPONENT)
        total.round(mode, null)
        assertFailsWith<IllegalStateException> { total.round(mode, null) }
    }
}
