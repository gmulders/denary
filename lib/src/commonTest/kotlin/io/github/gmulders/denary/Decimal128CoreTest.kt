package io.github.gmulders.denary

import io.github.gmulders.denary.comparison.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.string.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class Decimal128CoreTest {

    @Test fun ofFactory() {
        val d = Decimal128.of(false, 0, 0uL, 42uL)
        assertEquals("42", d.toString())
    }

    @Test fun ofExponentOutOfRange() {
        assertFailsWith<IllegalArgumentException> {
            Decimal128.of(false, 99999, 0uL, 1uL)
        }
    }

    @Test fun ofCoefficientTooLarge() {
        // 10^34 is one past the largest representable coefficient.
        assertFailsWith<IllegalArgumentException> {
            Decimal128.of(false, 0, 0x1ED09BEAD87C0uL, 0x378D8E6400000000uL)
        }
    }

    @Test fun parseWithDefaultStatus() {
        val d = Decimal128.parse("42", Decimal128Context.DEFAULT)
        assertEquals("42", d.toString())
    }

    @Test fun parseOrNullValid() {
        val d = Decimal128.parseOrNull("42")
        assertEquals("42", d.toString())
    }

    // By the Unicode rules a dotless i (U+0131) and a dotted capital I (U+0130)
    // are an i in another case, and a long s (U+017F) is an s.
    @Test fun parseTakesOnlyAsciiLettersInInfAndNaN() {
        val notAscii = listOf(
            "\u0131nf", "\u0130nf", "\u0131nfinity", "\u0130NFINITY", "inf\u0131nity",
            "\u017FNaN", "\u017FNaN12", "-\u017Fnan",
        )
        for (s in notAscii) assertNull(Decimal128.parseOrNull(s), s)

        for (s in listOf("inf", "INF", "iNf", "infinity", "INFINITY", "+iNfInItY")) {
            assertTrue(Decimal128.parse(s).isPositiveInfinity, s)
        }
        for (s in listOf("nan", "NAN", "nAn7")) assertTrue(Decimal128.parse(s).isQuietNaN, s)
        for (s in listOf("snan", "SNAN", "-SnAn12")) assertTrue(Decimal128.parse(s).isSignalingNaN, s)
    }

    @Test fun parseOrNullInvalid() {
        assertNull(Decimal128.parseOrNull("not_a_number"))
    }

    // A zero, an exponent in range, one too high and one too low are each
    // packed in their own way, so each gets cases, with their signals.
    @Test fun parsePacksIntoRange() {
        val cases = listOf(
            Triple("0E+9999", "0E+6111", setOf(Signal.CLAMPED)),
            Triple("-0E-9999", "-0E-6176", setOf(Signal.CLAMPED)),
            Triple("0E+6111", "0E+6111", emptySet()),
            Triple("1.5", "1.5", emptySet()),
            Triple("1E-6143", "1E-6143", emptySet()),
            Triple("1E-6176", "1E-6176", setOf(Signal.SUBNORMAL)),
            Triple("9".repeat(34) + "E+6111", "9." + "9".repeat(33) + "E+6144", emptySet()),
            Triple("12E+6110", "1.2E+6111", emptySet()),
            Triple("12E+6112", "1.20E+6113", setOf(Signal.CLAMPED)),
            Triple("1" + "0".repeat(33) + "E+6112", "Infinity",
                setOf(Signal.OVERFLOW, Signal.INEXACT, Signal.ROUNDED)),
            Triple("10E-6177", "1E-6176", setOf(Signal.SUBNORMAL, Signal.ROUNDED)),
            Triple("1E-6177", "0E-6176",
                setOf(Signal.UNDERFLOW, Signal.SUBNORMAL, Signal.INEXACT, Signal.ROUNDED, Signal.CLAMPED)),
        )
        for ((input, expected, signals) in cases) {
            val s = Decimal128Status()
            val d = Decimal128.parse(input, Decimal128Context.DEFAULT, s)
            assertEquals(expected, d.toString(), "parse($input)")
            assertEquals(signals, s.raised(), "signals of parse($input)")
        }
    }

    @Test fun parseLongDigitStringAllZeroTail() {
        val d = Decimal128.parse("1111111111111111111111111111111111" + "00000000")
        assertEquals(Decimal128.parse("1111111111111111111111111111111111E8"), d)
    }

    @Test fun parseLongDigitStringNonZeroTail() {
        val s = Decimal128Status()
        val d = Decimal128.parse("1111111111111111111111111111111111" + "00000001", Decimal128Context.DEFAULT, s)
        assertTrue(s.isRaised(Signal.INEXACT))
    }

    @Test fun parseOrNullBareSign() {
        assertNull(Decimal128.parseOrNull("+"))
        assertNull(Decimal128.parseOrNull("-"))
    }

    // Leading zeros don't count toward the 34 digits, so both strings round at
    // the same place.
    @Test fun parseLeadingZerosThenLongCoefficient() {
        val withZeros = Decimal128.parse("000" + "9".repeat(40))
        val without = Decimal128.parse("9".repeat(40))
        assertEquals(without, withZeros)
    }

    // The parser keeps only 38 digits and drops the rest. The dropped digits
    // here are not zero, so the result must still be inexact.
    @Test fun parseLongFractionTruncatesAndSignals() {
        val s = Decimal128Status()
        val d = Decimal128.parse("0." + "1".repeat(50), Decimal128Context.DEFAULT, s)
        assertEquals("0.1111111111111111111111111111111111", d.toString())
        assertTrue(s.isRaised(Signal.INEXACT))
    }

    @Test fun parseManyLeadingFractionalZeros() {
        val d = Decimal128.parse("0." + "0".repeat(30) + "123")
        assertEquals(Decimal128.parse("123E-33"), d)
    }

    @Test fun parseTrailingIntegerZerosKeptAsCoefficient() {
        val d = Decimal128.parse("100")
        assertEquals(0, d.exponent)
        assertEquals("100", d.toString())
    }

    @Test fun parseDotOnlyIsNull() {
        assertNull(Decimal128.parseOrNull("."))
        assertNull(Decimal128.parseOrNull("+."))
        assertNull(Decimal128.parseOrNull("-.E5"))
    }

    @Test fun parseThrowsOnABadString() {
        assertFailsWith<NumberFormatException> {
            Decimal128.parse("not_a_number")
        }
    }

    // With a context a bad string is rejected the same way, and raises
    // nothing. A long one is cut short in the message.
    @Test fun parseWithContextRejectsABadString() {
        val s = Decimal128Status()
        val e = assertFailsWith<NumberFormatException> {
            Decimal128.parse("1".repeat(50) + "x", Decimal128Context.DEFAULT, s)
        }
        assertEquals("Not a decimal number: \"" + "1".repeat(40) + "...\"", e.message)
        assertNull(Decimal128.parseOrNull("1..2", Decimal128Context.DEFAULT, s))
        assertTrue(s.isClean)
        assertEquals("1.5", Decimal128.parseOrNull("1.5", Decimal128Context.DEFAULT).toString())
    }

    // A number is valid input however large or small, so it is rounded into
    // the format and does not throw.
    @Test fun parseRoundsAnOutOfRangeNumberLikeAnyResult() {
        assertEquals(Decimal128.POSITIVE_INFINITY, Decimal128.parse("1E+99999"))
        assertTrue(Decimal128.parse("1E-99999").isZero)
    }

    @Test fun parseAcceptsNaNLiteral() {
        assertTrue(Decimal128.parse("NaN").isNaN)
    }

    // Char.isDigit() is true for the Arabic-Indic 3 (U+0663) as well, but it
    // is not a digit of a decimal number.
    @Test fun parseOrNullUnicodeDigitInCoefficient() {
        assertNull(Decimal128.parseOrNull("٣"))
    }

    // The Arabic-Indic 5 (U+0665) minus '0' is 1589, so a parser that trusts
    // Char.isDigit() would read this as 1E+1589.
    @Test fun parseOrNullUnicodeDigitInExponent() {
        assertNull(Decimal128.parseOrNull("1E٥"))
    }

    // The fullwidth 1 (U+FF11).
    @Test fun parseOrNullFullwidthDigitInCoefficient() {
        assertNull(Decimal128.parseOrNull("１"))
    }

    // A NaN with the Arabic-Indic 5 as its payload.
    @Test fun parseOrNullUnicodeDigitInNaNPayload() {
        assertNull(Decimal128.parseOrNull("NaN٥"))
    }

    // An exponent this large must not wrap around in Int arithmetic and come
    // out as an underflow.
    @Test fun parseHugePositiveExponentOverflows() {
        val result = Decimal128.parse("1E+2000000000")
        assertTrue(result.isInfinite, "Expected Infinity for huge positive exponent, got $result")
    }

    @Test fun parseHugeNegativeExponentUnderflows() {
        val result = Decimal128.parse("1E-2000000000")
        assertTrue(result.isZero, "Expected zero for huge negative exponent, got $result")
    }

    // The 100,000 digits push an exponent near the top of Int further up, and
    // the sum must not wrap around.
    @Test fun parseLongDigitStringExponentNearIntMax() {
        val digits = "1" + "0".repeat(100_000)
        val input = digits + "E+2147483647"
        val result = Decimal128.parse(input)
        assertTrue(result.isInfinite, "Expected Infinity, got $result")
    }

    // The written exponent -149999 is far out of range, but the 150,000 zeros
    // bring it back, and the value is exactly 10. So the parser must count
    // the digits before it checks the range.
    @Test fun parseDroppedDigitsCreditTheExponent() {
        val input = "1" + "0".repeat(150_000) + "E-149999"
        val result = Decimal128.parse(input)
        assertEquals(0, result.compareTo(Decimal128.parse("10")), "Expected 10, got $result")
    }

    // The parser caps a written exponent this large. The digits of the
    // coefficient must not move the capped exponent back into range.
    @Test fun parseSaturatedExponentSurvivesDigitCorrections() {
        val digits = "1" + "0".repeat(200_000)
        val up = Decimal128.parse(digits + "E+99999999999999999999999999")
        assertTrue(up.isInfinite, "Expected Infinity, got $up")
        val down = Decimal128.parse(digits + "E-99999999999999999999999999")
        assertTrue(down.isZero, "Expected zero, got $down")
    }

    @Test fun biasedExponentProperty() {
        val d = Decimal128.parse("1E10")
        assertEquals(10 + Decimal128.BIAS, d.biasedExponent)
    }

    @Test fun coefficientProperty() {
        val d = Decimal128.fromInt(42)
        assertEquals(0uL, d.coefficientHigh)
        assertEquals(42uL, d.coefficientLow)
    }

    @Test fun coefficientPropertyInfinity() {
        assertEquals(0uL, Decimal128.POSITIVE_INFINITY.coefficientHigh)
        assertEquals(0uL, Decimal128.POSITIVE_INFINITY.coefficientLow)
    }

    @Test fun hashCodeFinite() {
        val x = Decimal128.parse("1.0")
        val y = Decimal128.parse("1.00")
        assertEquals(x.hashCode(), y.hashCode())
    }

    @Test fun hashCodeZero() {
        assertEquals(Decimal128.ZERO.hashCode(), Decimal128.NEGATIVE_ZERO.hashCode())
    }

    @Test fun hashCodeNaN() {
        val h = Decimal128.NaN.hashCode()
        assertEquals(Int.MAX_VALUE, h)
    }

    @Test fun ieeeEqualsNaN() {
        assertFalse(Decimal128.NaN.ieeeEquals(Decimal128.NaN))
    }

    @Test fun ieeeEqualsNumberVsNaN() {
        assertFalse(Decimal128.ONE.ieeeEquals(Decimal128.NaN))
    }

    @Test fun equalsNonDecimal128() {
        assertFalse(Decimal128.ONE.equals("not a Decimal128"))
    }

    @Test fun equalsNaNvsNumber() {
        assertFalse(Decimal128.NaN.equals(Decimal128.ONE))
    }

    @Test fun equalsSameRef() {
        val d = Decimal128.ONE
        assertTrue(d.equals(d))
    }

    @Test fun equalsAllNaNsAreEqual() {
        assertTrue(Decimal128.SIGNALING_NAN == Decimal128.NaN)
    }

    @Test fun equalsIgnoresQuantum() {
        assertTrue(Decimal128.parse("1") == Decimal128.parse("1.00"))
    }

    @Test fun equalsIgnoresSignOfZero() {
        assertTrue(Decimal128.ZERO == Decimal128.NEGATIVE_ZERO)
    }

    @Test fun compareToSortsNaNHigh() {
        assertTrue(Decimal128.NaN > Decimal128.ONE)
        assertTrue(Decimal128.ONE < Decimal128.NaN)
        assertEquals(0, Decimal128.NaN.compareTo(Decimal128.NaN))
    }

    @Test fun toBitsRoundTripsThroughFromBits() {
        for (s in listOf("0", "-0", "1", "1.00", "-3.14159", "NaN", "Infinity", "-Infinity")) {
            val bits = Decimal128.parse(s).toBits()
            assertEquals(bits, Decimal128.fromBits(bits.first, bits.second).toBits(), "BID $s")
        }
    }

    @Test fun toDpdBitsRoundTripsThroughFromDpdBits() {
        for (s in listOf("0", "-0", "1", "1.00", "-3.14159", "NaN", "Infinity", "-Infinity")) {
            val bits = Decimal128.parse(s).toDpdBits()
            assertEquals(bits, Decimal128.fromDpdBits(bits.first, bits.second).toDpdBits(), "DPD $s")
        }
    }

    @Test fun negateDefaultArgs() {
        val d = Decimal128.ONE.negate()
        assertEquals(Decimal128.NEGATIVE_ONE, d)
    }

    @Test fun negateQNaN() {
        val d = Decimal128.NaN.negate()
        assertTrue(d.isQuietNaN)
    }

    @Test fun toScientificStringDefaultArgs() {
        val s = Decimal128.ONE.toScientificString()
        assertEquals("1", s)
    }

    @Test fun parseSubnormalRaisesSubnormal() {
        val s = Decimal128Status()
        Decimal128.parse("1E-6176", Decimal128Context.DEFAULT, s)
        assertTrue(s.isRaised(Signal.SUBNORMAL))
    }

    @Test fun parseNormalDoesNotRaiseSubnormal() {
        val s = Decimal128Status()
        Decimal128.parse("1E-6143", Decimal128Context.DEFAULT, s)
        assertTrue(!s.isRaised(Signal.SUBNORMAL))
    }

    @Test fun toPlainStringNaN() {
        assertTrue(Decimal128.NaN.toPlainString().contains("NaN"))
    }

    @Test fun toPlainStringInfinity() {
        assertEquals("Infinity", Decimal128.POSITIVE_INFINITY.toPlainString())
        assertEquals("-Infinity", Decimal128.NEGATIVE_INFINITY.toPlainString())
    }

    // A zero keeps its digits after the point, just like 1.20 does.
    @Test fun toPlainStringZero() {
        val cases = mapOf("0" to "0", "-0" to "-0", "0.00" to "0.00", "-0.0" to "-0.0", "0E+3" to "0")
        for ((input, expected) in cases) {
            assertEquals(expected, Decimal128.parse(input).toPlainString(), "toPlainString($input)")
        }
    }

    // Values that need no exponent come out in plain notation.
    @Test fun scientificStringUsesPlainNotationWhereItCan() {
        val cases = mapOf(
            "0" to "0",
            "-0" to "-0",
            "123" to "123",
            "1.23" to "1.23",
            "-1.23" to "-1.23",
            "0.0012" to "0.0012",
            "0.000001" to "0.000001",   // adjusted exponent -6, the last one without an E
            "0E-3" to "0.000",
        )
        for ((input, expected) in cases) {
            val d = Decimal128.parse(input)
            assertEquals(expected, d.toScientificString(), "toScientificString($input)")
        }
    }

    @Test fun compareToDefaultArgs() {
        assertTrue(Decimal128.ONE < Decimal128.fromInt(2))
    }

    @Test fun compareLargeExponentDifference() {
        val big = Decimal128.parse("1E+25")
        val small = Decimal128.parse("5")
        assertTrue(big > small)
        assertTrue(small < big)
    }

    @Test fun compareEqualValuesDifferentExponents() {
        val x = Decimal128.parse("1E+2")
        val y = Decimal128.parse("100")
        assertEquals(0, x.compareTo(y))
    }

    // Neighbours on either side of a power of ten.
    @Test fun compareAdjacentValuesLargeExponentDiff() {
        val x = Decimal128.parse("9.999999999999999999999999999999999E+6143")
        val y = Decimal128.parse("1E+6144")
        assertTrue(x < y)
    }

    @Test fun hashCodeNegative() {
        val h = Decimal128.NEGATIVE_ONE.hashCode()
        assertTrue(h != 0)
    }

    @Test fun hashCodePositiveInfinity() {
        val h = Decimal128.POSITIVE_INFINITY.hashCode()
        assertTrue(h != 0, "hashCode of +Inf should be nonzero")
    }

    @Test fun hashCodeNegativeInfinity() {
        val h = Decimal128.NEGATIVE_INFINITY.hashCode()
        assertTrue(h != 0, "hashCode of -Inf should be nonzero")
    }

    @Test fun hashCodeInfinitySignsDiffer() {
        assertTrue(
            Decimal128.POSITIVE_INFINITY.hashCode() != Decimal128.NEGATIVE_INFINITY.hashCode(),
            "+Inf and -Inf should have different hash codes"
        )
    }

    @Test fun compareSignalingExtension() {
        val s = Decimal128Status()
        Decimal128.NaN.compareSignalingLess(Decimal128.ONE, Decimal128Context.DEFAULT, s)
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    // The accessors on the raw words must agree with internalCoefficient.
    @Test fun coefficientAccessorsMatchUInt128Path() {
        for (s in listOf("0", "7", "1234567890", "9999999999999999999999999999999999", "123456789012345678901234567890")) {
            val d = Decimal128.parse(s)
            val c = d.internalCoefficient
            assertEquals(c.isZero, d.coefficientIsZero, "isZero $s")
            assertEquals(c.decimalDigits(), d.coefficientDigits(), "digits $s")
            assertEquals(c.toUInt256(), d.coefficientToUInt256(), "toUInt256 $s")
        }
    }
}
