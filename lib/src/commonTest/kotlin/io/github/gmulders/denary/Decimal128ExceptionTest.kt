package io.github.gmulders.denary

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class Decimal128ExceptionTest {

    @Test fun singleSignal() {
        val ex = Decimal128Exception(Signal.OVERFLOW)
        assertEquals(setOf(Signal.OVERFLOW), ex.signals)
        assertTrue(ex.message!!.contains("OVERFLOW"))
    }

    @Test fun multipleSignals() {
        val ex = Decimal128Exception(setOf(Signal.OVERFLOW, Signal.INEXACT))
        assertEquals(setOf(Signal.OVERFLOW, Signal.INEXACT), ex.signals)
    }

    @Test fun customMessage() {
        val ex = Decimal128Exception(Signal.INEXACT, "custom")
        assertEquals("custom", ex.message)
    }

    @Test fun emptySignalsThrows() {
        assertFailsWith<IllegalArgumentException> {
            Decimal128Exception(emptySet())
        }
    }
}
