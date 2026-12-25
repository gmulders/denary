package io.github.gmulders.denary

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Decimal128StatusTest {

    @Test fun freshStatusIsClean() {
        val s = Decimal128Status()
        assertTrue(s.isClean)
        assertEquals("Status{clean}", s.toString())
    }

    @Test fun raiseAndCheck() {
        val s = Decimal128Status()
        s.raise(Signal.INEXACT)
        assertFalse(s.isClean)
        assertTrue(s.isRaised(Signal.INEXACT))
        assertTrue(s.toString().contains("INEXACT"))
    }

    @Test fun clearResetsFlags() {
        val s = Decimal128Status()
        s.raise(Signal.OVERFLOW)
        s.clear()
        assertTrue(s.isClean)
    }

    @Test fun snapshotAndRestore() {
        val s = Decimal128Status()
        s.raise(Signal.INEXACT)
        val snap = s.snapshot()
        s.raise(Signal.OVERFLOW)
        s.restore(snap)
        assertTrue(s.isRaised(Signal.INEXACT))
        assertFalse(s.isRaised(Signal.OVERFLOW))
    }

    @Test fun raiseAndTestASetOfSignals() {
        val s = Decimal128Status()
        s.raise(setOf(Signal.INEXACT, Signal.ROUNDED))
        assertEquals(setOf(Signal.INEXACT, Signal.ROUNDED), s.raised())
        assertTrue(s.isAnyRaised(setOf(Signal.OVERFLOW, Signal.ROUNDED)))
        assertFalse(s.isAnyRaised(setOf(Signal.OVERFLOW, Signal.UNDERFLOW)))
        assertFalse(s.isAnyRaised(emptySet()))
    }

    @Test fun clearASetLeavesTheOtherSignalsRaised() {
        val s = Decimal128Status()
        s.raise(setOf(Signal.INEXACT, Signal.ROUNDED, Signal.OVERFLOW))
        s.clear(setOf(Signal.INEXACT, Signal.UNDERFLOW))
        assertEquals(setOf(Signal.ROUNDED, Signal.OVERFLOW), s.raised())
    }

    @Test fun restorePutsEverySignalBack() {
        val s = Decimal128Status()
        s.raise(Signal.INEXACT)
        val saved = s.raised()
        s.clear()
        s.raise(Signal.OVERFLOW)
        s.restore(saved)
        assertEquals(setOf(Signal.INEXACT), s.raised())
    }

    @Test fun restoreOfAGroupOnlyTouchesThatGroup() {
        val s = Decimal128Status()
        s.raise(Signal.INEXACT)
        val saved = s.raised()
        s.clear()
        s.raise(setOf(Signal.OVERFLOW, Signal.UNDERFLOW))
        s.restore(saved, setOf(Signal.INEXACT, Signal.OVERFLOW))
        assertEquals(setOf(Signal.INEXACT, Signal.UNDERFLOW), s.raised())
    }

    @Test fun aSavedSetCanBeTestedLikeTheLiveFlags() {
        val s = Decimal128Status()
        s.raise(Signal.INEXACT)
        val saved = s.raised()
        s.clear()
        assertTrue(saved.isAnyRaised(setOf(Signal.INEXACT, Signal.OVERFLOW)))
        assertFalse(saved.isAnyRaised(setOf(Signal.OVERFLOW)))
        assertFalse(saved.isAnyRaised(emptySet()))
    }

    @Test fun theSignalsAreTheFiveIeeeOnesAndThreeExtras() {
        assertEquals(
            listOf(
                Signal.INVALID_OPERATION, Signal.DIVISION_BY_ZERO, Signal.OVERFLOW, Signal.UNDERFLOW,
                Signal.SUBNORMAL, Signal.INEXACT, Signal.ROUNDED, Signal.CLAMPED,
            ),
            Signal.entries.toList(),
        )
        assertEquals(5, RoundingMode.entries.size)
    }
}
