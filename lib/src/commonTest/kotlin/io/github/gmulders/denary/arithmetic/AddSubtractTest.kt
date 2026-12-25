package io.github.gmulders.denary.arithmetic

import io.github.gmulders.denary.*
import kotlin.test.Test
import kotlin.test.assertEquals

class AddSubtractTest {

    @Test fun addNarrowPathAExpGreaterThanBExp() {
        // Lined up with 1, 1E18 becomes a 19-digit coefficient, which still fits
        // in a UInt128.
        val result = add(Decimal128.parse("1E18"), Decimal128.ONE)
        assertEquals(Decimal128.parse("1000000000000000001"), result)
    }
}
