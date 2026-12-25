package io.github.gmulders.denary.trig

import io.github.gmulders.denary.internal.UInt256
import io.github.gmulders.denary.internal.EXTENDED_SCALE
import io.github.gmulders.denary.internal.multiplyUInt256ByPow10

// Minimax polynomial coefficients for computing sine.
// The polynomial approximates sin(sqrt(t))/sqrt(t) over the interval
// [0, (π/128)^2] using 13 terms (degree 12), with a maximum error of ~7.6e-78.
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
//
// Generated using the Sollya remez() function.
private val SIN_MINIMAX_COEFFS = arrayOf(
    UInt256(0x0000000000000000uL, 0x0000013f3c591fb8uL, 0x6d9e6f9ba24a0110uL, 0x5b5ec75d348d5570uL), // c_12
    UInt256(0x0000000000000000uL, 0x0002ec3682629346uL, 0x6a5acdefcb820543uL, 0xdbfc3dcd6b117183uL), // c_11 (neg)
    UInt256(0x0000000000000000uL, 0x05c6e3bdb73d5c55uL, 0xa0c68c7df2cd793buL, 0x992e0230a9c4166duL), // c_10
    UInt256(0x0000000000000009uL, 0x7a4da340a0ab9265uL, 0x0d28aaa6331a3708uL, 0x13dde3e26754f7dduL), // c_9 (neg)
    UInt256(0x0000000000000ca9uL, 0x63b81856a5359302uL, 0x8cbb78e4694608b6uL, 0xddfaa95b55dabe26uL), // c_8
    UInt256(0x00000000000d73f9uL, 0xf399dc0f88ec32b5uL, 0x8774657a5a9bceb8uL, 0x904076a5df541b45uL), // c_7 (neg)
    UInt256(0x000000000b092309uL, 0xd43684be51c198e9uL, 0x1d7b4269d97824f0uL, 0x15ef39db40efd5b2uL), // c_6
    UInt256(0x00000006b99159fduL, 0x5138e3f9d1f92e0duL, 0xf71c7880adcbc213uL, 0x25af2a3183884758uL), // c_5 (neg)
    UInt256(0x000002e3bc74aad8uL, 0xe671f5583911ca00uL, 0x2e3bc74aad8e671fuL, 0x47d98cddc09babbfuL), // c_4
    UInt256(0x0000d00d00d00d00uL, 0xd00d00d00d00d00duL, 0x00d00d00d00d00d0uL, 0x0d00a0d9972fac67uL), // c_3 (neg)
    UInt256(0x0022222222222222uL, 0x2222222222222222uL, 0x2222222222222222uL, 0x22222221cd6ec5b1uL), // c_2
    UInt256(0x02aaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaa6ef5uL), // c_1 (neg)
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_0
)

// The even- and odd-degree terms of the polynomial above. That array runs
// from c_12 down to c_0, so the even-degree coefficients sit at the even
// positions.
internal val SIN_EVEN_COEFFS = arrayOf(
    SIN_MINIMAX_COEFFS[0],  SIN_MINIMAX_COEFFS[2],  SIN_MINIMAX_COEFFS[4],
    SIN_MINIMAX_COEFFS[6],  SIN_MINIMAX_COEFFS[8],  SIN_MINIMAX_COEFFS[10],
    SIN_MINIMAX_COEFFS[12],
)

internal val SIN_ODD_COEFFS = arrayOf(
    SIN_MINIMAX_COEFFS[1],  SIN_MINIMAX_COEFFS[3],  SIN_MINIMAX_COEFFS[5],
    SIN_MINIMAX_COEFFS[7],  SIN_MINIMAX_COEFFS[9],  SIN_MINIMAX_COEFFS[11],
)

// Minimax polynomial coefficients for computing cosine.
// The polynomial approximates cos(sqrt(t)) over the interval
// [0, (π/128)^2] using 14 terms (degree 13), with a maximum error of ~8.0e-81.
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
//
// Generated using the Sollya remez() function.
private val COS_MINIMAX_COEFFS = arrayOf(
    UInt256(0x0000000000000000uL, 0x0000000c473e8138uL, 0x5241bd95b5089a6fuL, 0x07a54fc4338a66cbuL), // c_13 (neg)
    UInt256(0x0000000000000000uL, 0x00001f2cf01970cbuL, 0xc142c8785a7f9cceuL, 0x55b17dcac8eca624uL), // c_12
    UInt256(0x0000000000000000uL, 0x004338e5b6dfe149uL, 0xb42548dce520f7b4uL, 0xead7684ecf3d7ca8uL), // c_11 (neg)
    UInt256(0x0000000000000000uL, 0x7950ae900808941euL, 0xa70e245a489376d0uL, 0xa51955e284df765fuL), // c_10
    UInt256(0x00000000000000b4uL, 0x13c31dcbecbbdd80uL, 0x24434daaa530d01fuL, 0xac52bc3e25d86e64uL), // c_9 (neg)
    UInt256(0x000000000000d73fuL, 0x9f399dc0f88ec32buL, 0x587746579f9812bduL, 0x61fe2b222540dd82uL), // c_8
    UInt256(0x0000000000c9cba5uL, 0x4603e4e905d6f8a2uL, 0xefd1f27546636b50uL, 0xc620b77e18ed9d45uL), // c_7 (neg)
    UInt256(0x000000008f76c77fuL, 0xc6c4bdaa26d4c3d6uL, 0x7f425f600e7ba577uL, 0xc3a7a8fabfca290buL), // c_6
    UInt256(0x00000049f93edde2uL, 0x7d71cbbc05b4fa99uL, 0x9e392d8777c170b6uL, 0x539086121b474345uL), // c_5 (neg)
    UInt256(0x00001a01a01a01a0uL, 0x1a01a01a01a01a01uL, 0xa01a01a01a01a01auL, 0x01a0113048cc0160uL), // c_4
    UInt256(0x0005b05b05b05b05uL, 0xb05b05b05b05b05buL, 0x05b05b05b05b05b0uL, 0x5b05b05aeba08d1euL), // c_3 (neg)
    UInt256(0x00aaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaa827auL), // c_2
    UInt256(0x0800000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_1 (neg)
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_0
)

// The even- and odd-degree terms of the polynomial above. That array runs
// from c_13 down to c_0, so the even-degree coefficients sit at the odd
// positions.
internal val COS_EVEN_COEFFS = arrayOf(
    COS_MINIMAX_COEFFS[1],  COS_MINIMAX_COEFFS[3],  COS_MINIMAX_COEFFS[5],
    COS_MINIMAX_COEFFS[7],  COS_MINIMAX_COEFFS[9],  COS_MINIMAX_COEFFS[11],
    COS_MINIMAX_COEFFS[13],
)

internal val COS_ODD_COEFFS = arrayOf(
    COS_MINIMAX_COEFFS[0],  COS_MINIMAX_COEFFS[2],  COS_MINIMAX_COEFFS[4],
    COS_MINIMAX_COEFFS[6],  COS_MINIMAX_COEFFS[8],  COS_MINIMAX_COEFFS[10],
    COS_MINIMAX_COEFFS[12],
)

// Minimax polynomial coefficients for computing arc tangent.
// The polynomial approximates atan(sqrt(t))/sqrt(t) over the interval
// [0, 0.0101] using 31 terms, with a maximum error of ~3.1e-79.
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
// Odd-degree coefficients are negative; the arrays hold their magnitudes
// and the even/odd split below puts the sign back.
//
// Generated using the Sollya remez() function.
private val ATAN_MINIMAX_COEFFS = arrayOf(
    UInt256(0x0039bc7aa3841f51uL, 0x8627470bf5f2f472uL, 0x62f1cbfc4390dbabuL, 0xebc3523e6e9c369cuL), // c_30
    UInt256(0x0044bdc17025aae9uL, 0xecdb0d10d6f5026duL, 0x681880b0a72a7614uL, 0x5746b749e63cceecuL), // c_29 (neg)
    UInt256(0x0047d3f0aecdd567uL, 0x2d3891fff16743f4uL, 0x95b72455c497e528uL, 0xa9f31d8e7a4f2454uL), // c_28
    UInt256(0x004a78bf729d9c9buL, 0x2047fe26ebdf3db0uL, 0x5f981dc0b28cc52buL, 0x89d6e42b76931c5cuL), // c_27 (neg)
    UInt256(0x004d48722ddabe44uL, 0x3c4f3f1fa1201206uL, 0x77308956c247787euL, 0x3a0c6c20bafc1fcduL), // c_26
    UInt256(0x005050504771647buL, 0xafc0c665f5dc60c1uL, 0x7d8e087c0a316a50uL, 0x3f0c360166db9faauL), // c_25 (neg)
    UInt256(0x005397829c97b283uL, 0x48197efba0c71808uL, 0x259f32b8abf5b607uL, 0x7984eaf22d96b60duL), // c_24
    UInt256(0x00572620ae4bc6d1uL, 0x3fac80394abeb8bbuL, 0x8c7ea3c92bda23cduL, 0xb8c95069c2788b11uL), // c_23 (neg)
    UInt256(0x005b05b05b05af03uL, 0xe3b89e0e43e2336buL, 0x3dfbce2706f515d4uL, 0x89119b410b7294c8uL), // c_22
    UInt256(0x005f417d05f417cduL, 0x39701652cb134c51uL, 0x0e39406ac55953fauL, 0xa4e377bccad03e59uL), // c_21 (neg)
    UInt256(0x0063e7063e7063e7uL, 0x0001922a20beb2aeuL, 0xe191dac5ff3f0271uL, 0xbec4c533611832d8uL), // c_20
    UInt256(0x0069069069069069uL, 0x0685f01a2f8197aeuL, 0xdf0aa29ca4f115f6uL, 0x1b0265f9d0fc1dd2uL), // c_19 (neg)
    UInt256(0x006eb3e45306eb3euL, 0x45305fc661c81b96uL, 0xfd79b535371e0debuL, 0x4a3f79e61ef9a4e8uL), // c_18
    UInt256(0x0075075075075075uL, 0x075074f53c7bf7e5uL, 0x13a5ab6bd13815e1uL, 0x88c9b718f6f85e42uL), // c_17 (neg)
    UInt256(0x007c1f07c1f07c1fuL, 0x07c1f07c0c722495uL, 0xb5a95107ca17cca7uL, 0xe2340bae9cd1f1afuL), // c_16
    UInt256(0x0084210842108421uL, 0x0842108420f813aduL, 0x964979b58cd5dec8uL, 0xee4f5859b29a8cb4uL), // c_15 (neg)
    UInt256(0x008d3dcb08d3dcb0uL, 0x8d3dcb08d3dca4a9uL, 0xd071d0f433925951uL, 0xcd64ee2c11fc0b66uL), // c_14
    UInt256(0x0097b425ed097b42uL, 0x5ed097b425ed0973uL, 0xed7da4fb6c0a63a1uL, 0xfb5e4031cead79dduL), // c_13 (neg)
    UInt256(0x00a3d70a3d70a3d7uL, 0x0a3d70a3d70a3d70uL, 0xa01245664a3f3933uL, 0xae08a14d80bb4c94uL), // c_12
    UInt256(0x00b21642c8590b21uL, 0x642c8590b21642c8uL, 0x590987c24355cf43uL, 0x102b261dee86ae5fuL), // c_11 (neg)
    UInt256(0x00c30c30c30c30c3uL, 0x0c30c30c30c30c30uL, 0xc30c3035066379dduL, 0x5343fb747c7d6232uL), // c_10
    UInt256(0x00d79435e50d7943uL, 0x5e50d79435e50d79uL, 0x435e50d76c95507buL, 0x78d16b4ecf51c53buL), // c_9 (neg)
    UInt256(0x00f0f0f0f0f0f0f0uL, 0xf0f0f0f0f0f0f0f0uL, 0xf0f0f0f0f0e834c1uL, 0x5983a30162b3e496uL), // c_8
    UInt256(0x0111111111111111uL, 0x1111111111111111uL, 0x1111111111110f94uL, 0xcf58e52a0732e5bcuL), // c_7 (neg)
    UInt256(0x013b13b13b13b13buL, 0x13b13b13b13b13b1uL, 0x3b13b13b13b13b13uL, 0x80e25be05f369fe9uL), // c_6
    UInt256(0x01745d1745d1745duL, 0x1745d1745d1745d1uL, 0x745d1745d1745d17uL, 0x45cd0c7893dfeeaauL), // c_5 (neg)
    UInt256(0x01c71c71c71c71c7uL, 0x1c71c71c71c71c71uL, 0xc71c71c71c71c71cuL, 0x71c71c2c5d23e366uL), // c_4
    UInt256(0x0249249249249249uL, 0x2492492492492492uL, 0x4924924924924924uL, 0x92492492468118b7uL), // c_3 (neg)
    UInt256(0x0333333333333333uL, 0x3333333333333333uL, 0x3333333333333333uL, 0x3333333333332584uL), // c_2
    UInt256(0x0555555555555555uL, 0x5555555555555555uL, 0x5555555555555555uL, 0x5555555555555555uL), // c_1 (neg)
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_0
)

// The even- and odd-degree terms of the polynomial above. That array runs from
// c_30 down to c_0, so the even-degree coefficients sit at the even positions.
internal val ATAN_EVEN_COEFFS = Array(16) { ATAN_MINIMAX_COEFFS[2 * it] }

internal val ATAN_ODD_COEFFS = Array(15) { ATAN_MINIMAX_COEFFS[2 * it + 1] }

// The spacing of the atan table, 1/20, at EXTENDED_SCALE. The table point for
// index k is k times this, and the index of an argument is the argument
// divided by it.
internal val ATAN_TABLE_STEP: UInt256 =
    multiplyUInt256ByPow10(UInt256(0uL, 0uL, 0uL, 5uL), EXTENDED_SCALE - 2)

// Precomputed atan(k * 0.05) for k = 0..20, in binary fixed-point at scale
// 2^252, for the table reduction of atan.
internal val ATAN_TABLE_BIN = arrayOf(
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // atan(0.00)
    UInt256(0x00cca12cbc94f933uL, 0xa80a7adb3eeaa653uL, 0x7fa9ea148d9ffc48uL, 0x695fbe461a851f02uL), // atan(0.05)
    UInt256(0x01983e282e2cc4c3uL, 0xadd9bf7cb9709e1fuL, 0xfa06aec4ef8fc1feuL, 0x31d69ede62b1a934uL), // atan(0.10)
    UInt256(0x0261da6cfaf9a07duL, 0x4b3088fb9b353751uL, 0x507945e58cb6a83auL, 0xddb7c24548e72c93uL), // atan(0.15)
    UInt256(0x0328883f1ee4c16cuL, 0xbb3c14c813aedc47uL, 0x080911849cba601cuL, 0xf3311c84306f4f4buL), // atan(0.20)
    UInt256(0x03eb6ebf25901bacuL, 0x55b71e7bd7de885fuL, 0x96a9fea40e22ce0duL, 0xade8e9d9f251269euL), // atan(0.25)
    UInt256(0x04a9ce9987abc178uL, 0xc77b5aaacbb77d8cuL, 0x007771e440a094f8uL, 0x1b208012e59ddf7cuL), // atan(0.30)
    UInt256(0x05630522aa717593uL, 0xa75bc72b76eddf1cuL, 0x43119bd6226e4eb1uL, 0xccc958577ba02793uL), // atan(0.35)
    UInt256(0x06168ddad9df6feeuL, 0x03660b62a9b79ed8uL, 0x4ceaef74c3ec530euL, 0x6bd9639cacccd90fuL), // atan(0.40)
    UInt256(0x06c4027a7b9e6f09uL, 0x1982cc9501d49b69uL, 0xc7b538315ce8f5e5uL, 0x366ebd85ec7321fcuL), // atan(0.45)
    UInt256(0x076b19c1586ed3dauL, 0x2b7f222f65e1d468uL, 0x1b70a0ac3930e6f8uL, 0x071678b7374b1238uL), // atan(0.50)
    UInt256(0x080ba5529f3671beuL, 0x80b16d28948389a6uL, 0x608838758e9e6e2buL, 0xe49de932832a47c6uL), // atan(0.55)
    UInt256(0x08a58eeafc867076uL, 0xf69547ace02f396duL, 0x7be6263c7a83aeb9uL, 0x9237d21071601315uL), // atan(0.60)
    UInt256(0x0938d5392a9f6a41uL, 0x67c2f1c9f867525euL, 0xaf7a3de623ccbdc9uL, 0x9c8d225eae56922euL), // atan(0.65)
    UInt256(0x09c58896bdea56bcuL, 0x35ac95fcd67694bbuL, 0xebafa3256bf912ceuL, 0x8374cc04956f4fcfuL), // atan(0.70)
    UInt256(0x0a4bc7d1934f7092uL, 0x419a87f2a457dac9uL, 0xee3f08689eeb2b9euL, 0x7214866658cc4ef4uL), // atan(0.75)
    UInt256(0x0acbbd2881f54924uL, 0xe2d656ae5b4520fauL, 0xf7ff3ee9e94b9962uL, 0x7d38072532f2ff77uL), // atan(0.80)
    UInt256(0x0b459b916257d9fauL, 0xadf585ff864d3b7euL, 0x1d7749bc463e1e98uL, 0xd7fcc960994f6c90uL), // atan(0.85)
    UInt256(0x0bb99c540301df2fuL, 0x06d5204b76e1908euL, 0xa0ca93427b85b260uL, 0x9e3b4a978614cbf4uL), // atan(0.90)
    UInt256(0x0c27fcfd8e9096ffuL, 0x83d5978afff5ed3fuL, 0x7bbb0f0a5e9543bcuL, 0x257c7632ea9a3274uL), // atan(0.95)
    UInt256(0x0c90fdaa22168c23uL, 0x4c4c6628b80dc1cduL, 0x129024e088a67cc7uL, 0x4020bbea63b139b2uL), // atan(1.00)
)
