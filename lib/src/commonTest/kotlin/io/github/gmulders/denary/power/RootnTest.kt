package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RootnTest {

    // rootn(x, -1) is 1/x. 1/(1E-6143) is 1E+6143, whose exponent is above the
    // largest one, so the coefficient is padded with zeros to fit. That raises
    // CLAMPED, as it does for pown.
    @Test
    fun rootnReciprocalFoldDownRaisesClamped() {
        val status = Decimal128Status()
        val result = rootn(Decimal128.parse("1E-6143"), -1, Decimal128Context.DEFAULT, status)
        assertEquals("1.00000000000000000000000000000000E+6143", result.toString())
        assertTrue(status.isRaised(Signal.CLAMPED))
    }

    @Test
    fun rootnNegativeReciprocalFoldDownRaisesClamped() {
        val status = Decimal128Status()
        val result = rootn(Decimal128.parse("-1E-6143"), -1, Decimal128Context.DEFAULT, status)
        assertEquals("-1.00000000000000000000000000000000E+6143", result.toString())
        assertTrue(status.isRaised(Signal.CLAMPED))
    }

    @Test
    fun rootnWithDefaultArgs() {
        val result = rootn(Decimal128.parse("8"), 3)
        assertEquals("2", result.toString())
    }

    @Test
    fun cbrtWithDefaultArgs() {
        val result = cbrt(Decimal128.parse("8"))
        assertEquals("2", result.toString())
    }

    @Test
    fun rootnOfOne() {
        val result = rootn(Decimal128.ONE, 5)
        assertEquals("1", result.toString())
    }

    // The root of 1 is exact, so it gets the preferred exponent floor(Q(x) / n).
    // For 1.00 that is floor(-2 / 3) = -1 when n is 3, and floor(-2 / -3) = 0
    // when n is -3.
    @Test
    fun rootnOfOneWithTrailingZerosGetsThePreferredExponent() {
        val status = Decimal128Status()
        assertEquals("1.0", rootn(Decimal128.parse("1.00"), 3, Decimal128Context.DEFAULT, status).toString())
        assertEquals("1", rootn(Decimal128.parse("1.00"), -3, Decimal128Context.DEFAULT, status).toString())
        assertEquals("1.00", rootn(Decimal128.parse("1.000000"), 3, Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isClean)
    }

    @Test
    fun rootnLargeN() {
        assertEquals("1.000693387462580632537568639303859", rootn(Decimal128.parse("2"), 1000).toString())
    }

    @Test
    fun rootnExactCubeGetsThePreferredExponent() {
        // The root is exact, so it gets the preferred exponent 0 and comes out
        // as 100, not 1E+2.
        val result = rootn(Decimal128.parse("1000000"), 3)
        assertEquals("100", result.toString())
    }

    @Test
    fun rootnExactCubeAtItsOwnExponent() {
        // Here the preferred exponent floor(3 / 3) = 1 is the root's own
        // exponent.
        val result = rootn(Decimal128.parse("1E3"), 3)
        assertEquals("1E+1", result.toString())
    }

    @Test
    fun rootnNegativeExactCube() {
        val result = rootn(Decimal128.parse("-8"), 3)
        assertEquals(Decimal128.parse("-2"), result)
    }

    // rootn(2^40, -2) = 2^-20, which is exact. The exactness check works out to
    // (5^20)^2 * 2^40 = 10^40, and that is 41 digits, so if the product wraps
    // UInt128 the root ends up looking inexact.
    @Test
    fun rootnNegativeExactNoOverflowInexact() {
        val status = Decimal128Status()
        val result = rootn(Decimal128.parse("1099511627776"), -2, Decimal128Context.DEFAULT, status)
        assertEquals("9.5367431640625E-7", result.toString())
        assertTrue(!status.isRaised(Signal.INEXACT), "exact root must not raise INEXACT")
    }

    @Test
    fun rootnNearExactButNotExact() {
        // Just above a perfect cube, so the exact-root check must reject it.
        val status = Decimal128Status()
        val result = rootn(Decimal128.parse("27.00000000000000000000000000000001"), 3, Decimal128Context.DEFAULT, status)
        assertEquals("3.000000000000000000000000000000000", result.toString())
        assertTrue(status.isRaised(Signal.INEXACT))
    }

    @Test
    fun rootnNegativeNNearExact() {
        // Just below a perfect cube, with a negative n, so the exact-root check
        // must reject it.
        val status = Decimal128Status()
        val result = rootn(Decimal128.parse("7.999999999999999999999999999999999"), -3, Decimal128Context.DEFAULT, status)
        assertEquals("0.5000000000000000000000000000000000", result.toString())
        assertTrue(status.isRaised(Signal.INEXACT))
    }

    @Test
    fun rootnNegativeN() {
        val status = Decimal128Status()
        assertEquals("0.5", rootn(Decimal128.parse("8"), -3, Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isClean)
    }

    // 2^112 has 34 digits, so its 112th and 56th roots are exact, with no
    // signals.
    @Test
    fun rootnFindsAnExactRootPastAHundred() {
        val x = Decimal128.parse("5192296858534827628530496329220096")
        val status = Decimal128Status()
        assertEquals("2", rootn(x, 112, Decimal128Context.DEFAULT, status).toString())
        assertEquals("4", rootn(x, 56, Decimal128Context.DEFAULT, status).toString())
        assertTrue(status.isClean, "rootn of an exact power raised $status")
    }

    // For a negative n and a root of 5^a, x is 2^k * 10^j. 2^k fits in 34
    // digits up to k = 112, but 5^k then needs 79, so the check can't simply
    // raise the root to the power. Each of these roots must still come back
    // exact, in every mode, with no signals.
    @Test
    fun rootnFindsAnExactRootForANegativeN() {
        val cases = listOf(
            Triple("1152921504606846976E-60", -60, "5"),
            Triple("1208925819614629174706176E-80", -40, "25"),
            Triple("5192296858534827628530496329220096E-112", -112, "5"),
            Triple("5192296858534827628530496329220096E-112", -56, "25"),
            Triple("2251799813685248E-51", -17, "125"),
        )
        for ((x, n, expected) in cases) {
            for (mode in RoundingMode.entries) {
                val status = Decimal128Status()
                val result = rootn(Decimal128.parse(x), n, Decimal128Context(roundingMode = mode), status)
                assertEquals(expected, result.toString(), "rootn($x, $n) in $mode")
                assertTrue(status.isClean, "rootn($x, $n) in $mode raised $status")
            }
        }
    }

    // rootn(x, 1) is x and exact, but a subnormal result still raises
    // SUBNORMAL, as it does for pown(x, 1).
    @Test
    fun rootnWithNOfOneRaisesSubnormalForASubnormalResult() {
        for (x in listOf("1E-6176", "-123E-6176")) {
            val status = Decimal128Status()
            val value = Decimal128.parse(x)
            assertEquals(value.toString(), rootn(value, 1, status = status).toString())
            assertTrue(status.isRaised(Signal.SUBNORMAL), "expected SUBNORMAL, got $status")
            assertTrue(!status.isRaised(Signal.INEXACT), "expected no INEXACT, got $status")
        }
    }

    // Just below an exact root the true root lies so close to a number or a
    // tie that exp(ln(x)/n) can't tell on which side. Each case lists the
    // result for HALF_EVEN, HALF_AWAY, TOWARD_ZERO, TOWARD_POSITIVE and
    // TOWARD_NEGATIVE.
    @Test
    fun rootnNextToARoundingBoundary() {
        val cases = listOf(
            // the root is 10 - 1E-33 - 1E-67, just below a number
            Triple("999.9999999999999999999999999999997", 3, listOf(
                "9.999999999999999999999999999999999", "9.999999999999999999999999999999999",
                "9.999999999999999999999999999999998", "9.999999999999999999999999999999999",
                "9.999999999999999999999999999999998",
            )),
            // the root is 10 - 5E-34 - 4E-67, just below a tie
            Triple("9999.999999999999999999999999999998", 4, listOf(
                "9.999999999999999999999999999999999", "9.999999999999999999999999999999999",
                "9.999999999999999999999999999999999", "10.00000000000000000000000000000000",
                "9.999999999999999999999999999999999",
            )),
            // just above a tie, for a negative n
            Triple("7.999999999999999999999999999999988", -3, listOf(
                "0.5000000000000000000000000000000003", "0.5000000000000000000000000000000003",
                "0.5000000000000000000000000000000002", "0.5000000000000000000000000000000003",
                "0.5000000000000000000000000000000002",
            )),
            // just below a tie, for a large n
            Triple("9.999999999999999999999999999999950E+299", 100, listOf(
                "999.9999999999999999999999999999999", "999.9999999999999999999999999999999",
                "999.9999999999999999999999999999999", "1000.000000000000000000000000000000",
                "999.9999999999999999999999999999999",
            )),
            // just above a number, for a negative n
            Triple("9.99999999999999999999999999999993E-22", -7, listOf(
                "1000.000000000000000000000000000001", "1000.000000000000000000000000000001",
                "1000.000000000000000000000000000001", "1000.000000000000000000000000000002",
                "1000.000000000000000000000000000001",
            )),
            // x is 2^98, so the root is 5^49 * 1E-49, which is a tie itself
            Triple("316912650057057350374175801344", -2, listOf(
                "1.776356839400250464677810668945312E-15", "1.776356839400250464677810668945313E-15",
                "1.776356839400250464677810668945312E-15", "1.776356839400250464677810668945313E-15",
                "1.776356839400250464677810668945312E-15",
            )),
            // x is 2^100, so the root is 5^50 * 1E-50, also a tie
            Triple("1267650600228229401496703205376", -2, listOf(
                "8.881784197001252323389053344726562E-16", "8.881784197001252323389053344726563E-16",
                "8.881784197001252323389053344726562E-16", "8.881784197001252323389053344726563E-16",
                "8.881784197001252323389053344726562E-16",
            )),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, n, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val status = Decimal128Status()
                val result = rootn(Decimal128.parse(x), n, Decimal128Context(roundingMode = mode), status)
                assertEquals(want, result.toString(), "rootn($x, $n) in $mode")
                assertTrue(status.isRaised(Signal.INEXACT), "rootn($x, $n) in $mode raised $status")
            }
        }
    }

    // No input of pow, rootn or compound is known to land on these places,
    // so we call settleNextToBoundary itself, for a square root. x is 1 or 25
    // with 40 zeros, give or take 1, so its root lies on the boundary or a
    // hair to one side of it, and coeff * 10^exp is the boundary.
    @Test
    fun settleNextToBoundaryAtTheEndsOfTheSubnormalRange() {
        val one = pow10UInt256(40)
        fun settle(x: UInt256, xExp: Int, coeff: UInt256, exp: Int, mode: RoundingMode) =
            settleNextToBoundary(BigNat.of(x), xExp - 40, 1L, 2L, coeff, exp, mode)

        // 5E-6177 is the tie between 0 and 1E-6176, and the root of 25E-12354.
        val firstTie = multiplyUInt256ByPow10(UInt256.FIVE, 75)
        val twentyFive = multiplyUInt256BySmall(one, 25uL)
        for (mode in listOf(RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY)) {
            assertEquals(firstTie, settle(twentyFive, -12354, firstTie, -6252, mode))
            assertEquals(firstTie + UInt256.ONE, settle(twentyFive + UInt256.ONE, -12354, firstTie, -6252, mode))
            assertEquals(firstTie - UInt256.ONE, settle(twentyFive - UInt256.ONE, -12354, firstTie, -6252, mode))
        }
        assertNull(settle(twentyFive, -12354, firstTie, -6252, RoundingMode.TOWARD_ZERO))

        // 1E-6176 with 78 digits, the most a UInt256 can hold.
        val smallest = pow10UInt256(77)
        for (mode in listOf(RoundingMode.TOWARD_ZERO, RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE)) {
            assertEquals(smallest, settle(one, -12352, smallest, -6253, mode))
            assertEquals(smallest + UInt256.ONE, settle(one + UInt256.ONE, -12352, smallest, -6253, mode))
            assertEquals(smallest - UInt256.ONE, settle(one - UInt256.ONE, -12352, smallest, -6253, mode))
        }
        assertNull(settle(one, -12352, smallest, -6253, RoundingMode.HALF_EVEN))

        // A tenth of 1E-6176 and less is far from every boundary but zero.
        for (mode in RoundingMode.entries) {
            assertNull(settle(one, -12354, smallest, -6254, mode))
            assertNull(settle(one, -12354, pow10UInt256(75), -6252, mode))
            assertNull(settle(one, -12400, pow10UInt256(75), -6275, mode))
        }

        // 1E-6143 is a boundary in every mode, and 1E-6142 only in the
        // directed ones.
        val smallestNormal = pow10UInt256(76)
        for (mode in RoundingMode.entries) {
            assertEquals(smallestNormal, settle(one, -12286, smallestNormal, -6219, mode))
            assertEquals(smallestNormal + UInt256.ONE, settle(one + UInt256.ONE, -12286, smallestNormal, -6219, mode))
            assertEquals(smallestNormal - UInt256.ONE, settle(one - UInt256.ONE, -12286, smallestNormal, -6219, mode))
        }
        assertNull(settle(one, -12284, smallestNormal, -6218, RoundingMode.HALF_EVEN))
        assertEquals(smallestNormal, settle(one, -12284, smallestNormal, -6218, RoundingMode.TOWARD_ZERO))
    }

    // p is 1.00001E-6 to the sixth, which has 31 digits, although 6 digits
    // times 6 would suggest 36.
    @Test
    fun rootnOfExactPowerIsExactInAllModes() {
        val p = Decimal128.parse("1.000060001500020000150000600001000E-36")
        for (mode in RoundingMode.entries) {
            val s = Decimal128Status()
            val r = rootn(p, 6, Decimal128Context(roundingMode = mode), s)
            assertTrue(r.compareTo(Decimal128.parse("1.00001E-6")) == 0, "rootn($p, 6) [$mode] = $r")
            assertTrue(!s.isRaised(Signal.INEXACT), "rootn($p, 6) [$mode]: spurious INEXACT")
        }
    }
}
