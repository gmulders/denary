package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.exp.*
import io.github.gmulders.denary.internal.TrueValue.JUST_ABOVE
import io.github.gmulders.denary.log.*
import kotlin.math.abs

// pow hands every whole exponent that fits in an Int to integerPower, just
// like pown. Repeated squaring takes about log2(n) multiplies however big n
// is, and ln and exp would lose digits for a base near 1, like
// pow(1 + 1E-25, 1000).
private val POWER_INTEGER_EXPONENT_RANGE = Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()

/**
 * Compute [x]^[y] for [pow] and [powr].
 *
 * An exact result gets the preferred exponent, y times the exponent of x,
 * rounded down, so pow(0.25, 0.5) is 0.5 and pow(2.000, 3) is 8.000000000.
 */
private fun powerCore(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    // 1^y is 1, with exponent floor(y * 0) = 0. Other ways to write 1, like
    // 1.00, get another exponent, like 1.00^2 = 1.0000, so those go on to
    // powerPositive.
    val isCanonicalOne = !x.isNegative && x.isFinite &&
        x.internalCoefficient == UInt128.ONE && x.exponent == 0
    if (isCanonicalOne) return Decimal128.ONE

    if (x.isInfinite) return powerInfBase(x, y)
    if (y.isInfinite) return powerInfExp(x, y)
    if (x.isZero) return powerZeroBase(x, y, status)

    val intExp = asExactInteger(y)

    val result = if (x.isNegative) {
        when (integerParity(y)) {
            // With an odd exponent the result is negative, so we round |x|^y
            // in the opposite direction and negate it.
            Parity.ODD -> {
                powerPositive(x.abs(), y, intExp, mode.flipped(), status).negate()
            }
            Parity.EVEN -> powerPositive(x.abs(), y, intExp, mode, status)
            null -> {
                raise(status, Signal.INVALID_OPERATION)
                return Decimal128.NaN
            }
        }
    } else {
        powerPositive(x, y, intExp, mode, status)
    }
    raiseRoundedAbovePreferred(result, floorTimesExponent(y, x.exponent), status)
    return result
}

/**
 * Compute [x]^[y].
 *
 * Special cases:
 * - `pow(x, ±0)` -> 1, even for a quiet NaN x
 * - `pow(+1, y)` -> 1, even for a quiet NaN y
 * - `pow(-1, ±Inf)` -> 1
 * - `pow(-Inf, y)` -> +Inf for y > 0 and +0 for y < 0, or -Inf and -0 when y
 *   is an odd integer
 * - `pow(x < 0, y)` -> qNaN for a finite x and a y that isn't an integer
 */
@Ieee754("9.2")
fun pow(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> powImpl(x, y, ctx.roundingMode, signals) }

internal fun powImpl(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isSignalingNaN || y.isSignalingNaN) {
        raise(status, Signal.INVALID_OPERATION)
        return if (x.isSignalingNaN) x.quietNaN() else y.quietNaN()
    }

    // pow(x, ±0) is 1 even when x is NaN, and pow(+1, y) is 1 even when y is
    // NaN, so we check these two before the NaNs.
    if (y.isZero) return Decimal128.ONE
    if (x.isFinite && !x.isNegative && x.compareTo(Decimal128.ONE) == 0) {
        // A 1 like 1.00 gets the preferred exponent, y times the exponent of
        // x, rounded down, so 1.00^2 is 1.0000. A NaN or infinite y has no such
        // exponent, so that gives 1.
        if (!y.isFinite) return Decimal128.ONE
        val preferredExp = floorTimesExponent(y, x.exponent)
        val result = closestCohortMember(Decimal128.ONE, preferredExp)
        raiseRoundedAbovePreferred(result, preferredExp, status)
        return result
    }

    if (x.isNaN || y.isNaN) return propagateNaN(x, y, status)

    return powerCore(x, y, mode, status)
}

/** Compute [x]^[y] for a positive [x]. */
private fun powerPositive(
    x: Decimal128,
    y: Decimal128,
    intExp: Long?,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {

    // A power of ten to a whole power is a power of ten again, so it is
    // exact. We only need to compute the exponent.
    if (intExp != null && x.isPowerOf10()) {
        return powerOfTenExact(
            valueExp = exponentTimesPower(x.adjustedExponent, intExp),
            idealExp = exponentTimesPower(x.exponent, intExp),
            sign = false, mode = mode, status = status,
        )
    }

    if (intExp != null && intExp in POWER_INTEGER_EXPONENT_RANGE) {
        return integerPower(x, intExp, mode, status)
    }

    if (x == Decimal128.ONE) return closestCohortMember(Decimal128.ONE, floorTimesExponent(y, x.exponent))

    exactPower(x, y, mode, status)?.let { return it }

    // Below we compute x^y as exp(y * ln(x)), with 76 digits. For an x very
    // close to 1 the result can lie closer to a rounding boundary than those
    // 76 digits can show. So for such an x we write x = 1 + u and add up the
    // binomial series exactly, as compound does.
    if (x.adjustedExponent == 0 || x.adjustedExponent == -1) {
        // x lies between 0.1 and 10, so this subtraction is exact.
        val u = subtractImpl(x, Decimal128.ONE, mode, null)
        // |u * y| is below 10^(uyAdj + 1).
        val uyAdj = u.adjustedExponent + y.adjustedExponent + 1
        if (u.adjustedExponent <= -(Decimal128.PRECISION / 2 + 1)) {
            when {
                // |u * y| < 10^-35, so the result rounds to 1 or to its
                // neighbour, as in compound.
                uyAdj <= -(Decimal128.PRECISION + 2) -> {
                    raiseInexact(status)
                    return roundedOne(u.isNegative xor y.isNegative, mode)
                }
                uyAdj <= -(Decimal128.PRECISION / 2 + 1) -> return binomialSeries(u, y, mode, status)
            }
        }
    }

    // Everything else we compute as x^y = exp(y * ln(x)).
    val (lnValue, lnNeg, lnScale) = lnScaled(x)
    val yCoeff = y.internalCoefficient
    val yExp = y.exponent
    val productNeg = lnNeg xor y.isNegative

    // A very small y * ln(x) has the same problem, for any x. There we add up
    // the series of exp.
    //
    // |y * ln(x)| is below 10^(productAdj + 1).
    val productAdj = y.adjustedExponent + lnValue.decimalDigits() - lnScale
    when {
        // |y * ln(x)| < 10^-35, so the result rounds to 1 or to its
        // neighbour.
        productAdj <= -(Decimal128.PRECISION + 2) -> {
            raiseInexact(status)
            return roundedOne(productNeg, mode)
        }
        productAdj <= -(Decimal128.PRECISION / 2 + 1) -> {
            // ln(x) is good to 62 digits. The product is as good.
            val product = BigNat.multiply(BigNat.of(yCoeff.toUInt256()), BigNat.of(lnValue))
            val error = BigNat.divideByPow10(product, LN_GOOD_DIGITS)
            exponentialSeries(product, error, lnScale - yExp, productNeg, mode, status)?.let { return it }
        }
    }

    // The digits of y times the digits of ln(x) can need more than the 256
    // bits that exp takes, so we keep the first 75 or 76 digits of the
    // product. We cut after the multiplication and never before it, because
    // y would multiply what we cut off as well.
    //
    // The product has productDigits digits, or one fewer.
    val productDigits = yCoeff.decimalDigits() + lnValue.decimalDigits()
    val fullScale = lnScale - yExp
    // |y * ln(x)| is 1E5 or more, so exp overflows or underflows.
    if (productDigits - 1 > fullScale + 5) return expOverflowOrUnderflow(productNeg, mode, status)
    val cut = maxOf(0, productDigits - EXTENDED_SCALE)
    val productScaled = mulDivPow10(yCoeff.toUInt256(), lnValue, cut)
    val productScale = fullScale - cut

    // When y is a fraction p/q, the value can lie closer to a rounding
    // boundary than the error from ln(x), e.g. pow(x, 0.5) for an x just below
    // a square.
    val fraction = lowestTermsFraction(y)?.takeIf { (p, q) -> abs(p) <= Int.MAX_VALUE && q <= Int.MAX_VALUE }
    if (fraction != null) {
        val unrounded = expUnrounded(productScaled, productNeg, productScale)
        if (unrounded != null) {
            val (coeff, exp) = unrounded
            val settled = settleNextToBoundary(x, fraction.first, fraction.second, coeff, exp, mode)
            if (settled != null) return roundToDecimal128From256(false, settled, exp, mode, status)
            return roundToDecimal128From256(false, coeff, exp, mode, status, trueValue = JUST_ABOVE)
        }
    }

    return expCore(productScaled, productNeg, mode, status, productScale)
}

/**
 * Return exp(z) from its series, 1 + z + z^2/2 + z^3/6 + ..., or null when
 * we don't know z well enough to round the result. |z| has to be below
 * 10^-17.
 */
private fun exponentialSeries(
    coeff: LongArray,
    error: LongArray,
    scale: Int,
    negative: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128? {
    // We add the terms the way binomialSeries does, see there. The one
    // difference is that we don't know z exactly. exp(z) is off by about as
    // much as z is, so we add twice the error of z to the margin.
    var plus = BigNat.ONE
    var minus = BigNat.ZERO
    var term = BigNat.ONE
    var unknown = BigNat.add(error, error)
    var k = 0
    while (true) {
        k++
        term = BigNat.multiply(term, coeff)
        val kTimes = BigNat.of(UInt256(0uL, 0uL, 0uL, k.toULong()))
        plus = BigNat.timesPow10(BigNat.multiply(plus, kTimes), scale)
        minus = BigNat.timesPow10(BigNat.multiply(minus, kTimes), scale)
        if (k > 1) unknown = BigNat.timesPow10(BigNat.multiply(unknown, kTimes), scale)

        val sum = BigNat.subtract(plus, minus)
        val margin = BigNat.add(BigNat.add(term, term), unknown)
        val lowEnd = divideByFactorial(BigNat.subtract(sum, margin), k)
        val highEnd = BigNat.add(divideByFactorial(BigNat.add(sum, margin), k), BigNat.ONE)
        val low = roundToDecimal128FromBigNat(false, lowEnd, -scale * k, mode)
        val high = roundToDecimal128FromBigNat(false, highEnd, -scale * k, mode)
        if (low == high) {
            raiseInexact(status)
            return low
        }
        // More terms don't help once they are smaller than what we don't
        // know about z.
        if (BigNat.compare(term, unknown) < 0) return null

        // For a negative z the odd powers are negative.
        if (negative && k % 2 == 1) minus = BigNat.add(minus, term)
        else plus = BigNat.add(plus, term)
    }
}

/**
 * Raise ROUNDED when [result] sits above [preferredExp]. An exact result only
 * sits there when it doesn't fit at [preferredExp], because it would need more
 * than 34 digits or because that exponent is below the smallest one. Either
 * way zeros were dropped.
 */
internal fun raiseRoundedAbovePreferred(
    result: Decimal128,
    preferredExp: Long,
    status: Decimal128Status?,
) {
    if (result.isFinite && !result.isZero && result.exponent > preferredExp) raise(status, Signal.ROUNDED)
}

/**
 * Compute floor([y] * [q]), the preferred exponent of x^y when [q] is the
 * exponent of x.
 *
 * It can land far outside the exponent range, and then only its sign
 * matters, so we clamp it to the Int range.
 */
internal fun floorTimesExponent(y: Decimal128, q: Int): Long {
    if (q == 0 || y.isZero) return 0L
    val negative = y.isNegative != (q < 0)
    val clamped = if (negative) Int.MIN_VALUE.toLong() else Int.MAX_VALUE.toLong()
    // The coefficient is under 10^34 and |q| under 10^4, so this stays below
    // 10^38 and fits a UInt128.
    val magnitude = y.internalCoefficient * UInt128.of(kotlin.math.abs(q).toULong())
    val e = y.exponent
    val whole: UInt128
    val fractional: Boolean
    when {
        e >= 0 -> {
            if (magnitude.decimalDigits() + e > 18) return clamped
            whole = magnitude.multiplyByPow10Safe(e)
            fractional = false
        }
        // With more than 38 decimals, y * q is below 1.
        -e > UInt128.MAX_DIGITS -> {
            whole = UInt128.ZERO
            fractional = true
        }
        else -> {
            val (quotient, remainder) = magnitude.divRem(UInt128.POWERS_OF_TEN[-e])
            whole = quotient
            fractional = !remainder.isZero
        }
    }
    if (whole.high != 0uL || whole.low > Int.MAX_VALUE.toULong()) return clamped
    val w = whole.low.toLong()
    return if (negative) -w - (if (fractional) 1L else 0L) else w
}

/**
 * Return [x]^[y] rounded, when it is a decimal of at most 35 digits, or null
 * when it isn't. [x] is positive.
 *
 * Write y = p/q in lowest terms. Then x^y is a finite decimal exactly when
 * x = s^q * 10^(fq) for a whole number s that doesn't end in 0, and, when p
 * is negative, s is also 1, a power of 2 or a power of 5. The value is then
 * s^p * 10^(fp). We don't bother with more than 35 digits, because every
 * rounding boundary has at most 35 digits, so a longer value never lies on
 * one and the exp path rounds it like any other value.
 */
private fun exactPower(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128? {
    val (p, q) = lowestTermsFraction(y) ?: return null
    var c = x.internalCoefficient
    var e = x.exponent.toLong()
    while (true) {
        c = c.divExact10() ?: break
        e++
    }
    if (e % q != 0L) return null
    val f = e / q
    val idealExp = floorTimesExponent(y, x.exponent)

    // x is a power of ten, so x^y = 10^(fp) is one digit however large p is.
    if (c == UInt128.ONE) {
        return powerOfTenExact(exponentTimesPower(f.toInt(), p), idealExp, sign = false, mode = mode, status = status)
    }

    // s is at least 2 and s^q = c has at most 34 digits, so q is at most 112.
    // The coefficient of the result is at least 2^|p|, so within 35 digits
    // |p| is at most 116. This also keeps the toInt calls below safe.
    if (q > 112L || p !in -116L..116L) return null
    val s = exactRoot(c, q.toInt()) ?: return null
    val n = abs(p).toInt()
    val coefficient: UInt128
    val exponent: Long
    if (p > 0) {
        coefficient = powerWithin35Digits(s, n) ?: return null
        exponent = f * p
    } else {
        val (numerator, tens) = reciprocalPowerWithin35Digits(UInt128.of(s), n) ?: return null
        coefficient = numerator
        exponent = f * p - tens
    }
    return roundExactPower(coefficient, exponent.toInt(), idealExp, mode, status)
}

/**
 * Return [x]^[n] rounded when its exact value has at most 35 digits, and null
 * when it doesn't. [x] is positive, [n] is not 0 or 1, and [resultNegative]
 * says that the caller negates the result.
 *
 * integerPowerWide gets a short exact power right too, but it works at 76
 * digits and then strips the zeros one by one, so this is many times faster.
 * For a negative n we also need it for the right answer, because
 * integerPowerWide computes x^|n| first, and that can be too long for its 76
 * digits while 1/x^|n| is short. 5^109 has 77 digits, but 1/5^109 =
 * 2^109 / 10^109 has only 33.
 */
private fun exactIntegerPower(
    x: Decimal128,
    n: Long,
    mode: RoundingMode,
    status: Decimal128Status?,
    resultNegative: Boolean,
): Decimal128? {
    // The coefficient of the result is at least 2^|n|, so within 35 digits |n|
    // is at most 116. This also keeps the toInt calls below safe.
    if (n !in -116L..116L) return null
    var c = x.internalCoefficient
    var e = x.exponent.toLong()
    while (true) {
        c = c.divExact10() ?: break
        e++
    }
    val coefficient: UInt128
    val exponent: Long
    if (n > 0) {
        // n is at least 2, and once c no longer fits in a ULong, c^2 already
        // has more than 35 digits.
        if (c.high != 0uL) return null
        coefficient = powerWithin35Digits(c.low, n.toInt()) ?: return null
        exponent = e * n
    } else {
        val (numerator, tens) = reciprocalPowerWithin35Digits(c, (-n).toInt()) ?: return null
        coefficient = numerator
        exponent = e * n - tens
    }
    // The caller negates the result, so we round in the opposite direction.
    val magnitudeMode = if (resultNegative) mode.flipped() else mode
    return roundExactPower(coefficient, exponent.toInt(), x.exponent.toLong() * n, magnitudeMode, status)
}

/**
 * Write 1/[s]^[n] as a whole number over a power of ten. Return the whole
 * number and the exponent of that power of ten, or null when there is no
 * such number of at most 35 digits. [s] doesn't end in 0.
 *
 * There is one only when s^n divides a power of ten, so when s is a power
 * of 2 or a power of 5. Then 1/2^a = 5^a / 10^a and 1/5^b = 2^b / 10^b.
 */
private fun reciprocalPowerWithin35Digits(s: UInt128, n: Int): Pair<UInt128, Int>? {
    var rest = s
    var twos = 0
    while (rest.low and 1uL == 0uL) {
        rest = rest.divRem(2uL).first
        twos++
    }
    var fives = 0
    while (true) {
        val (quotient, remainder) = rest.divRem(5uL)
        if (remainder != 0uL) break
        rest = quotient
        fives++
    }
    if (rest != UInt128.ONE) return null
    // s doesn't end in 0, so it is 2^twos or 5^fives and never a mix.
    val (base, k) = if (twos > 0) 5uL to twos else 2uL to fives
    val tens = k * n
    val numerator = powerWithin35Digits(base, tens) ?: return null
    return numerator to tens
}

/**
 * Write [y] as p/q in lowest terms, with p clamped to the Long range. Return
 * null when y is a whole number, or when it has more than 12 decimals,
 * because then x^y is never exact.
 */
private fun lowestTermsFraction(y: Decimal128): Pair<Long, Long>? {
    var numerator = y.internalCoefficient
    var decimals = -y.exponent
    while (decimals > 0) {
        numerator = numerator.divExact10() ?: break
        decimals--
    }
    if (decimals <= 0) return null
    // The numerator doesn't end in 0, so q is at least 2^decimals, and past
    // 12 decimals above 6176. Such a q only divides e = 0, and then x is 1,
    // which we handled before, or a whole number, which needs q <= 112.
    if (decimals > 12) return null
    var denominator = UInt128.POWERS_OF_TEN[decimals].low.toLong()
    while (denominator % 2L == 0L && (numerator.low and 1uL) == 0uL) {
        numerator = numerator.divRem(2uL).first
        denominator /= 2L
    }
    while (denominator % 5L == 0L) {
        val (quotient, remainder) = numerator.divRem(5uL)
        if (remainder != 0uL) break
        numerator = quotient
        denominator /= 5L
    }
    // A numerator past the Long range means |y| is above 9 million. A power
    // of ten then overflows or underflows whatever p is exactly, and for any
    // other x an exact result would have far more than 35 digits. So
    // Long.MAX_VALUE does just as well.
    val p = if (numerator.high != 0uL || numerator.low > Long.MAX_VALUE.toULong()) Long.MAX_VALUE
            else numerator.low.toLong()
    return (if (y.isNegative) -p else p) to denominator
}

/** Return the whole number s with s^[q] = [c], or null when there is none. */
private fun exactRoot(c: UInt128, q: Int): ULong? {
    val target = c.toUInt256()
    fun compareWithTarget(s: ULong): Int {
        var power = UInt256.ONE
        // We stop as soon as the power passes c, so it never gets beyond c * s
        // and always fits in 256 bits.
        repeat(q) {
            power = multiplyUInt256BySmall(power, s)
            if (power > target) return 1
        }
        return power.compareTo(target)
    }
    // We keep low^q <= c < high^q. First we double high until it passes the
    // root, then we halve the gap until high = low + 1, so that low is the
    // root rounded down.
    var low = 1uL
    var high = 2uL
    while (compareWithTarget(high) <= 0) high *= 2uL
    while (high - low > 1uL) {
        val mid = low + (high - low) / 2uL
        if (compareWithTarget(mid) <= 0) low = mid else high = mid
    }
    return if (compareWithTarget(low) == 0) low else null
}

/** Return [base]^[n] for an [n] of at least 1, or null when it has more than 35 digits. */
private fun powerWithin35Digits(base: ULong, n: Int): UInt128? {
    // We use repeated squaring, so base^112 takes eight multiplications
    // instead of 112.
    val limit = pow10UInt256(35)
    var power = UInt256(0uL, 0uL, 0uL, base)
    var mask = n.takeHighestOneBit() shr 1
    while (mask != 0) {
        // The square of a number of 64 bits or more has more than 35 digits,
        // so we only ever square a single word.
        if (power.w1 != 0uL) return null
        power = mul64Full(power.w0, power.w0).toUInt256()
        if (n and mask != 0) power = multiplyUInt256BySmall(power, base)
        if (power >= limit) return null
        mask = mask shr 1
    }
    return power.toUInt128()
}

/**
 * Round the exact value [coefficient] * 10^[exponent], where [coefficient]
 * doesn't end in 0. When the value needs no rounding, it gets the exponent
 * closest to [idealExp] that 34 digits allow.
 */
private fun roundExactPower(
    coefficient: UInt128,
    exponent: Int,
    idealExp: Long,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val lowest = maxOf(
        exponent.toLong() + coefficient.decimalDigits() - Decimal128.PRECISION,
        Decimal128.MIN_EXPONENT.toLong(),
    )
    // When lowest is above exponent, the value has 35 digits or a digit below
    // the smallest subnormal, so we must round it.
    val resultExp = if (lowest <= exponent) idealExp.coerceIn(lowest, exponent.toLong()).toInt() else exponent
    return roundToDecimal128(
        sign = false,
        coefficient = coefficient.multiplyByPow10Safe(exponent - resultExp),
        exponent = resultExp,
        mode = mode, status = status,
    )
}

/**
 * Multiply two longs, saturating to [Long.MAX_VALUE] or [Long.MIN_VALUE] on
 * overflow instead of wrapping.
 */
private fun boundedProduct(a: Long, b: Long): Long {
    if (a == 0L || b == 0L) return 0L
    val p = a * b
    if (p / b != a) return if ((a > 0L) == (b > 0L)) Long.MAX_VALUE else Long.MIN_VALUE
    return p
}

/** Compute [base]^[n] for a whole number [n]. */
private fun integerPower(
    base: Decimal128,
    n: Long,
    mode: RoundingMode,
    status: Decimal128Status?,
    resultNegative: Boolean = false,
): Decimal128 {
    if (n == 1L) return roundToDecimal128(base.sign, base.internalCoefficient, base.exponent,
        mode = mode, status = status)
    exactIntegerPower(base, n, mode, status, resultNegative)?.let { return it }
    return integerPowerWide(
        base.internalCoefficient.toUInt256(), base.exponent, n,
        idealExp = base.exponent.toLong() * n,
        mode = mode, status = status, resultNegative = resultNegative,
    )
}

/**
 * Compute ([baseCoeff] * 10^[baseExp])^[n] for a base of up to 76 digits.
 *
 * @param idealExp the preferred exponent of an exact result.
 * @param baseBelow `true` if the base is 1 more than [baseCoeff] * 10^[baseExp],
 *   which is then too long for 76 digits. The result is then never exact.
 */
internal fun integerPowerWide(
    baseCoeff: UInt256,
    baseExp: Int,
    n: Long,
    idealExp: Long,
    mode: RoundingMode,
    status: Decimal128Status?,
    resultNegative: Boolean = false,
    baseBelow: Boolean = false,
): Decimal128 {
    val isNeg = n < 0
    var exp = if (isNeg) -n else n

    val baseDigits = baseCoeff.decimalDigits()
    val pad = EXTENDED_SCALE - baseDigits
    require(pad >= 0) { "Integer power base has to fit 76 digits, got $baseDigits" }
    var bCoeff = multiplyUInt256ByPow10(baseCoeff, pad)
    var bExp = baseExp - pad

    // log10(base) lies between baseAdj and baseAdj + 1, so the exponent of
    // base^|n| lies between |n| * baseAdj and |n| * (baseAdj + 1). When that
    // clearly overflows or underflows, we skip the loop.
    val absN = if (isNeg) -n else n
    val baseAdj = baseDigits.toLong() + baseExp.toLong() - 1
    val estLow: Long
    val estHigh: Long
    if (baseAdj in -1L..0L && absN > 1000) {
        // For a base between 0.1 and 10 one of the guesses is 0, which never
        // reaches a limit, so we estimate with a Double log10 instead.
        val dropped = maxOf(baseDigits - 18, 0)
        val top = if (dropped > 0) baseCoeff.divPow10(dropped) else baseCoeff
        val log10Base = kotlin.math.log10(top.w0.toDouble()) + (baseExp + dropped).toDouble()
        val est = (log10Base * absN.toDouble()).toLong()
        estLow = est
        estHigh = est
    } else {
        estLow = boundedProduct(baseAdj, absN)
        estHigh = boundedProduct(baseAdj + 1L, absN)
    }

    if (estLow > Decimal128.MAX_EXPONENT + 100L) {
        return if (isNeg) raiseUnderflow(resultNegative, mode, status).abs()
               else raiseOverflow(resultNegative, mode, status).abs()
    }
    if (estHigh < Decimal128.MIN_EXPONENT.toLong() - 100L) {
        return if (isNeg) raiseOverflow(resultNegative, mode, status).abs()
               else raiseUnderflow(resultNegative, mode, status).abs()
    }

    // r is the running product, and starts at 1.
    var rCoeff = pow10UInt256(EXTENDED_SCALE - 1)
    var rExp = -(EXTENDED_SCALE - 1)
    var rIsOne = true

    // A product keeps its first 76 digits. When it drops a digit that is not
    // 0, the result is never exact either.
    var below = baseBelow

    // For each bit of |n|, from the lowest, we multiply r by the base when the
    // bit is 1, and then square the base.
    while (exp > 0) {
        if (exp and 1L == 1L) {
            // While r is still 1, we take the base as it is, and don't spend
            // a whole multiplication on 1 times the base.
            if (rIsOne) {
                rCoeff = bCoeff
                rExp = bExp
                rIsOne = false
            } else {
                val (nr, shift, cut) = mul256Trimmed(rCoeff, bCoeff)
                rCoeff = nr
                rExp += bExp + shift
                if (cut) below = true
            }
        }
        exp = exp shr 1
        if (exp == 0L) break
        val (nb, shift, cut) = mul256Trimmed(bCoeff, bCoeff)
        bCoeff = nb
        bExp = 2 * bExp + shift
        if (cut) below = true
    }

    val rDigits = rCoeff.decimalDigits()
    val adjExp = rDigits + rExp - 1

    val exactBase: LongArray
    val exactBaseExp: Int
    if (baseBelow) {
        exactBase = BigNat.add(BigNat.timesPow10(BigNat.of(baseCoeff), baseExp), BigNat.ONE)
        exactBaseExp = 0
    } else {
        exactBase = BigNat.of(baseCoeff)
        exactBaseExp = baseExp
    }

    // For negative n, we need 1/r. We do this at high precision to avoid
    // double-rounding (rounding r first, then rounding 1/r).
    if (isNeg) {
        // We only give up when 1/r lies below the smallest subnormal. Any
        // earlier would turn exact subnormals into 0, like
        // (10^1029)^-6 = 1E-6174.
        if (adjExp > -Decimal128.MIN_EXPONENT.toLong() + 1) {
            return raiseUnderflow(resultNegative, mode, status).abs()
        }
        if (adjExp < Decimal128.MIN_EXPONENT.toLong() - Decimal128.PRECISION) {
            return raiseOverflow(resultNegative, mode, status).abs()
        }
        // 1/r = 10^152 / r, at 76 digits.
        val (recipCoeff, recipRest) = divRem512by256(ONE_EXTENDED_SQ_HI, ONE_EXTENDED_SQ_LO, rCoeff)
        val recipExp = -2 * EXTENDED_SCALE - rExp

        // For an exact result like 2^-1 = 0.5 we strip trailing zeros, up to
        // idealExp.
        if (!below && recipRest.isZero) {
            var rc = recipCoeff; var re = recipExp
            while (rc.decimalDigits() > Decimal128.PRECISION || re < idealExp) {
                rc = rc.divExact10() ?: break
                re++
            }

            return roundToDecimal128From256(
                sign = resultNegative, coefficient = rc, exponent = re,
                mode = mode, status = status,
            ).abs()
        }

        // Otherwise the result has more digits than our 76, and it can lie
        // closer to a rounding boundary than our error. So next to a boundary
        // we compare with it exactly.
        val settled = settleNextToBoundary(exactBase, exactBaseExp, n, 1L, recipCoeff, recipExp, mode)
        if (settled != null) {
            return roundToDecimal128From256(resultNegative, settled, recipExp, mode, status).abs()
        }

        // Anywhere else it is enough to tell the rounding that the result is
        // not exact. We say just above, although the true value can lie just
        // below our digits too. That only makes a difference when the digits
        // sit exactly on a boundary, and those went to settleNextToBoundary.
        return roundToDecimal128From256(
            sign = resultNegative, coefficient = recipCoeff, exponent = recipExp,
            mode = mode, status = status, trueValue = JUST_ABOVE,
        ).abs()
    }

    if (adjExp > Decimal128.MAX_EXPONENT + Decimal128.PRECISION) {
        return raiseOverflow(resultNegative, mode, status).abs()
    }

    // For an exact result like 2^10 = 1024 we strip trailing zeros, up to
    // idealExp.
    if (!below) {
        while (rCoeff.decimalDigits() > Decimal128.PRECISION || rExp < idealExp) {
            rCoeff = rCoeff.divExact10() ?: break
            rExp++
        }

        return roundToDecimal128From256(
            sign = resultNegative, coefficient = rCoeff, exponent = rExp,
            mode = mode, status = status,
        ).abs()
    }

    val settled = settleNextToBoundary(exactBase, exactBaseExp, n, 1L, rCoeff, rExp, mode)
    if (settled != null) {
        return roundToDecimal128From256(resultNegative, settled, rExp, mode, status).abs()
    }

    return roundToDecimal128From256(
        sign = resultNegative, coefficient = rCoeff, exponent = rExp,
        mode = mode, status = status, trueValue = JUST_ABOVE,
    ).abs()
}

/**
 * Return x^y for an infinite [x]: ±Inf for y > 0 and ±0 for y < 0, negative
 * only for -Inf and an odd integer y.
 */
private fun powerInfBase(x: Decimal128, y: Decimal128): Decimal128 {
    val negative = x.isNegative && !y.isInfinite && integerParity(y) == Parity.ODD
    return if (y.isNegative) {
        if (negative) Decimal128.NEGATIVE_ZERO else Decimal128.ZERO
    } else {
        if (negative) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
    }
}

private fun powerInfExp(
    x: Decimal128,
    y: Decimal128,
): Decimal128 {
    val absX = x.abs()
    val cmpOne = absX.compareTo(Decimal128.ONE)
    return when {
        cmpOne == 0 -> Decimal128.ONE
        cmpOne > 0 -> if (y.isNegative) Decimal128.ZERO else Decimal128.POSITIVE_INFINITY
        else -> if (y.isNegative) Decimal128.POSITIVE_INFINITY else Decimal128.ZERO
    }
}

private fun powerZeroBase(
    x: Decimal128,
    y: Decimal128,
    status: Decimal128Status?,
): Decimal128 {
    // y is non-zero (y=0 handled earlier)
    val parity = integerParity(y)
    val negSign = x.isNegative && parity == Parity.ODD
    if (y.isNegative) {
        raise(status, Signal.DIVISION_BY_ZERO)
        return if (negSign) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
    }
    // The zero is exact, so it gets the preferred exponent: pown(0E-3, 2) is
    // 0E-6.
    val zero = if (negSign) Decimal128.NEGATIVE_ZERO else Decimal128.ZERO
    return zeroAtPreferredExponent(zero, floorTimesExponent(y, x.exponent), status)
}

private enum class Parity { ODD, EVEN }

private fun integerParity(v: Decimal128): Parity? {
    val coeff = v.internalCoefficient
    val exp = v.exponent

    return when {
        exp < 0 -> {
            var c = coeff
            repeat(-exp) {
                c = c.divExact10() ?: return null
            }
            if (c.low and 1uL == 0uL) Parity.EVEN else Parity.ODD
        }

        exp == 0 -> if (coeff.low and 1uL == 0uL) Parity.EVEN else Parity.ODD

        // Positive exponent means the value is coeff * 10^exp, which is
        // always even because 10 is even.
        else -> Parity.EVEN
    }
}

/**
 * Return 10^[valueExp] with an exponent as close to [idealExp] as 34 digits
 * allow, so pow(10, 3) is 1000 and pow(10, 200) gets all 34 digits.
 */
internal fun powerOfTenExact(
    valueExp: Long,
    idealExp: Long,
    sign: Boolean,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (valueExp > Decimal128.MAX_EXPONENT + Decimal128.PRECISION - 1) return raiseOverflow(sign, mode, status)
    if (valueExp < Decimal128.MIN_EXPONENT) return raiseUnderflow(sign, mode, status)
    val lowest = maxOf(valueExp - (Decimal128.PRECISION - 1), Decimal128.MIN_EXPONENT.toLong())
    val exp = idealExp.coerceIn(lowest, valueExp)
    val coefficient = UInt128.POWERS_OF_TEN[(valueExp - exp).toInt()]
    return roundToDecimal128(sign, coefficient, exp.toInt(), mode = mode, status = status)
}

private fun exponentTimesPower(k: Int, n: Long): Long =
    k.toLong() * n.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())

internal fun asExactInteger(v: Decimal128): Long? {
    if (!v.isFinite) return null
    var c = v.internalCoefficient
    val exp = v.exponent

    if (exp < 0) {
        for (i in 0 until -exp) {
            c = c.divExact10() ?: return null
        }
    } else if (exp > 0) {
        // A Long has at most 19 digits. We check this before we multiply,
        // because the multiplication wraps around past 2^128.
        if (c.decimalDigits() + exp > 19) return null
        c = c.multiplyByPow10Safe(exp)
    }

    if (c.high != 0uL) return null
    val lv = c.low.toLong()
    if (lv < 0) return null
    return if (v.isNegative) -lv else lv
}

/**
 * Compute [x]^[y], defined as e^([y] * ln([x])), so only for x >= 0.
 *
 * Special cases:
 * - `powr(x < 0, y)` -> qNaN
 * - `powr(±0, ±0)`, `powr(+Inf, ±0)` and `powr(1, ±Inf)` -> qNaN
 * - `powr(±0, y)` -> +Inf for y < 0 and +0 for y > 0
 */
@Ieee754("9.2")
fun powr(
    x: Decimal128,
    y: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> powrImpl(x, y, ctx.roundingMode, signals) }

private fun powrImpl(
    x: Decimal128,
    y: Decimal128,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isNaN || y.isNaN) return propagateNaN(x, y, status)

    if (x.isNegative && !x.isZero) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }

    if (y.isZero) {
        if (x.isZero || x.isInfinite) {
            raise(status, Signal.INVALID_OPERATION)
            return Decimal128.NaN
        }
        return Decimal128.ONE
    }

    if (y.isInfinite && x == Decimal128.ONE) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }

    // We turn -0 into +0, because e^(y * ln(x)) is never negative.
    return powerCore(x.abs(), y, mode, status)
}

/**
 * Compute [x]^[n].
 *
 * Special cases:
 * - `pown(x, 0)` -> 1, even for a quiet NaN x
 * - `pown(±0, n < 0)` -> ±Inf, negative only for -0 and an odd n
 */
@Ieee754("9.2")
fun pown(
    x: Decimal128,
    n: Int,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> pownImpl(x, n, ctx.roundingMode, signals) }

internal fun pownImpl(
    x: Decimal128,
    n: Int,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    if (x.isSignalingNaN) {
        raise(status, Signal.INVALID_OPERATION)
        return x.quietNaN()
    }

    if (n == 0) return Decimal128.ONE

    if (x.isNaN) return propagateNaN(x, x, status)
    if (x.isInfinite) return powerInfBase(x, Decimal128.fromInt(n))
    if (x.isZero) return powerZeroBase(x, Decimal128.fromInt(n), status)

    val preferredExp = x.exponent.toLong() * n
    val resultNeg = x.isNegative && n % 2 != 0

    val result = if (x.isPowerOf10()) {
        powerOfTenExact(
            valueExp = x.adjustedExponent.toLong() * n,
            idealExp = preferredExp,
            sign = resultNeg, mode = mode, status = status,
        )
    } else {
        val absResult = integerPower(x.abs(), n.toLong(), mode, status, resultNeg)
        if (resultNeg) absResult.negate() else absResult
    }
    raiseRoundedAbovePreferred(result, preferredExp, status)
    return result
}
