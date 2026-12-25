package io.github.gmulders.denary

import io.github.gmulders.denary.arithmetic.divide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class Decimal128ContextTest {

    @Test fun strictContextTraps() {
        assertTrue(Signal.INVALID_OPERATION in Decimal128Context.STRICT.traps)
        assertTrue(Signal.OVERFLOW in Decimal128Context.STRICT.traps)
    }

    @Test fun withKeepsWhatItIsNotGiven() {
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
        val trapping = ctx.with(traps = setOf(Signal.OVERFLOW))
        assertEquals(RoundingMode.TOWARD_ZERO, trapping.roundingMode)
        assertEquals(setOf(Signal.OVERFLOW), trapping.traps)
        val rounding = trapping.with(roundingMode = RoundingMode.HALF_AWAY)
        assertEquals(RoundingMode.HALF_AWAY, rounding.roundingMode)
        assertEquals(setOf(Signal.OVERFLOW), rounding.traps)
    }

    @Test fun aContextDoesNotFollowTheSetItWasGiven() {
        val mine = mutableSetOf(Signal.OVERFLOW)
        val ctx = Decimal128Context(traps = mine)
        val copy = ctx.with(roundingMode = RoundingMode.TOWARD_ZERO)
        mine += Signal.DIVISION_BY_ZERO

        assertEquals(setOf(Signal.OVERFLOW), ctx.traps)
        assertEquals(setOf(Signal.OVERFLOW), copy.traps)
        assertEquals(Decimal128.POSITIVE_INFINITY, divide(Decimal128.ONE, Decimal128.ZERO, ctx))
        assertEquals(Decimal128.POSITIVE_INFINITY, divide(Decimal128.ONE, Decimal128.ZERO, copy))
    }

    // On the JVM a set from setOf() can be cast to a MutableSet and emptied.
    // The set a context hands out is not the one it works with, so that does
    // nothing to the context.
    @Test fun aContextDoesNotFollowTheSetItHandsOut() {
        val ctx = Decimal128Context(traps = setOf(Signal.DIVISION_BY_ZERO))
        @Suppress("UNCHECKED_CAST")
        (ctx.traps as? MutableSet<Signal>)?.clear()

        assertEquals(setOf(Signal.DIVISION_BY_ZERO), ctx.traps)
        assertFailsWith<Decimal128Exception> { divide(Decimal128.ONE, Decimal128.ZERO, ctx) }
    }
}
