package io.github.gmulders.denary

import io.github.gmulders.denary.codec.*
import io.github.gmulders.denary.comparison.compareByValue
import io.github.gmulders.denary.comparison.compareTotal
import io.github.gmulders.denary.comparison.compareTotalMag
import io.github.gmulders.denary.comparison.ieeeEquals
import io.github.gmulders.denary.internal.*
import io.github.gmulders.denary.quantize.fromDoubleImpl
import io.github.gmulders.denary.quantize.fromFloatImpl
import io.github.gmulders.denary.string.*

/**
 * A decimal floating-point number with up to 34 significant digits (IEEE 754 decimal128).
 *
 * A finite value is `(-1)^sign * coefficient * 10^exponent`, where the
 * coefficient is a whole number of at most 34 digits and the exponent lies
 * between -6176 and 6111. So `12.50` is the coefficient 1250 with exponent -2,
 * and `1E+3` is the coefficient 1 with exponent 3.
 *
 * Because the value is built on powers of ten, a number written in decimal is
 * stored exactly, as long as it fits in 34 digits. That is the big difference
 * from a [Double], which has no exact form for `0.1`:
 * ```
 * "0.1".toDecimal128() + "0.2".toDecimal128()   // 0.3
 * 0.1 + 0.2                                     // 0.30000000000000004
 * ```
 *
 * Besides finite numbers there are two infinities and two kinds of NaN, quiet
 * and signaling. A NaN can carry a payload of up to 33 digits. Zero has a sign
 * too, so `-0` exists next to `0`.
 *
 * Numerically equal values can still have different exponents. Such a group
 * of values is called a cohort. `1`, `1.0` and `1.00` are in the same cohort:
 * they are equal, also under `==`, but they are stored differently and print
 * differently. (Binary floating point has no cohorts, because there a normal
 * number always starts with a hidden 1, and so every number has exactly one
 * form.) Each operation picks the exponent of its result by a rule. Use
 * [exponent] to see the difference, or [TotalOrder] to sort by it.
 * ```
 * "1.00".toDecimal128() == "1".toDecimal128()   // true
 * "1.00".toDecimal128().exponent                // -2
 * ```
 *
 * ## Creating values
 * To get a [Decimal128] from text, use [parse], or [parseOrNull] when the text
 * may not be a number. To get one from a number, use [fromInt], [fromLong],
 * [fromULong], etc. To get one from a [Double] or [Float], use [fromDouble] or
 * [fromFloat]. These convert the exact binary value, as the example below
 * shows. The same conversions exist as extensions, such as
 * `"12.50".toDecimal128()` and `42.toDecimal128()`.
 * ```
 * Decimal128.parse("12.50")      // 12.50
 * Decimal128.fromInt(42)         // 42
 * Decimal128.fromDouble(0.1)     // 0.1000000000000000055511151231257827
 * ```
 *
 * ## Calculating
 * The plain operators round half-even and throw the signals away:
 * ```
 * val total = "19.99".toDecimal128() * 3        // 59.97
 * ```
 * Inside `decimal { ... }` every operation uses the same context and writes
 * to the same status, so afterwards you can see what happened:
 * ```
 * val status = Decimal128Status()
 * val third = decimal(status = status) { parse("1") / parse("3") }
 * // third is 0.3333333333333333333333333333333333
 * status.isRaised(Signal.INEXACT)               // true
 * ```
 * Every operation also exists as a plain function with the context and the
 * status as arguments, such as `add(x, y, ctx, status)`.
 *
 * ## Encodings
 * IEEE 754 defines two 128-bit encodings for decimal128. BID stores the
 * coefficient as a binary integer and is what most software uses. DPD packs
 * it three decimal digits per 10 bits and is what IBM hardware uses. Use
 * [toBits] and [fromBits] for BID, and [toDpdBits] and [fromDpdBits] for DPD.
 * ```
 * val (hi, lo) = x.toBits()
 * Decimal128.fromBits(hi, lo) == x              // true
 * ```
 */
class Decimal128 internal constructor(
    // The constructor does not check its arguments, so every caller must keep
    // these invariants:
    // - FINITE: coefficient in [0, 10^34), exponent in [MIN_EXPONENT, MAX_EXPONENT]
    // - INFINITY: coefficient 0, exponent 0
    // - QNAN/SNAN: payload (held in the coefficient) in [0, 10^33), exponent 0
    // The sign is free for every kind, so -0 and -NaN exist.
    internal val kind: Kind,
    internal val sign: Boolean,
    /**
     * The exponent of the value, as in `coefficient * 10^exponent`, so `12.50` has exponent -2.
     *
     * This is the unbiased exponent. The encodings store it with [BIAS] added. For an
     * infinity or a NaN it is 0.
     */
    @Ieee754("3.3")
    val exponent: Int,
    // We keep the coefficient as two ULongs instead of a UInt128. A UInt128
    // would be an extra object for every value, and so more work for the GC.
    internal val coeffHi: ULong,
    internal val coeffLo: ULong,
    // `true` unless the value was decoded from a non-canonical encoding.
    private val canonical: Boolean = true,
) : Comparable<Decimal128> {

    /** Build from a [UInt128] coefficient. */
    internal constructor(
        kind: Kind,
        sign: Boolean,
        exponent: Int,
        coefficient: UInt128,
        canonical: Boolean = true,
    ) : this(kind, sign, exponent, coefficient.high, coefficient.low, canonical)

    /** The coefficient as a [UInt128]. A new UInt128 is allocated on each read. */
    internal val internalCoefficient: UInt128 get() = UInt128(coeffHi, coeffLo)

    internal val coefficientIsZero: Boolean get() = coeffHi == 0uL && coeffLo == 0uL

    internal fun coefficientToUInt256(): UInt256 = UInt256(0uL, 0uL, coeffHi, coeffLo)

    internal fun coefficientDigits(): Int = decimalDigits(coeffHi, coeffLo)

    internal enum class Kind { FINITE, INFINITY, QNAN, SNAN }

    /**
     * A comparator that orders values by the total order.
     *
     * Unlike [equals], it distinguishes `1` from `1.00`.
     *
     * @see io.github.gmulders.denary.comparison.totalOrder
     */
    @Extension
    object TotalOrder : Comparator<Decimal128> {
        @Extension
        override fun compare(a: Decimal128, b: Decimal128): Int = compareTotal(a, b)
    }

    /**
     * A comparator that orders values by the total order of the magnitudes.
     *
     * Unlike [equals], it distinguishes `1` from `1.00`.
     *
     * @see io.github.gmulders.denary.comparison.totalOrderMag
     */
    @Extension
    object TotalOrderMag : Comparator<Decimal128> {
        @Extension
        override fun compare(a: Decimal128, b: Decimal128): Int = compareTotalMag(a, b)
    }

    companion object {
        /** Exponent bias. */
        @Ieee754("3.6", "3.5.2")
        const val BIAS = 6176

        /** The radix of the format, which is ten. */
        @Ieee754("5.7.2", operations = ["radix"])
        const val RADIX = 10

        /**
         * `true` if the library conforms to IEEE 754-1985.
         *
         * It does not, because that edition only has binary formats.
         */
        @Ieee754("5.7.1", operations = ["is754version1985"])
        const val IS_754_VERSION_1985 = false

        /**
         * `true` if the library conforms to IEEE 754-2008.
         *
         * It does not, because it follows the 2019 edition where the two differ.
         * For example, 2019 dropped `minNum` and `maxNum` and added
         * [minimum][io.github.gmulders.denary.comparison.minimum] and its siblings.
         */
        @Ieee754("5.7.1", operations = ["is754version2008"])
        const val IS_754_VERSION_2008 = false

        /** `true` if the library conforms to IEEE 754-2019, which it does. */
        @Ieee754("5.7.1", operations = ["is754version2019"])
        const val IS_754_VERSION_2019 = true

        /** Maximum number of decimal digits in the coefficient. */
        @Ieee754("3.3")
        const val PRECISION = 34

        /** Maximum adjusted exponent, see [adjustedExponent]. */
        @Ieee754("3.3")
        const val EMAX = 6144

        /** Minimum adjusted exponent for normal values, see [adjustedExponent]. */
        @Ieee754("3.3")
        const val EMIN = 1 - EMAX

        /** Maximum biased exponent. */
        internal const val MAX_BIASED_EXP = 2 * EMAX - 1

        /**
         * The smallest value of [exponent], -6176. Not to be confused with [EMIN],
         * which is about the adjusted exponent.
         */
        internal const val MIN_EXPONENT = -BIAS

        /** The largest value of [exponent], 6111. */
        internal const val MAX_EXPONENT = MAX_BIASED_EXP - BIAS

        /** Positive infinity (+Inf). */
        @Ieee754("3.3")
        val POSITIVE_INFINITY: Decimal128  = Decimal128(Kind.INFINITY, false, 0,            UInt128.ZERO)

        /** Negative infinity (-Inf). */
        @Ieee754("3.3")
        val NEGATIVE_INFINITY: Decimal128  = Decimal128(Kind.INFINITY, true,  0,            UInt128.ZERO)

        /** Quiet NaN (not-a-number). */
        @Ieee754("3.3")
        val NaN: Decimal128                = Decimal128(Kind.QNAN,     false, 0,            UInt128.ZERO)

        /** Signaling NaN. */
        @Ieee754("3.3")
        val SIGNALING_NAN: Decimal128      = Decimal128(Kind.SNAN,     false, 0,            UInt128.ZERO)

        /** Positive zero (+0). */
        @Ieee754("3.3")
        val ZERO: Decimal128               = Decimal128(Kind.FINITE,   false, 0,            UInt128.ZERO)

        /** Negative zero (-0). */
        @Ieee754("3.3")
        val NEGATIVE_ZERO: Decimal128      = Decimal128(Kind.FINITE,   true,  0,            UInt128.ZERO)

        /** Positive zero with the smallest exponent, 0E-6176. */
        @Extension
        val TINY_ZERO: Decimal128          = Decimal128(Kind.FINITE,   false, MIN_EXPONENT, UInt128.ZERO)

        /** Negative zero with the smallest exponent, -0E-6176. */
        @Extension
        val NEGATIVE_TINY_ZERO: Decimal128 = Decimal128(Kind.FINITE,   true,  MIN_EXPONENT, UInt128.ZERO)

        /** The value 1. */
        @Extension
        val ONE: Decimal128                = Decimal128(Kind.FINITE,   false, 0,            UInt128.ONE)

        /** The value -1. */
        @Extension
        val NEGATIVE_ONE: Decimal128       = Decimal128(Kind.FINITE,   true,  0,            UInt128.ONE)

        /** The value 10. */
        @Extension
        val TEN: Decimal128                = Decimal128(Kind.FINITE,   false, 0,            UInt128.TEN)

        /** Largest finite value (9999...9 * 10^6111). */
        @Ieee754("3.3")
        val MAX_VALUE: Decimal128          = Decimal128(Kind.FINITE,   false, MAX_EXPONENT, UInt128.MAX_COEFFICIENT)

        /** Most negative finite value (-MAX_VALUE). */
        @Ieee754("3.3")
        val NEGATIVE_MAX_VALUE: Decimal128 = Decimal128(Kind.FINITE,   true,  MAX_EXPONENT, UInt128.MAX_COEFFICIENT)

        /** Smallest positive subnormal value (1 * 10^-6176). */
        @Ieee754("3.3")
        val MIN_VALUE: Decimal128          = Decimal128(Kind.FINITE,   false, MIN_EXPONENT, UInt128.ONE)

        /** Smallest positive normal value (10^33 * 10^-6176 = 10^-6143). */
        @Ieee754("3.3")
        val MIN_NORMAL: Decimal128         = Decimal128(Kind.FINITE,   false, MIN_EXPONENT, UInt128.POWERS_OF_TEN[PRECISION - 1])

        /** Decode a 128-bit BID encoding. Delegates to the codec. */
        @Ieee754("5.5.2", "3.5.2", operations = ["decodeBinary"])
        fun fromBits(hi: ULong, lo: ULong): Decimal128 = decodeBid(hi, lo)

        /** Decode a 128-bit DPD encoding. Delegates to the codec. */
        @Ieee754("5.5.2", "3.5.2", operations = ["decodeDecimal"])
        fun fromDpdBits(hi: ULong, lo: ULong): Decimal128 = decodeDpd(hi, lo)

        /**
         * Decode a 32 hex digits BID encoding.
         *
         * @throws NumberFormatException when the string is not exactly 32 hex digits.
         */
        @Extension
        fun fromHexString(hex: String): Decimal128 = decodeBidHex(hex)

        /**
         * Decode a 32 hex digits DPD encoding.
         *
         * @throws NumberFormatException when the string is not exactly 32 hex digits.
         */
        @Extension
        fun fromDpdHexString(hex: String): Decimal128 = decodeDpdHex(hex)

        /**
         * Build a FINITE Decimal128 from sign, biased exponent, and
         * coefficient.
         *
         * The coefficient must be < 10^34; the biased exponent must be in
         * `[0, MAX_BIASED_EXP]`.
         */
        internal fun pack(sign: Boolean, biasedExp: Int, coefficient: UInt128): Decimal128 {
            require(biasedExp in 0..MAX_BIASED_EXP) { "Exponent out of range: $biasedExp" }
            require(coefficient < UInt128.TEN_POW_34) { "Coefficient >= 10^34" }
            return Decimal128(Kind.FINITE, sign, biasedExp - BIAS, coefficient)
        }

        /**
         * Create from unbiased exponent and coefficient.
         *
         * `value = (-1)^sign * coefficient * 10^exponent`
         *
         * @throws [IllegalArgumentException] if the exponent is outside the
         *   representable range, or the coefficient is 10^34 or larger.
         */
        @Extension
        fun of(sign: Boolean, exponent: Int, coefficientHigh: ULong, coefficientLow: ULong): Decimal128 {
            val biased = exponent + BIAS
            require(biased in 0..MAX_BIASED_EXP) {
                "Exponent $exponent out of representable range [$MIN_EXPONENT, $MAX_EXPONENT]"
            }
            return pack(sign, biased, UInt128(coefficientHigh, coefficientLow))
        }

        /** Create from an [Int]. */
        @Ieee754("5.4.1", operations = ["convertFromInt"])
        fun fromInt(value: Int): Decimal128 = fromLong(value.toLong())

        /** Create from a [Long]. */
        @Ieee754("5.4.1", operations = ["convertFromInt"])
        fun fromLong(value: Long): Decimal128 {
            if (value in -1L..20L) return INT_CACHE[(value + 1).toInt()]
            val sign = value < 0
            val absVal = when {
                value == Long.MIN_VALUE -> 9223372036854775808uL  // 2^63
                sign -> (-value).toULong()
                else -> value.toULong()
            }
            return pack(sign, BIAS, UInt128.of(absVal))
        }

        /** Create from a [UInt]. */
        @Ieee754("5.4.1", operations = ["convertFromInt"])
        fun fromUInt(value: UInt): Decimal128 = fromULong(value.toULong())

        /** Create from a [ULong]. */
        @Ieee754("5.4.1", operations = ["convertFromInt"])
        fun fromULong(value: ULong): Decimal128 = pack(false, BIAS, UInt128.of(value))

        /**
         * Create from a [Double].
         *
         * The exact binary value is converted to decimal, and rounded to 34
         * digits when it has more.
         */
        @Ieee754("5.4.2", operations = ["convertFormat"])
        fun fromDouble(
            d: Double,
            ctx: Decimal128Context = Decimal128Context.DEFAULT,
            status: Decimal128Status? = null,
        ): Decimal128 =
            withTraps(ctx, status) { signals -> fromDoubleImpl(d, ctx.roundingMode, signals) }

        /**
         * Create from a [Float].
         *
         * The exact binary value is converted to decimal, and rounded to 34
         * digits when it has more.
         */
        @Ieee754("5.4.2", operations = ["convertFormat"])
        fun fromFloat(
            f: Float,
            ctx: Decimal128Context = Decimal128Context.DEFAULT,
            status: Decimal128Status? = null,
        ): Decimal128 =
            withTraps(ctx, status) { signals -> fromFloatImpl(f, ctx.roundingMode, signals) }

        private val INT_CACHE: Array<Decimal128> = Array(22) { i ->
            val v = i - 1 // -1..20
            Decimal128(Kind.FINITE, v < 0, 0, UInt128.of(if (v < 0) (-v).toULong() else v.toULong()))
        }

        /**
         * Parse a decimal string, and throw when it is not a number.
         *
         * The string has one of these forms, where the letters may be in
         * lowercase or uppercase:
         * ```
         * [+|-]digits[.digits][E[+|-]digits]
         * [+|-]Inf
         * [+|-]Infinity
         * [+|-]NaN[digits]
         * [+|-]sNaN[digits]
         * ```
         * The digits before or after the point may be left out, but not both.
         * The digits after a NaN are its payload, at most 33 of them.
         *
         * Examples:
         * ```
         * 12
         * -12.50
         * .5
         * 5.
         * 1.2E+3
         * 1e-7
         * +Inf
         * -infinity
         * NaN
         * sNaN42
         * ```
         *
         * More than 34 digits are rounded, and so is a number too large or too
         * small for the format, so `1E+9999` gives infinity. Use the overload
         * with a context and a status to see or trap that, and [parseOrNull] to
         * get `null` instead of an exception.
         *
         * @throws NumberFormatException when the string is not a number.
         */
        @Ieee754("5.4.2", "5.12", "5.12.2", operations = ["convertFromDecimalCharacter"])
        fun parse(s: String): Decimal128 = parseImpl(s) ?: throw notANumber(s)

        /**
         * Parse a decimal string under the given [ctx] and [status].
         *
         * It accepts the same forms as [parse]. A string that is not a number
         * still throws, because that is a bug in the input and not an
         * arithmetic result.
         *
         * @throws NumberFormatException when the string is not a number.
         */
        @Ieee754("5.4.2", "5.12", "5.12.2", operations = ["convertFromDecimalCharacter"])
        fun parse(
            s: String,
            ctx: Decimal128Context,
            status: Decimal128Status? = null,
        ): Decimal128 =
            withTraps(ctx, status) { signals -> parseImpl(s, ctx.roundingMode, signals) } ?: throw notANumber(s)

        /**
         * Parse a decimal string and return `null` when it is not a number.
         *
         * It accepts the same forms as [parse].
         */
        @Extension
        fun parseOrNull(s: String): Decimal128? = parseImpl(s)

        /**
         * Parse a decimal string under the given [ctx] and [status], and return
         * `null` when it is not a number.
         *
         * It accepts the same forms as [parse].
         */
        @Extension
        fun parseOrNull(
            s: String,
            ctx: Decimal128Context,
            status: Decimal128Status? = null,
        ): Decimal128? =
            withTraps(ctx, status) { signals -> parseImpl(s, ctx.roundingMode, signals) }

        // The string can be megabytes long, so we only quote the start of it.
        private fun notANumber(s: String): NumberFormatException {
            val shown = if (s.length <= 40) s else s.substring(0, 40) + "..."
            return NumberFormatException("Not a decimal number: \"$shown\"")
        }
    }

    /** `true` if the sign bit is set. */
    @Ieee754("5.7.2", operations = ["isSignMinus"])
    val isNegative: Boolean get() = sign

    /** `true` if this is +0 or -0. */
    @Ieee754("5.7.2")
    val isZero: Boolean get() = kind == Kind.FINITE && coefficientIsZero

    /** `true` if this represents +Infinity. */
    @Extension
    val isPositiveInfinity: Boolean get() = kind == Kind.INFINITY && !sign

    /** `true` if this represents -Infinity. */
    @Extension
    val isNegativeInfinity: Boolean get() = kind == Kind.INFINITY && sign

    /** `true` if this represents ±Infinity. */
    @Ieee754("5.7.2")
    val isInfinite: Boolean get() = kind == Kind.INFINITY

    /** `true` if this represents a NaN (quiet or signaling). */
    @Ieee754("5.7.2")
    val isNaN: Boolean get() = kind == Kind.QNAN || kind == Kind.SNAN

    /** `true` if this represents a quiet NaN. */
    @Extension
    val isQuietNaN: Boolean get() = kind == Kind.QNAN

    /** `true` if this represents a signaling NaN. */
    @Ieee754("5.7.2", operations = ["isSignaling"])
    val isSignalingNaN: Boolean get() = kind == Kind.SNAN

    /** `true` if this is a finite number (not NaN, not Infinity). */
    @Ieee754("5.7.2")
    val isFinite: Boolean get() = kind == Kind.FINITE

    /** `true` if finite, non-zero, and not subnormal. */
    @Ieee754("5.7.2")
    val isNormal: Boolean
        get() = kind == Kind.FINITE && !coefficientIsZero && !isSubnormal

    /** `true` if the source encoding was canonical. */
    @Ieee754("5.7.2")
    val isCanonical: Boolean get() = canonical

    /** The biased exponent. Only meaningful for finite numbers. */
    @Extension
    val biasedExponent: Int get() = exponent + BIAS

    /**
     * The exponent in scientific notation, so 1 for `12.50` (`1.250E+1`).
     *
     * For a finite non-zero value this is `logB` as an `Int`. For zero,
     * infinity and NaN the number has no meaning.
     */
    @Extension
    val adjustedExponent: Int
        get() = exponent + coefficientDigits() - 1

    /**
     * The high 64 bits of the coefficient, or 0 for non-finite values.
     *
     * Pair this with [coefficientLow] and [exponent] to inspect the value, or
     * to rebuild it with [of].
     */
    @Extension
    val coefficientHigh: ULong get() = if (kind == Kind.FINITE) coeffHi else 0uL

    /** The low 64 bits of the coefficient, or 0 for non-finite values. */
    @Extension
    val coefficientLow: ULong get() = if (kind == Kind.FINITE) coeffLo else 0uL

    /**
     * Compare by value: `1` equals `1.00`, `-0` equals `+0`, and all NaNs are
     * equal and sort highest.
     *
     * This is the Kotlin collection rule, the one `sorted()` and the operators
     * `<` and `>` use. It differs from IEEE 754 only for NaN, which IEEE leaves
     * unordered: here `1 < NaN` is `true`, and in IEEE it is `false`.
     *
     * @see ieeeEquals for IEEE equality, where NaN is unequal to everything
     */
    @Extension
    override fun compareTo(other: Decimal128): Int = compareByValue(other)

    /**
     * Convert to String.
     *
     * Uses scientific notation (e.g. `1.2E+20`) when the exponent is positive
     * or the adjusted exponent is less than -6; plain notation (e.g. `0.0012`)
     * otherwise.
     */
    @Extension
    override fun toString(): String = toScientificString()

    /**
     * `true` if [other] has the same value, with the same rules as [compareTo].
     *
     * That is what lets a [Decimal128] work as a set or map key.
     *
     * @see ieeeEquals
     */
    @Extension
    override fun equals(other: Any?): Boolean {
        if (other !is Decimal128) return false
        if (other === this) return true
        return compareTo(other) == 0
    }

    /**
     * A hash code that agrees with [equals]: we strip trailing zeros first, so
     * equal values like `1.0` and `1.00` hash alike, `-0` and `+0` hash alike,
     * and all NaNs share one hash.
     */
    @Extension
    override fun hashCode(): Int =
        if (isNaN) {
            Int.MAX_VALUE
        } else if (kind != Kind.FINITE) {
            if (sign) -2 else 2
        } else if (isZero) {
            0
        } else {
            var coeff = internalCoefficient
            var exp = exponent
            do {
                coeff = coeff.divExact10() ?: break
                exp++
            } while (true)
            var h = coeff.hashCode()
            h = 31 * h + exp.hashCode()
            if (isNegative) h = -h
            h
        }

    /**
     * Convert a signaling NaN to its quiet counterpart, preserving sign and
     * payload.
     *
     * A quiet NaN is returned unchanged. The receiver must be a NaN; callers
     * are expected to guard with [isNaN].
     *
     * @throws IllegalArgumentException if this is not a NaN.
     */
    @Extension
    fun quietNaN(): Decimal128 {
        require(isNaN) { "quietNaN called on non-NaN value" }
        return if (kind == Kind.SNAN) Decimal128(Kind.QNAN, sign, 0, coeffHi, coeffLo) else toCanonical()
    }

    /**
     * Return this value with [isCanonical] set to `true`.
     *
     * An operation that returns one of its operands goes through here,
     * because a result is always canonical.
     */
    internal fun toCanonical(): Decimal128 =
        if (canonical) this else Decimal128(kind, sign, exponent, coeffHi, coeffLo)

    /**
     * `true` if this is finite and non-zero, but smaller in magnitude than
     * [MIN_NORMAL].
     */
    @Ieee754("5.7.2")
    val isSubnormal: Boolean
        get() = kind == Kind.FINITE && !coefficientIsZero && adjustedExponent < EMIN

    /** Returns the classification of this value. */
    @Ieee754("5.7.2", operations = ["class"])
    fun classify(): Decimal128Class = when {
        isSignalingNaN -> Decimal128Class.SIGNALING_NAN
        isQuietNaN -> Decimal128Class.QUIET_NAN
        isNegativeInfinity -> Decimal128Class.NEGATIVE_INFINITY
        isPositiveInfinity -> Decimal128Class.POSITIVE_INFINITY
        isZero && isNegative -> Decimal128Class.NEGATIVE_ZERO
        isZero -> Decimal128Class.POSITIVE_ZERO
        isSubnormal && isNegative -> Decimal128Class.NEGATIVE_SUBNORMAL
        isSubnormal -> Decimal128Class.POSITIVE_SUBNORMAL
        isNegative -> Decimal128Class.NEGATIVE_NORMAL
        else -> Decimal128Class.POSITIVE_NORMAL
    }

    /**
     * `true` if this and [other] share the same exponent.
     *
     * Two NaNs or two Infinities always match.
     */
    @Ieee754("5.7.3")
    fun sameQuantum(other: Decimal128): Boolean = when {
        this.isNaN && other.isNaN -> true
        this.isInfinite && other.isInfinite -> true
        this.isFinite && other.isFinite -> this.exponent == other.exponent
        else -> false
    }

    /**
     * Copy with the sign flipped, quietly.
     *
     * The IEEE 754-2019 section 5.5.1 sign-bit flip: it touches only the sign,
     * raises nothing, and leaves a signaling NaN signaling.
     */
    @Ieee754("5.5.1")
    fun negate(): Decimal128 = Decimal128(kind, !sign, exponent, coeffHi, coeffLo)

    /**
     * Copy with the sign cleared, quietly.
     *
     * The IEEE 754-2019 section 5.5.1 sign-bit clear: it touches only the sign,
     * raises nothing, and leaves a signaling NaN signaling.
     */
    @Ieee754("5.5.1")
    fun abs(): Decimal128 = Decimal128(kind, false, exponent, coeffHi, coeffLo)

    /**
     * Copy with the sign taken from [other], quietly.
     *
     * The IEEE 754-2019 section 5.5.1 sign-bit copy: it touches only the sign,
     * raises nothing, and leaves a signaling NaN signaling.
     */
    @Ieee754("5.5.1")
    fun copySign(other: Decimal128): Decimal128 =
        Decimal128(kind, other.sign, exponent, coeffHi, coeffLo)

    /**
     * Encode this Decimal128 as the 128-bit BID encoding, returned as (hi, lo).
     *
     * The inverse of [fromBits].
     */
    @Ieee754("5.5.2", "3.5.2", operations = ["encodeBinary"])
    fun toBits(): Pair<ULong, ULong> = encodeBidBits()

    /**
     * Encode this Decimal128 as the 128-bit DPD encoding, returned as (hi, lo).
     *
     * The inverse of [fromDpdBits].
     */
    @Ieee754("5.5.2", "3.5.2", operations = ["encodeDecimal"])
    fun toDpdBits(): Pair<ULong, ULong> = encodeDpdBits()

    /**
     * Encode this Decimal128 as a 32-character lowercase hex string
     * representing the 128-bit BID encoding.
     */
    @Extension
    fun toHexString(): String = encodeBidHex()

    /**
     * Encode this Decimal128 as a 32-character lowercase hex string
     * representing the 128-bit DPD encoding.
     */
    @Extension
    fun toDpdHexString(): String = encodeDpdHex()
}
