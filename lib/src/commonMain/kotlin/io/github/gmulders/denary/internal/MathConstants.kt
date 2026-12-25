package io.github.gmulders.denary.internal

import io.github.gmulders.denary.*

internal const val WORKING_SCALE = 40
internal const val EXTENDED_SCALE = 76

// The maximum value of |ln(x)| is about 14200 (ln(1E-6176) ~= -14221). With 72
// digits after the point that still fits in a UInt256.
internal const val LN_SUM_SCALE = 72

// The digits of lnScaled we count on. Its polynomial for ln(1 + u) / u is good
// to 3.5e-63, see LnTables.kt.
internal const val LN_GOOD_DIGITS = 62

// sin, cos and tan reduce x with Cody-Waite, which writes x with 40 digits
// after the point in a UInt256. That only fits while x is below 10^37, so an
// adjusted exponent of 36 at most. Larger x use Payne-Hanek reduction.
internal const val CODY_WAITE_TOP_ADJUSTED_EXP = UInt256.MAX_DIGITS - WORKING_SCALE - 1

// Past this adjusted exponent atan, atanPi and atan2 are so close to their
// limits that we can just return the limit directly.
internal const val ATAN_HALF_PI_ADJUSTED_EXP = Decimal128.PRECISION + 2

// Past this adjusted exponent asinh(x) and acosh(x) are ln(2|x|), plus or
// minus 1/(4x^2), and the terms after that are too small to have impact on
// the result.
internal const val LN_OF_TWICE_X_ADJUSTED_EXP = Decimal128.PRECISION / 2

// ln(10) * 10^40
internal val LN10_SCALED: UInt256 = uint256FromDecimalString(
    "23025850929940456840179914546843642076011"
)

// 1/ln(10) * 10^40
internal val INV_LN10_SCALED: UInt256 = uint256FromDecimalString(
    "4342944819032518276511289189166050822943"
)

// ln(10) * 10^76 (correctly rounded)
internal val LN10_EXTENDED: UInt256 = uint256FromDecimalString(
    "23025850929940456840179914546843642076011014886287729760333279009675726096774"
)

// 1/ln(10) * 10^76 (correctly rounded)
internal val INV_LN10_EXTENDED: UInt256 = uint256FromDecimalString(
    "4342944819032518276511289189166050822943970058036665661144537831658646492089"
)

// ln(2) * 10^76 (correctly rounded)
internal val LN2_EXTENDED: UInt256 = uint256FromDecimalString(
    "6931471805599453094172321214581765680755001343602552541206800094933936219697"
)

// 1/ln(2) * 10^76 (correctly rounded)
internal val INV_LN2_EXTENDED: UInt256 = uint256FromDecimalString(
    "14426950408889634073599246810018921374266459541529859341354494069311092191812"
)


// π/2 * 10^40 (high part of Cody-Waite decomposition, 41 digits)
internal val PI_HALF_HI: UInt256 = uint256FromDecimalString(
    "15707963267948966192313216916397514420985"
)

// Low 36 digits of π/2 * 10^76 not captured by PI_HALF_HI * 10^36.
// PI_HALF_76 = PI_HALF_HI * 10^36 + PI_HALF_LO
internal val PI_HALF_LO: UInt256 = uint256FromDecimalString(
    "846996875529104874722961539082031431"
)

// The 36 digits of π/2 that come after PI_HALF_LO.
// PI_HALF_112 = PI_HALF_76 * 10^36 + PI_HALF_TAIL
internal val PI_HALF_TAIL: UInt256 = uint256FromDecimalString(
    "044993140174126710585339910740432566"
)

// 2/π * 10^40
internal val TWO_OVER_PI_SCALED: UInt256 = uint256FromDecimalString(
    "6366197723675813430755350534900574481378"
)

// π * 10^76
internal val PI_SCALED: UInt256 = uint256FromDecimalString(
    "31415926535897932384626433832795028841971693993751058209749445923078164062862"
)

// π/4 * 10^76
internal val PI_OVER_4_SCALED: UInt256 = uint256FromDecimalString(
    "7853981633974483096156608458198757210492923498437764552437361480769541015715"
)

// 3π/4 * 10^76
internal val THREE_PI_OVER_4_SCALED: UInt256 = uint256FromDecimalString(
    "23561944901923449288469825374596271631478770495313293657312084442308623047146"
)

// π/2 * 10^76 (full single-piece constant for atan2)
internal val PI_HALF_SCALED: UInt256 = uint256FromDecimalString(
    "15707963267948966192313216916397514420985846996875529104874722961539082031431"
)


internal val HALF_D128 = Decimal128(Decimal128.Kind.FINITE, false, -1, UInt128(0uL, 5uL))
internal val NEG_HALF_D128 = Decimal128(Decimal128.Kind.FINITE, true, -1, UInt128(0uL, 5uL))
internal val ONE_P34_D128 = Decimal128(Decimal128.Kind.FINITE, false, -33, UInt128.POWERS_OF_TEN[33])
internal val NEG_ONE_P34_D128 = Decimal128(Decimal128.Kind.FINITE, true, -33, UInt128.POWERS_OF_TEN[33])
internal val HALF_P34_D128 = Decimal128(Decimal128.Kind.FINITE, false, -34, UInt128.POWERS_OF_TEN[33] * UInt128(0uL, 5uL))
internal val NEG_HALF_P34_D128 = Decimal128(Decimal128.Kind.FINITE, true, -34, UInt128.POWERS_OF_TEN[33] * UInt128(0uL, 5uL))
internal val THREE_HALVES_D128 = Decimal128(Decimal128.Kind.FINITE, false, -1, UInt128(0uL, 15uL))
internal val QUARTER_D128 = Decimal128(Decimal128.Kind.FINITE, false, -2, UInt128(0uL, 25uL))
internal val NEG_QUARTER_D128 = Decimal128(Decimal128.Kind.FINITE, true, -2, UInt128(0uL, 25uL))
internal val THREE_QUARTER_D128 = Decimal128(Decimal128.Kind.FINITE, false, -2, UInt128(0uL, 75uL))
internal val NEG_THREE_QUARTER_D128 = Decimal128(Decimal128.Kind.FINITE, true, -2, UInt128(0uL, 75uL))
internal val FIVE_QUARTER_D128 = Decimal128(Decimal128.Kind.FINITE, false, -2, UInt128(0uL, 125uL))
internal val SEVEN_QUARTER_D128 = Decimal128(Decimal128.Kind.FINITE, false, -2, UInt128(0uL, 175uL))
internal val TWO_D128 = Decimal128(Decimal128.Kind.FINITE, false, 0, UInt128(0uL, 2uL))

// 10^40 as UInt256. Used as the unit value at WORKING_SCALE.
internal val ONE_SCALED = multiplyUInt256ByPow10(UInt256.ONE, WORKING_SCALE)

// 10^75 as UInt256. Threshold for "u < 0.1" checks at EXTENDED_SCALE.
internal val TENTH_EXTENDED = multiplyUInt256ByPow10(UInt256.ONE, EXTENDED_SCALE - 1)

// 10^76 as UInt256. Used as the unit value at EXTENDED_SCALE.
internal val ONE_EXTENDED = multiplyUInt256ByPow10(UInt256.ONE, EXTENDED_SCALE)

// 10^152 as a 512-bit value (two UInt256 halves). Used for computing
// reciprocals at EXTENDED_SCALE.
private val ONE_EXTENDED_SQ = mul256x256Full(ONE_EXTENDED, ONE_EXTENDED)
internal val ONE_EXTENDED_SQ_HI: UInt256 = ONE_EXTENDED_SQ.first
internal val ONE_EXTENDED_SQ_LO: UInt256 = ONE_EXTENDED_SQ.second

// Precomputed powers of 10 as UInt256.
internal val POW10_36 = multiplyUInt256ByPow10(UInt256.ONE, 36)
internal val POW10_44 = multiplyUInt256ByPow10(UInt256.ONE, 44)
internal val POW10_60 = multiplyUInt256ByPow10(UInt256.ONE, 60)
internal val POW10_70 = multiplyUInt256ByPow10(UInt256.ONE, 70)
internal val HALF_POW10_60 = multiplyUInt256ByPow10(UInt256.FIVE, 59)

// 10^120 as a 512-bit value (two UInt256 halves).
private val POW10_120 = mul256x256Full(POW10_60, POW10_60)
internal val POW10_120_HI: UInt256 = POW10_120.first
internal val POW10_120_LO: UInt256 = POW10_120.second

// 5 * 10^119 as a 512-bit value: the midpoint of [0, 10^120).
private val MID_POW10_120 = mul256x256Full(POW10_60, HALF_POW10_60)
internal val MID_POW10_120_HI: UInt256 = MID_POW10_120.first
internal val MID_POW10_120_LO: UInt256 = MID_POW10_120.second

// 1.0 in binary fixed-point at scale 2^252.
internal val BINARY_ONE = UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL)

// π/2 in binary fixed-point at scale 2^252.
internal val PI_HALF_BIN = UInt256(0x1921fb54442d1846uL, 0x9898cc51701b839auL, 0x252049c1114cf98euL, 0x804177d4c7627364uL)

