package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.divide
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.power.compound
import io.github.gmulders.denary.power.pow
import io.github.gmulders.denary.power.pown
import io.github.gmulders.denary.power.powr
import io.github.gmulders.denary.power.sqrt
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbRoundingMode
import io.github.gmulders.denary.props.support.arbZero
import io.github.gmulders.denary.props.support.assertSmallRelativeTo
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.context
import io.github.gmulders.denary.props.support.javaMode
import io.github.gmulders.denary.props.support.maxMagnitude
import io.github.gmulders.denary.props.support.repEq
import io.github.gmulders.denary.props.support.valueEq
import io.github.gmulders.denary.props.support.valueLe
import io.github.gmulders.denary.quantize.scaleB
import io.github.gmulders.denary.props.support.stepped
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.map
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Laws for pown, pow, powr and compound. */
class PowerPropertyTest {

    private val arbPositive: Arb<Decimal128> = arbFinite().map { it.abs() }

    // Finite values above -1, the compound domain.
    private val arbAboveMinusOne: Arb<Decimal128> =
        arbFinite().map { if (it.isNegative && it.adjustedExponent >= 0) it.abs() else it }

    @Test
    fun pownSmallExponents() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val sZero = Decimal128Status()
        assertTrue(repEq(pown(x, 0, context(mode), sZero), Decimal128.ONE), "pown($x, 0) [$mode] is not 1E0")
        assertTrue(sZero.raised().isEmpty(), "pown($x, 0) [$mode]: spurious ${sZero.raised()}")

        assertTrue(repEq(pown(x, 1, context(mode), null), x), "pown($x, 1) [$mode] changed the operand")

        val s1 = Decimal128Status()
        val viaPown = pown(x, -1, context(mode), s1)
        val s2 = Decimal128Status()
        val viaDivide = divide(Decimal128.ONE, x, context(mode), s2)
        assertTrue(repEq(viaPown, viaDivide), "pown($x, -1) [$mode] = $viaPown but 1/x = $viaDivide")
        assertEquals(s1.raised(), s2.raised(), "pown($x, -1) [$mode]: signals differ from divide")
    }

    @Test
    fun pownTwoIsMultiply() = checkProp(arbFinite(), arbRoundingMode) { x, mode ->
        val viaPown = pown(x, 2, context(mode), null)
        val viaMultiply = multiply(x, x, context(mode), null)
        assertTrue(valueEq(viaPown, viaMultiply), "pown($x, 2) [$mode] = $viaPown but x*x = $viaMultiply")
    }

    @Test
    fun powerAtAHalfAgreesWithSqrt() = checkProp(arbPositive, arbRoundingMode) { x, mode ->
        if (x.isZero) return@checkProp
        val viaPower = pow(x, Decimal128.parse("0.5"), context(mode), null)
        val viaSqrt = sqrt(x, context(mode), null)
        if (viaPower.isFinite && viaSqrt.isFinite && !viaSqrt.isZero) {
            assertTrue(valueEq(viaPower, viaSqrt), "pow($x, 0.5) [$mode] = $viaPower but sqrt = $viaSqrt")
        }
    }

    // pow hands a whole exponent to the same repeated squaring as pown, so the
    // two must agree exactly.
    @Test
    fun entryPointsAgree() = checkProp(arbFinite(), Arb.int(-120..120), arbRoundingMode) { x, n, mode ->
        val pownStatus = Decimal128Status()
        val viaPown = pown(x, n, context(mode), pownStatus)
        val powStatus = Decimal128Status()
        val viaPow = pow(x, Decimal128.fromInt(n), context(mode), powStatus)
        assertTrue(repEq(viaPown, viaPow), "pown($x, $n) [$mode] = $viaPown but pow = $viaPow")
        assertEquals(pownStatus.raised(), powStatus.raised(), "pown($x, $n) [$mode]: signals differ from pow")
    }

    @Test
    fun powrAgreesWithPowerForPositiveBases() = checkProp(arbPositive, arbFinite(), arbRoundingMode) { x, y, mode ->
        if (x.isZero) return@checkProp
        val viaPowr = powr(x, y, context(mode), null)
        val viaPower = pow(x, y, context(mode), null)
        assertTrue(valueEq(viaPowr, viaPower), "powr($x, $y) [$mode] = $viaPowr but power = $viaPower")
    }

    // A base and an n for which the exact power has 35 digits or a few more
    // or fewer. pown has a short path for an exact power of at most 35 digits,
    // and this is where it starts and stops.
    private val arbPowerNear35Digits: Arb<Pair<Decimal128, Int>> = arbitrary { rs ->
        val r = rs.random
        val base: BigInteger
        val n: Int
        if (r.nextBoolean()) {
            // A positive n, up to a few past 116, the last n for which 2^n has
            // 35 digits. The base is within three of the largest whole number
            // whose power has at most 35 digits.
            n = r.nextInt(2, 121)
            val limit = BigInteger.TEN.pow(35)
            var largest = BigDecimal(Math.pow(10.0, 35.0 / n)).toBigInteger()
            while (largest.pow(n) >= limit) largest--
            while ((largest + BigInteger.ONE).pow(n) < limit) largest++
            base = (largest + BigInteger.valueOf(r.nextLong(-3, 4))).max(BigInteger.ONE)
        } else {
            // A negative n. 1/base^|n| is exact only when the base is a power
            // of 2 or of 5. 1/2^k is 5^k / 10^k, and 5^k has 35 digits up to
            // k = 50. 1/5^k is 2^k / 10^k, and 2^k has 35 digits up to k = 116.
            val two = r.nextBoolean()
            val power = r.nextInt(1, 5)
            base = BigInteger.valueOf(if (two) 2L else 5L).pow(power)
            n = -((if (two) 50 else 116) / power + r.nextInt(-1, 2))
        }
        val sign = if (r.nextBoolean()) "-" else ""
        Decimal128.parse("$sign${base}E${r.nextInt(-20, 21)}") to n
    }

    @Test
    fun pownIsTheExactPowerRoundedOnceNearThe35DigitLine() = checkProp(arbPowerNear35Digits, arbRoundingMode) { (x, n), mode ->
        val status = Decimal128Status()
        val actual = pown(x, n, context(mode), status)
        val to34Digits = MathContext(34, javaMode(mode))
        val power = BigDecimal(x.toString()).pow(kotlin.math.abs(n))
        val rounded = if (n > 0) power.round(to34Digits) else BigDecimal.ONE.divide(power, to34Digits)
        val exact = if (n > 0) rounded.compareTo(power) == 0 else rounded.multiply(power).compareTo(BigDecimal.ONE) == 0
        assertTrue(valueEq(Decimal128.parse(rounded.toString()), actual), "pown($x, $n) [$mode] = $actual, the exact power rounds to $rounded")
        assertEquals(!exact, status.isRaised(Signal.INEXACT), "pown($x, $n) [$mode]: INEXACT")
    }

    @Test
    fun pownSignRule() = checkProp(arbFinite(), Arb.int(-120..120), arbRoundingMode) { x, n, mode ->
        val r = pown(x, n, context(mode), null)
        if (r.isNaN || n == 0) return@checkProp
        val expected = if (n % 2 != 0) x.isNegative else false
        assertEquals(expected, r.isNegative, "pown($x, $n) [$mode] = $r: wrong sign")
    }

    @Test
    fun pownReciprocalPairs() = checkProp(arbFinite(), Arb.int(1..100), arbRoundingMode) { x, n, mode ->
        if (x.isZero) return@checkProp
        val s1 = Decimal128Status()
        val p = pown(x, n, context(mode), s1)
        val s2 = Decimal128Status()
        val q = pown(x, -n, context(mode), s2)
        if (s1.isRaised(Signal.OVERFLOW) || s2.isRaised(Signal.OVERFLOW)) {
            // The other one then lies below the normal range. It only raises
            // UNDERFLOW when it is also inexact, so an exact result, such as
            // a power of ten, raises none.
            val (other, otherStatus) = if (s1.isRaised(Signal.OVERFLOW)) q to s2 else p to s1
            assertTrue(
                otherStatus.isRaised(Signal.UNDERFLOW) || other.isSubnormal || other.isZero,
                "pown($x, ±$n) [$mode]: overflow paired with $other and ${otherStatus.raised()}",
            )
            return@checkProp
        }
        // An underflow doesn't mean the reciprocal overflows: 1E-6144 is below
        // the normal range, but 1E+6144 is a normal number.
        if (s1.isRaised(Signal.UNDERFLOW) || s2.isRaised(Signal.UNDERFLOW)) return@checkProp
        val product = multiply(p, q, context(mode), null)
        val diff = subtract(product, Decimal128.ONE, context(RoundingMode.HALF_EVEN), null)
        assertSmallRelativeTo(8, diff, Decimal128.ONE) {
            "pown($x, $n) * pown($x, -$n) [$mode] = $product"
        }
    }

    @Test
    fun pownAddsExponents() = checkProp(arbFinite(), Arb.int(-60..60), Arb.int(-60..60), arbRoundingMode) { x, m, n, mode ->
        if (x.isZero) return@checkProp
        val s = Decimal128Status()
        val lhs = pown(x, m + n, context(mode), s)
        val pm = pown(x, m, context(mode), s)
        val pn = pown(x, n, context(mode), s)
        val rhs = multiply(pm, pn, context(mode), s)
        if (s.isRaised(Signal.OVERFLOW) || s.isRaised(Signal.UNDERFLOW)) return@checkProp
        // The three powns and the multiply each round once.
        val diff = subtract(lhs, rhs, context(RoundingMode.HALF_EVEN), null)
        assertSmallRelativeTo(12, diff, maxMagnitude(lhs, rhs)) {
            "pown($x, ${m + n}) [$mode] = $lhs but pown*pown = $rhs"
        }
    }

    @Test
    fun pownMonotoneInTheExponent() = checkProp(arbPositive, Arb.int(-80..80), arbRoundingMode) { xRaw, n, mode ->
        if (xRaw.isZero) return@checkProp
        val x = xRaw
        if (valueEq(x, Decimal128.ONE)) return@checkProp
        val pN = pown(x, n, context(mode), null)
        val pN1 = pown(x, n + 1, context(mode), null)
        if (x.compareTo(Decimal128.ONE) > 0) {
            assertTrue(valueLe(pN, pN1), "pown($x, n) not monotone [$mode]: $pN > $pN1 at n=$n")
        } else {
            assertTrue(valueLe(pN1, pN), "pown($x, n) not antitone [$mode]: $pN1 > $pN at n=$n")
        }
    }

    @Test
    fun compoundSpecialExponents() = checkProp(arbAboveMinusOne, Arb.int(-50..50), arbRoundingMode) { x, n, mode ->
        val sZero = Decimal128Status()
        assertTrue(repEq(compound(x, 0, context(mode), sZero), Decimal128.ONE), "compound($x, 0) [$mode] is not 1E0")
        assertTrue(sZero.raised().isEmpty(), "compound($x, 0) [$mode]: spurious ${sZero.raised()}")

        val s1 = Decimal128Status()
        val viaCompound = compound(x, 1, context(mode), s1)
        val s2 = Decimal128Status()
        val viaAdd = add(Decimal128.ONE, x, context(mode), s2)
        assertTrue(repEq(viaCompound, viaAdd), "compound($x, 1) [$mode] = $viaCompound but 1+x = $viaAdd")
        assertEquals(s1.raised(), s2.raised(), "compound($x, 1) [$mode]: signals differ from add")
    }

    @Test
    fun compoundOfZeroIsOne() = checkProp(arbZero, Arb.int(-50..50), arbRoundingMode) { z, n, mode ->
        val s = Decimal128Status()
        val r = compound(z, n, context(mode), s)
        assertTrue(valueEq(r, Decimal128.ONE), "compound(${z}{q=${z.exponent}}, $n) [$mode] = $r, not 1")
        assertFalse(s.isRaised(Signal.INEXACT), "compound($z, $n) [$mode]: spurious INEXACT")
        // The 1 comes back at the preferred exponent min(0, Q(z)) * n, or as
        // close to it as 34 digits allow.
        val ideal = minOf(0, z.exponent).toLong() * n
        val paddedExp = ideal.coerceIn(-(Decimal128.PRECISION - 1).toLong(), 0L).toInt()
        assertEquals(paddedExp, r.exponent, "compound(${z}{q=${z.exponent}}, $n) [$mode] = $r, wrong quantum")
    }

    @Test
    fun compoundAgreesWithPownWhenTheBaseIsExact() =
        checkProp(arbAboveMinusOne, Arb.int(-50..50), arbRoundingMode) { x, n, mode ->
            val sAdd = Decimal128Status()
            val base = add(Decimal128.ONE, x, context(RoundingMode.HALF_EVEN), sAdd)
            if (sAdd.isRaised(Signal.INEXACT)) return@checkProp
            val s = Decimal128Status()
            val lhs = compound(x, n, context(mode), s)
            val rhs = pown(base, n, context(mode), s)
            if (s.isRaised(Signal.OVERFLOW) || s.isRaised(Signal.UNDERFLOW)) return@checkProp
            val diff = subtract(lhs, rhs, context(RoundingMode.HALF_EVEN), null)
            assertSmallRelativeTo(6, diff, maxMagnitude(lhs, rhs)) {
                "compound($x, $n) [$mode] = $lhs but pown(1+x, $n) = $rhs"
            }
        }

    // A whole number n with 1 to 10 digits and either sign, and two values of
    // x within four steps of a line where compound switches path. It switches
    // on the size of n * x, at 10^-35 and at 10^-17, so where the line lies in
    // x depends on the number of digits of n.
    private val arbCompoundNearSwitch: Arb<Triple<Int, Decimal128, Decimal128>> = arbitrary { rs ->
        val r = rs.random
        val digits = r.nextInt(1, 11)
        var smallest = 1L
        repeat(digits - 1) { smallest *= 10 }
        val largest = minOf(smallest * 10 - 1, Int.MAX_VALUE.toLong())
        val magnitude = r.nextLong(smallest, largest + 1).toInt()
        val n = if (r.nextBoolean()) magnitude else -magnitude
        val lineExp = (if (r.nextBoolean()) -35 else -17) - digits
        val line = Decimal128.parse("1E$lineExp").let { if (r.nextBoolean()) it.negate() else it }
        Triple(n, stepped(line, r.nextInt(-4, 5)), stepped(line, r.nextInt(-4, 5)))
    }

    @Test
    fun compoundMonotoneAcrossItsSwitchPoints() =
        checkProp(arbCompoundNearSwitch, arbRoundingMode) { (n, x1, x2), mode ->
            val (lo, hi) = if (valueLe(x1, x2)) x1 to x2 else x2 to x1
            val rLo = compound(lo, n, context(mode), null)
            val rHi = compound(hi, n, context(mode), null)
            val ordered = if (n > 0) valueLe(rLo, rHi) else valueLe(rHi, rLo)
            assertTrue(ordered, "compound(x, $n) [$mode] not monotone: compound($lo) = $rLo, compound($hi) = $rHi")
        }

    // (1 + x)^n is above 1 exactly when x and n have the same sign. Rounding
    // can bring it to 1, but not past it, and not onto it when the mode
    // rounds away from 1.
    @Test
    fun compoundStaysOnItsSideOfOne() =
        checkProp(arbCompoundNearSwitch, arbRoundingMode) { (n, x, _), mode ->
            val r = compound(x, n, context(mode), null)
            val cmp = r.compareTo(Decimal128.ONE)
            val rightSide = if (x.isNegative == (n < 0)) {
                if (mode == RoundingMode.TOWARD_POSITIVE) cmp > 0 else cmp >= 0
            } else {
                if (mode == RoundingMode.TOWARD_NEGATIVE || mode == RoundingMode.TOWARD_ZERO) cmp < 0 else cmp <= 0
            }
            assertTrue(rightSide, "compound($x, $n) [$mode] = $r, on the wrong side of 1")
        }

    @Test
    fun pownOfPowersOfTenIsExact() = checkProp(Arb.int(-60..60), Arb.int(-100..100), arbRoundingMode) { k, n, mode ->
        val resultExp = k.toLong() * n
        if (resultExp !in Decimal128.MIN_EXPONENT.toLong()..Decimal128.EMAX.toLong()) return@checkProp
        val base = Decimal128.of(false, k, 0uL, 1uL)
        val s = Decimal128Status()
        val r = pown(base, n, context(mode), s)
        assertFalse(s.isRaised(Signal.INEXACT), "pown(1E$k, $n) [$mode]: spurious INEXACT")
        val sScale = Decimal128Status()
        val expected = scaleB(Decimal128.ONE, resultExp.toInt(), context(RoundingMode.HALF_EVEN), sScale)
        assertTrue(valueEq(r, expected), "pown(1E$k, $n) [$mode] = $r, not 1E$resultExp")
        assertEquals(resultExp.toInt(), r.adjustedExponent, "pown(1E$k, $n) [$mode]: adjusted exponent of $r")
    }
}
