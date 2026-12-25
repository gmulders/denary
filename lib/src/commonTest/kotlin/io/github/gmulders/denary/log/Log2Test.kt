package io.github.gmulders.denary.log

import io.github.gmulders.denary.*

import kotlin.test.Test
import kotlin.test.assertEquals

class Log2Test {

    private fun testLog2(xStr: String, expectedStr: String) {
        val x = Decimal128.parse(xStr)
        val result = log2(x, Decimal128Context.DEFAULT, null)
        val expected = Decimal128.parse(expectedStr)
        assertEquals(expected.toString(), result.toString(),
            "log2($xStr): expected $expectedStr, got $result")
    }

    // The expected values come from Mathematica, rounded to 34 digits.
    @Test fun log2_8()    = testLog2("8", "3")
    @Test fun log2_1024() = testLog2("1024", "10")

    // With 76 decimals, a log2(x) above about 11.58 no longer fits in 256 bits.
    @Test fun log2_3000()  = testLog2("3000", "11.55074678538324322506469723241599")
    @Test fun log2_10000() = testLog2("10000", "13.28771237954944939148127771795756")
    @Test fun log2_99999() = testLog2("99999", "16.60962604741426761677112164838798")

    // The same for an x below 1.
    @Test fun log2_0_0001()  = testLog2("0.0001", "-13.28771237954944939148127771795756")
    @Test fun log2_3_2e_4()  = testLog2("3.2E-4", "-11.60964047443681173935159714744695")
}
