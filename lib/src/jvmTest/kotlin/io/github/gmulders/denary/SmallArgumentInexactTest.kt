package io.github.gmulders.denary

import io.github.gmulders.denary.comparison.compareTotal
import io.github.gmulders.denary.exp.exp
import io.github.gmulders.denary.exp.expm1
import io.github.gmulders.denary.log.logp1
import io.github.gmulders.denary.trig.acos
import io.github.gmulders.denary.trig.asin
import io.github.gmulders.denary.trig.asinPi
import io.github.gmulders.denary.trig.asinh
import io.github.gmulders.denary.trig.atan
import io.github.gmulders.denary.trig.atanPi
import io.github.gmulders.denary.trig.atanh
import io.github.gmulders.denary.trig.cos
import io.github.gmulders.denary.trig.cosh
import io.github.gmulders.denary.trig.sin
import io.github.gmulders.denary.trig.sinh
import io.github.gmulders.denary.trig.tan
import io.github.gmulders.denary.trig.tanh
import kotlin.test.Test
import kotlin.test.fail

/**
 * Check, for small arguments, that INEXACT is raised exactly when rounding up
 * and rounding down give different results.
 *
 * If the series for a small x stops at a value that looks exact while the true
 * value is not, a directed mode leaves the result where it is although INEXACT
 * is raised. That happens for short numbers like 1.8E-14, where the random
 * samples of UniversalPropertyTest rarely land. So this tries every number of
 * up to three digits between 1E-30 and 1E-5, of both signs.
 */
class SmallArgumentInexactTest {

    private val ops: List<Pair<String, (Decimal128, Decimal128Context, Decimal128Status?) -> Decimal128>> = listOf(
        "atan" to ::atan,
        "asin" to ::asin,
        "asinh" to ::asinh,
        "atanPi" to ::atanPi,
        "asinPi" to ::asinPi,
        "atanh" to ::atanh,
        "sin" to ::sin,
        "tan" to ::tan,
        "sinh" to ::sinh,
        "cosh" to ::cosh,
        "tanh" to ::tanh,
        "cos" to ::cos,
        "acos" to ::acos,
        "exp" to ::exp,
        "expm1" to ::expm1,
        "logp1" to ::logp1,
    )

    @Test
    fun inexactExactlyWhenTheDirectedModesDiffer() {
        val failures = mutableListOf<String>()
        for ((name, f) in ops) {
            for (adjExp in -30..-6) {
                for (coeff in 1..999) {
                    val digits = coeff.toString()
                    val exp = adjExp - (digits.length - 1)
                    for (sign in listOf("", "-")) {
                        val x = Decimal128.parse("$sign${digits}E$exp")
                        val sUp = Decimal128Status()
                        val up = f(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), sUp)
                        val sDown = Decimal128Status()
                        val down = f(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), sDown)
                        val differ = compareTotal(up, down) != 0
                        val inexactUp = sUp.isRaised(Signal.INEXACT)
                        val inexactDown = sDown.isRaised(Signal.INEXACT)
                        if (differ != inexactUp || differ != inexactDown) {
                            failures += "$name($x): up = $up, down = $down, INEXACT up = $inexactUp, down = $inexactDown"
                        }
                    }
                }
            }
        }
        if (failures.isNotEmpty()) {
            fail("${failures.size} failures, the first ones:\n" + failures.take(10).joinToString("\n"))
        }
    }
}
