package io.github.gmulders.denary.trig

import io.github.gmulders.denary.*

import kotlin.test.Test
import kotlin.test.assertEquals

class TrigMinimaxTest {

    private fun testSin(xStr: String, expectedStr: String) {
        val result = sin(Decimal128.parse(xStr))
        assertEquals(expectedStr, result.toString(), "sin($xStr)")
    }

    private fun testCos(xStr: String, expectedStr: String) {
        val result = cos(Decimal128.parse(xStr))
        assertEquals(expectedStr, result.toString(), "cos($xStr)")
    }

    private fun testTan(xStr: String, expectedStr: String) {
        val result = tan(Decimal128.parse(xStr))
        assertEquals(expectedStr, result.toString(), "tan($xStr)")
    }

    // The expected values come from mpmath, rounded to 34 digits.
    @Test fun sin_half()  = testSin("0.5", "0.4794255386042030002732879352155714")
    @Test fun sin_one()   = testSin("1",   "0.8414709848078965066525023216302990")
    @Test fun sin_two()   = testSin("2",   "0.9092974268256816953960198659117448")
    @Test fun sin_small() = testSin("0.001", "0.0009999998333333416666664682539710097")
    @Test fun sin_100()   = testSin("100", "-0.5063656411097587936565576104597854")

    @Test fun cos_half()  = testCos("0.5", "0.8775825618903727161162815826038297")
    @Test fun cos_one()   = testCos("1",   "0.5403023058681397174009366074429766")
    @Test fun cos_two()   = testCos("2",   "-0.4161468365471423869975682295007622")
    @Test fun cos_small() = testCos("0.001", "0.9999995000000416666652777778025794")
    @Test fun cos_100()   = testCos("100", "0.8623188722876839341019385139508425")

    @Test fun tan_half()    = testTan("0.5", "0.5463024898437905132551794657802854")
    @Test fun tan_one()     = testTan("1",   "1.557407724654902230506974807458360")
    @Test fun tan_two()     = testTan("2",   "-2.185039863261518991643306102313683")
    @Test fun tan_small()   = testTan("0.001", "0.001000000333333466666720634942504418")
    @Test fun tan_piOver4() = testTan("0.7853981633974483096156608458198757", "1.000000000000000000000000000000000")
}
