package io.github.gmulders.denary.log

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LnTest {

    private fun testLn(xStr: String, expectedStr: String) {
        val x = Decimal128.parse(xStr)
        val result = ln(x, Decimal128Context.DEFAULT, null)
        val expected = Decimal128.parse(expectedStr)
        assertEquals(expected.toString(), result.toString(),
            "ln($xStr): expected $expectedStr, got $result")
    }

    // The expected values come from Mathematica, rounded to 34 digits.
    @Test fun ln_2()     = testLn("2", "0.6931471805599453094172321214581766")
    @Test fun ln_e()     = testLn("2.718281828459045235360287471352662", "0.9999999999999999999999999999999998")
    @Test fun ln_10()    = testLn("10", "2.302585092994045684017991454684364")
    @Test fun ln_0_5()   = testLn("0.5", "-0.6931471805599453094172321214581766")
    @Test fun ln_0_1()   = testLn("0.1", "-2.302585092994045684017991454684364")
    @Test fun ln_100()   = testLn("100", "4.605170185988091368035982909368728")
    @Test fun ln_pi()    = testLn("3.141592653589793238462643383279503", "1.144729885849400174143427351353059")

    // Within 0.1 of 1, where ln works with the distance to 1.
    @Test fun ln_1_001() = testLn("1.001", "0.0009995003330835331668093989205350115")
    @Test fun ln_0_999() = testLn("0.999", "-0.001000500333583533500142982254068345")

    // Further from 1, where ln starts from a table.
    @Test fun ln_1_23()  = testLn("1.23", "0.2070141693843261272260257005912049")
    @Test fun ln_1_5()   = testLn("1.5",  "0.4054651081081643819780131154643491")

    // Small and large values
    @Test fun ln_0_01()  = testLn("0.01", "-4.605170185988091368035982909368728")
    @Test fun ln_1e_10() = testLn("1E-10", "-23.02585092994045684017991454684364")
    @Test fun ln_1e10()  = testLn("1E+10", "23.02585092994045684017991454684364")
    @Test fun ln_9999()  = testLn("9999", "9.210240366975849377736632318723170")

    @Test fun lnNearOnePrecisionBoundary() {
        // x - 1 = 1E-33, so ln hands it to the series of logp1.
        val x = Decimal128.parse("1.000000000000000000000000000000001")
        assertEquals("9.999999999999999999999999999999995E-34", ln(x).toString())
    }

    // lnScaled promises 62 digits, however small ln(x) is. Here x is 1 - u
    // and 1 + u for the smallest u there is on each side, and ln(x) is
    // -(u + u^2/2) and u - u^2/2, because the next term is too small to
    // count.
    @Test fun lnScaledKeepsItsDigitsNextToOne() {
        val (below, belowNegative, belowScale) = lnScaled(Decimal128.parse("0.9999999999999999999999999999999999"))
        assertTrue(belowNegative)
        assertTrue(below.decimalDigits() > LN_GOOD_DIGITS, "only ${below.decimalDigits()} digits")
        val belowExpected = pow10UInt256(belowScale - 34) + multiplyUInt256ByPow10(UInt256.FIVE, belowScale - 69)
        val belowError = if (below > belowExpected) below - belowExpected else belowExpected - below
        assertTrue(belowError < pow10UInt256(below.decimalDigits() - LN_GOOD_DIGITS), "off by $belowError")

        val (above, aboveNegative, aboveScale) = lnScaled(Decimal128.parse("1.000000000000000000000000000000001"))
        assertTrue(!aboveNegative)
        assertTrue(above.decimalDigits() > LN_GOOD_DIGITS, "only ${above.decimalDigits()} digits")
        val aboveExpected = pow10UInt256(aboveScale - 33) - multiplyUInt256ByPow10(UInt256.FIVE, aboveScale - 67)
        val aboveError = if (above > aboveExpected) above - aboveExpected else aboveExpected - above
        assertTrue(aboveError < pow10UInt256(above.decimalDigits() - LN_GOOD_DIGITS), "off by $aboveError")
    }

    @Test fun log10DefaultArgs() {
        val result = log10(Decimal128.parse("100"))
        assertEquals("2", result.toString())
    }

    @Test fun log2DefaultArgs() {
        val result = log2(Decimal128.parse("8"))
        assertEquals("3", result.toString())
    }

    @Test
    fun logsOfOneAreExactlyPlusZero() {
        for (zeros in 0..33) {
            val one = Decimal128.parse(if (zeros == 0) "1" else "1." + "0".repeat(zeros))
            for (mode in RoundingMode.entries) {
                for ((name, f) in listOf<Pair<String, (Decimal128, Decimal128Context, Decimal128Status?) -> Decimal128>>(
                    "ln" to ::ln, "log10" to ::log10, "log2" to ::log2,
                )) {
                    val status = Decimal128Status()
                    val r = f(one, Decimal128Context(roundingMode = mode), status)
                    assertTrue(r.isZero && !r.isNegative, "$name($one) [$mode] = $r, not +0")
                    assertTrue(status.raised().isEmpty(), "$name($one) [$mode]: spurious signals ${status.raised()}")
                }
            }
        }
    }

    @Test fun log2ExactPowersOfTwo() {
        assertTrue(log2(Decimal128.parse("1")).isZero)                       // 2^0
        assertEquals("10", log2(Decimal128.parse("1024")).toString())        // 2^10
        assertEquals("64", log2(Decimal128.parse("18446744073709551616")).toString()) // 2^64
    }

    // The polynomial for x near 1 is good to 62 digits, and these results lie
    // closer to a number of 34 digits than that. So ln hands u = x - 1 to the
    // series of logp1 when |u| is below 1E-12, and that series works at the
    // scale of u. The values are u - u^2/2 + u^3/3 and -(u + u^2/2 + u^3/3)
    // for u = 1E-31, to 34 digits.
    @Test fun lnHandsNearOneArgumentsToTheSeriesEarlyEnough() {
        val up = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
        val down = Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE)
        val above = Decimal128.parse("1.0000000000000000000000000000001")
        assertEquals("9.999999999999999999999999999999500E-32", ln(above).toString())
        assertEquals("9.999999999999999999999999999999501E-32", ln(above, up, null).toString())
        val below = Decimal128.parse("0.9999999999999999999999999999999")
        assertEquals("-1.000000000000000000000000000000050E-31", ln(below).toString())
        assertEquals("-1.000000000000000000000000000000051E-31", ln(below, down, null).toString())
    }
}
