package io.github.gmulders.denary.trig

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class TrigReductionTest {

    private fun codyWaite(x: Decimal128): ReducedArg =
        codyWaiteReducePiOver2(x.toWorkingScale()) ?: fail("Cody-Waite gave up on $x")

    private fun randomArgument(random: Random, adjustedExp: Int): Decimal128 {
        val digits = buildString {
            append(random.nextInt(1, 10))
            repeat(Decimal128.PRECISION - 1) { append(random.nextInt(10)) }
        }
        return Decimal128.parse("${digits}E${adjustedExp - (Decimal128.PRECISION - 1)}")
    }

    // The angle n * π/2 + r that a reduction stands for, between 0 and 2π.
    private fun ReducedArg.angle(): UInt256 {
        val quarterTurns = multiplyUInt256BySmall(PI_HALF_SCALED, quadrant.toULong())
        return when {
            !rNeg -> quarterTurns + rScaled
            quarterTurns >= rScaled -> quarterTurns - rScaled
            else -> PI_SCALED + PI_SCALED - rScaled
        }
    }

    // Cody-Waite takes n = round(x * 2/π) times π/2 off x. For a small n the
    // digits of π/2 past the 76th do not reach the rest, so we can say what it
    // has to be.
    @Test
    fun codyWaiteTakesOffTheNearestMultipleOfHalfPi() {
        val cases = listOf(
            "0.7" to 0, "0.9" to 1, "1.5" to 1, "2.3" to 1, "2.4" to 2, "3" to 2,
            "4" to 3, "5" to 3, "5.6" to 4, "7" to 4, "10" to 6,
        )
        for ((x, n) in cases) {
            val xScaled = multiplyUInt256ByPow10(Decimal128.parse(x).toWorkingScale(), EXTENDED_SCALE - WORKING_SCALE)
            val multiple = multiplyUInt256BySmall(PI_HALF_SCALED, n.toULong())
            val negative = xScaled < multiple
            val rest = if (negative) multiple - xScaled else xScaled - multiple

            val reduced = codyWaite(Decimal128.parse(x))
            assertEquals(n % 4, reduced.quadrant, "quadrant for $x")
            assertEquals(negative, reduced.rNeg, "sign of the rest for $x")
            assertEquals(rest, reduced.rScaled, "rest for $x")
        }
    }

    // The polynomials for sin and cos were fitted for a rest up to π/4. n
    // comes from a 2/π of 40 digits, so next to 1E37 the rest can pass π/4 by
    // a little, but by less than 0.001.
    @Test
    fun codyWaiteRestStaysWithinAQuarterOfPi() {
        val random = Random(1)
        val limit = PI_OVER_4_SCALED + pow10UInt256(EXTENDED_SCALE - 3)
        for (adjustedExp in -1..CODY_WAITE_TOP_ADJUSTED_EXP) {
            repeat(200) {
                val x = randomArgument(random, adjustedExp)
                val reduced = codyWaiteReducePiOver2(x.toWorkingScale()) ?: return@repeat
                assertTrue(reduced.rScaled <= limit, "the rest for $x is ${reduced.rScaled}E-76")
            }
        }
    }

    // Payne-Hanek never multiplies π/2 by n, so it is a check on Cody-Waite
    // for an x of any size. Both are good to a few units in the 76th digit.
    // Next to π/4 the two may take a different n, so we compare the angles and
    // not the rests.
    @Test
    fun codyWaiteAgreesWithPayneHanek() {
        val random = Random(2)
        val tolerance = UInt256(0uL, 0uL, 0uL, 8uL)
        for (adjustedExp in -1..CODY_WAITE_TOP_ADJUSTED_EXP) {
            repeat(200) {
                val x = randomArgument(random, adjustedExp)
                val codyWaite = codyWaiteReducePiOver2(x.toWorkingScale()) ?: return@repeat
                val payneHanek = payneHanekReducePiOver2(x.internalCoefficient, x.exponent)
                val a = codyWaite.angle()
                val b = payneHanek.angle()
                val apart = if (a > b) a - b else b - a
                val difference = if (apart > PI_SCALED) PI_SCALED + PI_SCALED - apart else apart
                assertTrue(difference <= tolerance, "the angles for $x are ${difference}E-76 apart")
            }
        }
    }
}
