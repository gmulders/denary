package io.github.gmulders.denary.quantize

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ScaleBHugeExponentTest {
    @Test fun hugeIntegerExponentOverflows() {
        // n is 10^20 - 1, which is too large for an Int. It is still a whole
        // number, so the result just overflows.
        val hugeN = Decimal128.fromBits(0x3040000000000005uL, 0x6bc75e2d630fffffuL)
        val status = Decimal128Status()
        val result = scaleB(Decimal128.ONE, hugeN, Decimal128Context.DEFAULT, status)
        assertTrue(result.isPositiveInfinity)
        assertEquals(setOf(Signal.OVERFLOW, Signal.INEXACT, Signal.ROUNDED), status.raised())
    }

    @Test fun hugeNegativeExponentUnderflows() {
        val status = Decimal128Status()
        val result = scaleB(Decimal128.ONE, Decimal128.parse("-1E+30"), Decimal128Context.DEFAULT, status)
        assertTrue(result.isZero)
        assertTrue(status.isRaised(Signal.UNDERFLOW))
        assertTrue(status.isRaised(Signal.INEXACT))
    }

    @Test fun anyWayOfWritingAWholeNumberWorks() {
        val x = Decimal128.parse("1.5")
        assertEquals("1.5E+20", scaleB(x, Decimal128.parse("20")).toString())
        assertEquals("1.5E+20", scaleB(x, Decimal128.parse("2E+1")).toString())
        assertEquals("1.5E+20", scaleB(x, Decimal128.parse("20.0")).toString())
        assertEquals("1.5E-20", scaleB(x, Decimal128.parse("-2.0E+1")).toString())
        assertEquals("1.5", scaleB(x, Decimal128.parse("0E+5")).toString())
    }

    @Test fun aNonWholeOrInfiniteExponentIsInvalid() {
        for (n in listOf("0.5", "20.1", "1E-1", "Infinity", "-Infinity")) {
            val status = Decimal128Status()
            val result = scaleB(Decimal128.ONE, Decimal128.parse(n), Decimal128Context.DEFAULT, status)
            assertTrue(result.isNaN, n)
            assertEquals(setOf(Signal.INVALID_OPERATION), status.raised(), n)
        }
    }

    @Test fun zeroAndInfinityKeepTheirValueForAnyExponent() {
        assertTrue(scaleB(Decimal128.POSITIVE_INFINITY, Decimal128.parse("-1E+30")).isPositiveInfinity)
        assertTrue(scaleB(Decimal128.NEGATIVE_ZERO, Decimal128.parse("1E+30")).let { it.isZero && it.isNegative })
    }
}

class ScaleBDefaultArgsTest {
    @Test fun basic() {
        val result = scaleB(Decimal128.parse("1.5"), Decimal128.fromInt(3))
        assertTrue(result.isFinite)
        assertEquals(Decimal128.parse("1500"), result)
    }
}

class ScaleBIntDefaultArgsTest {
    @Test fun basic() {
        val result = scaleB(Decimal128.parse("1.5"), 3)
        assertTrue(result.isFinite)
        assertEquals(Decimal128.parse("1500"), result)
    }
}

class LogBDefaultArgsTest {
    @Test fun basic() {
        val result = logB(Decimal128.parse("123"))
        assertEquals("2", result.toString())
    }
}

class RaiseAllExceptTest {
    @Test fun copiesNonExcludedSignals() {
        val from = Decimal128Status()
        from.raise(Signal.INEXACT)
        from.raise(Signal.OVERFLOW)
        val to = Decimal128Status()
        raiseAllExcept(from, to, Signal.INEXACT)
        assertTrue(!to.isRaised(Signal.INEXACT))
        assertTrue(to.isRaised(Signal.OVERFLOW))
    }

    @Test fun excludesAllWhenAllExcluded() {
        val from = Decimal128Status()
        from.raise(Signal.INEXACT)
        from.raise(Signal.ROUNDED)
        val to = Decimal128Status()
        raiseAllExcept(from, to, Signal.INEXACT, Signal.ROUNDED)
        assertTrue(!to.isRaised(Signal.INEXACT))
        assertTrue(!to.isRaised(Signal.ROUNDED))
    }
}

class RaiseAllFromTest {
    @Test fun copiesAllSignals() {
        val from = Decimal128Status()
        from.raise(Signal.INEXACT)
        from.raise(Signal.ROUNDED)
        from.raise(Signal.OVERFLOW)
        val to = Decimal128Status()
        raiseAllFrom(from, to)
        assertTrue(to.isRaised(Signal.INEXACT))
        assertTrue(to.isRaised(Signal.ROUNDED))
        assertTrue(to.isRaised(Signal.OVERFLOW))
    }

    @Test fun emptySourceCopiesNothing() {
        val from = Decimal128Status()
        val to = Decimal128Status()
        raiseAllFrom(from, to)
        assertTrue(!to.isRaised(Signal.INEXACT))
        assertTrue(!to.isRaised(Signal.ROUNDED))
    }
}

class RoundToIntegralExactDefaultArgsTest {
    @Test fun basic() {
        val result = roundToIntegralExact(Decimal128.parse("2.7"))
        assertEquals("3", result.toString())
    }
}

class RoundToIntegralTrapsTest {
    @Test fun aSignalingNaNTrapsWithTheContextGiven() {
        val status = Decimal128Status()
        val ex = assertFailsWith<Decimal128Exception> {
            roundToIntegral(
                Decimal128.SIGNALING_NAN, RoundingMode.HALF_EVEN,
                Decimal128Context(traps = setOf(Signal.INVALID_OPERATION)), status,
            )
        }
        assertEquals(setOf(Signal.INVALID_OPERATION), ex.signals)
        assertEquals(setOf(Signal.INVALID_OPERATION), status.raised())
    }

    @Test fun theModeWinsOverTheRoundingModeOfTheContext() {
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
        assertEquals(Decimal128.parse("3"), roundToIntegral(Decimal128.parse("2.5"), RoundingMode.HALF_AWAY, ctx))
    }
}

class QuantizeDefaultArgsTest {
    @Test fun basic() {
        val result = quantize(Decimal128.parse("2.17"), Decimal128.parse("0.1"))
        assertEquals("2.2", result.toString())
    }
}

class TrimDefaultArgsTest {
    @Test fun basic() {
        val result = trim(Decimal128.parse("1.200"))
        assertEquals("1.2", result.toString())
    }
}

// In these cases quantize has to drop at least as many digits as the
// coefficient has, so the coefficient runs out before it is done. The result
// must still round as if every digit had been dropped.
class QuantizeDropExhaustsCoefficientTest {

    @Test fun dropEqualsDigitCountRoundsToZero() {
        // 12345E-10 is 1.2345E-6, so quantizing to 1E-5 drops all five digits
        // and rounds down to 0.
        val status = Decimal128Status()
        val result = quantize(Decimal128.parse("12345E-10"), Decimal128.parse("1E-5"), Decimal128Context.DEFAULT, status)
        assertEquals("0.00000", result.toString())
        assertTrue(status.isRaised(Signal.INEXACT))
        assertTrue(status.isRaised(Signal.ROUNDED))
    }

    @Test fun dropExceedsDigitCountRoundsToZero() {
        // Here there are six digits to drop, but only five in the coefficient.
        val status = Decimal128Status()
        val result = quantize(Decimal128.parse("12345E-10"), Decimal128.parse("1E-4"), Decimal128Context.DEFAULT, status)
        assertEquals("0.0000", result.toString())
        assertTrue(status.isRaised(Signal.INEXACT))
        assertTrue(status.isRaised(Signal.ROUNDED))
    }

    @Test fun dropEqualsDigitCountRoundsATieToEven() {
        // 5E-6 is exactly half of 1E-5, so half-even rounds it to the even
        // neighbor, 0.
        val result = quantize(Decimal128.parse("5E-6"), Decimal128.parse("1E-5"))
        assertEquals("0.00000", result.toString())
    }

    @Test fun dropEqualsDigitCountRoundsUpPastHalf() {
        // 6E-6 is 0.6 of 1E-5, so it rounds up to 1E-5.
        val result = quantize(Decimal128.parse("6E-6"), Decimal128.parse("1E-5"))
        assertEquals("0.00001", result.toString())
    }

    // quantize raises SUBNORMAL for a tiny result, and not for a tiny operand
    // that it rounds to zero.
    @Test fun subnormalGoesByTheResult() {
        val rounded = Decimal128Status()
        val zero = quantize(Decimal128.parse("4E-6170"), Decimal128.parse("1E-6169"), Decimal128Context.DEFAULT, rounded)
        assertEquals("0E-6169", zero.toString())
        assertEquals(setOf(Signal.INEXACT, Signal.ROUNDED), rounded.raised())

        val kept = Decimal128Status()
        val tiny = quantize(Decimal128.parse("6E-6170"), Decimal128.parse("1E-6169"), Decimal128Context.DEFAULT, kept)
        assertEquals("1E-6169", tiny.toString())
        assertEquals(setOf(Signal.INEXACT, Signal.ROUNDED, Signal.SUBNORMAL), kept.raised())
    }

    @Test fun hugeDropOnValidTinyValue() {
        // A value at the smallest exponent quantized to the largest one, so there
        // are more than 12000 digits to drop.
        val status = Decimal128Status()
        val result = quantize(Decimal128.parse("9E-6176"), Decimal128.parse("1E+6111"), Decimal128Context.DEFAULT, status)
        assertEquals("0E+6111", result.toString())
        assertTrue(status.isRaised(Signal.INEXACT))
        assertTrue(status.isRaised(Signal.ROUNDED))
    }
}
