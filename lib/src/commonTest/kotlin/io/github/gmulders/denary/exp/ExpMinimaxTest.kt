package io.github.gmulders.denary.exp

import io.github.gmulders.denary.*

import kotlin.test.Test
import kotlin.test.assertEquals

class ExpMinimaxTest {

    private fun testExpMinimax(xStr: String, expectedStr: String) {
        val x = Decimal128.parse(xStr)
        val result = exp(x, Decimal128Context.DEFAULT, null)
        val expected = Decimal128.parse(expectedStr)
        assertEquals(expected.toString(), result.toString(),
            "exp($xStr): expected $expectedStr, got $result")
    }

    // The expected values come from Mathematica, rounded to 34 digits.
    @Test fun exp_half()     = testExpMinimax("0.5",   "1.648721270700128146848650787814164")
    @Test fun exp_one()      = testExpMinimax("1",     "2.718281828459045235360287471352662")
    @Test fun exp_neg_one()  = testExpMinimax("-1",    "0.3678794411714423215955237701614609")
    @Test fun exp_small()    = testExpMinimax("0.001", "1.001000500166708341668055753993058")
    @Test fun exp_two()      = testExpMinimax("2",     "7.389056098930650227230427460575008")
    @Test fun exp_ten()      = testExpMinimax("10",    "22026.46579480671651695790064528424")
    @Test fun exp_pi()       = testExpMinimax("3.141592653589793238462643383279503",
                                              "23.14069263277926900572908636794855")
}
