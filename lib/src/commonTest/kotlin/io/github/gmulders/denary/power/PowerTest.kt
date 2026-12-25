package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PowerTest {

    @Test
    fun powerWithDefaultArgs() {
        val result = pow(Decimal128.parse("2"), Decimal128.parse("3"))
        assertTrue(result.isFinite)
        assertEquals(Decimal128.parse("8"), result)
    }

    @Test
    fun powrWithDefaultArgs() {
        val result = powr(Decimal128.parse("2"), Decimal128.parse("3"))
        assertTrue(result.isFinite)
    }

    @Test
    fun pownWithDefaultArgs() {
        val result = pown(Decimal128.parse("2"), 3)
        assertTrue(result.isFinite)
        assertEquals(Decimal128.parse("8"), result)
    }

    @Test
    fun powerOf10LargeExponentOverflow() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("10"), Decimal128.parse("7000"), Decimal128Context.DEFAULT, status)
        assertTrue(result.isInfinite)
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    @Test
    fun powerOf10LargeExponentUnderflow() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("10"), Decimal128.parse("-7000"), Decimal128Context.DEFAULT, status)
        assertTrue(result.isZero)
        assertTrue(status.isRaised(Signal.UNDERFLOW))
    }

    @Test
    fun powerOf10LargeExponentNormal() {
        val result = pow(Decimal128.parse("10"), Decimal128.parse("200"))
        assertEquals("1.000000000000000000000000000000000E+200", result.toString())
    }

    // 1E+3056 squared has ideal exponent 6112, one past the largest, so the
    // result is written as 10E+6111, and that raises CLAMPED.
    @Test
    fun powerOf10FoldDownRaisesClamped() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("1E+3056"), Decimal128.parse("2"), Decimal128Context.DEFAULT, status)
        assertEquals("1.0E+6112", result.toString())
        assertTrue(status.isRaised(Signal.CLAMPED))
        assertTrue(!status.isRaised(Signal.ROUNDED), "exact fold-down must not raise ROUNDED")
    }

    @Test
    fun pownOf10FoldDownRaisesClamped() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("1E+3056"), 2, Decimal128Context.DEFAULT, status)
        assertEquals("1.0E+6112", result.toString())
        assertTrue(status.isRaised(Signal.CLAMPED))
        assertTrue(!status.isRaised(Signal.ROUNDED), "exact fold-down must not raise ROUNDED")
    }

    @Test
    fun powerOf10ExactSubnormalRaisesSubnormal() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("10"), Decimal128.parse("-6170"), Decimal128Context.DEFAULT, status)
        assertEquals("1E-6170", result.toString())
        assertTrue(status.isRaised(Signal.SUBNORMAL))
        assertTrue(!status.isRaised(Signal.UNDERFLOW), "exact subnormal must not raise UNDERFLOW")
    }

    @Test
    fun pownOf10ExactSubnormalRaisesSubnormal() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("10"), -6170, Decimal128Context.DEFAULT, status)
        assertEquals("1E-6170", result.toString())
        assertTrue(status.isRaised(Signal.SUBNORMAL))
        assertTrue(!status.isRaised(Signal.UNDERFLOW), "exact subnormal must not raise UNDERFLOW")
    }

    // 1.0^2.5 is exactly 1, at the exponent floor(2.5 * -1) = -3.
    @Test
    fun powerNonCanonicalOneBase() {
        val result = pow(Decimal128.parse("1.0"), Decimal128.parse("2.5"))
        assertEquals("1.000", result.toString())
    }

    @Test
    fun powerPositiveExponentBExpPositive() {
        val result = pow(Decimal128.parse("2"), Decimal128.parse("2E1"))
        assertTrue(result.isFinite)
        assertEquals(Decimal128.parse("1048576"), result)
    }

    @Test
    fun powrOneInfIsInvalid() {
        val status = Decimal128Status()
        val result = powr(Decimal128.ONE, Decimal128.POSITIVE_INFINITY, Decimal128Context.DEFAULT, status)
        assertTrue(result.isNaN)
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    // powr drops the sign of a negative zero and keeps its exponent, so the
    // result gets the exponent floor(y * Q(x)), as for a positive zero.
    @Test
    fun powrOfANegativeZeroKeepsTheExponent() {
        assertEquals("0E-10", powrText("0E-5", "2"))
        assertEquals("0E-10", powrText("-0E-5", "2"))
        assertEquals("0E+3", powrText("-0E+7", "0.5"))
    }

    @Test
    fun integerPowerNegExpIntermedOverflow() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("1E62"), Decimal128.parse("-100"), Decimal128Context.DEFAULT, status)
        assertTrue(result.isZero || result.toString().startsWith("1E-"))
        assertTrue(status.isRaised(Signal.UNDERFLOW))
    }

    @Test
    fun integerPowerNegExpIntermedUnderflow() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("1E-62"), Decimal128.parse("-100"), Decimal128Context.DEFAULT, status)
        assertTrue(result.isInfinite)
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    @Test
    fun integerPowerPositiveOverflow() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("1E62"), Decimal128.parse("100"), Decimal128Context.DEFAULT, status)
        assertTrue(result.isInfinite)
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    @Test
    fun pownLargePositiveOverflow() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("10"), 7000, Decimal128Context.DEFAULT, status)
        assertTrue(result.isInfinite)
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    @Test
    fun pownLargeNegativeUnderflow() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("10"), -7000, Decimal128Context.DEFAULT, status)
        assertTrue(result.isZero)
        assertTrue(status.isRaised(Signal.UNDERFLOW))
    }

    @Test
    fun powerOf10UnderflowTowardPositiveNotClamped() {
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("10"), Decimal128.parse("-7000"), ctx, status)
        assertTrue(!result.isZero)
        assertTrue(status.isRaised(Signal.UNDERFLOW))
    }

    @Test
    fun integerPowerNegExpUnderflowTowardPositive() {
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("1E62"), Decimal128.parse("-100"), ctx, status)
        assertTrue(!result.isZero)
        assertTrue(status.isRaised(Signal.UNDERFLOW))
    }

    @Test
    fun pownNegExpIntermedTinyOverflow() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("0.01"), -3138, Decimal128Context.DEFAULT, status)
        assertTrue(result.isInfinite)
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    // 0.09 has adjusted exponent -2, but log10(0.09) is about -1.05, so these
    // results are far from the limits. The expected values come from mpmath.
    @Test
    fun pownSmallBaseUnderflowThresholdIsFinite() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("0.09"), 3200, Decimal128Context.DEFAULT, status)
        assertEquals("3.767300002153612332007049142969827E-3347", result.toString())
        assertTrue(!status.isRaised(Signal.UNDERFLOW), "result is representable, no underflow")
        assertTrue(!status.isRaised(Signal.OVERFLOW))
    }

    @Test
    fun pownSmallBaseNegExpOverflowThresholdIsFinite() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("0.09"), -3200, Decimal128Context.DEFAULT, status)
        assertEquals("2.654420936554934923339683901190323E+3346", result.toString())
        assertTrue(!status.isRaised(Signal.OVERFLOW), "result is representable, no overflow")
        assertTrue(!status.isRaised(Signal.UNDERFLOW))
    }

    @Test
    fun pownSmallerBaseStillFinite() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("0.05"), 4000, Decimal128Context.DEFAULT, status)
        assertEquals("7.586078703467378572231205303686837E-5205", result.toString())
        assertTrue(!status.isRaised(Signal.UNDERFLOW))
    }

    // 0.9 has adjusted exponent -1, so here the estimate comes from a Double
    // log10 instead.
    @Test
    fun pownNearOneBaseFinite() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("0.9"), 32000, Decimal128Context.DEFAULT, status)
        assertEquals("5.758403037514526446350889654502561E-1465", result.toString())
        assertTrue(!status.isRaised(Signal.UNDERFLOW))
    }

    @Test
    fun powerNegBaseEvenParityExpLt0() {
        val result = pow(Decimal128.parse("-2"), Decimal128.parse("2.0"))
        assertEquals(Decimal128.parse("4"), result)
    }

    @Test
    fun powerNegBaseOddParityExpLt0() {
        val result = pow(Decimal128.parse("-2"), Decimal128.parse("3.0"))
        assertEquals(Decimal128.parse("-8"), result)
    }

    @Test
    fun powerNonPowerOf10LargeIntExp() {
        val result = pow(Decimal128.parse("2"), Decimal128.parse("200"))
        assertTrue(result.isFinite)
    }

    @Test
    fun powerLargeIntegerExponentOverflowsLong() {
        val result = pow(Decimal128.parse("2"), Decimal128.parse("9.3E18"))
        assertTrue(result.isInfinite || result.isFinite)
    }

    @Test
    fun powerNonIntegerExponentProductZero() {
        val result = pow(Decimal128.parse("1.000000000000000000000000000000001"), Decimal128.parse("1E-30"))
        assertTrue(result.isFinite)
    }

    @Test
    fun power10Cubed_exactQuantum() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("10"), Decimal128.parse("3"), Decimal128Context.DEFAULT, status)
        assertEquals("1000", result.toString())
        assertTrue(Signal.entries.none { status.isRaised(it) }, "Expected no signals")
    }

    @Test
    fun power2_neg1_exactQuantum() {
        val result = pow(Decimal128.parse("2"), Decimal128.parse("-1"))
        assertEquals("0.5", result.toString())
    }

    @Test
    fun power2_10_exactQuantum() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("2"), Decimal128.parse("10"), Decimal128Context.DEFAULT, status)
        println("pow(2, 10) = '$result' coeff=${result.internalCoefficient} exp=${result.exponent}")
        println("signals: ${Signal.entries.filter { status.isRaised(it) }}")
        assertEquals("1024", result.toString())
    }

    @Test
    fun pown_pow10_reciprocal() {
        val expected = Decimal128.parse("1E+6143")
        assertEquals(expected, pown(Decimal128.parse("1E-6143"), -1))
        assertEquals(expected, pown(Decimal128.parse("1.000000000000000000000000000000000E-6143"), -1))
    }

    @Test
    fun powerNearOneBasePositiveQuantumExponent() {
        val expected = pow(Decimal128.parse("1.05"), Decimal128.parse("1000"))
        val result = pow(Decimal128.parse("1.05"), Decimal128.parse("1E+3"))
        assertTrue(result.isFinite, "Expected finite result but got $result")
        assertEquals(expected, result)
    }

    @Test
    fun powerNearOneBasePositiveQuantumExponentLarger() {
        val expected = pow(Decimal128.parse("1.05"), Decimal128.parse("10000"))
        val result = pow(Decimal128.parse("1.05"), Decimal128.parse("1E+4"))
        assertTrue(result.isFinite, "Expected finite result but got $result")
        assertEquals(expected, result)
    }

    @Test
    fun powerSNaNZeroRaisesInvalid() {
        val status = Decimal128Status()
        val snan = Decimal128.parse("sNaN")
        val result = pow(snan, Decimal128.ZERO, Decimal128Context.DEFAULT, status)
        assertTrue(result.isNaN, "pow(sNaN, 0) should return NaN, got $result")
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test
    fun powerQNaNZeroReturnsOne() {
        val result = pow(Decimal128.NaN, Decimal128.ZERO)
        assertEquals(Decimal128.ONE, result)
    }

    @Test
    fun pownSNaNZeroRaisesInvalid() {
        val status = Decimal128Status()
        val snan = Decimal128.parse("sNaN")
        val result = pown(snan, 0, Decimal128Context.DEFAULT, status)
        assertTrue(result.isNaN, "pown(sNaN, 0) should return NaN, got $result")
        assertTrue(status.isRaised(Signal.INVALID_OPERATION))
    }

    @Test
    fun pownQNaNZeroReturnsOne() {
        val result = pown(Decimal128.NaN, 0)
        assertEquals(Decimal128.ONE, result)
    }

    // y * ln(x) is about 1.158E+37, far past where exp overflows.
    @Test
    fun powerProductReductionOverflow512() {
        val x = Decimal128.parse("1E+6144")
        val y = Decimal128.parse("818487392640223619067753972627363.1")
        val status = Decimal128Status()
        val result = pow(x, y, Decimal128Context.DEFAULT, status)
        assertTrue(result.isInfinite, "Expected +Infinity but got $result")
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    private fun powStatus(x: String, y: String): Pair<Decimal128, Decimal128Status> {
        val status = Decimal128Status()
        val r = pow(Decimal128.parse(x), Decimal128.parse(y), Decimal128Context.DEFAULT, status)
        return r to status
    }

    @Test
    fun powNegInfNonIntegerIsPositiveInfinity() {
        val (r, st) = powStatus("-Infinity", "0.5")
        assertEquals(Decimal128.POSITIVE_INFINITY, r)
        assertTrue(Signal.entries.none { st.isRaised(it) }, "pow(-Inf, 0.5) must not signal")
    }

    @Test
    fun powNegInfNegativeNonIntegerIsPositiveZero() {
        val (r, st) = powStatus("-Infinity", "-0.5")
        assertTrue(r.isZero && !r.isNegative, "expected +0 but got $r")
        assertTrue(Signal.entries.none { st.isRaised(it) }, "pow(-Inf, -0.5) must not signal")
    }

    @Test
    fun powNegInfOddIntegerKeepsSign() {
        assertEquals(Decimal128.NEGATIVE_INFINITY, powStatus("-Infinity", "3").first)
        assertEquals(Decimal128.POSITIVE_INFINITY, powStatus("-Infinity", "2").first)
        val negZero = powStatus("-Infinity", "-3").first
        assertTrue(negZero.isZero && negZero.isNegative, "pow(-Inf, -3) should be -0")
        val posZero = powStatus("-Infinity", "-2").first
        assertTrue(posZero.isZero && !posZero.isNegative, "pow(-Inf, -2) should be +0")
    }

    @Test
    fun powNegInfInfiniteExponent() {
        assertEquals(Decimal128.POSITIVE_INFINITY, powStatus("-Infinity", "Infinity").first)
        val (r, st) = powStatus("-Infinity", "-Infinity")
        assertTrue(r.isZero && !r.isNegative, "pow(-Inf, -Inf) should be +0")
        assertTrue(Signal.entries.none { st.isRaised(it) })
    }

    @Test
    fun powMinusOneInfiniteExponentIsOne() {
        assertEquals(Decimal128.ONE, powStatus("-1", "Infinity").first)
        assertEquals(Decimal128.ONE, powStatus("-1", "-Infinity").first)
    }

    @Test
    fun powOnePartnerNaNIsOne() {
        val (r, st) = powStatus("1", "NaN")
        assertEquals(Decimal128.ONE, r)
        assertTrue(Signal.entries.none { st.isRaised(it) })
        assertEquals(Decimal128.ONE, powStatus("1.0", "NaN").first)
    }

    @Test
    fun powQuietNaNZeroExponentIsOne() {
        val (r, _) = powStatus("NaN", "0")
        assertEquals(Decimal128.ONE, r)
    }

    @Test
    fun powFiniteNegativeNonIntegerIsInvalid() {
        val (r, st) = powStatus("-8", "0.2")
        assertTrue(r.isNaN)
        assertTrue(st.isRaised(Signal.INVALID_OPERATION))
    }

    @Test
    fun powSignalingNaNIsInvalid() {
        val (r, st) = powStatus("sNaN", "2")
        assertTrue(r.isNaN)
        assertTrue(st.isRaised(Signal.INVALID_OPERATION))
    }

    @Test
    fun powDelegatesFiniteToPower() {
        assertEquals(Decimal128.parse("1024"), powStatus("2", "10").first)
        assertEquals(Decimal128.parse("-8"), powStatus("-2", "3").first)
    }

    // (-2E2050)^3 is -8E6150.
    @Test
    fun pownNegativeBaseOddExponentOverflowKeepsSign() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("-2E2050"), 3, Decimal128Context.DEFAULT, status)
        assertEquals(Decimal128.NEGATIVE_INFINITY, result)
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    // (-2E-2071)^-3 is about -1.25E+6212.
    @Test
    fun pownNegativeBaseOddNegativeExponentReciprocalOverflowKeepsSign() {
        val status = Decimal128Status()
        val result = pown(Decimal128.parse("-2E-2071"), -3, Decimal128Context.DEFAULT, status)
        assertEquals(Decimal128.NEGATIVE_INFINITY, result)
        assertTrue(status.isRaised(Signal.OVERFLOW))
    }

    // The coefficient times 10^18 wraps around 2^128 to exactly 262144, so
    // asExactInteger has to reject this before it multiplies.
    @Test
    fun asExactIntegerRejectsWrappingLargeMagnitude() {
        val v = Decimal128.parse("1183241514548696285674702744127081E+18")
        assertEquals(null, asExactInteger(v))
    }

    @Test
    fun asExactIntegerAcceptsGenuineIntegers() {
        assertEquals(5000L, asExactInteger(Decimal128.parse("5E+3")))
        assertEquals(9223372036854775807L, asExactInteger(Decimal128.parse("9223372036854775807")))
        assertEquals(123L, asExactInteger(Decimal128.parse("123.000")))
        assertEquals(-42L, asExactInteger(Decimal128.parse("-42")))
    }

    @Test
    fun asExactIntegerRejectsAboveLongMax() {
        assertEquals(null, asExactInteger(Decimal128.parse("1E+19")))
        assertEquals(null, asExactInteger(Decimal128.parse("9223372036854775808")))
    }

    private fun powSignals(base: String, exp: String): Set<Signal> {
        val s = Decimal128Status()
        pow(Decimal128.parse(base), Decimal128.parse(exp), Decimal128Context.DEFAULT, s)
        return s.raised()
    }

    // 6.0^2 is exactly 36.00, so nothing is rounded.
    @Test
    fun powExactFractionalBaseNoRounded() {
        assertEquals(emptySet(), powSignals("6.0", "2"))
    }

    @Test
    fun powRaisesRoundedWhenAnExactPowerMissesItsPreferredExponent() {
        val rounded = setOf(Signal.ROUNDED)
        assertPowInEveryMode("2000000000000000000000000000000000E-33", "3",
            RoundingMode.entries.associateWith { "8.000000000000000000000000000000000" }, rounded)
        assertPowInEveryMode("1.00", "100",
            RoundingMode.entries.associateWith { "1.000000000000000000000000000000000" }, rounded)
        assertPowInEveryMode("10", "200",
            RoundingMode.entries.associateWith { "1.000000000000000000000000000000000E+200" }, rounded)
        assertPowInEveryMode("4.00", "50.5",
            RoundingMode.entries.associateWith { "2535301200456458802993406410752.000" }, rounded)
        val status = Decimal128Status()
        powr(Decimal128.parse("4.00"), Decimal128.parse("50.5"), Decimal128Context.DEFAULT, status)
        assertEquals(rounded, status.raised(), "powr(4.00, 50.5)")
    }

    private fun signals(base: String, exp: String): Set<Signal> {
        val s = Decimal128Status()
        pow(Decimal128.parse(base), Decimal128.parse(exp), Decimal128Context.DEFAULT, s)
        return s.raised()
    }

    @Test fun powExactSquareRootIsExact() {
        assertEquals(Decimal128.parse("3"), pow(Decimal128.parse("9"), Decimal128.parse("0.5")))
        assertEquals(emptySet(), signals("9", "0.5"), "9^0.5 = 3 is exact")
    }

    @Test fun powExactFourthRootIsExact() {
        assertEquals(Decimal128.parse("2"), pow(Decimal128.parse("16"), Decimal128.parse("0.25")))
        assertEquals(emptySet(), signals("16", "0.25"), "16^0.25 = 2 is exact")
    }

    @Test fun powExactThreeHalvesIsExact() {
        assertEquals(Decimal128.parse("8"), pow(Decimal128.parse("4"), Decimal128.parse("1.5")))
        assertEquals(emptySet(), signals("4", "1.5"), "4^1.5 = 8 is exact")
    }

    @Test fun powInexactSquareRootStaysInexact() {
        assertTrue(Signal.INEXACT in signals("2", "0.5"), "2^0.5 must stay inexact")
    }

    @Test fun powExactRootIsRepresentationIndependent() {
        assertEquals(signals("9", "0.5"), signals("9000000000000000000000000000000000E-33", "0.5"),
            "exactness must not depend on the base's representation")
    }

    private fun assertPowInEveryMode(
        x: String,
        y: String,
        expected: Map<RoundingMode, String>,
        signals: Set<Signal>,
    ) {
        for ((mode, value) in expected) {
            val status = Decimal128Status()
            val result = pow(Decimal128.parse(x), Decimal128.parse(y), Decimal128Context(mode), status)
            assertEquals(value, result.toString(), "pow($x, $y) in $mode")
            assertEquals(signals, status.raised(), "pow($x, $y) in $mode")
        }
    }

    @Test
    fun powExactInEveryRoundingMode() {
        val cases = listOf(
            Triple("1E+3000", "1.5", "1E+4500"),
            Triple("1E-3000", "1.5", "1E-4500"),
            Triple("4E+2500", "1.5", "8E+3750"),
            Triple("16E-2400", "2.5", "1.024E-5997"),
            Triple("4", "50.5", "2535301200456458802993406410752"),
            Triple("1E+128", "0.0078125", "1E+1"),
            Triple("1E+200", "0.005", "1E+1"),
            Triple("4E-480", "-0.5", "5E+239"),
        )
        for ((x, y, expected) in cases) {
            assertPowInEveryMode(x, y, RoundingMode.entries.associateWith { expected }, emptySet())
        }
    }

    // 1/5^109 is 2^109 / 10^109, so it is exact with 33 digits, although 5^109
    // itself has 77 digits and doesn't fit the 76 that pown multiplies in.
    @Test
    fun exactNegativePowerOfFiveInEveryRoundingMode() {
        val cases = listOf(
            Triple("5", -109, "6.49037107316853453566312041152512E-77"),
            Triple("5", -111, "2.596148429267413814265248164610048E-78"),
            Triple("5", -112, "5.192296858534827628530496329220096E-79"),
            Triple("25", -56, "5.192296858534827628530496329220096E-79"),
            Triple("-5", -109, "-6.49037107316853453566312041152512E-77"),
            Triple("5000E-35", -109, "6.49037107316853453566312041152512E+3411"),
            Triple("125E+40", -37, "2.596148429267413814265248164610048E-1558"),
        )
        for ((x, n, expected) in cases) {
            assertPowInEveryMode(x, n.toString(), RoundingMode.entries.associateWith { expected }, emptySet())
            for (mode in RoundingMode.entries) {
                val status = Decimal128Status()
                val result = pown(Decimal128.parse(x), n, Decimal128Context(mode), status)
                assertEquals(expected, result.toString(), "pown($x, $n) in $mode")
                assertEquals(emptySet(), status.raised(), "pown($x, $n) in $mode")
            }
        }
    }

    // 1E-6150 is subnormal but exact, so it raises SUBNORMAL and not UNDERFLOW.
    @Test
    fun powExactSubnormalInEveryRoundingMode() {
        assertPowInEveryMode("1E-4100", "1.5", RoundingMode.entries.associateWith { "1E-6150" }, setOf(Signal.SUBNORMAL))
    }

    @Test
    fun powExactDoesNotThrowWhenInexactIsTrapped() {
        val ctx = Decimal128Context(RoundingMode.HALF_EVEN, setOf(Signal.INEXACT))
        assertEquals("5E+239", pow(Decimal128.parse("4E-480"), Decimal128.parse("-0.5"), ctx).toString())
    }

    // x = (128E-5)^8 and y = -7/8, so x^y = (128E-5)^-7 = 5^49 * 10^-14. That
    // has 35 digits and ends in 5, so it lies exactly halfway between two
    // neighbours, and the rounding mode decides which one we get.
    @Test
    fun powExactTieAt35Digits() {
        assertPowInEveryMode(
            "72057594037927936E-40", "-0.875",
            mapOf(
                RoundingMode.HALF_EVEN to "177635683940025046467.7810668945312",
                RoundingMode.HALF_AWAY to "177635683940025046467.7810668945313",
                RoundingMode.TOWARD_ZERO to "177635683940025046467.7810668945312",
                RoundingMode.TOWARD_POSITIVE to "177635683940025046467.7810668945313",
                RoundingMode.TOWARD_NEGATIVE to "177635683940025046467.7810668945312",
            ),
            setOf(Signal.INEXACT, Signal.ROUNDED),
        )
    }

    // 0.9999999999999999800000000000000001^1.5 = (10^17 - 1)^3 * 10^-51 is
    // exact, but it has 51 digits, and it lies only 10^-51 below
    // 0.9999999999999999700000000000000003.
    @Test
    fun powExactValueCloseToABoundary() {
        assertPowInEveryMode(
            "0.9999999999999999800000000000000001", "1.5",
            mapOf(
                RoundingMode.HALF_EVEN to "0.9999999999999999700000000000000003",
                RoundingMode.HALF_AWAY to "0.9999999999999999700000000000000003",
                RoundingMode.TOWARD_ZERO to "0.9999999999999999700000000000000002",
                RoundingMode.TOWARD_POSITIVE to "0.9999999999999999700000000000000003",
                RoundingMode.TOWARD_NEGATIVE to "0.9999999999999999700000000000000002",
            ),
            setOf(Signal.INEXACT, Signal.ROUNDED),
        )
    }

    // The exponent of the result, 100 * 1E+17, is more than a Long holds. A
    // product that wrapped around would turn negative, and the result would
    // underflow to zero.
    @Test
    fun powerOfTenWithHugeIntegerExponentOverflows() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("1E+100"), Decimal128.parse("1E+17"), Decimal128Context.DEFAULT, status)
        assertEquals(Decimal128.POSITIVE_INFINITY, result)
        assertTrue(status.isRaised(Signal.OVERFLOW))
        assertTrue(!status.isRaised(Signal.UNDERFLOW))
    }

    @Test
    fun powerOfTenWithHugeIntegerExponentUnderflows() {
        val status = Decimal128Status()
        val result = pow(Decimal128.parse("1E-100"), Decimal128.parse("1E+17"), Decimal128Context.DEFAULT, status)
        assertTrue(result.isZero, "got $result")
        assertTrue(status.isRaised(Signal.UNDERFLOW))
        assertTrue(!status.isRaised(Signal.OVERFLOW))
    }

    // The exact power has its last digit at exponent -33 * 1E18, which
    // doesn't fit in a Long. The result has 34 digits, so digits were
    // dropped and ROUNDED must be raised.
    @Test
    fun hugeIntegerExponentStillRaisesRoundedOffThePreferredExponent() {
        val status = Decimal128Status()
        pow(Decimal128.parse("1.000000000000000000000000000000001"), Decimal128.parse("1E+18"), Decimal128Context.DEFAULT, status)
        assertTrue(status.isRaised(Signal.ROUNDED))
    }

    // 1/1E-6143 has its ideal exponent past the largest, so it gets trailing
    // zeros to fit, and that raises CLAMPED. The other powers sit at their
    // ideal exponent, or as close to it as 34 digits allow.
    @Test
    fun powerOfTenBaseFoldsAndKeepsItsIdealQuantum() {
        val status = Decimal128Status()
        val tiny = Decimal128.parse("1E-6143")
        val viaPower = pow(tiny, Decimal128.parse("-1"), Decimal128Context.DEFAULT, status)
        assertEquals("1.00000000000000000000000000000000E+6143", viaPower.toString())
        assertTrue(status.isRaised(Signal.CLAMPED))
        assertEquals(viaPower.toString(), pown(tiny, -1).toString())
        assertEquals("1000", pow(Decimal128.parse("10"), Decimal128.parse("3")).toString())
        assertEquals("1E+3", pow(Decimal128.parse("1E+1"), Decimal128.parse("3")).toString())
        assertEquals("1.000000000000000000000000000000000E+34", pow(Decimal128.parse("10"), Decimal128.parse("34")).toString())
        assertEquals("0.01", pow(Decimal128.parse("1E+2"), Decimal128.parse("-1")).toString())
    }

    // The ideal exponent is n times the base's exponent (IEEE section 9.2.2).
    @Test
    fun exactIntegerPowersSitAtTheIdealExponent() {
        assertEquals("4E+6000", pown(Decimal128.parse("2E+3000"), 2).toString())
        assertEquals("4E+6000", pow(Decimal128.parse("2E+3000"), Decimal128.parse("2")).toString())
        assertEquals("2.25E+4", pow(Decimal128.parse("15E+1"), Decimal128.parse("2")).toString())
        assertEquals("225", pow(Decimal128.parse("15"), Decimal128.parse("2")).toString())
        assertEquals("1024", pown(Decimal128.parse("2"), 10).toString())
        assertEquals("0.5", pown(Decimal128.parse("2"), -1).toString())
    }

    private fun powText(x: String, y: String) = pow(Decimal128.parse(x), Decimal128.parse(y)).toString()
    private fun powrText(x: String, y: String) = powr(Decimal128.parse(x), Decimal128.parse(y)).toString()

    private val padded2 = "2.000000000000000000000000000000000"
    private val padded8 = "8.000000000000000000000000000000000"
    private val padded1 = "1.000000000000000000000000000000000"

    // IEEE section 9.2.2 gives an exact pow or powr result the exponent
    // floor(y * Q(x)), so a padded base keeps its zeros: 2.000...0 cubed is
    // 8.000...0.
    @Test
    fun exactPowSitsAtFloorOfYTimesTheBaseExponent() {
        assertEquals(padded8, powText(padded2, "3"))
        assertEquals(padded8, powrText(padded2, "3"))
        assertEquals("-8", powText("-2", "3"))
        assertEquals("0.25", powText("0.5", "2"))
        assertEquals("0.25", powrText("0.5", "2"))
    }

    // For a non-integer y too, IEEE section 9.2.2 gives an exact result the
    // exponent floor(y * Q(x)), so 6.25^0.5 is 2.5 and 9.00^0.5 is 3.0.
    @Test
    fun exactFractionalPowSitsAtFloorOfYTimesTheBaseExponent() {
        assertEquals("2", powText("4", "0.5"))
        assertEquals("0.5", powText("0.25", "0.5"))
        assertEquals("2.5", powText("6.25", "0.5"))
        assertEquals("3.375", powText("2.25", "1.5"))
        assertEquals("3.0", powText("9.00", "0.5"))
        assertEquals("3.0", powrText("9.00", "0.5"))
    }

    // 1 to any power is exactly 1, and only its zeros are left to decide.
    @Test
    fun aPowerOfOneKeepsThePreferredZeros() {
        assertEquals("1.0", powText("1.00", "0.5"))
        assertEquals("1.000000", powText("1.00", "3"))
        assertEquals("1", powText("1.00", "-3"))
        assertEquals(padded1, powText("1.00", "1E+40"))
        assertEquals("1", powText("1", "0.5"))
        assertEquals(padded1, powText(padded1, "1E+6111"))
        assertEquals(padded1, powText(padded1, "9.999999999999999999999999999999999E+6144"))
        assertEquals("1", powText(padded1, "-9.999999999999999999999999999999999E+6144"))
    }

    @Test
    fun floorTimesExponentRoundsTowardMinusInfinity() {
        assertEquals(-2L, floorTimesExponent(Decimal128.parse("0.5"), -3))
        assertEquals(-3L, floorTimesExponent(Decimal128.parse("1.5"), -2))
        assertEquals(1L, floorTimesExponent(Decimal128.parse("-0.5"), -3))
        assertEquals(0L, floorTimesExponent(Decimal128.parse("0.007"), 5))
        assertEquals(-1L, floorTimesExponent(Decimal128.parse("-0.007"), 5))
        assertEquals(-1L, floorTimesExponent(Decimal128.parse("1E-6176"), -1))
        assertEquals(Int.MIN_VALUE.toLong(), floorTimesExponent(Decimal128.parse("1E+40"), -1))
        assertEquals(Int.MAX_VALUE.toLong(), floorTimesExponent(Decimal128.parse("-1E+40"), -1))
        assertEquals(0L, floorTimesExponent(Decimal128.parse("123.456"), 0))
    }

    // pow uses repeated squaring for a whole exponent that fits in an Int.
    // Above that it adds up the binomial series for an x this close to 1, and
    // these cases sit on both sides of that line. They are not in the Wolfram
    // corpus, because Wolfram works out the exact power first, which here has
    // billions of digits. The results come from mpmath at 120 digits.
    @Test
    fun powIsRightOnBothSidesOfTheIntLimitOfTheExponent() {
        val aboveOne = "1.000000000000000000000000000000001"
        val belowOne = "0.9999999999999999999999999999999999"
        // x, y, and the result rounded to nearest, down and up.
        val cases = listOf(
            listOf(aboveOne, "2147483647", "1.000000000000000000000002147483647",
                "1.000000000000000000000002147483647", "1.000000000000000000000002147483648"),
            listOf(aboveOne, "2147483648", "1.000000000000000000000002147483648",
                "1.000000000000000000000002147483648", "1.000000000000000000000002147483649"),
            listOf(aboveOne, "-2147483648", "0.9999999999999999999999978525163520",
                "0.9999999999999999999999978525163520", "0.9999999999999999999999978525163521"),
            listOf(aboveOne, "-2147483649", "0.9999999999999999999999978525163510",
                "0.9999999999999999999999978525163510", "0.9999999999999999999999978525163511"),
            listOf(belowOne, "2147483647", "0.9999999999999999999999997852516353",
                "0.9999999999999999999999997852516353", "0.9999999999999999999999997852516354"),
            listOf(belowOne, "2147483648", "0.9999999999999999999999997852516352",
                "0.9999999999999999999999997852516352", "0.9999999999999999999999997852516353"),
            listOf(belowOne, "-2147483648", "1.000000000000000000000000214748365",
                "1.000000000000000000000000214748364", "1.000000000000000000000000214748365"),
            listOf(belowOne, "-2147483649", "1.000000000000000000000000214748365",
                "1.000000000000000000000000214748364", "1.000000000000000000000000214748365"),
        )
        for ((x, y, nearest, down, up) in cases) {
            for (mode in RoundingMode.entries) {
                val expected = when (mode) {
                    RoundingMode.TOWARD_POSITIVE -> up
                    RoundingMode.TOWARD_ZERO, RoundingMode.TOWARD_NEGATIVE -> down
                    else -> nearest
                }
                val status = Decimal128Status()
                val result = pow(Decimal128.parse(x), Decimal128.parse(y), Decimal128Context(roundingMode = mode), status)
                assertEquals(expected, result.toString(), "pow($x, $y) in $mode")
                assertTrue(status.isRaised(Signal.INEXACT), "pow($x, $y) in $mode")
            }
        }
    }

    // For an x next to c^q and y = p/q, x^y lies extremely close to a rounding
    // boundary.
    @Test
    fun powNextToARoundingBoundary() {
        val cases = listOf(
            Triple("0.00999999999999999999999999999999989", "0.5", listOf(
                "0.09999999999999999999999999999999945", "0.09999999999999999999999999999999945",
                "0.09999999999999999999999999999999944", "0.09999999999999999999999999999999945",
                "0.09999999999999999999999999999999944",
            )),
            Triple("0.009999999999999999999999999999999981", "0.5", listOf(
                "0.09999999999999999999999999999999990", "0.09999999999999999999999999999999990",
                "0.09999999999999999999999999999999990", "0.09999999999999999999999999999999991",
                "0.09999999999999999999999999999999990",
            )),
            Triple("0.2499999999999999999999999999999982", "1.5", listOf(
                "0.1249999999999999999999999999999987", "0.1249999999999999999999999999999987",
                "0.1249999999999999999999999999999986", "0.1249999999999999999999999999999987",
                "0.1249999999999999999999999999999986",
            )),
            Triple("0.00999999999999999999999999999999995", "-0.5", listOf(
                "10.00000000000000000000000000000003", "10.00000000000000000000000000000003",
                "10.00000000000000000000000000000002", "10.00000000000000000000000000000003",
                "10.00000000000000000000000000000002",
            )),
            Triple("0.00000999999999999999999999999999999988", "0.6", listOf(
                "0.0009999999999999999999999999999999928", "0.0009999999999999999999999999999999928",
                "0.0009999999999999999999999999999999927", "0.0009999999999999999999999999999999928",
                "0.0009999999999999999999999999999999927",
            )),
            Triple("0.000009999999999999999999999999999999975", "-7.4", listOf(
                "1.000000000000000000000000000000019E+37", "1.000000000000000000000000000000019E+37",
                "1.000000000000000000000000000000018E+37", "1.000000000000000000000000000000019E+37",
                "1.000000000000000000000000000000018E+37",
            )),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, y, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val ctx = Decimal128Context(roundingMode = mode)
                assertEquals(want, pow(Decimal128.parse(x), Decimal128.parse(y), ctx).toString(), "pow($x, $y) in $mode")
                assertEquals(want, powr(Decimal128.parse(x), Decimal128.parse(y), ctx).toString(), "powr($x, $y) in $mode")
            }
        }
    }

    // These results are subnormal, so they are rounded at the digit of
    // 1E-6176 and not at their 34th digit, and both lie a hair above a tie
    // there. 1.5625E-4096 to the power 1.5 is 1.953125E-6144, and 1.6E-4915
    // to the power 1.25 is 3.2E-6144. The last digits of x move the result
    // from there to the tie.
    @Test
    fun powWithAFractionJustAboveASubnormalTie() {
        val cases = listOf(
            Triple("1562500000000000000000000000000008E-4129", "1.5", listOf(
                "1.95312500000000000000000000000002E-6144", "1.95312500000000000000000000000002E-6144",
                "1.95312500000000000000000000000001E-6144", "1.95312500000000000000000000000002E-6144",
                "1.95312500000000000000000000000001E-6144",
            )),
            Triple("1599999999999999999999999999999998E-4948", "1.25", listOf(
                "3.20000000000000000000000000000000E-6144", "3.20000000000000000000000000000000E-6144",
                "3.19999999999999999999999999999999E-6144", "3.20000000000000000000000000000000E-6144",
                "3.19999999999999999999999999999999E-6144",
            )),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        val tinyAndInexact = setOf(Signal.UNDERFLOW, Signal.SUBNORMAL, Signal.INEXACT, Signal.ROUNDED)
        for ((x, y, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val ctx = Decimal128Context(roundingMode = mode)
                val status = Decimal128Status()
                assertEquals(want, pow(Decimal128.parse(x), Decimal128.parse(y), ctx, status).toString(), "pow($x, $y) in $mode")
                assertEquals(tinyAndInexact, status.raised(), "pow($x, $y) in $mode")
                val powrStatus = Decimal128Status()
                assertEquals(want, powr(Decimal128.parse(x), Decimal128.parse(y), ctx, powrStatus).toString(), "powr($x, $y) in $mode")
                assertEquals(tinyAndInexact, powrStatus.raised(), "powr($x, $y) in $mode")
            }
        }
    }

    // Each x is 1 + u, and each y is a whole number plus a small part, chosen
    // so that the terms in u^2 of x^y cancel. That leaves x^y just above a
    // short number, closer than 76 digits can show. The second case is the
    // first with trailing zeros on y, which must not matter.
    @Test
    fun powNextToOneWithATunedExponent() {
        val cases = listOf(
            Triple("0.99999999999999999999999999", "3.00000000000000000000000003", listOf(
                "0.9999999999999999999999999700000000", "0.9999999999999999999999999700000000",
                "0.9999999999999999999999999700000000", "0.9999999999999999999999999700000001",
                "0.9999999999999999999999999700000000",
            )),
            Triple("0.99999999999999999999999999", "3.000000000000000000000000030000000", listOf(
                "0.9999999999999999999999999700000000", "0.9999999999999999999999999700000000",
                "0.9999999999999999999999999700000000", "0.9999999999999999999999999700000001",
                "0.9999999999999999999999999700000000",
            )),
            Triple("0.99999999999999999999999997", "2.00000000000000000000000003", listOf(
                "0.9999999999999999999999999400000000", "0.9999999999999999999999999400000000",
                "0.9999999999999999999999999400000000", "0.9999999999999999999999999400000001",
                "0.9999999999999999999999999400000000",
            )),
            Triple("1.000000000000000000000000001", "-3.000000000000000000000000006", listOf(
                "0.9999999999999999999999999970000000", "0.9999999999999999999999999970000000",
                "0.9999999999999999999999999970000000", "0.9999999999999999999999999970000001",
                "0.9999999999999999999999999970000000",
            )),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, y, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val ctx = Decimal128Context(roundingMode = mode)
                val status = Decimal128Status()
                assertEquals(want, pow(Decimal128.parse(x), Decimal128.parse(y), ctx, status).toString(), "pow($x, $y) in $mode")
                assertEquals(want, powr(Decimal128.parse(x), Decimal128.parse(y), ctx).toString(), "powr($x, $y) in $mode")
                assertTrue(status.isRaised(Signal.INEXACT), "pow($x, $y) in $mode is inexact")
            }
        }
    }

    // The base lies within 1E-30 of 1, so ln(x) is tiny, and y is so large
    // that it multiplies every error in ln(x) up to the last digit of the
    // result. The third and fourth case have the same y, written short and
    // with 34 digits, and that must not matter. The expected values come
    // from mpmath at 900 digits.
    @Test
    fun powNextToOneWithAHugeExponent() {
        val cases = listOf(
            Triple("0.9999999999999999999999999999999999", "-34492E+33", listOf(
                "9.300942953917109500871826157499998E+1497", "9.300942953917109500871826157499998E+1497",
                "9.300942953917109500871826157499998E+1497", "9.300942953917109500871826157499999E+1497",
                "9.300942953917109500871826157499998E+1497",
            )),
            Triple("0.9999999999999999999999999999999999", "-62434E+33", listOf(
                "2.979671004184132317465456348980581E+2711", "2.979671004184132317465456348980581E+2711",
                "2.979671004184132317465456348980580E+2711", "2.979671004184132317465456348980581E+2711",
                "2.979671004184132317465456348980580E+2711",
            )),
            Triple("0.9999999999999999999999999999999999", "-1E+38", listOf(
                "8.806818225662921587261496007648964E+4342", "8.806818225662921587261496007648964E+4342",
                "8.806818225662921587261496007648964E+4342", "8.806818225662921587261496007648965E+4342",
                "8.806818225662921587261496007648964E+4342",
            )),
            Triple("0.9999999999999999999999999999999999", "-1.000000000000000000000000000000000E+38", listOf(
                "8.806818225662921587261496007648964E+4342", "8.806818225662921587261496007648964E+4342",
                "8.806818225662921587261496007648964E+4342", "8.806818225662921587261496007648965E+4342",
                "8.806818225662921587261496007648964E+4342",
            )),
            Triple("0.9999999999999999999999999999999998", "7E+37", listOf(
                "7.537951771629720907593006284130582E-6081", "7.537951771629720907593006284130582E-6081",
                "7.537951771629720907593006284130582E-6081", "7.537951771629720907593006284130583E-6081",
                "7.537951771629720907593006284130582E-6081",
            )),
            Triple("0.9999999999999999999999999999999984", "3E+34", listOf(
                "1.425164082740935106285321028034005E-21", "1.425164082740935106285321028034005E-21",
                "1.425164082740935106285321028034005E-21", "1.425164082740935106285321028034006E-21",
                "1.425164082740935106285321028034005E-21",
            )),
            Triple("1.00000000000000000000000000000048", "-2.5E+15", listOf(
                "0.9999999999999988000000000000007200", "0.9999999999999988000000000000007200",
                "0.9999999999999988000000000000007199", "0.9999999999999988000000000000007200",
                "0.9999999999999988000000000000007199",
            )),
            Triple("1.00000000000000000000000000000003", "-1E+16", listOf(
                "0.9999999999999997000000000000000450", "0.9999999999999997000000000000000450",
                "0.9999999999999997000000000000000449", "0.9999999999999997000000000000000450",
                "0.9999999999999997000000000000000449",
            )),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, y, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val ctx = Decimal128Context(roundingMode = mode)
                val status = Decimal128Status()
                assertEquals(want, pow(Decimal128.parse(x), Decimal128.parse(y), ctx, status).toString(), "pow($x, $y) in $mode")
                assertEquals(setOf(Signal.INEXACT, Signal.ROUNDED), status.raised(), "pow($x, $y) in $mode")
                val powrStatus = Decimal128Status()
                assertEquals(want, powr(Decimal128.parse(x), Decimal128.parse(y), ctx, powrStatus).toString(), "powr($x, $y) in $mode")
                assertEquals(setOf(Signal.INEXACT, Signal.ROUNDED), powrStatus.raised(), "powr($x, $y) in $mode")
            }
        }
    }

    // A very small y gives a result next to 1 for any x. In these cases y is
    // chosen so that the result lies extremely close to a rounding boundary.
    @Test
    fun powWithAVerySmallExponent() {
        val cases = listOf(
            Triple("0.999999999999999912672212348892768", "-5.725554413419981573342574586404014E-18", listOf(
                "1.000000000000000000000000000000001", "1.000000000000000000000000000000001",
                "1.000000000000000000000000000000000", "1.000000000000000000000000000000001",
                "1.000000000000000000000000000000000",
            )),
            Triple("3.865451", "-7.396021022341677362588248234416836E-35", listOf(
                "0.9999999999999999999999999999999999", "0.9999999999999999999999999999999999",
                "0.9999999999999999999999999999999998", "0.9999999999999999999999999999999999",
                "0.9999999999999999999999999999999998",
            )),
            Triple("2.738502337412980935441403144480111", "9.926433427233222167269160398013860E-34", listOf(
                "1.000000000000000000000000000000001", "1.000000000000000000000000000000001",
                "1.000000000000000000000000000000001", "1.000000000000000000000000000000002",
                "1.000000000000000000000000000000001",
            )),
            Triple("7.008293E+30", "-2.111942916118897723469770312393778E-36", listOf(
                "0.9999999999999999999999999999999998", "0.9999999999999999999999999999999998",
                "0.9999999999999999999999999999999998", "0.9999999999999999999999999999999999",
                "0.9999999999999999999999999999999998",
            )),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, y, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val ctx = Decimal128Context(roundingMode = mode)
                val status = Decimal128Status()
                assertEquals(want, pow(Decimal128.parse(x), Decimal128.parse(y), ctx, status).toString(), "pow($x, $y) in $mode")
                assertEquals(want, powr(Decimal128.parse(x), Decimal128.parse(y), ctx).toString(), "powr($x, $y) in $mode")
                assertTrue(status.isRaised(Signal.INEXACT), "pow($x, $y) in $mode is inexact")
            }
        }
    }

    // x^n has far more digits than the repeated squaring keeps, and for these
    // x it lies just above a number of 34 digits.
    @Test
    fun wholePowerNextToARoundingBoundary() {
        val cases = listOf(
            Triple("0.99999999999999999999999999999999", 3, listOf(
                "0.9999999999999999999999999999999700", "0.9999999999999999999999999999999700",
                "0.9999999999999999999999999999999700", "0.9999999999999999999999999999999701",
                "0.9999999999999999999999999999999700",
            )),
            Triple("0.99999999999999999999999999999999", -3, listOf(
                "1.000000000000000000000000000000030", "1.000000000000000000000000000000030",
                "1.000000000000000000000000000000030", "1.000000000000000000000000000000031",
                "1.000000000000000000000000000000030",
            )),
            Triple("0.99999999999999999999999999999999", 12345, listOf(
                "0.9999999999999999999999999998765500", "0.9999999999999999999999999998765500",
                "0.9999999999999999999999999998765500", "0.9999999999999999999999999998765501",
                "0.9999999999999999999999999998765500",
            )),
            Triple("0.9999999999999999999999999999999", 17, listOf(
                "0.9999999999999999999999999999983000", "0.9999999999999999999999999999983000",
                "0.9999999999999999999999999999983000", "0.9999999999999999999999999999983001",
                "0.9999999999999999999999999999983000",
            )),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, n, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val ctx = Decimal128Context(roundingMode = mode)
                assertEquals(want, pow(Decimal128.parse(x), Decimal128.parse(n.toString()), ctx).toString(), "pow($x, $n) in $mode")
                assertEquals(want, pown(Decimal128.parse(x), n, ctx).toString(), "pown($x, $n) in $mode")
            }
        }
    }

    // A power of ten is exact while it fits, but out of range it is rounded,
    // so it must raise INEXACT too.
    @Test
    fun powerExtremeOverAndUnderflowMustRaiseInexact() {
        val base = Decimal128.parse("-1.0000000000000000000000E+6127")
        val sUnder = Decimal128Status()
        pow(base, Decimal128.parse("-10.00"), Decimal128Context.DEFAULT, sUnder)
        assertTrue(
            sUnder.isRaised(Signal.INEXACT) && sUnder.isRaised(Signal.ROUNDED),
            "pow underflow raised only ${sUnder.raised()}",
        )
        val sOver = Decimal128Status()
        pow(base.abs(), Decimal128.parse("10.00"), Decimal128Context.DEFAULT, sOver)
        assertTrue(
            sOver.isRaised(Signal.INEXACT) && sOver.isRaised(Signal.ROUNDED),
            "pow overflow raised only ${sOver.raised()}",
        )
    }

    @Test
    fun powerOfExactlyRepresentableResultIsExactInAllModes() {
        val x = Decimal128.parse("1E-6176")
        val half = Decimal128.parse("0.5")
        val expected = Decimal128.parse("1E-3088")
        for (mode in RoundingMode.entries) {
            val s = Decimal128Status()
            val r = pow(x, half, Decimal128Context(roundingMode = mode), s)
            assertTrue(r.compareTo(expected) == 0, "pow(1E-6176, 0.5) [$mode] = $r")
            assertTrue(!s.isRaised(Signal.INEXACT), "pow(1E-6176, 0.5) [$mode]: spurious INEXACT")
        }
    }

    @Test
    fun powerOfExactSubnormalPowerOfTenIsExact() {
        val base = Decimal128.parse("-1.00000000E+1029")
        for (mode in RoundingMode.entries) {
            val s = Decimal128Status()
            val r = pow(base, Decimal128.fromInt(-6), Decimal128Context(roundingMode = mode), s)
            assertTrue(r.compareTo(Decimal128.parse("1E-6174")) == 0, "pow(-1E+1029, -6) [$mode] = $r")
            assertTrue(!s.isRaised(Signal.INEXACT), "pow(-1E+1029, -6) [$mode]: spurious INEXACT")
        }
    }

    // (1 + 1E-25)^1000 lies a few trillionths of a unit in the last place
    // above a number of 34 digits, so both pow and pown must round it up in
    // TOWARD_POSITIVE.
    @Test
    fun powerMatchesPownForALargeIntegerExponent() {
        val base = Decimal128.parse("1.0000000000000000000000001")
        val n = 1000
        for (mode in RoundingMode.entries) {
            val ctx = Decimal128Context(roundingMode = mode)
            val viaPower = pow(base, Decimal128.fromInt(n), ctx, null)
            val viaPown = pown(base, n, ctx, null)
            assertEquals(viaPown.toString(), viaPower.toString(), "pow($base, $n) [$mode]")
        }
        val up = pow(base, Decimal128.fromInt(n), Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        assertEquals("1.000000000000000000000100000000001", up.toString())
    }
}
