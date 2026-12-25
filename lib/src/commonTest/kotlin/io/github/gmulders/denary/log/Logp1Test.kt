package io.github.gmulders.denary.log

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertEquals

class Logp1Test {

    // Here x^2/2 is just over half a unit in the last digit. Taking it off
    // leaves the result just below halfway, so it rounds to ...999.
    @Test fun logp1OfATinyXJustBelowHalfway() {
        assertEquals("3.169999999999999999999999999999999E-34", logp1(Decimal128.parse("3.17E-34")).toString())
        assertEquals("1.002999999999999999999999999999999E-33", logp1(Decimal128.parse("1.003E-33")).toString())
    }

    @Test fun logp1TinyNegative() {
        // logp1(-1E-34) lies only 0.05 of a unit beyond x, so it rounds back
        // to x.
        val result = logp1(Decimal128.parse("-1E-34"))
        assertEquals("-1.000000000000000000000000000000000E-34", result.toString())
    }

    @Test fun logp1OfAVeryTinyXRoundsToX() {
        assertEquals("1.000000000000000000000000000000000E-50", logp1(Decimal128.parse("1E-50")).toString())
    }

    // For |x| just below 1E-26, x^2/2 shows up in the last digits of the
    // result, and the digits beyond them decide which way the directed modes
    // round.
    @Test fun logp1TinyDirectedRounding() {
        val up = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
        val down = Decimal128Context(RoundingMode.TOWARD_NEGATIVE)
        val x = Decimal128.parse("9999999999999999999999999999999999E-60")
        assertEquals("9.999999999999999999999999949999999E-27", logp1(x, down).toString())
        assertEquals("9.999999999999999999999999950000000E-27", logp1(x, up).toString())
        // For a negative x, x^2/2 is added to |x| instead of taken off.
        val xn = Decimal128.parse("-9999999999999999999999999999999999E-60")
        assertEquals("-1.000000000000000000000000005000000E-26", logp1(xn, down).toString())
        assertEquals("-1.000000000000000000000000004999999E-26", logp1(xn, up).toString())
    }

    // In both cases 1 + x has 35 digits, and it must not be rounded before ln
    // is taken.
    @Test fun logp1LargeDirectedRounding() {
        val up = Decimal128Context(RoundingMode.TOWARD_POSITIVE)
        val down = Decimal128Context(RoundingMode.TOWARD_NEGATIVE)
        val frac = Decimal128.parse("9.999999999999999999999999999999999")
        assertEquals("2.397895272798370544061943577965129", logp1(frac, down).toString())
        assertEquals("2.397895272798370544061943577965130", logp1(frac, up).toString())
        val intX = Decimal128.parse("2E34")
        assertEquals("78.98104034235749856602894158072655", logp1(intX, down).toString())
        assertEquals("78.98104034235749856602894158072656", logp1(intX, up).toString())
    }

    // For a tiny x, logp1(x) lies just below x, and expm1 of a negative x just
    // above x. In the lowest normal decade the result of a full-width x then
    // stays in that decade, so it is normal. Only a subnormal x, or exactly
    // 1E-6143, gives a tiny result.
    @Test fun lowestNormalDecadeIsNotTiny() {
        val status = Decimal128Status()
        val x = Decimal128.parse("1.434938055807135974731490494420416E-6143")
        assertEquals("1.434938055807135974731490494420416E-6143", logp1(x, Decimal128Context.DEFAULT, status).toString())
        val y = Decimal128.parse("-4.571833393975140970012432479422575E-6143")
        assertEquals("-4.571833393975140970012432479422575E-6143",
            io.github.gmulders.denary.exp.expm1(y, Decimal128Context.DEFAULT, status).toString())
        assertFalse(status.isRaised(Signal.UNDERFLOW), "normal result flagged as underflow")
        assertFalse(status.isRaised(Signal.SUBNORMAL), "normal result flagged as subnormal")
        val edge = Decimal128Status()
        logp1(Decimal128.parse("1E-6143"), Decimal128Context.DEFAULT, edge)
        assertTrue(edge.isRaised(Signal.UNDERFLOW), "logp1(1E-6143) slips under the smallest normal")
    }

    // For x = a + a^2/3 the terms in a^3 cancel, and logp1(x) = a - a^2/6 + ...
    // lies less than 1E-64 of a unit from a tie or a 34-digit number. The
    // expected results are for HALF_EVEN, HALF_AWAY, TOWARD_ZERO,
    // TOWARD_POSITIVE and TOWARD_NEGATIVE.
    @Test
    fun logp1OfASmallArgumentNextToARoundingBoundary() {
        val cases = listOf(
            "3.000000000000000000000000000000003E-33" to listOf(
                "2.999999999999999999999999999999999E-33", "2.999999999999999999999999999999999E-33",
                "2.999999999999999999999999999999998E-33", "2.999999999999999999999999999999999E-33",
                "2.999999999999999999999999999999998E-33",
            ),
            "6.000000000000000000000000000000012E-33" to listOf(
                "5.999999999999999999999999999999994E-33", "5.999999999999999999999999999999994E-33",
                "5.999999999999999999999999999999994E-33", "5.999999999999999999999999999999995E-33",
                "5.999999999999999999999999999999994E-33",
            ),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val result = logp1(Decimal128.parse(x), Decimal128Context(roundingMode = mode))
                assertEquals(want, result.toString(), "logp1($x) in $mode")
            }
        }
    }
}
