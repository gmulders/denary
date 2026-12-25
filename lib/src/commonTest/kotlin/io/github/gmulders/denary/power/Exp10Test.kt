package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Exp10Test {

    @Test fun exp10DefaultArgs() {
        val r = exp10(Decimal128.ZERO)
        assertEquals(Decimal128.ONE, r)
    }

    @Test fun exp10WithContext() {
        val r = exp10(Decimal128.ZERO, Decimal128Context.DEFAULT)
        assertEquals(Decimal128.ONE, r)
    }

    @Test fun exp10ExactSubnormalRaisesSubnormal() {
        val status = Decimal128Status()
        val r = exp10(Decimal128.parse("-6170"), Decimal128Context.DEFAULT, status)
        assertEquals("1E-6170", r.toString())
        assertTrue(status.isRaised(Signal.SUBNORMAL), "exp10 of an exact subnormal must raise SUBNORMAL like power")
        assertTrue(!status.isRaised(Signal.UNDERFLOW), "exact subnormal must not raise UNDERFLOW")
    }

    // exp10 prefers exponent 0 (section 9.2.2), so a power of ten above the top
    // exponent comes out with all 34 digits. That fits as it is, so there is no
    // CLAMPED. But 34 digits can't reach exponent 0, so the zeros past them are
    // dropped, and that raises ROUNDED.
    @Test fun exp10AboveTheTopExponentKeepsAllDigits() {
        val status = Decimal128Status()
        val r = exp10(Decimal128.parse("6112"), Decimal128Context.DEFAULT, status)
        assertEquals("1.000000000000000000000000000000000E+6112", r.toString())
        assertEquals(setOf(Signal.ROUNDED), status.raised())
    }
}
