package io.github.gmulders.denary

import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.divide
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.exp.expm1
import io.github.gmulders.denary.log.logp1
import io.github.gmulders.denary.quantize.toDouble
import io.github.gmulders.denary.trig.sin
import io.github.gmulders.denary.trig.sinh
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * When an operation raises several signals and the context traps more than
 * one of them, the exception must name every trapped signal, not just the
 * first.
 */
class MultiTrapTest {

    @Test fun zeroDivZeroTrapsInvalid() {
        val ctx = Decimal128Context(
            traps = setOf(Signal.INVALID_OPERATION),
        )
        val ex = assertFailsWith<Decimal128Exception> {
            divide(Decimal128.ZERO, Decimal128.ZERO, ctx)
        }
        assertEquals(setOf(Signal.INVALID_OPERATION), ex.signals)
    }

    @Test fun overflowTrapsAllRequestedCompanions() {
        val ctx = Decimal128Context(traps = setOf(Signal.OVERFLOW, Signal.INEXACT))
        val ex = assertFailsWith<Decimal128Exception> {
            multiply(Decimal128.MAX_VALUE, Decimal128.MAX_VALUE, ctx)
        }
        assertEquals(setOf(Signal.OVERFLOW, Signal.INEXACT), ex.signals)
    }

    @Test fun underflowToZeroTrapsUnderflowAndClamped() {
        val ex = assertFailsWith<Decimal128Exception> {
            multiply(Decimal128.MIN_VALUE, Decimal128.MIN_VALUE, Decimal128Context(traps = setOf(Signal.UNDERFLOW, Signal.CLAMPED)))
        }
        assertTrue(Signal.UNDERFLOW in ex.signals, "expected UNDERFLOW, got ${ex.signals}")
        assertTrue(Signal.CLAMPED in ex.signals, "expected CLAMPED, got ${ex.signals}")
    }

    // 1E-6150 is exact, so it raises SUBNORMAL and not UNDERFLOW.
    @Test fun aTrapOnUnderflowLetsAnExactTinyResultPass() {
        val a = Decimal128.parse("1E-3100")
        val b = Decimal128.parse("1E-3050")
        val status = Decimal128Status()
        assertEquals("1E-6150", multiply(a, b, Decimal128Context.STRICT, status).toString())
        assertEquals(setOf(Signal.SUBNORMAL), status.raised())

        val trapSubnormal = Decimal128Context(traps = setOf(Signal.SUBNORMAL))
        val e = assertFailsWith<Decimal128Exception> { multiply(a, b, trapSubnormal) }
        assertEquals(setOf(Signal.SUBNORMAL), e.signals)
    }

    @Test fun throwIfTrappedNamesEveryTrappedSignal() {
        val signals = Signal.UNDERFLOW or Signal.CLAMPED or Signal.ROUNDED
        val ctx = Decimal128Context(traps = setOf(Signal.UNDERFLOW, Signal.CLAMPED, Signal.OVERFLOW))
        val status = Decimal128Status()
        val ex = assertFailsWith<Decimal128Exception> {
            throwIfTrapped(signals, ctx, status)
        }
        assertEquals(setOf(Signal.UNDERFLOW, Signal.CLAMPED), ex.signals)
        assertEquals(setOf(Signal.UNDERFLOW, Signal.CLAMPED, Signal.ROUNDED), status.raised())
    }

    @Test fun throwIfTrappedOnlyRecordsWhenNothingIsTrapped() {
        val status = Decimal128Status()
        throwIfTrapped(Signal.INEXACT or Signal.ROUNDED, Decimal128Context(traps = setOf(Signal.OVERFLOW)), status)
        assertEquals(setOf(Signal.INEXACT, Signal.ROUNDED), status.raised())
    }

    // A signal that is already on the status belongs to an earlier operation,
    // so it must not make a later one throw.
    @Test fun signalFromAnEarlierOperationDoesNotTrapALaterOne() {
        val status = Decimal128Status()
        status.raise(Signal.INEXACT)
        val ctx = Decimal128Context(traps = setOf(Signal.INEXACT))
        assertEquals(Decimal128.parse("3"), add(Decimal128.ONE, Decimal128.parse("2"), ctx, status))
    }

    @Test fun raiseAllExceptDropsExcludedSignal() {
        val from = Decimal128Status()
        from.raise(Signal.INEXACT)
        from.raise(Signal.ROUNDED)
        val to = Decimal128Status()
        raiseAllExcept(from, to, Signal.ROUNDED)
        assertTrue(to.isRaised(Signal.INEXACT))
        assertFalse(to.isRaised(Signal.ROUNDED))
    }

    // sinh must overflow the way a multiply does, with all three signals in
    // the exception.
    @Test fun sinhOverflowTrapsAllCompanions() {
        val ctx = Decimal128Context(traps = setOf(Signal.OVERFLOW, Signal.INEXACT, Signal.ROUNDED))
        val ex = assertFailsWith<Decimal128Exception> {
            sinh(Decimal128.parse("1E6"), ctx)
        }
        assertEquals(setOf(Signal.OVERFLOW, Signal.INEXACT, Signal.ROUNDED), ex.signals)
    }

    // STRICT traps OVERFLOW but not INEXACT or ROUNDED. Those two must still
    // reach the status before the exception is thrown.
    @Test fun sinhOverflowUnderStrictRecordsCompanions() {
        val status = Decimal128Status()
        assertFailsWith<Decimal128Exception> {
            sinh(Decimal128.parse("1E6"), Decimal128Context.STRICT, status)
        }
        assertTrue(status.isRaised(Signal.INEXACT), "INEXACT must reach the status before the trap throws")
        assertTrue(status.isRaised(Signal.ROUNDED), "ROUNDED must reach the status before the trap throws")
    }

    // Every rounded result raises INEXACT and ROUNDED, and both must reach the
    // exception.
    @Test fun sinTrapsInexactAndRoundedTogether() {
        val ctx = Decimal128Context(traps = setOf(Signal.INEXACT, Signal.ROUNDED))
        val ex = assertFailsWith<Decimal128Exception> {
            sin(Decimal128.parse("0.5"), ctx)
        }
        assertEquals(setOf(Signal.INEXACT, Signal.ROUNDED), ex.signals)
    }

    @Test fun toDoubleOverflowTrapsInexactAndOverflow() {
        val ctx = Decimal128Context(traps = setOf(Signal.INEXACT, Signal.OVERFLOW))
        val ex = assertFailsWith<Decimal128Exception> {
            Decimal128.parse("1E400").toDouble(ctx)
        }
        assertEquals(setOf(Signal.INEXACT, Signal.OVERFLOW), ex.signals)
    }

    // For a tiny x, expm1 and logp1 give a subnormal, with INEXACT, ROUNDED,
    // SUBNORMAL and UNDERFLOW. All four must be raised at once, or a trap on
    // INEXACT would throw before UNDERFLOW is raised.
    @Test fun expm1TinySubnormalTrapsInexactAndUnderflow() {
        val ctx = Decimal128Context(traps = setOf(Signal.UNDERFLOW, Signal.INEXACT))
        val ex = assertFailsWith<Decimal128Exception> {
            expm1(Decimal128.parse("1E-6150"), ctx)
        }
        assertEquals(setOf(Signal.UNDERFLOW, Signal.INEXACT), ex.signals)
    }

    @Test fun logp1TinySubnormalTrapsInexactAndUnderflow() {
        val ctx = Decimal128Context(traps = setOf(Signal.UNDERFLOW, Signal.INEXACT))
        val ex = assertFailsWith<Decimal128Exception> {
            logp1(Decimal128.parse("1E-6150"), ctx)
        }
        assertEquals(setOf(Signal.UNDERFLOW, Signal.INEXACT), ex.signals)
    }

    // A trap only fires for its own signal, so 1/3 raises INEXACT and goes on.
    @Test fun trapForAnotherSignalLetsTheResultThrough() {
        val ctx = Decimal128Context(traps = setOf(Signal.OVERFLOW))
        val status = Decimal128Status()
        val r = divide(Decimal128.ONE, Decimal128.parse("3"), ctx, status)
        assertEquals("0.3333333333333333333333333333333333", r.toString())
        assertTrue(status.isRaised(Signal.INEXACT))
    }
}
