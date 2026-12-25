package io.github.gmulders.denary.power

import io.github.gmulders.denary.*
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.arithmetic.divideImpl
import io.github.gmulders.denary.comparison.nextDown
import io.github.gmulders.denary.comparison.nextUp
import io.github.gmulders.denary.exp.*
import io.github.gmulders.denary.log.*

/**
 * Compute [x]^(1/[n]).
 *
 * Special cases:
 * - `rootn(x, 0)` -> qNaN
 * - `rootn(x < 0, n)` -> qNaN for an even n
 * - `rootn(±0, n > 0)` -> ±0, negative only for -0 and an odd n
 * - `rootn(±0, n < 0)` -> ±Inf, negative only for -0 and an odd n
 */
@Ieee754("9.2")
fun rootn(
    x: Decimal128,
    n: Int,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 =
    withTraps(ctx, status) { signals -> rootnImpl(x, n, ctx.roundingMode, signals) }

private fun rootnImpl(
    x: Decimal128,
    n: Int,
    mode: RoundingMode,
    status: Decimal128Status?,
): Decimal128 {
    val nan = x.quietNaNOrNull(status)
    if (nan != null) return nan

    if (n == 0) {
        raise(status, Signal.INVALID_OPERATION)
        return Decimal128.NaN
    }

    val odd = n % 2 != 0

    if (x.isZero) {
        return if (n > 0) {
            // The zero is exact, so it gets the preferred exponent:
            // rootn(-0E-7, 3) is -0E-3.
            val zero = if (odd) zeroWithSignOf(x) else Decimal128.ZERO
            zeroAtPreferredExponent(zero, x.exponent.floorDiv(n).toLong(), status)
        } else {
            raise(status, Signal.DIVISION_BY_ZERO)
            if (odd && x.isNegative) Decimal128.NEGATIVE_INFINITY else Decimal128.POSITIVE_INFINITY
        }
    }

    // Negative x is only valid for odd n. For odd n, compute rootn(|x|, n)
    // with flipped rounding (because the result will be negated).
    if (x.isNegative) {
        if (!odd) {
            raise(status, Signal.INVALID_OPERATION)
            return Decimal128.NaN
        }
        return rootnImpl(x.abs(), n, mode.flipped(), status).negate()
    }

    if (x.isInfinite) return if (n > 0) Decimal128.POSITIVE_INFINITY else Decimal128.ZERO

    if (n == 1) {
        if (x.isSubnormal) raise(status, Signal.SUBNORMAL)
        return x.toCanonical()
    }
    if (n == -1) return divideImpl(Decimal128.ONE, x, mode, status)
    if (n == 2) return sqrtImpl(x, mode, status)

    // General: exp(ln(x) / n). We divide the extended-precision ln(x) by n
    // as an integer, so we don't lose digits representing 1/n as a Decimal128.
    val (lnValue, lnNeg, lnScale) = lnScaled(x)

    val absN = if (n > 0) n.toLong() else -(n.toLong())
    val divided = lnValue.divRemScalar(absN.toULong()).first
    val resultNeg = lnNeg xor (n < 0)

    // We keep the unrounded digits, so later we can check how close they are
    // to a rounding boundary. When ln(x)/n is very small, expUnrounded returns
    // null, because the root is 1 or the number next to it.
    val tempStatus = Decimal128Status()
    val unrounded = expUnrounded(divided, resultNeg, lnScale)
    val approx = if (unrounded == null) {
        expCore(divided, resultNeg, mode, tempStatus, lnScale)
    } else {
        raiseInexact(tempStatus)
        roundToDecimal128From256(false, unrounded.first, unrounded.second, mode, tempStatus)
    }

    val preferredExp = if (n > 0) x.exponent.floorDiv(n) else null

    // The root can be exact, as rootn(8, 3) = 2 is. The approximation can then
    // land one unit off, so we also try its two neighbours, and check each in
    // integer arithmetic.
    val xStripped = stripAllTrailingZeros(x)
    for (candidate in listOf(approx, nextUp(approx), nextDown(approx))) {
        val reduced = stripAllTrailingZeros(candidate)
        if (verifyExactRoot(reduced, xStripped, n)) {
            return if (preferredExp != null) adjustQuantum(reduced, preferredExp) else reduced
        }
    }

    if (unrounded != null) {
        val settled = settleNextToBoundary(x, if (n > 0) 1L else -1L, absN, unrounded.first, unrounded.second, mode)
        if (settled != null) return roundToDecimal128From256(false, settled, unrounded.second, mode, status)
    }

    raiseAllFrom(tempStatus, status)
    return approx
}

// ln(x) is never off by more than about 4E-64, however large it is, so the
// digits of x^(p/q) we get from it are good to about 4E-30 of a step of the
// result, times p/q. For a p/q up to 1 we don't trust them to say on which
// side of a rounding boundary the value lies when they are within 1E-27 of a
// step from it.
private const val UNSURE_DIGITS = 27

/**
 * Return a coefficient one unit past the rounding boundary that [coeff] lies
 * next to, on the side where x^(p/q) lies, or null when [coeff] is not next
 * to one. q is positive and p is not zero.
 *
 * [coeff] * 10^[exp] is our approximation of x^(p/q) before rounding. The
 * boundary is a number the result can round to in the directed modes, and a
 * tie between two such numbers in the other two. In those two 1E-6143 is a
 * boundary as well, because a result below it is tiny and raises UNDERFLOW.
 */
internal fun settleNextToBoundary(x: Decimal128, p: Long, q: Long, coeff: UInt256, exp: Int, mode: RoundingMode): UInt256? =
    settleNextToBoundary(BigNat.of(x.coefficientToUInt256()), x.exponent, p, q, coeff, exp, mode)

/** The same for an x of any length, given as [xCoeff] * 10^[xExp]. */
internal fun settleNextToBoundary(
    xCoeff: LongArray, xExp: Int, p: Long, q: Long, coeff: UInt256, exp: Int, mode: RoundingMode,
): UInt256? {
    // A p/q above 1 makes the error of ln(x) that many times larger, so we
    // also count values a bit further out as next to a boundary: one digit
    // for every digit p has more than q, and one more to be safe.
    val absP = if (p > 0) p else -p
    val widerBy = maxOf(0, UInt128.of(absP.toULong()).decimalDigits() - UInt128.of(q.toULong()).decimalDigits() + 1)

    // The result is rounded at its 34th digit, or at the digit of 1E-6176
    // when that one comes first, as it does for a subnormal result.
    val digits = coeff.decimalDigits()
    val cut = maxOf(digits - Decimal128.PRECISION, Decimal128.MIN_EXPONENT - exp)

    // When the rounding place lies above all our digits, or 10^cut would not
    // fit a UInt256, the value is at most about a tenth of 1E-6176. The only
    // boundary near it is zero, and the value lies above zero whatever its
    // digits are, so there is nothing to compare.
    if (cut > minOf(digits, UInt256.MAX_DIGITS)) return null

    val step = pow10UInt256(cut)
    val half = step.divRemScalar(2uL).first
    val unsure = pow10UInt256(cut - UNSURE_DIGITS + widerBy)
    val tail = coeff.divRem(step).second
    val numberBelow = coeff - tail

    val nearNumber = when {
        tail < unsure -> numberBelow
        step - tail < unsure -> numberBelow + step
        else -> null
    }
    val boundary = if (mode == RoundingMode.HALF_EVEN || mode == RoundingMode.HALF_AWAY) {
        val distanceToTie = if (tail > half) tail - half else half - tail
        when {
            distanceToTie < unsure -> numberBelow + half
            nearNumber != null && isSmallestNormal(nearNumber, exp) -> nearNumber
            else -> return null
        }
    } else {
        nearNumber ?: return null
    }

    // We compare x^(p/q) with the boundary exactly. When x^(p/q) is the tie
    // itself, as 5^49 * 1E-49 is for rootn(2^98, -2), we return the tie.
    val boundaryCoeff = boundary.divPow10(cut - 1)
    return when (comparePowerWith(xCoeff, xExp, p, q, boundaryCoeff, exp + cut - 1)) {
        1 -> boundary + UInt256.ONE
        -1 -> boundary - UInt256.ONE
        else -> boundary
    }
}

/** `true` if [coeff] * 10^[exp] is 1E-6143, the smallest normal number. */
private fun isSmallestNormal(coeff: UInt256, exp: Int): Boolean {
    val zeros = Decimal128.EMIN - exp
    return zeros in 0..UInt256.MAX_DIGITS && coeff == pow10UInt256(zeros)
}

/**
 * Compare x^(p/q) with b = [bCoeff] * 10^[bExp], and return 1, 0 or -1 when
 * x^(p/q) is larger, the same or smaller. x is [xCoeff] * 10^[xExp].
 */
private fun comparePowerWith(xCoeff: LongArray, xExp: Int, p: Long, q: Long, bCoeff: UInt256, bExp: Int): Int {
    // For p > 0, x^(p/q) > b exactly when x^p > b^q, and for p < 0 exactly
    // when 1 > x^|p| * b^q. So we compare whole powers, which we work out
    // between a lower and an upper bound of 100 digits each. When the bounds
    // of the two sides overlap, we try again with twice the digits, until they
    // don't, or until they hold every digit.
    val absP = if (p > 0) p else -p
    val bBig = BigNat.of(bCoeff)
    var digits = 100
    while (true) {
        val xPower = powerBounds(xCoeff, absP, digits)
        val bPower = powerBounds(bBig, q, digits)
        val xPowerExp = xExp * absP + xPower.exp
        val bPowerExp = bExp * q + bPower.exp
        val exact = BigNat.compare(xPower.low, xPower.high) == 0 && BigNat.compare(bPower.low, bPower.high) == 0

        // We give both sides the same exponent first.
        val leftLow: LongArray
        val leftHigh: LongArray
        val rightLow: LongArray
        val rightHigh: LongArray
        if (p > 0) {
            val shift = (xPowerExp - bPowerExp).toInt()
            leftLow = if (shift > 0) BigNat.timesPow10(xPower.low, shift) else xPower.low
            leftHigh = if (shift > 0) BigNat.timesPow10(xPower.high, shift) else xPower.high
            rightLow = if (shift < 0) BigNat.timesPow10(bPower.low, -shift) else bPower.low
            rightHigh = if (shift < 0) BigNat.timesPow10(bPower.high, -shift) else bPower.high
        } else {
            leftLow = BigNat.timesPow10(BigNat.ONE, -(xPowerExp + bPowerExp).toInt())
            leftHigh = leftLow
            rightLow = BigNat.multiply(xPower.low, bPower.low)
            rightHigh = BigNat.multiply(xPower.high, bPower.high)
        }
        if (BigNat.compare(leftLow, rightHigh) > 0) return 1
        if (BigNat.compare(leftHigh, rightLow) < 0) return -1
        if (exact) return 0
        digits *= 2
    }
}

/** A lower and an upper bound of a number, both in units of 10^[exp]. */
private class PowerBounds(val low: LongArray, val high: LongArray, val exp: Long)

/**
 * Return [base]^[n] between two bounds that keep about [digits] digits.
 */
private fun powerBounds(base: LongArray, n: Long, digits: Int): PowerBounds {
    // We use repeated squaring (binary exponentiation).
    var result = PowerBounds(BigNat.ONE, BigNat.ONE, 0L)
    var square = PowerBounds(base, base, 0L)
    var rest = n
    while (true) {
        if (rest and 1L == 1L) result = timesBounds(result, square, digits)
        rest = rest shr 1
        if (rest == 0L) break
        square = timesBounds(square, square, digits)
    }
    return result
}

private fun timesBounds(a: PowerBounds, b: PowerBounds, digits: Int): PowerBounds {
    val low = BigNat.multiply(a.low, b.low)
    val high = BigNat.multiply(a.high, b.high)
    val drop = BigNat.digits(high) - digits
    if (drop <= 0) return PowerBounds(low, high, a.exp + b.exp)

    // We cut both bounds down to the digits we keep. That rounds them down,
    // so we add 1 to the upper one.
    return PowerBounds(
        BigNat.divideByPow10(low, drop),
        BigNat.add(BigNat.divideByPow10(high, drop), BigNat.ONE),
        a.exp + b.exp + drop,
    )
}

/**
 * Checks whether [candidate]^[n] == [x] using integer arithmetic.
 *
 * Both values must be stripped of trailing zeros. For positive n we check
 * c^n == cx directly. For negative n, c^|n| * cx should be a power of 10.
 */
private fun verifyExactRoot(candidate: Decimal128, x: Decimal128, n: Int): Boolean {
    val c = candidate.internalCoefficient
    val e = candidate.exponent.toLong()
    val cx = x.internalCoefficient
    val ex = x.exponent.toLong()

    if (n > 0) {
        val cPow = intPow(c, n.toLong()) ?: return false
        return cPow == cx && e * n == ex
    }

    // For a negative n, x * candidate^|n| has to be 1, so cx * c^|n| has to be
    // a power of 10, 10^k. Neither has a factor 10, so either c is 2^a and cx
    // is 5^k, or c is 5^a and cx is 2^k, with k = a|n|. We check it that way,
    // because c^|n| itself can need 79 digits: 5^112 for the root of
    // 2^112 * 10^-112.
    val absN = -n.toLong()
    val (prime, a) = powerOfTwoOrFive(c) ?: return false
    val k = a * absN
    val cxExpected = intPow(UInt128.of(if (prime == 2uL) 5uL else 2uL), k) ?: return false
    return cx == cxExpected && e * absN + ex == -k
}

/**
 * Return 2 or 5 and the power when [c] is a power of that prime, and null
 * otherwise.
 */
private fun powerOfTwoOrFive(c: UInt128): Pair<ULong, Long>? {
    if (c.isZero) return null
    for (prime in listOf(2uL, 5uL)) {
        var rest = c
        var power = 0L
        while (true) {
            val (quotient, remainder) = rest.divRem(prime)
            if (remainder != 0uL) break
            rest = quotient
            power++
        }
        if (rest == UInt128.ONE) return Pair(prime, power)
    }
    return null
}

/** Return [base]^[exp], or null when it doesn't fit in 128 bits. */
private fun intPow(base: UInt128, exp: Long): UInt128? {
    // We use repeated squaring (binary exponentiation).
    var result = UInt128.ONE
    var b = base
    var e = exp
    while (e > 0) {
        if (e and 1L == 1L) result = fitsUInt128(multiply256(result, b)) ?: return null
        e = e shr 1
        if (e == 0L) break
        // A bit of exp is still set, so the result will be multiplied by this
        // square or a larger one. If the square doesn't fit, the result won't
        // either.
        b = fitsUInt128(multiply256(b, b)) ?: return null
    }
    return result
}

private fun fitsUInt128(p: UInt256): UInt128? =
    if (p.w3 != 0uL || p.w2 != 0uL) null else p.toUInt128()

private fun adjustQuantum(v: Decimal128, targetExp: Int): Decimal128 {
    val currentExp = v.exponent
    if (currentExp == targetExp) return v
    val shift = currentExp - targetExp
    val c = v.internalCoefficient.multiplyByPow10Safe(shift)
    return Decimal128(v.kind, v.isNegative, targetExp, c)
}

/** Compute the cube root of [x]. */
@Extension
fun cbrt(
    x: Decimal128,
    ctx: Decimal128Context = Decimal128Context.DEFAULT,
    status: Decimal128Status? = null,
): Decimal128 = rootn(x, 3, ctx, status)
