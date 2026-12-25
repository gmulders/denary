package io.github.gmulders.denary.internal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PipelineTest {

    @Test fun powerOf10() {
        assertEquals(0, powerOf10(UInt128.ONE))
        assertEquals(3, powerOf10(UInt128.of(1000uL)))
        assertNull(powerOf10(UInt128.of(1001uL)))
        assertNull(powerOf10(UInt128.ZERO))
        assertEquals(3, powerOf10(UInt256(0uL, 0uL, 0uL, 1000uL)))
        assertNull(powerOf10(UInt256(0uL, 0uL, 0uL, 2000uL)))
        assertNull(powerOf10(UInt256.ZERO))
    }
}
