package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals

class Exp2Test {

    @Test fun exp2DefaultArgs() {
        val r = exp2(Decimal128.ZERO)
        assertEquals(Decimal128.ONE, r)
    }

    @Test fun exp2WithContext() {
        val r = exp2(Decimal128.ZERO, Decimal128Context.DEFAULT)
        assertEquals(Decimal128.ONE, r)
    }
}
