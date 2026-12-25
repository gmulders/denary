package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.arithmetic.fma
import io.github.gmulders.denary.arithmetic.fmod
import io.github.gmulders.denary.arithmetic.remainder
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.valueLe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Laws for remainder and fmod. */
class IntegerDivisionPropertyTest {

    @Test
    fun fmodCarriesTheDividendSign() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, y, mode ->
        val r = fmod(x, y, context(mode), null)
        if (r.isNaN) return@checkProp
        assertEquals(x.isNegative, r.isNegative, "fmod($x, $y) [$mode] = $r: sign differs from the dividend")
    }

    @Test
    fun remainderMagnitudesAreBounded() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, y, mode ->
        val absY = y.abs()
        val truncated = fmod(x, y, context(mode), null)
        if (!truncated.isNaN) {
            assertTrue(truncated.abs().compareTo(absY) < 0, "fmod($x, $y) [$mode] = $truncated, not below |y|")
        }
        val near = remainder(x, y, context(mode), null)
        if (!near.isNaN) {
            // fma rounds 2|r| - |y| only once, so if the true value were
            // positive, the result couldn't come out zero or negative.
            val excess = fma(TWO, near.abs(), absY.negate(), context(RoundingMode.HALF_EVEN), null)
            assertTrue(
                valueLe(excess, Decimal128.ZERO),
                "remainder($x, $y) [$mode] = $near, above |y|/2 (excess $excess)",
            )
        }
    }

    @Test
    fun remainderIgnoresTheDivisorSign() = checkProp(arbFinite(), arbFinite(), arbRoundingMode) { x, y, mode ->
        val s1 = Decimal128Status()
        val r1 = remainder(x, y, context(mode), s1)
        val s2 = Decimal128Status()
        val r2 = remainder(x, y.negate(), context(mode), s2)
        assertTrue(repEq(r1, r2), "remainder($x, ±$y) [$mode]: $r1 vs $r2")
        assertEquals(s1.raised(), s2.raised(), "remainder($x, ±$y) [$mode]: signals differ")
    }

    private companion object {
        val TWO: Decimal128 = Decimal128.parse("2")
    }
}
