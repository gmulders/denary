package io.github.gmulders.denary.exp

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import kotlin.test.Test
import kotlin.test.assertEquals

class ExpInternalTest {

    @Test fun expCoreZeroInput() {
        val result = expCore(
            xScaled = UInt256.ZERO,
            xNegative = false,
            mode = RoundingMode.HALF_EVEN,
            status = null,
            scale = WORKING_SCALE,
        )
        assertEquals(Decimal128.ONE, result)
    }

    @Test fun expExtendedOfZeroIsOne() {
        val (decCoeff, decExp) = expExtended(
            sign = false,
            coeff = UInt128.ZERO,
            exp = 0,
        )
        val result = roundToDecimal128From256(
            sign = false,
            coefficient = decCoeff,
            exponent = decExp,
            mode = RoundingMode.HALF_EVEN,
            status = null,
        )
        assertEquals(Decimal128.ONE, result)
    }
}
