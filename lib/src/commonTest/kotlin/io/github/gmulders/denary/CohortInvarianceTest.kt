package io.github.gmulders.denary

import io.github.gmulders.denary.comparison.compareTotal
import io.github.gmulders.denary.exp.exp
import io.github.gmulders.denary.exp.expm1
import io.github.gmulders.denary.internal.padToFullPrecision
import io.github.gmulders.denary.log.ln
import io.github.gmulders.denary.log.log10
import io.github.gmulders.denary.log.log2
import io.github.gmulders.denary.log.logp1
import io.github.gmulders.denary.power.exp10
import io.github.gmulders.denary.power.exp2
import io.github.gmulders.denary.trig.acos
import io.github.gmulders.denary.trig.acosPi
import io.github.gmulders.denary.trig.acosh
import io.github.gmulders.denary.trig.asin
import io.github.gmulders.denary.trig.asinPi
import io.github.gmulders.denary.trig.asinh
import io.github.gmulders.denary.trig.atan
import io.github.gmulders.denary.trig.atan2
import io.github.gmulders.denary.trig.atan2Pi
import io.github.gmulders.denary.trig.atanPi
import io.github.gmulders.denary.trig.atanh
import io.github.gmulders.denary.trig.cos
import io.github.gmulders.denary.trig.cosPi
import io.github.gmulders.denary.trig.cosh
import io.github.gmulders.denary.trig.sin
import io.github.gmulders.denary.trig.sinPi
import io.github.gmulders.denary.trig.sinh
import io.github.gmulders.denary.trig.tan
import io.github.gmulders.denary.trig.tanPi
import io.github.gmulders.denary.trig.tanh
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Check that the functions that depend only on the value of their argument
 * give the same result, exponent included, and the same signals when the
 * argument is written out to 34 digits.
 *
 * pow, sqrt, hypot and a few others are left out, because there the exponent
 * of an exact result follows the exponent of x: pow(2.000, 3) is 8.000000000.
 */
class CohortInvarianceTest {

    private val ctx = Decimal128Context.DEFAULT

    private fun invariant(name: String, value: String, op: (Decimal128, Decimal128Status) -> Decimal128) {
        val canonical = Decimal128.parse(value)
        val padded = canonical.padToFullPrecision()
        assertTrue(canonical.exponent != padded.exponent,
            "$name: padToFullPrecision did not widen $value")

        val sc = Decimal128Status()
        val rc = op(canonical, sc)
        val sp = Decimal128Status()
        val rp = op(padded, sp)

        assertEquals(0, compareTotal(rc, rp),
            "$name($value): result differs by value or quantum, canonical=$rc padded=$rp")
        assertEquals(sc.raised(), sp.raised(),
            "$name($value): signals differ, canonical=${sc.raised()} padded=${sp.raised()}")
    }

    private fun unary(name: String, values: List<String>, op: (Decimal128, Decimal128Status) -> Decimal128) {
        for (v in values) invariant(name, v, op)
    }

    @Test fun expInvariant() = unary("exp", listOf("0.5", "1.5", "2", "0.007", "70")) { x, s -> exp(x, ctx, s) }
    @Test fun expm1Invariant() = unary("expm1", listOf("0.5", "1.5", "2", "0.007", "70")) { x, s -> expm1(x, ctx, s) }
    @Test fun exp2Invariant() = unary("exp2", listOf("0.5", "1.5", "2", "0.007", "70")) { x, s -> exp2(x, ctx, s) }
    @Test fun exp10Invariant() = unary("exp10", listOf("0.5", "1.5", "2", "0.007", "70")) { x, s -> exp10(x, ctx, s) }

    @Test fun lnInvariant() = unary("ln", listOf("0.5", "1.5", "2", "3", "0.007", "70")) { x, s -> ln(x, ctx, s) }
    @Test fun logp1Invariant() = unary("logp1", listOf("0.5", "1.5", "2", "0.007", "70")) { x, s -> logp1(x, ctx, s) }
    @Test fun log10Invariant() = unary("log10", listOf("0.5", "1.5", "2", "3", "0.007", "70")) { x, s -> log10(x, ctx, s) }
    @Test fun log2Invariant() = unary("log2", listOf("0.5", "1.5", "2", "3", "0.007", "70")) { x, s -> log2(x, ctx, s) }

    @Test fun sinInvariant() = unary("sin", listOf("0.5", "1.5", "2", "3", "0.007", "70")) { x, s -> sin(x, ctx, s) }
    @Test fun cosInvariant() = unary("cos", listOf("0.5", "1.5", "2", "3", "0.007", "70")) { x, s -> cos(x, ctx, s) }
    @Test fun tanInvariant() = unary("tan", listOf("0.5", "1.5", "2", "0.007", "70")) { x, s -> tan(x, ctx, s) }
    @Test fun atanInvariant() = unary("atan", listOf("0.5", "1.5", "2", "3", "0.007", "70")) { x, s -> atan(x, ctx, s) }
    @Test fun asinInvariant() = unary("asin", listOf("0.5", "0.25", "0.8", "0.007")) { x, s -> asin(x, ctx, s) }
    @Test fun acosInvariant() = unary("acos", listOf("0.5", "0.25", "0.8", "0.007")) { x, s -> acos(x, ctx, s) }

    @Test fun sinhInvariant() = unary("sinh", listOf("0.5", "1.5", "2", "0.007")) { x, s -> sinh(x, ctx, s) }
    @Test fun coshInvariant() = unary("cosh", listOf("0.5", "1.5", "2")) { x, s -> cosh(x, ctx, s) }
    @Test fun tanhInvariant() = unary("tanh", listOf("0.5", "1.5", "2", "0.007", "70")) { x, s -> tanh(x, ctx, s) }
    @Test fun asinhInvariant() = unary("asinh", listOf("0.5", "1.5", "2", "0.007", "70")) { x, s -> asinh(x, ctx, s) }
    @Test fun acoshInvariant() = unary("acosh", listOf("1.5", "2", "3", "70")) { x, s -> acosh(x, ctx, s) }
    @Test fun atanhInvariant() = unary("atanh", listOf("0.5", "0.25", "0.8", "0.007")) { x, s -> atanh(x, ctx, s) }

    @Test fun sinPiInvariant() = unary("sinPi", listOf("0.5", "1.5", "0.25", "0.007")) { x, s -> sinPi(x, ctx, s) }
    @Test fun cosPiInvariant() = unary("cosPi", listOf("0.5", "1.5", "0.25", "0.007")) { x, s -> cosPi(x, ctx, s) }
    @Test fun tanPiInvariant() = unary("tanPi", listOf("0.007", "0.3", "0.7")) { x, s -> tanPi(x, ctx, s) }
    @Test fun atanPiInvariant() = unary("atanPi", listOf("0.5", "1.5", "2", "3", "0.007", "70")) { x, s -> atanPi(x, ctx, s) }
    @Test fun asinPiInvariant() = unary("asinPi", listOf("0.5", "0.25", "0.8", "0.007")) { x, s -> asinPi(x, ctx, s) }
    @Test fun acosPiInvariant() = unary("acosPi", listOf("0.5", "0.25", "0.8", "0.007")) { x, s -> acosPi(x, ctx, s) }

    private fun binary(name: String, pairs: List<Pair<String, String>>,
                       op: (Decimal128, Decimal128, Decimal128Status) -> Decimal128) {
        for ((x, y) in pairs) {
            val ca = Decimal128.parse(x)
            val cb = Decimal128.parse(y)
            val sc = Decimal128Status()
            val rc = op(ca, cb, sc)
            val sp = Decimal128Status()
            val rp = op(ca.padToFullPrecision(), cb.padToFullPrecision(), sp)
            assertEquals(0, compareTotal(rc, rp), "$name($x, $y): result differs, $rc vs $rp")
            assertEquals(sc.raised(), sp.raised(),
                "$name($x, $y): signals differ, ${sc.raised()} vs ${sp.raised()}")
        }
    }

    @Test fun atan2Invariant() = binary("atan2",
        listOf("3" to "4", "0.5" to "1.5", "2" to "70", "0.007" to "9")) { y, x, s ->
        atan2(y, x, ctx, s)
    }

    @Test fun atan2PiInvariant() = binary("atan2Pi",
        listOf("3" to "4", "0.5" to "1.5", "2" to "70", "0.007" to "9")) { y, x, s ->
        atan2Pi(y, x, ctx, s)
    }
}
