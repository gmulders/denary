@file:Suppress("NOTHING_TO_INLINE")

package io.github.gmulders.denary.internal

// Knuth's long division ("Algorithm D" in Vol. 2 of "The Art of Computer
// Programming," Section 4.3.1) written out for all needed sizes of the
// dividend and the divisor.
//
// This is simply long division as done on paper; however, instead of using
// single-digit numbers, we use 64-bit words as our digits. The knuthDivide2by1
// function will be slightly different because we divide two words by one word.
// We divide these two words into 32-bit halves which serve as our digits;
// furthermore, it has its own comments.
//
// All of the other functions operate as follows:
// 1. Normalize: Left-shift both the divisor and the dividend until the
//    top-most bit in the divisor is set. This will leave us with the correct
//    quotient and keep our guesses close.
// 2. We calculate the quotient from the top down, one word at a time. Each of
//    these calculations occurs during what are called the "j=" steps in the
//    provided code. Each step occurs as follows:
//    - Guess the value of the word being calculated by dividing the top two
//      words of the remainder by the top word of the divisor. The top word of
//      the remainder is never greater than the top word of the divisor, but it
//      could potentially be equal to it. Since if they were equal then we
//      would not be able to perform the division in 64-bits, we guess the
//      largest word instead. Also, this guess will never be more than one
//      greater than the true answer.
//    - refineQhat calculates whether or not our initial guess is valid based
//      upon comparison with the next word of the divisor. It reduces our
//      initial guess as long as it is greater than it should be. Once reduced,
//      our guess will either be accurate or one higher than accuracy
//      (exercises 4.3.1-19 and 20 in The Art of Computer Programming). The
//      guess for the largest-word was already so close, so we don't need to
//      call refineQhat.
//    - multiply our divisor by our guess and subtract this product from our
//      remainder.
//    - If we obtained a negative result when performing the subtraction, then
//      our guess was too high by one. Thus, we reduce it by one and then add
//      back a copy of our divisor (using addBack3 or addBack4).
// 3. Right-shift our remainder. We do not need to right-shift our quotient.
//
// There are a few differences in the steps for different sizes:
// - In the functions with a two-word divisor, we don't need to add back any
//   numbers because the next word that refineQhat considers is also the last
//   word in the divisor and therefore the resulting guess is always correct.
//   Since we don't have an add-back to catch a guess that is too high here, we
//   call refineQhat for the largest-word guess too. One of the arguments for
//   refineQhat is the leftover of the guess division. Here that is the second
//   word of the remainder plus the top word of the divisor. If that sum does
//   not fit in 64 bits, the guess cannot be too high, and we skip refineQhat.
// - When we divide a four-word dividend, in the first step the top word only
//   holds the bits that were shifted out during the normalization step. The
//   shift is at most 63 bits, so this means the top bit of that word is always
//   clear, and since the top bit of the divisor's top word is set, the
//   largest-word case cannot happen there.
// - The eight-word dividend versions require the top four words of the
//   dividend to be less than the divisor. Because of this, the quotient will
//   always fit in four words, so we skip the steps j > 3.

/**
 * 128 / 64 division, used as the trial-quotient primitive by the larger variants.
 * Requires divisor != 0 and hi < divisor so the quotient fits in 64 bits.
 */
internal fun knuthDivide2by1(hi: ULong, lo: ULong, divisor: ULong): DivRem {
    require(divisor != 0uL) { "Division by zero" }
    require(hi < divisor) { "Quotient overflow: hi >= divisor" }
    // Shift the divisor until its top bit is set. Then a guess from the top
    // digits alone is at most 2 too high, and the loops below correct it.
    val shift = divisor.countLeadingZeroBits()
    val dNorm = divisor shl shift
    val dHi = dNorm shr 32
    val dLo = dNorm and 0xFFFF_FFFFuL

    val nHi = if (shift == 0) hi else (hi shl shift) or (lo shr (64 - shift))
    val nLo = lo shl shift

    val u1 = nLo shr 32
    val u0 = nLo and 0xFFFF_FFFFuL

    // The quotient comes in two 32-bit halves: divide by the high half
    // of the divisor, then refine by checking the low half.
    var qhat = nHi / dHi
    var rhat = nHi % dHi
    while (qhat >= 0x1_0000_0000uL || qhat * dLo > rhat * 0x1_0000_0000uL + u1) {
        qhat--; rhat += dHi; if (rhat >= 0x1_0000_0000uL) break
    }
    val q1 = qhat

    val prod1 = q1 * dNorm
    val rem1 = nHi * 0x1_0000_0000uL + u1 - prod1

    // Low half-word, same idea with the remainder from above.
    qhat = rem1 / dHi
    rhat = rem1 % dHi
    while (qhat >= 0x1_0000_0000uL || qhat * dLo > rhat * 0x1_0000_0000uL + u0) {
        qhat--; rhat += dHi; if (rhat >= 0x1_0000_0000uL) break
    }

    val q = (q1 shl 32) or qhat
    return DivRem(q, lo - q * divisor)
}

/**
 * 512 / 256 division. Requires d.w3 != 0, so the divisor uses all 4 words,
 * and hi < d so the quotient fits in 256 bits.
 */
internal fun knuthDivide8by4(
    lo: UInt256, hi: UInt256, d: UInt256,
): Pair<UInt256, UInt256> {
    require(d.w3 != 0uL) { "High divisor word is zero" }
    require(hi < d) { "Quotient overflow: hi >= divisor" }
    val shift = d.w3.countLeadingZeroBits()

    val v0: ULong; val v1: ULong; val v2: ULong; val v3: ULong
    var u0: ULong; var u1: ULong; var u2: ULong; var u3: ULong
    var u4: ULong; var u5: ULong; var u6: ULong; var u7: ULong

    if (shift > 0) {
        val rshift = 64 - shift
        v3 = (d.w3 shl shift) or (d.w2 shr rshift)
        v2 = (d.w2 shl shift) or (d.w1 shr rshift)
        v1 = (d.w1 shl shift) or (d.w0 shr rshift)
        v0 = d.w0 shl shift
        u7 = (hi.w3 shl shift) or (hi.w2 shr rshift)
        u6 = (hi.w2 shl shift) or (hi.w1 shr rshift)
        u5 = (hi.w1 shl shift) or (hi.w0 shr rshift)
        u4 = (hi.w0 shl shift) or (lo.w3 shr rshift)
        u3 = (lo.w3 shl shift) or (lo.w2 shr rshift)
        u2 = (lo.w2 shl shift) or (lo.w1 shr rshift)
        u1 = (lo.w1 shl shift) or (lo.w0 shr rshift)
        u0 = lo.w0 shl shift
    } else {
        v3 = d.w3; v2 = d.w2; v1 = d.w1; v0 = d.w0
        u7 = hi.w3; u6 = hi.w2; u5 = hi.w1; u4 = hi.w0
        u3 = lo.w3; u2 = lo.w2; u1 = lo.w1; u0 = lo.w0
    }

    var pLo: ULong; var pHi: ULong; var sum: ULong; var carry: ULong

    // j=4 is always 0 because the quotient fits in 4 words.

    // j=3
    var q3: ULong
    if (u7 >= v3) {
        q3 = ULong.MAX_VALUE
    } else {
        val r3 = divRem128by64Full(u7, u6, v3)
        q3 = refineQhat(r3.quotient, r3.remainder, v3, v2, u5)
    }
    pLo = q3 * v0
    carry = mulHigh64(q3, v0)
    if (u3 < pLo) carry++
    u3 -= pLo
    pLo = q3 * v1
    pHi = mulHigh64(q3, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u4 < sum) carry++
    u4 -= sum
    pLo = q3 * v2
    pHi = mulHigh64(q3, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u5 < sum) carry++
    u5 -= sum
    pLo = q3 * v3
    pHi = mulHigh64(q3, v3)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u6 < sum) carry++
    u6 -= sum
    if (u7 < carry) {
        q3--
        addBack4(v0, v1, v2, v3, u3, u4, u5, u6,
            { u3 = it }, { u4 = it }, { u5 = it }, { u6 = it })
    }

    // j=2
    var q2: ULong
    if (u6 >= v3) {
        q2 = ULong.MAX_VALUE
    } else {
        val r2 = divRem128by64Full(u6, u5, v3)
        q2 = refineQhat(r2.quotient, r2.remainder, v3, v2, u4)
    }
    pLo = q2 * v0
    carry = mulHigh64(q2, v0)
    if (u2 < pLo) carry++
    u2 -= pLo
    pLo = q2 * v1
    pHi = mulHigh64(q2, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u3 < sum) carry++
    u3 -= sum
    pLo = q2 * v2
    pHi = mulHigh64(q2, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u4 < sum) carry++
    u4 -= sum
    pLo = q2 * v3
    pHi = mulHigh64(q2, v3)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u5 < sum) carry++
    u5 -= sum
    if (u6 < carry) {
        q2--
        addBack4(v0, v1, v2, v3, u2, u3, u4, u5,
            { u2 = it }, { u3 = it }, { u4 = it }, { u5 = it })
    }

    // j=1
    var q1: ULong
    if (u5 >= v3) {
        q1 = ULong.MAX_VALUE
    } else {
        val r1 = divRem128by64Full(u5, u4, v3)
        q1 = refineQhat(r1.quotient, r1.remainder, v3, v2, u3)
    }
    pLo = q1 * v0
    carry = mulHigh64(q1, v0)
    if (u1 < pLo) carry++
    u1 -= pLo
    pLo = q1 * v1
    pHi = mulHigh64(q1, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u2 < sum) carry++
    u2 -= sum
    pLo = q1 * v2
    pHi = mulHigh64(q1, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u3 < sum) carry++
    u3 -= sum
    pLo = q1 * v3
    pHi = mulHigh64(q1, v3)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u4 < sum) carry++
    u4 -= sum
    if (u5 < carry) {
        q1--
        addBack4(v0, v1, v2, v3, u1, u2, u3, u4,
            { u1 = it }, { u2 = it }, { u3 = it }, { u4 = it })
    }

    // j=0
    var q0: ULong
    if (u4 >= v3) {
        q0 = ULong.MAX_VALUE
    } else {
        val r0 = divRem128by64Full(u4, u3, v3)
        q0 = refineQhat(r0.quotient, r0.remainder, v3, v2, u2)
    }
    pLo = q0 * v0
    carry = mulHigh64(q0, v0)
    if (u0 < pLo) carry++
    u0 -= pLo
    pLo = q0 * v1
    pHi = mulHigh64(q0, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u1 < sum) carry++
    u1 -= sum
    pLo = q0 * v2
    pHi = mulHigh64(q0, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u2 < sum) carry++
    u2 -= sum
    pLo = q0 * v3
    pHi = mulHigh64(q0, v3)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u3 < sum) carry++
    u3 -= sum
    if (u4 < carry) {
        q0--
        addBack4(v0, v1, v2, v3, u0, u1, u2, u3,
            { u0 = it }, { u1 = it }, { u2 = it }, { u3 = it })
    }

    // Undo the normalization shift on the remainder.
    val rem = if (shift > 0) {
        val rshift = 64 - shift
        UInt256(
            u3 shr shift,
            (u2 shr shift) or (u3 shl rshift),
            (u1 shr shift) or (u2 shl rshift),
            (u0 shr shift) or (u1 shl rshift),
        )
    } else {
        UInt256(u3, u2, u1, u0)
    }

    return UInt256(q3, q2, q1, q0) to rem
}

/**
 * 256 / 128 division. Requires dHigh != 0, so the divisor uses both words.
 */
internal fun knuthDivide4by2(
    u: UInt256, dLow: ULong, dHigh: ULong,
): Pair<UInt256, UInt128> {
    require(dHigh != 0uL) { "High divisor word is zero" }
    val shift = dHigh.countLeadingZeroBits()

    val v0: ULong; val v1: ULong
    var u0: ULong; var u1: ULong; var u2: ULong; var u3: ULong; var u4: ULong

    if (shift > 0) {
        val rshift = 64 - shift
        v1 = (dHigh shl shift) or (dLow shr rshift)
        v0 = dLow shl shift
        u4 = u.w3 shr rshift
        u3 = (u.w3 shl shift) or (u.w2 shr rshift)
        u2 = (u.w2 shl shift) or (u.w1 shr rshift)
        u1 = (u.w1 shl shift) or (u.w0 shr rshift)
        u0 = u.w0 shl shift
    } else {
        v1 = dHigh
        v0 = dLow
        u4 = 0uL; u3 = u.w3; u2 = u.w2; u1 = u.w1; u0 = u.w0
    }

    var pLo: ULong; var sum: ULong; var carry: ULong

    // j=2
    val r2 = divRem128by64Full(u4, u3, v1)
    val q2 = refineQhat(r2.quotient, r2.remainder, v1, v0, u2)
    pLo = q2 * v0
    carry = mulHigh64(q2, v0)
    if (u2 < pLo) carry++
    u2 -= pLo
    pLo = q2 * v1
    sum = pLo + carry
    u3 -= sum

    // j=1
    var q1: ULong
    if (u3 >= v1) {
        q1 = ULong.MAX_VALUE
        val nr = u2 + v1
        if (nr >= u2) q1 = refineQhat(q1, nr, v1, v0, u1)
    } else {
        val r1 = divRem128by64Full(u3, u2, v1)
        q1 = refineQhat(r1.quotient, r1.remainder, v1, v0, u1)
    }
    pLo = q1 * v0
    carry = mulHigh64(q1, v0)
    if (u1 < pLo) carry++
    u1 -= pLo
    pLo = q1 * v1
    sum = pLo + carry
    u2 -= sum

    // j=0
    var q0: ULong
    if (u2 >= v1) {
        q0 = ULong.MAX_VALUE
        val nr = u1 + v1
        if (nr >= u1) q0 = refineQhat(q0, nr, v1, v0, u0)
    } else {
        val r0 = divRem128by64Full(u2, u1, v1)
        q0 = refineQhat(r0.quotient, r0.remainder, v1, v0, u0)
    }
    pLo = q0 * v0
    carry = mulHigh64(q0, v0)
    if (u0 < pLo) carry++
    u0 -= pLo
    pLo = q0 * v1
    sum = pLo + carry
    u1 -= sum

    val rem = if (shift > 0) {
        val rshift = 64 - shift
        UInt128((u1 shr shift), (u0 shr shift) or (u1 shl rshift))
    } else {
        UInt128(u1, u0)
    }

    return UInt256(0uL, q2, q1, q0) to rem
}

/**
 * Knuth's "add back" step. When the trial quotient digit came out one too
 * high, we subtracted one divisor too many and the running remainder dipped
 * slightly negative. Adding one copy of the 3-word divisor (v0, v1, v2) back
 * in undoes that, carrying up word by word.
 *
 * The carry that falls out of the top word gets dropped on purpose: it's the
 * borrow the over-subtraction left behind finally coming home, so the two
 * cancel and the remainder is back in range. That's why there's nothing to
 * return.
 */
private inline fun addBack3(
    v0: ULong, v1: ULong, v2: ULong,
    u0: ULong, u1: ULong, u2: ULong,
    setU0: (ULong) -> Unit, setU1: (ULong) -> Unit, setU2: (ULong) -> Unit,
) {
    var s = u0 + v0
    var c = if (s < u0) 1uL else 0uL
    setU0(s)
    s = u1 + v1 + c
    c = if (s < v1 || (c == 1uL && s == v1)) 1uL else 0uL
    setU1(s)
    s = u2 + v2 + c
    setU2(s)
}

/**
 * 256 / 192 division. Requires d2 != 0, so the divisor uses all 3 words.
 */
internal fun knuthDivide4by3(
    u: UInt256, d0: ULong, d1: ULong, d2: ULong,
): Pair<UInt256, UInt256> {
    require(d2 != 0uL) { "High divisor word is zero" }
    val shift = d2.countLeadingZeroBits()

    val v0: ULong; val v1: ULong; val v2: ULong
    var u0: ULong; var u1: ULong; var u2: ULong; var u3: ULong; var u4: ULong

    if (shift > 0) {
        val rshift = 64 - shift
        v2 = (d2 shl shift) or (d1 shr rshift)
        v1 = (d1 shl shift) or (d0 shr rshift)
        v0 = d0 shl shift
        u4 = u.w3 shr rshift
        u3 = (u.w3 shl shift) or (u.w2 shr rshift)
        u2 = (u.w2 shl shift) or (u.w1 shr rshift)
        u1 = (u.w1 shl shift) or (u.w0 shr rshift)
        u0 = u.w0 shl shift
    } else {
        v2 = d2
        v1 = d1
        v0 = d0
        u4 = 0uL; u3 = u.w3; u2 = u.w2; u1 = u.w1; u0 = u.w0
    }

    var pLo: ULong; var pHi: ULong; var sum: ULong; var carry: ULong

    // j=1
    val r1 = divRem128by64Full(u4, u3, v2)
    var q1 = refineQhat(r1.quotient, r1.remainder, v2, v1, u2)
    pLo = q1 * v0
    carry = mulHigh64(q1, v0)
    if (u1 < pLo) carry++
    u1 -= pLo
    pLo = q1 * v1
    pHi = mulHigh64(q1, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u2 < sum) carry++
    u2 -= sum
    pLo = q1 * v2
    pHi = mulHigh64(q1, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u3 < sum) carry++
    u3 -= sum
    if (u4 < carry) {
        q1--
        addBack3(v0, v1, v2, u1, u2, u3,
            { u1 = it }, { u2 = it }, { u3 = it })
    }

    // j=0
    var q0: ULong
    if (u3 >= v2) {
        q0 = ULong.MAX_VALUE
    } else {
        val r0 = divRem128by64Full(u3, u2, v2)
        q0 = refineQhat(r0.quotient, r0.remainder, v2, v1, u1)
    }
    pLo = q0 * v0
    carry = mulHigh64(q0, v0)
    if (u0 < pLo) carry++
    u0 -= pLo
    pLo = q0 * v1
    pHi = mulHigh64(q0, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u1 < sum) carry++
    u1 -= sum
    pLo = q0 * v2
    pHi = mulHigh64(q0, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u2 < sum) carry++
    u2 -= sum
    if (u3 < carry) {
        q0--
        addBack3(v0, v1, v2, u0, u1, u2,
            { u0 = it }, { u1 = it }, { u2 = it })
    }

    val rem = if (shift > 0) {
        val rshift = 64 - shift
        UInt256(0uL,
            u2 shr shift,
            (u1 shr shift) or (u2 shl rshift),
            (u0 shr shift) or (u1 shl rshift))
    } else {
        UInt256(0uL, u2, u1, u0)
    }

    return UInt256(0uL, 0uL, q1, q0) to rem
}

/**
 * 256 / 256 division. Requires d.w3 != 0, so the divisor uses all 4 words.
 */
internal fun knuthDivide4by4(
    u: UInt256, d: UInt256,
): Pair<UInt256, UInt256> {
    require(d.w3 != 0uL) { "High divisor word is zero" }
    val shift = d.w3.countLeadingZeroBits()

    val v0: ULong; val v1: ULong; val v2: ULong; val v3: ULong
    var u0: ULong; var u1: ULong; var u2: ULong; var u3: ULong; var u4: ULong

    if (shift > 0) {
        val rshift = 64 - shift
        v3 = (d.w3 shl shift) or (d.w2 shr rshift)
        v2 = (d.w2 shl shift) or (d.w1 shr rshift)
        v1 = (d.w1 shl shift) or (d.w0 shr rshift)
        v0 = d.w0 shl shift
        u4 = u.w3 shr rshift
        u3 = (u.w3 shl shift) or (u.w2 shr rshift)
        u2 = (u.w2 shl shift) or (u.w1 shr rshift)
        u1 = (u.w1 shl shift) or (u.w0 shr rshift)
        u0 = u.w0 shl shift
    } else {
        v3 = d.w3; v2 = d.w2; v1 = d.w1; v0 = d.w0
        u4 = 0uL; u3 = u.w3; u2 = u.w2; u1 = u.w1; u0 = u.w0
    }

    var pLo: ULong; var pHi: ULong; var sum: ULong; var carry: ULong

    // j=0
    val r0 = divRem128by64Full(u4, u3, v3)
    var q0 = refineQhat(r0.quotient, r0.remainder, v3, v2, u2)
    pLo = q0 * v0
    carry = mulHigh64(q0, v0)
    if (u0 < pLo) carry++
    u0 -= pLo
    pLo = q0 * v1
    pHi = mulHigh64(q0, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u1 < sum) carry++
    u1 -= sum
    pLo = q0 * v2
    pHi = mulHigh64(q0, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u2 < sum) carry++
    u2 -= sum
    pLo = q0 * v3
    pHi = mulHigh64(q0, v3)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u3 < sum) carry++
    u3 -= sum
    if (u4 < carry) {
        q0--
        addBack4(v0, v1, v2, v3, u0, u1, u2, u3,
            { u0 = it }, { u1 = it }, { u2 = it }, { u3 = it })
    }

    val rem = if (shift > 0) {
        val rshift = 64 - shift
        UInt256(
            u3 shr shift,
            (u2 shr shift) or (u3 shl rshift),
            (u1 shr shift) or (u2 shl rshift),
            (u0 shr shift) or (u1 shl rshift),
        )
    } else {
        UInt256(u3, u2, u1, u0)
    }

    return UInt256(0uL, 0uL, 0uL, q0) to rem
}

/**
 * 512 / 128 division. Requires the upper 128 bits of hi to be zero
 * and (hi.w1, hi.w0) < (dHigh, dLow) so the quotient fits in 256 bits.
 */
internal fun knuthDivide8by2(
    lo: UInt256, hi: UInt256, dLow: ULong, dHigh: ULong,
): Pair<UInt256, UInt256> {
    require(hi.w3 == 0uL && hi.w2 == 0uL &&
        (hi.w1 < dHigh || (hi.w1 == dHigh && hi.w0 < dLow))) {
        "Quotient overflow: hi >= divisor"
    }
    val shift = dHigh.countLeadingZeroBits()

    val v0: ULong; val v1: ULong
    var u0: ULong; var u1: ULong; var u2: ULong; var u3: ULong
    var u4: ULong; var u5: ULong

    if (shift > 0) {
        val rshift = 64 - shift
        v1 = (dHigh shl shift) or (dLow shr rshift)
        v0 = dLow shl shift
        u5 = (hi.w1 shl shift) or (hi.w0 shr rshift)
        u4 = (hi.w0 shl shift) or (lo.w3 shr rshift)
        u3 = (lo.w3 shl shift) or (lo.w2 shr rshift)
        u2 = (lo.w2 shl shift) or (lo.w1 shr rshift)
        u1 = (lo.w1 shl shift) or (lo.w0 shr rshift)
        u0 = lo.w0 shl shift
    } else {
        v1 = dHigh
        v0 = dLow
        u5 = hi.w1; u4 = hi.w0
        u3 = lo.w3; u2 = lo.w2; u1 = lo.w1; u0 = lo.w0
    }

    var pLo: ULong; var sum: ULong; var carry: ULong

    // j=6..4 are always 0 because the quotient fits in 4 words.

    // j=3
    var q3: ULong
    if (u5 >= v1) {
        q3 = ULong.MAX_VALUE
        val nr = u4 + v1
        if (nr >= u4) q3 = refineQhat(q3, nr, v1, v0, u3)
    } else {
        val r3 = divRem128by64Full(u5, u4, v1)
        q3 = refineQhat(r3.quotient, r3.remainder, v1, v0, u3)
    }
    pLo = q3 * v0
    carry = mulHigh64(q3, v0)
    if (u3 < pLo) carry++
    u3 -= pLo
    pLo = q3 * v1
    sum = pLo + carry
    u4 -= sum

    // j=2
    var q2: ULong
    if (u4 >= v1) {
        q2 = ULong.MAX_VALUE
        val nr = u3 + v1
        if (nr >= u3) q2 = refineQhat(q2, nr, v1, v0, u2)
    } else {
        val r2 = divRem128by64Full(u4, u3, v1)
        q2 = refineQhat(r2.quotient, r2.remainder, v1, v0, u2)
    }
    pLo = q2 * v0
    carry = mulHigh64(q2, v0)
    if (u2 < pLo) carry++
    u2 -= pLo
    pLo = q2 * v1
    sum = pLo + carry
    u3 -= sum

    // j=1
    var q1: ULong
    if (u3 >= v1) {
        q1 = ULong.MAX_VALUE
        val nr = u2 + v1
        if (nr >= u2) q1 = refineQhat(q1, nr, v1, v0, u1)
    } else {
        val r1 = divRem128by64Full(u3, u2, v1)
        q1 = refineQhat(r1.quotient, r1.remainder, v1, v0, u1)
    }
    pLo = q1 * v0
    carry = mulHigh64(q1, v0)
    if (u1 < pLo) carry++
    u1 -= pLo
    pLo = q1 * v1
    sum = pLo + carry
    u2 -= sum

    // j=0
    var q0: ULong
    if (u2 >= v1) {
        q0 = ULong.MAX_VALUE
        val nr = u1 + v1
        if (nr >= u1) q0 = refineQhat(q0, nr, v1, v0, u0)
    } else {
        val r0 = divRem128by64Full(u2, u1, v1)
        q0 = refineQhat(r0.quotient, r0.remainder, v1, v0, u0)
    }
    pLo = q0 * v0
    carry = mulHigh64(q0, v0)
    if (u0 < pLo) carry++
    u0 -= pLo
    pLo = q0 * v1
    sum = pLo + carry
    u1 -= sum

    val rem = if (shift > 0) {
        val rshift = 64 - shift
        UInt256(0uL, 0uL, u1 shr shift, (u0 shr shift) or (u1 shl rshift))
    } else {
        UInt256(0uL, 0uL, u1, u0)
    }
    return UInt256(q3, q2, q1, q0) to rem
}

/**
 * 512 / 192 division. Requires hi.w3 == 0 and
 * (hi.w2, hi.w1, hi.w0) < (d2, d1, d0) so the quotient fits in 256 bits.
 */
internal fun knuthDivide8by3(
    lo: UInt256, hi: UInt256, d0: ULong, d1: ULong, d2: ULong,
): Pair<UInt256, UInt256> {
    require(hi.w3 == 0uL &&
        (hi.w2 < d2 || (hi.w2 == d2 &&
            (hi.w1 < d1 || (hi.w1 == d1 && hi.w0 < d0))))) {
        "Quotient overflow: hi >= divisor"
    }
    val shift = d2.countLeadingZeroBits()

    val v0: ULong; val v1: ULong; val v2: ULong
    var u0: ULong; var u1: ULong; var u2: ULong; var u3: ULong
    var u4: ULong; var u5: ULong; var u6: ULong

    if (shift > 0) {
        val rshift = 64 - shift
        v2 = (d2 shl shift) or (d1 shr rshift)
        v1 = (d1 shl shift) or (d0 shr rshift)
        v0 = d0 shl shift
        u6 = (hi.w2 shl shift) or (hi.w1 shr rshift)
        u5 = (hi.w1 shl shift) or (hi.w0 shr rshift)
        u4 = (hi.w0 shl shift) or (lo.w3 shr rshift)
        u3 = (lo.w3 shl shift) or (lo.w2 shr rshift)
        u2 = (lo.w2 shl shift) or (lo.w1 shr rshift)
        u1 = (lo.w1 shl shift) or (lo.w0 shr rshift)
        u0 = lo.w0 shl shift
    } else {
        v2 = d2
        v1 = d1
        v0 = d0
        u6 = hi.w2; u5 = hi.w1; u4 = hi.w0
        u3 = lo.w3; u2 = lo.w2; u1 = lo.w1; u0 = lo.w0
    }

    var pLo: ULong; var pHi: ULong; var sum: ULong; var carry: ULong

    // j=5,4 are always 0 because the quotient fits in 4 words.

    // j=3
    var q3: ULong
    if (u6 >= v2) {
        q3 = ULong.MAX_VALUE
    } else {
        val r3 = divRem128by64Full(u6, u5, v2)
        q3 = refineQhat(r3.quotient, r3.remainder, v2, v1, u4)
    }
    pLo = q3 * v0
    carry = mulHigh64(q3, v0)
    if (u3 < pLo) carry++
    u3 -= pLo
    pLo = q3 * v1
    pHi = mulHigh64(q3, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u4 < sum) carry++
    u4 -= sum
    pLo = q3 * v2
    pHi = mulHigh64(q3, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u5 < sum) carry++
    u5 -= sum
    if (u6 < carry) {
        q3--
        addBack3(v0, v1, v2, u3, u4, u5,
            { u3 = it }, { u4 = it }, { u5 = it })
    }

    // j=2
    var q2: ULong
    if (u5 >= v2) {
        q2 = ULong.MAX_VALUE
    } else {
        val r2 = divRem128by64Full(u5, u4, v2)
        q2 = refineQhat(r2.quotient, r2.remainder, v2, v1, u3)
    }
    pLo = q2 * v0
    carry = mulHigh64(q2, v0)
    if (u2 < pLo) carry++
    u2 -= pLo
    pLo = q2 * v1
    pHi = mulHigh64(q2, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u3 < sum) carry++
    u3 -= sum
    pLo = q2 * v2
    pHi = mulHigh64(q2, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u4 < sum) carry++
    u4 -= sum
    if (u5 < carry) {
        q2--
        addBack3(v0, v1, v2, u2, u3, u4,
            { u2 = it }, { u3 = it }, { u4 = it })
    }

    // j=1
    var q1: ULong
    if (u4 >= v2) {
        q1 = ULong.MAX_VALUE
    } else {
        val r1 = divRem128by64Full(u4, u3, v2)
        q1 = refineQhat(r1.quotient, r1.remainder, v2, v1, u2)
    }
    pLo = q1 * v0
    carry = mulHigh64(q1, v0)
    if (u1 < pLo) carry++
    u1 -= pLo
    pLo = q1 * v1
    pHi = mulHigh64(q1, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u2 < sum) carry++
    u2 -= sum
    pLo = q1 * v2
    pHi = mulHigh64(q1, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u3 < sum) carry++
    u3 -= sum
    if (u4 < carry) {
        q1--
        addBack3(v0, v1, v2, u1, u2, u3,
            { u1 = it }, { u2 = it }, { u3 = it })
    }

    // j=0
    var q0: ULong
    if (u3 >= v2) {
        q0 = ULong.MAX_VALUE
    } else {
        val r0 = divRem128by64Full(u3, u2, v2)
        q0 = refineQhat(r0.quotient, r0.remainder, v2, v1, u1)
    }
    pLo = q0 * v0
    carry = mulHigh64(q0, v0)
    if (u0 < pLo) carry++
    u0 -= pLo
    pLo = q0 * v1
    pHi = mulHigh64(q0, v1)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u1 < sum) carry++
    u1 -= sum
    pLo = q0 * v2
    pHi = mulHigh64(q0, v2)
    sum = pLo + carry
    carry = pHi + if (sum < pLo) 1uL else 0uL
    if (u2 < sum) carry++
    u2 -= sum
    if (u3 < carry) {
        q0--
        addBack3(v0, v1, v2, u0, u1, u2,
            { u0 = it }, { u1 = it }, { u2 = it })
    }

    val rem = if (shift > 0) {
        val rshift = 64 - shift
        UInt256(0uL,
            u2 shr shift,
            (u1 shr shift) or (u2 shl rshift),
            (u0 shr shift) or (u1 shl rshift))
    } else {
        UInt256(0uL, u2, u1, u0)
    }
    return UInt256(q3, q2, q1, q0) to rem
}

/**
 * Checks the next divisor word to tighten the trial quotient from "off by
 * at most 2" down to "off by at most 1".
 */
private inline fun refineQhat(
    qhat0: ULong, rhat0: ULong,
    vTop: ULong, vNext: ULong, uPrev: ULong,
): ULong {
    var qhat = qhat0
    var rhat = rhat0
    while (true) {
        val qvHi = mulHigh64(qhat, vNext)
        val qvLo = qhat * vNext
        if (qvHi > rhat || (qvHi == rhat && qvLo > uPrev)) {
            qhat--
            val newRhat = rhat + vTop
            if (newRhat < rhat) break
            rhat = newRhat
        } else break
    }
    return qhat
}

/**
 * Same "add back" as addBack3, just one word wider: it runs when the trial
 * quotient came out one too high, so folding one copy of the 4-word divisor
 * (v0..v3) back in walks the remainder into range.
 *
 * The top-word carry is dropped for the same reason, it's the borrow from
 * over-subtracting coming home to cancel, so there's nothing to return.
 */
private inline fun addBack4(
    v0: ULong, v1: ULong, v2: ULong, v3: ULong,
    u0: ULong, u1: ULong, u2: ULong, u3: ULong,
    setU0: (ULong) -> Unit, setU1: (ULong) -> Unit,
    setU2: (ULong) -> Unit, setU3: (ULong) -> Unit,
) {
    var s = u0 + v0
    var c = if (s < u0) 1uL else 0uL
    setU0(s)
    s = u1 + v1 + c
    c = if (s < v1 || (c == 1uL && s == v1)) 1uL else 0uL
    setU1(s)
    s = u2 + v2 + c
    c = if (s < v2 || (c == 1uL && s == v2)) 1uL else 0uL
    setU2(s)
    s = u3 + v3 + c
    setU3(s)
}
