package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.comparison.compareTotal
import io.github.gmulders.denary.comparison.compareTotalMag
import io.github.gmulders.denary.comparison.ieeeEquals
import io.github.gmulders.denary.comparison.maximum
import io.github.gmulders.denary.comparison.maximumNumber
import io.github.gmulders.denary.comparison.minimum
import io.github.gmulders.denary.comparison.minimumMagnitude
import io.github.gmulders.denary.comparison.minimumNumber
import io.github.gmulders.denary.comparison.nextDown
import io.github.gmulders.denary.comparison.nextUp
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.arbSpecial
import io.github.gmulders.denary.props.support.arbZero
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.cohortVariants
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.valueEq
import io.github.gmulders.denary.props.support.valueLe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.next
import kotlin.math.sign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Laws for comparison, min and max, and the next numbers up and down. */
class ComparisonPropertyTest {

    // One pair in four is the same value written in two ways, because
    // comparisons go wrong most easily on those, and on NaNs.
    private val base: Arb<Decimal128> = Arb.choose(
        8 to arbFinite(),
        1 to arbZero,
        1 to arbSpecial,
    )
    private val arbPair: Arb<Pair<Decimal128, Decimal128>> = arbitrary { rs ->
        val x = base.next(rs)
        val y = if (rs.random.nextInt(4) == 0) {
            val variants = cohortVariants(x)
            variants[rs.random.nextInt(variants.size)]
        } else {
            base.next(rs)
        }
        x to y
    }

    @Test
    fun compareToLaws() = checkProp(arbPair, base) { (x, y), z ->
        assertEquals(-y.compareTo(x).sign, x.compareTo(y).sign, "compareTo not antisymmetric: $x, $y")
        if (x <= y && y <= z) {
            assertTrue(x <= z, "compareTo not transitive: $x <= $y <= $z")
        }
        assertEquals(x.compareTo(y) == 0, x == y, "equals inconsistent with compareTo: $x, $y")
        if (x == y) {
            assertEquals(x.hashCode(), y.hashCode(), "equal values hash apart: $x, $y")
        }
    }

    @Test
    fun compareTotalLaws() = checkProp(arbPair, base) { (x, y), z ->
        assertEquals(-compareTotal(y, x).sign, compareTotal(x, y).sign, "compareTotal not antisymmetric: $x, $y")
        if (compareTotal(x, y) <= 0 && compareTotal(y, z) <= 0) {
            assertTrue(compareTotal(x, z) <= 0, "compareTotal not transitive: $x, $y, $z")
        }
        if (!x.isNaN && !y.isNaN && x.compareTo(y) != 0) {
            assertEquals(
                x.compareTo(y).sign, compareTotal(x, y).sign,
                "compareTotal disagrees with compareTo for distinct values: $x, $y",
            )
        }
        assertEquals(
            compareTotal(x.abs(), y.abs()), compareTotalMag(x, y),
            "compareTotalMag inconsistent: $x, $y",
        )
        assertTrue(compareTotal(Decimal128.NEGATIVE_ZERO, Decimal128.ZERO) < 0, "-0 does not sort below +0")
    }

    @Test
    fun ieeeEqualsLaws() = checkProp(arbPair) { (x, y) ->
        assertEquals(!x.isNaN, x.ieeeEquals(x), "ieeeEquals($x, itself)")
        if (!x.isNaN && !y.isNaN) {
            assertEquals(x.compareTo(y) == 0, x.ieeeEquals(y), "ieeeEquals disagrees with compareTo: $x, $y")
        }
    }

    @Test
    fun minMaxLaws() = checkProp(arbPair, arbRoundingMode) { (x, y), mode ->
        val lo = minimum(x, y, context(mode), null)
        val hi = maximum(x, y, context(mode), null)
        if (lo.isNaN || hi.isNaN) return@checkProp
        assertTrue(valueLe(lo, hi), "minimum($x, $y) [$mode] = $lo above maximum = $hi")
        assertTrue(
            compareTotal(lo, x) == 0 || compareTotal(lo, y) == 0,
            "minimum($x, $y) [$mode] = $lo is neither operand",
        )
        assertTrue(
            compareTotal(hi, x) == 0 || compareTotal(hi, y) == 0,
            "maximum($x, $y) [$mode] = $hi is neither operand",
        )
        assertTrue(valueEq(lo, minimum(y, x, context(mode), null)), "minimum($x, $y) [$mode] not symmetric")
        val mirrored = minimum(x.negate(), y.negate(), context(mode), null).negate()
        assertTrue(valueEq(hi, mirrored), "maximum($x, $y) [$mode] = $hi but mirrored minimum = $mirrored")
    }

    @Test
    fun magnitudeFamilyLaws() = checkProp(arbPair, arbRoundingMode) { (x, y), mode ->
        val m = minimumMagnitude(x, y, context(mode), null)
        if (m.isNaN || x.isNaN || y.isNaN) return@checkProp
        assertTrue(
            valueLe(m.abs(), x.abs()) && valueLe(m.abs(), y.abs()),
            "minimumMagnitude($x, $y) [$mode] = $m",
        )
    }

    @Test
    fun numberFamilyLaws() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        assertTrue(
            valueEq(maximumNumber(Decimal128.NaN, x, context(mode), null), x),
            "maximumNumber(qNaN, $x) [$mode] lost the number",
        )
        assertTrue(
            valueEq(minimumNumber(x, Decimal128.NaN, context(mode), null), x),
            "minimumNumber($x, qNaN) [$mode] lost the number",
        )
        val s = Decimal128Status()
        val r = maximumNumber(Decimal128.SIGNALING_NAN, x, context(mode), s)
        assertTrue(valueEq(r, x), "maximumNumber(sNaN, $x) [$mode] = $r")
        assertTrue(s.isRaised(Signal.INVALID_OPERATION), "maximumNumber(sNaN, $x) [$mode]: INVALID missing")
        assertTrue(
            maximumNumber(Decimal128.NaN, Decimal128.NaN, context(mode), null).isNaN,
            "maximumNumber(NaN, NaN) [$mode] is not NaN",
        )
    }

    // nextDown(nextUp(x)) = x means that nothing lies between x and nextUp(x).
    @Test
    fun adjacencyLaws() = checkProp(Arb.choose(9 to arbFinite(), 1 to arbZero), arbFinite()) { x, y ->
        val up = nextUp(x)
        assertTrue(x.compareTo(up) < 0, "nextUp($x) = $up not above")
        assertTrue(valueEq(nextDown(up), x), "nextDown(nextUp($x)) = ${nextDown(up)}")
        val (lo, hi) = if (valueLe(x, y)) x to y else y to x
        assertTrue(valueLe(nextUp(lo), nextUp(hi)), "nextUp not monotone: $lo, $hi")
    }
}
