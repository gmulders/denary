package io.github.gmulders.denary.internal

import java.math.BigInteger
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.fail

/**
 * Check the bignum layer against `java.math.BigInteger`.
 *
 * Each function works out the answer for random inputs, and BigInteger works
 * it out too, and the two must agree. The inputs mix random words with a few
 * awkward ones, such as zero, the word boundary at 2^32 and the values at the
 * top of a word, because that is where carries and borrows go wrong.
 *
 * There are also cases built by hand for two corners of Knuth's division, the
 * add-back and the largest-word guess, because random inputs almost never
 * reach them.
 *
 * This lives in jvmTest only because BigInteger is a JVM class. The code under
 * test is common.
 */
class BignumAgainstBigIntegerTest {

    private fun ULong.bi(): BigInteger = BigInteger(java.lang.Long.toUnsignedString(this.toLong()))
    private fun UInt128.bi(): BigInteger = high.bi().shiftLeft(64).or(low.bi())
    private fun UInt256.bi(): BigInteger =
        w3.bi().shiftLeft(192).or(w2.bi().shiftLeft(128)).or(w1.bi().shiftLeft(64)).or(w0.bi())

    private val M64 = BigInteger.ONE.shiftLeft(64).subtract(BigInteger.ONE)
    private val M128 = BigInteger.ONE.shiftLeft(128).subtract(BigInteger.ONE)
    private val M256 = BigInteger.ONE.shiftLeft(256).subtract(BigInteger.ONE)

    private val special = ulongArrayOf(
        0uL, 1uL, 2uL, 3uL, 9uL, 10uL,
        0xFFFF_FFFFuL, 0x1_0000_0000uL, 0x1_0000_0001uL,
        0x7FFF_FFFF_FFFF_FFFFuL, 0x8000_0000_0000_0000uL, 0x8000_0000_0000_0001uL,
        ULong.MAX_VALUE, ULong.MAX_VALUE - 1uL, ULong.MAX_VALUE - 2uL,
        10_000_000_000_000_000_000uL,
    )

    private fun Random.word(): ULong =
        if (nextInt(3) == 0) special[nextInt(special.size)] else nextLong().toULong()

    private fun Random.u128(): UInt128 = UInt128(word(), word())
    private fun Random.u256(): UInt256 = UInt256(word(), word(), word(), word())

    private fun biToU128(v: BigInteger) = UInt128(
        v.shiftRight(64).and(M64).toLong().toULong(), v.and(M64).toLong().toULong())

    private fun biToU256(v: BigInteger) = UInt256(
        v.shiftRight(192).and(M64).toLong().toULong(),
        v.shiftRight(128).and(M64).toLong().toULong(),
        v.shiftRight(64).and(M64).toLong().toULong(),
        v.and(M64).toLong().toULong())

    // All three implementations of the high half of a 64x64 product have to
    // agree, because which one runs depends on the platform and the JVM version.
    @Test
    fun mulHigh64Variants() {
        val rnd = Random(1)
        repeat(200_000) {
            val a = rnd.word(); val b = rnd.word()
            val expected = a.bi().multiply(b.bi()).shiftRight(64)
            assertEquals(expected, mulHigh64(a, b).bi(), "mulHigh64 a=$a b=$b")
            assertEquals(expected, mulHigh64Portable(a, b).bi(), "portable a=$a b=$b")
            assertEquals(expected, mulHigh64Fallback(a.toLong(), b.toLong()).bi(), "fallback a=$a b=$b")
        }
    }

    @Test
    fun uint128AddSubMulShift() {
        val rnd = Random(2)
        repeat(100_000) {
            val a = rnd.u128(); val b = rnd.u128()
            assertEquals(a.bi().add(b.bi()).and(M128), (a + b).bi(), "add $a $b")
            assertEquals(a.bi().subtract(b.bi()).and(M128), (a - b).bi(), "sub $a $b")
            assertEquals(a.bi().multiply(b.bi()).and(M128), (a * b).bi(), "mul $a $b")
            assertEquals(a.bi().compareTo(b.bi()), a.compareTo(b).coerceIn(-1, 1), "cmp")
        }
        // The shift counts that matter are the word boundaries and the ones past
        // the width of the type. In Kotlin a shift by 64 is a shift by 0, so the
        // code has to handle counts of 64 and more itself.
        val shifts = intArrayOf(0, 1, 31, 32, 33, 63, 64, 65, 96, 127, 128, 129, 200)
        repeat(20_000) {
            val a = rnd.u128()
            for (n in shifts) {
                assertEquals(a.bi().shiftLeft(n).and(M128), (a shl n).bi(), "shl $n")
                assertEquals(a.bi().shiftRight(n), (a shr n).bi(), "shr $n")
            }
        }
    }

    @Test
    fun uint128Division() {
        val rnd = Random(3)
        repeat(100_000) {
            val a = rnd.u128()
            var d = rnd.word(); if (d == 0uL) d = 1uL
            val (q, r) = a.divRem(d)
            assertEquals(a.bi().divide(d.bi()), q.bi(), "divRem64 q a=$a d=$d")
            assertEquals(a.bi().mod(d.bi()), r.bi(), "divRem64 r a=$a d=$d")
        }
        repeat(100_000) {
            val a = rnd.u128()
            var d = rnd.u128(); if (d.isZero) d = UInt128.ONE
            val (q, r) = a.divRem(d)
            assertEquals(a.bi().divide(d.bi()), q.bi(), "divRem128 q a=$a d=$d")
            assertEquals(a.bi().mod(d.bi()), r.bi(), "divRem128 r a=$a d=$d")
        }
        // Division by ten has its own fast path. divExact10 must return null
        // unless the value is a multiple of ten.
        repeat(50_000) {
            val a = rnd.u128()
            var rem = 0uL
            val q = a.divRem10 { rem = it }
            assertEquals(a.bi().divide(BigInteger.TEN), q.bi(), "divRem10 q $a")
            assertEquals(a.bi().mod(BigInteger.TEN), rem.bi(), "divRem10 r $a")
            val exact = a.divExact10()
            if (a.bi().mod(BigInteger.TEN).signum() == 0) {
                assertEquals(a.bi().divide(BigInteger.TEN), exact!!.bi(), "divExact10 $a")
            } else {
                assertEquals(null, exact, "divExact10 nonnull $a")
            }
        }
    }

    // The two-word over one-word step is the core of everything above it, so it
    // gets its own sweep. The high word has to stay below the divisor, because
    // that is what the caller promises and what keeps the quotient one word.
    @Test
    fun knuth2by1Direct() {
        val rnd = Random(4)
        repeat(200_000) {
            var d = rnd.word(); if (d == 0uL) d = 1uL
            val hi = rnd.word() % d
            val lo = rnd.word()
            val res = knuthDivide2by1(hi, lo, d)
            val n = hi.bi().shiftLeft(64).or(lo.bi())
            assertEquals(n.divide(d.bi()), res.quotient.bi(), "2by1 q hi=$hi lo=$lo d=$d")
            assertEquals(n.mod(d.bi()), res.remainder.bi(), "2by1 r hi=$hi lo=$lo d=$d")
        }
    }

    @Test
    fun uint256AddSubCmpShift() {
        val rnd = Random(5)
        repeat(100_000) {
            val a = rnd.u256(); val b = rnd.u256()
            assertEquals(a.bi().add(b.bi()).and(M256), (a + b).bi(), "add256")
            assertEquals(a.bi().subtract(b.bi()).and(M256), (a - b).bi(), "sub256")
            assertEquals(a.bi().compareTo(b.bi()), a.compareTo(b).coerceIn(-1, 1), "cmp256")
            val (d, borrow) = sub256WithBorrow(a, b)
            assertEquals(a.bi().subtract(b.bi()).and(M256), d.bi(), "sub256wb")
            assertEquals(a.bi() < b.bi(), borrow, "borrow flag")
        }
        val shifts = intArrayOf(0, 1, 63, 64, 65, 127, 128, 129, 191, 192, 193, 255, 256, 300)
        repeat(10_000) {
            val a = rnd.u256()
            for (n in shifts) {
                assertEquals(a.bi().shiftLeft(n).and(M256), shlUInt256(a, n).bi(), "shl256 $n")
                assertEquals(a.bi().shiftRight(n), shrUInt256(a, n).bi(), "shr256 $n")
            }
        }
    }

    // multiply256 and mul256x256Full return the whole product, and
    // multiplyUInt256BySmall keeps the low 256 bits.
    @Test
    fun wideMultiplies() {
        val rnd = Random(6)
        repeat(100_000) {
            val a = rnd.u128(); val b = rnd.u128()
            assertEquals(a.bi().multiply(b.bi()), multiply256(a, b).bi(), "multiply256 $a $b")
        }
        repeat(100_000) {
            val a = rnd.u256(); val b = rnd.u256()
            val (hi, lo) = mul256x256Full(a, b)
            assertEquals(a.bi().multiply(b.bi()), hi.bi().shiftLeft(256).or(lo.bi()), "mul256full")
        }
        repeat(100_000) {
            val a = rnd.u256(); val f = rnd.word()
            assertEquals(a.bi().multiply(f.bi()).and(M256), multiplyUInt256BySmall(a, f).bi(), "mulSmall")
        }
    }

    @Test
    fun uint256Divisions() {
        val rnd = Random(7)
        repeat(80_000) {
            val a = rnd.u256()
            var d = rnd.word(); if (d == 0uL) d = 1uL
            val (q, r) = a.divRemScalar(d)
            assertEquals(a.bi().divide(d.bi()), q.bi(), "scalar q")
            assertEquals(a.bi().mod(d.bi()), r.bi(), "scalar r")
        }
        repeat(80_000) {
            val a = rnd.u256()
            var d = rnd.u128(); if (d.isZero) d = UInt128.ONE
            val (q, r) = a.divRem(d)
            assertEquals(a.bi().divide(d.bi()), q.bi(), "256/128 q a=$a d=$d")
            assertEquals(a.bi().mod(d.bi()), r.bi(), "256/128 r a=$a d=$d")
        }
        repeat(80_000) {
            val a = rnd.u256()
            var d = rnd.u256(); if (d.isZero) d = UInt256.ONE
            val (q, r) = a.divRem(d)
            assertEquals(a.bi().divide(d.bi()), q.bi(), "256/256 q a=$a d=$d")
            assertEquals(a.bi().mod(d.bi()), r.bi(), "256/256 r a=$a d=$d")
        }
        // A 512-bit dividend only has a 256-bit quotient when the high half is
        // smaller than the divisor, so we fold it down modulo the divisor to
        // land inside the contract instead of throwing most draws away.
        repeat(80_000) {
            val lo = rnd.u256()
            var d = rnd.u256(); if (d.isZero) d = UInt256.ONE
            val hi = biToU256(rnd.u256().bi().mod(d.bi()))
            val (q, r) = divRem512by256(hi, lo, d)
            val n = hi.bi().shiftLeft(256).or(lo.bi())
            assertEquals(n.divide(d.bi()), q.bi(), "512/256 q hi=$hi lo=$lo d=$d")
            assertEquals(n.mod(d.bi()), r.bi(), "512/256 r hi=$hi lo=$lo d=$d")
        }
        repeat(50_000) {
            val a = rnd.u256()
            var rem = 0uL
            val q = a.divRem10 { rem = it }
            assertEquals(a.bi().divide(BigInteger.TEN), q.bi(), "u256 divRem10 q")
            assertEquals(a.bi().mod(BigInteger.TEN), rem.bi(), "u256 divRem10 r")
        }
    }

    /**
     * Aim at the add-back of Knuth's division, which random inputs almost never
     * reach.
     *
     * When the guess for a quotient word is one too high, the step subtracts
     * too much and has to add the divisor back. Dividing a power of two by a
     * power of two plus one does that, because the top words alone can't tell
     * the divisor from the power of two. Each case does it for a different
     * divisor width.
     */
    @Test
    fun addBackTriggers() {
        val b63 = 0x8000_0000_0000_0000uL

        run {
            val u = UInt256(b63, 0uL, 0uL, 0uL)
            val (q, r) = knuthDivide4by3(u, 1uL, 0uL, b63)
            val v = b63.bi().shiftLeft(128).add(BigInteger.ONE)
            assertEquals(u.bi().divide(v), q.bi(), "4by3 addback q")
            assertEquals(u.bi().mod(v), r.bi(), "4by3 addback r")
        }
        run {
            val u = UInt256(b63, 0uL, 0uL, 0uL)
            val d = UInt256(b63, 0uL, 0uL, 1uL)
            val (q, r) = knuthDivide4by4(u, d)
            assertEquals(u.bi().divide(d.bi()), q.bi(), "4by4 addback q")
            assertEquals(u.bi().mod(d.bi()), r.bi(), "4by4 addback r")
        }
        run {
            val hi = UInt256(0uL, 0uL, 0uL, 1uL)
            val lo = UInt256.ZERO
            val d = UInt256(b63, 0uL, 0uL, 1uL)
            val (q, r) = knuthDivide8by4(lo, hi, d)
            val n = BigInteger.ONE.shiftLeft(256)
            assertEquals(n.divide(d.bi()), q.bi(), "8by4 addback q")
            assertEquals(n.mod(d.bi()), r.bi(), "8by4 addback r")
        }
        // Here the dividend's high half is exactly one below the divisor, so
        // their top words are equal and the first step guesses the largest word.
        run {
            val d = UInt256(b63, 0uL, 0uL, 1uL)
            val hi = UInt256(b63, 0uL, 0uL, 0uL)
            val lo = UInt256.ZERO
            val (q, r) = knuthDivide8by4(lo, hi, d)
            val n = hi.bi().shiftLeft(256)
            assertEquals(n.divide(d.bi()), q.bi(), "8by4 equal top words q")
            assertEquals(n.mod(d.bi()), r.bi(), "8by4 equal top words r")
        }
        run {
            val hi = UInt256(0uL, 0uL, 0uL, 1uL)
            val lo = UInt256.ZERO
            val (q, r) = knuthDivide8by3(lo, hi, 1uL, 0uL, b63)
            val v = b63.bi().shiftLeft(128).add(BigInteger.ONE)
            val n = BigInteger.ONE.shiftLeft(256)
            assertEquals(n.divide(v), q.bi(), "8by3 addback q")
            assertEquals(n.mod(v), r.bi(), "8by3 addback r")
        }
        // The same shape, but the divisor's top bit is clear, so normalizing
        // really shifts. The add-back then works on shifted values, and the
        // remainder has to be shifted back correctly.
        run {
            val d2 = 0x4000_0000_0000_0000uL
            val u = UInt256(d2, 0uL, 0uL, 0uL)
            val (q, r) = knuthDivide4by3(u, 1uL, 0uL, d2)
            val v = d2.bi().shiftLeft(128).add(BigInteger.ONE)
            assertEquals(u.bi().divide(v), q.bi(), "4by3 shifted q")
            assertEquals(u.bi().mod(v), r.bi(), "4by3 shifted r")
        }
    }

    /**
     * Aim at the largest-word guess of Knuth's division.
     *
     * When the top word of the remainder equals the top word of the divisor,
     * dividing the top two words would give a quotient that doesn't fit in a
     * word, so the guess is the largest word instead. The cases build that for
     * several divisor widths. One uses a divisor whose top word is all ones,
     * so that the sum refineQhat looks at doesn't fit in 64 bits either.
     */
    @Test
    fun qhatMaxBranches() {
        val b63 = 0x8000_0000_0000_0000uL

        run {
            val v1 = b63; val v0 = 5uL
            val u = UInt256(v1, 3uL, 0xDEAD_BEEFuL, 42uL)
            val (q, r) = knuthDivide4by2(u, v0, v1)
            val d = v1.bi().shiftLeft(64).or(v0.bi())
            assertEquals(u.bi().divide(d), q.bi(), "4by2 qmax q")
            assertEquals(u.bi().mod(d), r.bi(), "4by2 qmax r")
        }
        run {
            val v1 = ULong.MAX_VALUE; val v0 = ULong.MAX_VALUE
            val u = UInt256(v1, ULong.MAX_VALUE - 1uL, 7uL, 9uL)
            val (q, r) = knuthDivide4by2(u, v0, v1)
            val d = v1.bi().shiftLeft(64).or(v0.bi())
            assertEquals(u.bi().divide(d), q.bi(), "4by2 qmax2 q")
            assertEquals(u.bi().mod(d), r.bi(), "4by2 qmax2 r")
        }
        run {
            val v2 = b63; val v1 = 4uL; val v0 = 5uL
            val u = UInt256(v2, 3uL, 1uL, 2uL)
            val (q, r) = knuthDivide4by3(u, v0, v1, v2)
            val d = v2.bi().shiftLeft(128).or(v1.bi().shiftLeft(64)).or(v0.bi())
            assertEquals(u.bi().divide(d), q.bi(), "4by3 qmax q")
            assertEquals(u.bi().mod(d), r.bi(), "4by3 qmax r")
        }
        // A 512-bit dividend whose high half is one below the divisor, with an
        // all-ones low half, so the quotient is MAX in every word.
        run {
            val dHigh = b63; val dLow = 1uL
            val hi = UInt256(0uL, 0uL, dHigh, 0uL)
            val lo = UInt256(ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE, ULong.MAX_VALUE)
            val (q, r) = knuthDivide8by2(lo, hi, dLow, dHigh)
            val d = dHigh.bi().shiftLeft(64).or(dLow.bi())
            val n = hi.bi().shiftLeft(256).or(lo.bi())
            assertEquals(n.divide(d), q.bi(), "8by2 near-top q")
            assertEquals(n.mod(d), r.bi(), "8by2 near-top r")
        }
    }

    // The digit count drives how much we round and when we clamp, so it has to
    // be right on both sides of every power of ten rather than just nearby.
    @Test
    fun decimalDigitBoundaries() {
        var p = BigInteger.ONE
        for (k in 0..38) {
            if (p <= M128) {
                val v = biToU128(p)
                assertEquals(k + 1, v.decimalDigits(), "digits(10^$k)")
                assertEquals(p, UInt128.POWERS_OF_TEN[k].bi(), "table 10^$k")
            }
            val pm1 = p.subtract(BigInteger.ONE)
            if (pm1.signum() > 0 && pm1 <= M128) {
                assertEquals(k, biToU128(pm1).decimalDigits(), "digits(10^$k - 1)")
            }
            p = p.multiply(BigInteger.TEN)
        }
        assertEquals(1, UInt128.ZERO.decimalDigits(), "digits(0)")
        assertEquals(39, biToU128(M128).decimalDigits(), "digits(2^128-1)")

        p = BigInteger.ONE
        for (k in 0..77) {
            if (p <= M256) {
                assertEquals(k + 1, biToU256(p).decimalDigits(), "digits256(10^$k)")
                assertEquals(p, UInt256.POWERS_OF_TEN_256[k].bi(), "table256 10^$k")
            }
            val pm1 = p.subtract(BigInteger.ONE)
            if (pm1.signum() > 0 && pm1 <= M256) {
                assertEquals(k, biToU256(pm1).decimalDigits(), "digits256(10^$k - 1)")
            }
            p = p.multiply(BigInteger.TEN)
        }
        assertEquals(1, UInt256.ZERO.decimalDigits(), "digits256(0)")
        assertEquals(78, biToU256(M256).decimalDigits(), "digits256(2^256-1)")

        val rnd = Random(8)
        repeat(5_000) {
            val a = rnd.u128()
            assertEquals(a.bi().toString(), a.toDecimalString(), "u128 toString")
            val b = rnd.u256()
            assertEquals(b.bi().toString(), b.toDecimalString(), "u256 toString")
            assertEquals(b.bi(), uint256FromDecimalString(b.bi().toString()).bi(), "u256 parse")
        }
    }

    @Test
    fun binaryFixedPointOps() {
        val rnd = Random(9)
        // A product of 16 or more doesn't fit, and the multiply must refuse it
        // instead of returning the low bits. Random full-width operands land on
        // both sides of that line. The second loop keeps both operands below 4,
        // so that every product fits and the arithmetic itself is checked.
        repeat(25_000) {
            val a = rnd.u256(); val b = rnd.u256()
            val expected = a.bi().multiply(b.bi()).shiftRight(BINARY_SCALE_BITS)
            if (expected > M256) {
                assertFailsWith<IllegalArgumentException>("fixedMul past 16 a=$a b=$b") { binaryFixedMul(a, b) }
            } else {
                assertEquals(expected, binaryFixedMul(a, b).bi(), "fixedMul")
            }
        }
        repeat(25_000) {
            val a = UInt256(rnd.word() and 0x3FFF_FFFF_FFFF_FFFFuL, rnd.word(), rnd.word(), rnd.word())
            val b = UInt256(rnd.word() and 0x3FFF_FFFF_FFFF_FFFFuL, rnd.word(), rnd.word(), rnd.word())
            val expected = a.bi().multiply(b.bi()).shiftRight(BINARY_SCALE_BITS)
            assertEquals(expected, binaryFixedMul(a, b).bi(), "fixedMul under 16")
        }
        repeat(2_000) {
            val s = rnd.u256()
            if (s.isZero) return@repeat
            val expected = s.bi().shiftLeft(BINARY_SCALE_BITS).sqrt()
            assertEquals(expected, binaryFixedSqrt(s).bi(), "fixedSqrt s=$s")
        }
        // For an input of at most 64 bits, the square root takes its starting
        // guess from the whole input.
        for (w in special) {
            if (w == 0uL) continue
            val s = UInt256(0uL, 0uL, 0uL, w)
            val expected = s.bi().shiftLeft(BINARY_SCALE_BITS).sqrt()
            assertEquals(expected, binaryFixedSqrt(s).bi(), "fixedSqrt small $w")
        }
        repeat(20_000) {
            val a = rnd.u256(); var b = rnd.u256()
            if (b.isZero) b = UInt256.ONE
            val n = a.bi().shiftLeft(BINARY_SCALE_BITS)
            if (n.divide(b.bi()) > M256) return@repeat
            try {
                assertEquals(n.divide(b.bi()), binaryFixedDivide(a, b).bi(), "fixedDiv")
            } catch (e: IllegalArgumentException) {
                fail("fixedDiv threw in-contract: a=$a b=$b: ${e.message}")
            }
        }
        repeat(20_000) {
            val coeff = UInt128(rnd.word() and 0xFuL, rnd.word())
            val exp = rnd.nextInt(-80, 3)
            val expected = if (exp >= 0)
                coeff.bi().multiply(BigInteger.TEN.pow(exp)).shiftLeft(BINARY_SCALE_BITS)
            else
                coeff.bi().shiftLeft(BINARY_SCALE_BITS).divide(BigInteger.TEN.pow(-exp))
            if (expected > M256) return@repeat
            val v = decimalToBinaryFixed(coeff, exp)
            assertEquals(expected, v.bi(), "dec2bin coeff=$coeff exp=$exp")
        }
        // With an exponent of 0 or more the value is shifted straight up, so 16
        // or more doesn't fit. 15 and 1E1 still fit, and 16, 2E1 and 1E2 must be
        // refused.
        assertEquals(BigInteger.valueOf(15).shiftLeft(BINARY_SCALE_BITS), decimalToBinaryFixed(UInt128(0uL, 15uL), 0).bi())
        assertEquals(BigInteger.TEN.shiftLeft(BINARY_SCALE_BITS), decimalToBinaryFixed(UInt128(0uL, 1uL), 1).bi())
        for ((coeff, exp) in listOf(16uL to 0, 2uL to 1, 1uL to 2)) {
            assertFailsWith<IllegalArgumentException>("dec2bin $coeff E$exp") {
                decimalToBinaryFixed(UInt128(0uL, coeff), exp)
            }
        }
        // Going back to decimal rounds half up. The conversion accepts values up
        // to about 11.579, and the top word is drawn across that whole range, so
        // the sweep also sees values close to the limit, where the rounding
        // carry has the least room.
        val limitTopWord = M256.shiftLeft(BINARY_SCALE_BITS)
            .divide(BigInteger.TEN.pow(76)).shiftRight(192).toLong().toULong()
        repeat(20_000) {
            val v = UInt256(rnd.word() % limitTopWord, rnd.word(), rnd.word(), rnd.word())
            val (coeff, exp) = binaryFixedToDecimal(v)
            assertEquals(-76, exp)
            val num = v.bi().multiply(BigInteger.TEN.pow(76))
            val expected = num.shiftRight(BINARY_SCALE_BITS - 1).add(BigInteger.ONE).shiftRight(1)
            assertEquals(expected, coeff.bi(), "bin2dec v=$v")
        }
        // Above about 11.579 the coefficient would need a 257th bit. The limit is
        // floor(2^508 / 10^76). The last value that fits must convert correctly,
        // and the next one must be refused.
        run {
            val limit = BigInteger.ONE.shiftLeft(508).divide(BigInteger.TEN.pow(76))
            val (coeff, _) = binaryFixedToDecimal(biToU256(limit))
            val num = limit.multiply(BigInteger.TEN.pow(76))
            val expected = num.shiftRight(BINARY_SCALE_BITS - 1).add(BigInteger.ONE).shiftRight(1)
            assertEquals(expected, coeff.bi(), "bin2dec at the top of its range")
            assertEquals(256, expected.bitLength(), "the top of the range should fill 256 bits")

            assertFailsWith<IllegalArgumentException>("one past the limit should be refused") {
                binaryFixedToDecimal(biToU256(limit.add(BigInteger.ONE)))
            }
            assertFailsWith<IllegalArgumentException>("the format maximum should be refused") {
                binaryFixedToDecimal(biToU256(M256))
            }
        }
    }

    // Every polynomial in the library is evaluated by multiplying by x,
    // shifting, adding the next coefficient, and repeating (Horner's rule). The
    // reference takes the same steps instead of working the polynomial out
    // exactly, because this checks the arithmetic of the loop, not the method.
    @Test
    fun horner() {
        val rnd = Random(10)
        // Keep x below 1, which at this scale means the top word stays under
        // 2^60, and spread it over that whole range so the shifts in the loop
        // see something other than near-zero inputs.
        repeat(2_000) {
            val x = UInt256(rnd.word() and 0x0FFF_FFFF_FFFF_FFFFuL, rnd.word(), rnd.word(), rnd.word())
            val coeffs = Array(5) { UInt256(0uL, rnd.word(), rnd.word(), rnd.word()) }
            val got = binaryHornerPoly(x, coeffs).bi()
            var expected = coeffs[0].bi()
            for (i in 1 until coeffs.size) {
                expected = expected.multiply(x.bi()).shiftRight(BINARY_SCALE_BITS).and(M256)
                    .add(coeffs[i].bi()).and(M256)
            }
            assertEquals(expected, got, "horner")
        }
    }
}
