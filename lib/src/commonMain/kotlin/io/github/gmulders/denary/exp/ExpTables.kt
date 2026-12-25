package io.github.gmulders.denary.exp

import io.github.gmulders.denary.internal.UInt256

// Minimax polynomial coefficients for computing exp(s).
// The polynomial approximates exp(s) over the interval [-0.018, 0.018]
// using 26 terms, with a maximum error of ~6.9e-80.
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
//
// Generated using the Sollya remez() function.
//
// We need more terms here than for the other polynomials, because exp(s)
// is squared six times afterwards, and that multiplies its relative error
// by 64.
internal val EXP_MINIMAX_COEFFS = arrayOf(
    UInt256(0x0000000000000000uL, 0x0000013f3d1168a4uL, 0x86e1053c0544c831uL, 0xb25404609d83e698uL), // c_25
    UInt256(0x0000000000000000uL, 0x00001f2cf6b818e2uL, 0xe617a2abfe16b499uL, 0x83069eb55123445buL), // c_24
    UInt256(0x0000000000000000uL, 0x0002ec368262b58buL, 0x2d2c770e6063ee88uL, 0x07ba6e5a70799ddbuL), // c_23
    UInt256(0x0000000000000000uL, 0x004338e5b6de4d2duL, 0x7203acbfd6dbf99fuL, 0x3425701c215583abuL), // c_22
    UInt256(0x0000000000000000uL, 0x05c6e3bdb73d5c65uL, 0xa1d6e8a92c0f9a27uL, 0xe66dfaec46f8c20fuL), // c_21
    UInt256(0x0000000000000000uL, 0x7950ae9008089456uL, 0xc2ad645887b8dde4uL, 0xcbb3d8698d859359uL), // c_20
    UInt256(0x0000000000000009uL, 0x7a4da340a0ab9265uL, 0x0f1ef271710861cauL, 0x90d739b02f5a7af9uL), // c_19
    UInt256(0x00000000000000b4uL, 0x13c31dcbecbbdd80uL, 0x1f3d2ede13162f35uL, 0x5fa67e1944cb4c91uL), // c_18
    UInt256(0x0000000000000ca9uL, 0x63b81856a5359302uL, 0x8cbbbd598cbbd50auL, 0x78c7ad832d141803uL), // c_17
    UInt256(0x000000000000d73fuL, 0x9f399dc0f88ec32buL, 0x58779410c5baa43euL, 0xc87606962b031e1duL), // c_16
    UInt256(0x00000000000d73f9uL, 0xf399dc0f88ec32b5uL, 0x8774657f12e67839uL, 0x4175ed4334bbbf4duL), // c_15
    UInt256(0x0000000000c9cba5uL, 0x4603e4e905d6f8a2uL, 0xefd1f2720d3f97cauL, 0x4b52f4ae2efaa28cuL), // c_14
    UInt256(0x000000000b092309uL, 0xd43684be51c198e9uL, 0x1d7b4269d9bc81c4uL, 0x3f26f1e6cba88965uL), // c_13
    UInt256(0x000000008f76c77fuL, 0xc6c4bdaa26d4c3d6uL, 0x7f425f600e930fcbuL, 0x0b2de87ad8815651uL), // c_12
    UInt256(0x00000006b99159fduL, 0x5138e3f9d1f92e0duL, 0xf71c7880adcbc463uL, 0x8c2afbb210785fb5uL), // c_11
    UInt256(0x00000049f93edde2uL, 0x7d71cbbc05b4fa99uL, 0x9e392d8777c17044uL, 0x65d156ec0a52ea20uL), // c_10
    UInt256(0x000002e3bc74aad8uL, 0xe671f5583911ca00uL, 0x2e3bc74aad8e671fuL, 0x55aa12995c9f181fuL), // c_9
    UInt256(0x00001a01a01a01a0uL, 0x1a01a01a01a01a01uL, 0xa01a01a01a01a01auL, 0x0303e07a4b98b004uL), // c_8
    UInt256(0x0000d00d00d00d00uL, 0xd00d00d00d00d00duL, 0x00d00d00d00d00d0uL, 0x0d00cfb14b117121uL), // c_7
    UInt256(0x0005b05b05b05b05uL, 0xb05b05b05b05b05buL, 0x05b05b05b05b05b0uL, 0x5b05adc602d8e461uL), // c_6
    UInt256(0x0022222222222222uL, 0x2222222222222222uL, 0x2222222222222222uL, 0x22222222229daff9uL), // c_5
    UInt256(0x00aaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaad28a707uL), // c_4
    UInt256(0x02aaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaa5duL), // c_3
    UInt256(0x07ffffffffffffffuL, 0xffffffffffffffffuL, 0xffffffffffffffffuL, 0xffffffffffffff0euL), // c_2
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_1
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_0
)

// The even and odd terms, for a negative s (see expExtended). The array
// above runs from c_25 down to c_0, so the odd-degree coefficients sit at
// the even positions.
internal val EXP_EVEN_COEFFS = Array(13) { EXP_MINIMAX_COEFFS[2 * it + 1] }

internal val EXP_ODD_COEFFS = Array(13) { EXP_MINIMAX_COEFFS[2 * it] }

// Precomputed expm1(k/64) values in binary fixed-point at scale 2^252.
// 64 entries for k = 0, 1, ..., 63 (k = 64 is unreachable because |x| < 1).
//
// Generated with mpmath at 200 decimal digits of precision.
internal val EXPM1_TABLE = arrayOf(
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // k=0
    UInt256(0x004080ab55de3917uL, 0xab864b3e9044e6b4uL, 0x56f21041f46276ecuL, 0xb06a421c8bd85d6cuL), // k=1
    UInt256(0x008205601127ec98uL, 0xe0bd083aba80c97auL, 0x6aa5017852446806uL, 0xb13fdf317f61860fuL), // k=2
    UInt256(0x00c49236829e8bc2uL, 0x92cfe63d64b295eauL, 0x1da758b460877c90uL, 0x3650604546d3fa72uL), // k=3
    UInt256(0x01082b577d34ed7duL, 0x5b1a019e225c9a95uL, 0x1ba29557587c246fuL, 0x8c497d80dde7f9e4uL), // k=4
    UInt256(0x014cd4fc989cd645uL, 0x55ea19c6e279c5e0uL, 0xa6409a56a4a4b216uL, 0xb898c0ff7187a0f5uL), // k=5
    UInt256(0x0192937074e0cd68uL, 0x93d18cdba80eabc2uL, 0x9e7b47b51d4d864euL, 0x8084c3a11ea07b0fuL), // k=6
    UInt256(0x01d96b0eff0e793duL, 0x158f49a640d8602buL, 0xeec5365b4d472245uL, 0xfe128d9738948499uL), // k=7
    UInt256(0x02216045b6f5ccf9uL, 0xced688384e06b8d4uL, 0x278bf0c84a957057uL, 0xd776b61e502312ceuL), // k=8
    UInt256(0x026a7793f601642buL, 0x5d730c0089a0e0b2uL, 0x4cec78fd0c6ad807uL, 0x0efab208edf2b3a5uL), // k=9
    UInt256(0x02b4b58b372c7950uL, 0x13767c0c59d7d934uL, 0xa6542ec4461ea8a1uL, 0xda474d7d937972efuL), // k=10
    UInt256(0x03001ecf601af700uL, 0xbd5c89634fff557cuL, 0x6e8b1333eec8093euL, 0x3aa748f286baa0b4uL), // k=11
    UInt256(0x034cb8170b58352duL, 0x4e0c48cb7c664934uL, 0x508e6b0a713048f1uL, 0x8461b695be2e8d01uL), // k=12
    UInt256(0x039a862bd3c1065fuL, 0x7469e72f43f07755uL, 0x14cc9ba2095e8d5euL, 0x9667dc78acb5bcb7uL), // k=13
    UInt256(0x03e98deaa11dcbaauL, 0x377bdc040c05156duL, 0x7577607602144b39uL, 0x4479e48e979df08cuL), // k=14
    UInt256(0x0439d443f5f158eeuL, 0x3a4d178ca5bd3e80uL, 0xfe90c7bf9cfffff2uL, 0x18644f7da7afc6bauL), // k=15
    UInt256(0x048b5e3c3e818667uL, 0x67bc3b69baabe534uL, 0xec43887164bbe2b0uL, 0xa993e8cf15a620bfuL), // k=16
    UInt256(0x04de30ec211e6013uL, 0xb5223eca17126a03uL, 0x830a701aa4d36afduL, 0xe8db9c6c9900ea95uL), // k=17
    UInt256(0x05325180cfacf76cuL, 0xa2d982992369fb64uL, 0xec646587d37f4142uL, 0x26f50910fee39ea8uL), // k=18
    UInt256(0x0587c53c5a7af027uL, 0x61d27802f26de5f4uL, 0x18835c042453bbe2uL, 0x9c15108e2cded684uL), // k=19
    UInt256(0x05de9176045ff53buL, 0x513246531754403cuL, 0x29db2c2f00cf3270uL, 0xbe2032d5f422f831uL), // k=20
    UInt256(0x0636bb9a9832584duL, 0x2730c7dc9233c262uL, 0x3d0ec2842d41014euL, 0xf560fc572dd8a86duL), // k=21
    UInt256(0x0690492cbf9432cfuL, 0xdaf98105237a74b3uL, 0x0b936a6273bc12eeuL, 0xdb2cbd9aac7537b1uL), // k=22
    UInt256(0x06eb3fc55b1e75b4uL, 0x9d64cdddcbf31037uL, 0xf5cef67b0dce1090uL, 0xd15c9111a9b2a496uL), // k=23
    UInt256(0x0747a513dbef6a62uL, 0x3478b659b092405cuL, 0x578fa421f34b8db7uL, 0xdb86d76f073a87a8uL), // k=24
    UInt256(0x07a57ede9ea23de3uL, 0x3fb5db6e12f5900euL, 0x977c8013bc9482deuL, 0x9f19a9ed44e54acbuL), // k=25
    UInt256(0x0804d30347b545cbuL, 0xacb9bb718894bd9duL, 0x4cb5480a7c268e80uL, 0x9219538cb53c419duL), // k=26
    UInt256(0x0865a7772164c541uL, 0x5dc21ba14a55a272uL, 0x92e78463e76ce654uL, 0xbde856cb55c53221uL), // k=27
    UInt256(0x08c802477b000fdcuL, 0x24db40ed853110beuL, 0xf137e20cf0aa4fdfuL, 0x2760ec30aed6184cuL), // k=28
    UInt256(0x092be99a09beffb7uL, 0x337fcf9d3f3c9f50uL, 0xb1833b8a3d5657a3uL, 0xf6727c60fc897454uL), // k=29
    UInt256(0x099163ad4b1dcc13uL, 0x718f70534e8a0292uL, 0xea8221fb3532d537uL, 0x3cdff3a3552ba180uL), // k=30
    UInt256(0x09f876d8e8c56650uL, 0x5817ebd721981e9duL, 0x1dc653b84f193105uL, 0x81ff82c7d434a257uL), // k=31
    UInt256(0x0a61298e1e069bc9uL, 0x72dfefab6df33f9buL, 0x1f651f16c130b475uL, 0x9c44bfc906367f2duL), // k=32
    UInt256(0x0acb82581eee5453uL, 0x1b7d93e1447e769cuL, 0x659ac01750fa37b1uL, 0x70fff454e10cd36buL), // k=33
    UInt256(0x0b3787dc80f95ea2uL, 0xecce1d7062a8356buL, 0xfec2b8d9bce09fd4uL, 0xdc54e3089dbeb7e1uL), // k=34
    UInt256(0x0ba540dba56e55e9uL, 0x6f0139e3835c04cfuL, 0x754740f927035210uL, 0x9a64188b589011deuL), // k=35
    UInt256(0x0c14b43125644644uL, 0x32aa513ba422005euL, 0xb74c2ffc3e7e9ea8uL, 0xf25454f5fc969191uL), // k=36
    UInt256(0x0c85e8d43f7cd07buL, 0xa28c206608004f30uL, 0x71f5f71b07b2f8a7uL, 0x0dce00f95bdade69uL), // k=37
    UInt256(0x0cf8e5d84758a8b7uL, 0xecd8e944dd998976uL, 0x4b079a776decf199uL, 0x4fe5ea39b9a63a5cuL), // k=38
    UInt256(0x0d6db26d16cd677euL, 0x38effa297122a7d7uL, 0x09600a7a284f6b23uL, 0xab5e646822a47368uL), // k=39
    UInt256(0x0de455df80e3c05cuL, 0xa897b072f6daa5bcuL, 0x5942e1ee80a070feuL, 0x14280cff85855266uL), // k=40
    UInt256(0x0e5cd799c6a54e32uL, 0x24a85f511ba8fb8cuL, 0x8824c8db23054f5cuL, 0x6c1dbf7faa2fd72fuL), // k=41
    UInt256(0x0ed73f240dc141f8uL, 0x757b1c4dffda4cc8uL, 0xab8077eb06c80984uL, 0x3b12c18b9c06e40buL), // k=42
    UInt256(0x0f539424d90f5e65uL, 0x76d1cf4ae770982cuL, 0xe91e8ea7c708377auL, 0x740493ba8cc0ccefuL), // k=43
    UInt256(0x0fd1de6182f8c89duL, 0x2c3b6d08c6597224uL, 0x224e114f55b04c76uL, 0x3a54143ba8e936a0uL), // k=44
    UInt256(0x105225beb9ce548buL, 0xf481ccc2e3e47f62uL, 0xba8fd8b9a1ed848buL, 0x21936a7c2a5f4ea5uL), // k=45
    UInt256(0x10d47240fe141257uL, 0xfe5033423135e0ebuL, 0x4bd0077f19fd30e6uL, 0xd7ec95bab6cdf778uL), // k=46
    UInt256(0x1158cc0d22ca01aduL, 0x5b7b443d39edcaa9uL, 0x3e593cfd26f94886uL, 0x47c3cceb2026878cuL), // k=47
    UInt256(0x11df3b68cfb9ef7auL, 0x986addc7dcee21f2uL, 0x56208d5aaa84203cuL, 0x00346e51c87da20euL), // k=48
    UInt256(0x1267c8bb05d2a306uL, 0x8f47996682b5ea7auL, 0x15c4bd020468155auL, 0x7ae78561c4dd0bc1uL), // k=49
    UInt256(0x12f27c8ca598a01duL, 0x4fe81eb0becb11d3uL, 0xb6395f91e005c77buL, 0xba60f55a50cfccc1uL), // k=50
    UInt256(0x137f5f88f7b4e56buL, 0x7362ee651f657a0buL, 0x68c6a4bbb422d91fuL, 0x28414155f55e47f8uL), // k=51
    UInt256(0x140e7a7e37aa2fffuL, 0x223a7861b5865c55uL, 0x9cc59200690f39aauL, 0xcdd7b0e5c99ecf88uL), // k=52
    UInt256(0x149fd65e20b96f4euL, 0x9454fee029291deauL, 0x02ef76224f7cd6f2uL, 0x3709adb950763be7uL), // k=53
    UInt256(0x15337c3e7cfe3817uL, 0x08e2df602f1cab92uL, 0x81cdc08e6860a551uL, 0x336f44595845d819uL), // k=54
    UInt256(0x15c97559b6cc27e7uL, 0x5132ae84c82ae06euL, 0xc35ba6cd7a37747duL, 0x1560cf1f2afc0f30uL), // k=55
    UInt256(0x1661cb0f6c564f38uL, 0x443feaf672143a7euL, 0xacca15d6a45b9532uL, 0x4a21d765b612cee6uL), // k=56
    UInt256(0x16fc86e505a9dc96uL, 0x0a7d923a502676beuL, 0x44d0f3148c0b09dauL, 0xc7bfbc0eea412520uL), // k=57
    UInt256(0x1799b2864d056891uL, 0x740642087dd05cc3uL, 0xd46387118989090auL, 0x4c9e989d9feab72fuL), // k=58
    UInt256(0x183957c6099667fauL, 0xca3f0d3a132ed6cauL, 0x1afebdc1f863c274uL, 0xb8ce2d8a8e449982uL), // k=59
    UInt256(0x18db809e9ca6704auL, 0x25bfd953414f0f56uL, 0xc5439d7aa18e721fuL, 0xea2535aef6039c1auL), // k=60
    UInt256(0x19803732a1422116uL, 0xa828a835e065a7e0uL, 0x1427d8e3c7009facuL, 0x1a5504623ca6e7afuL), // k=61
    UInt256(0x1a2785cd8e63ad18uL, 0x7f474dbeb602a681uL, 0x057a26784ac48129uL, 0x04a51a10980c7611uL), // k=62
    UInt256(0x1ad176e45bab256buL, 0xc54063979ca53b2auL, 0xbdc08df2386fa854uL, 0xa4f0c0bd4ab8cc80uL), // k=63
)

// Minimax polynomial coefficients for computing (exp(s)-1)/s.
// The polynomial approximates (exp(s)-1)/s over the interval [0, 1/64]
// using 23 terms, with a maximum error of ~4.7e-79.
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
//
// Generated using the Sollya remez() function.
internal val EXPM1_MINIMAX_COEFFS = arrayOf(
    UInt256(0x0000000000000000uL, 0x0002f1d6191adb4fuL, 0x948003e019b7a582uL, 0x0c8eb26e74ce5361uL), // c_22
    UInt256(0x0000000000000000uL, 0x0043386ca812a88cuL, 0xe656060079871205uL, 0xa1c5aad4c9dc2dbfuL), // c_21
    UInt256(0x0000000000000000uL, 0x05c6e3c408422392uL, 0x0ecdeb88e7359a19uL, 0xfd28d34719f65076uL), // c_20
    UInt256(0x0000000000000000uL, 0x7950ae8fcd5b98b5uL, 0xfd2667f0c1692b19uL, 0x51b684a60cd60ce1uL), // c_19
    UInt256(0x0000000000000009uL, 0x7a4da340a23e1b12uL, 0xe2a042d5c5b3338duL, 0xa0b193220cf70ae2uL), // c_18
    UInt256(0x00000000000000b4uL, 0x13c31dcbecb39bcduL, 0x9601271e9796e1d3uL, 0xe4700b6cda8223c1uL), // c_17
    UInt256(0x0000000000000ca9uL, 0x63b81856a535b4f2uL, 0xd77b442c73942f99uL, 0x2031139f9d2f1f17uL), // c_16
    UInt256(0x000000000000d73fuL, 0x9f399dc0f88ec2bcuL, 0x960ba9f5fe0441eduL, 0x1837e6a20bbe53e1uL), // c_15
    UInt256(0x00000000000d73f9uL, 0xf399dc0f88ec32b6uL, 0xa8da311470a5d378uL, 0x97ac5707fa852510uL), // c_14
    UInt256(0x0000000000c9cba5uL, 0x4603e4e905d6f8a2uL, 0xed722a9f8cac2683uL, 0xc7cda7d4aaa12dd0uL), // c_13
    UInt256(0x000000000b092309uL, 0xd43684be51c198e9uL, 0x1d7f449a17e6ccc5uL, 0x50a128206ba43181uL), // c_12
    UInt256(0x000000008f76c77fuL, 0xc6c4bdaa26d4c3d6uL, 0x7f4259f39b82e52duL, 0x2f09ac810fd9223auL), // c_11
    UInt256(0x00000006b99159fduL, 0x5138e3f9d1f92e0duL, 0xf71c7886851f0e71uL, 0xbaa2f9de9de3342fuL), // c_10
    UInt256(0x00000049f93edde2uL, 0x7d71cbbc05b4fa99uL, 0x9e392d8772cd0772uL, 0x6da0df8621a26dd5uL), // c_9
    UInt256(0x000002e3bc74aad8uL, 0xe671f5583911ca00uL, 0x2e3bc74aad91a9d9uL, 0xfa6ba38853846c9auL), // c_8
    UInt256(0x00001a01a01a01a0uL, 0x1a01a01a01a01a01uL, 0xa01a01a01a019e78uL, 0xa077c6d31390fc00uL), // c_7
    UInt256(0x0000d00d00d00d00uL, 0xd00d00d00d00d00duL, 0x00d00d00d00d00d0uL, 0xa71774772ed91b41uL), // c_6
    UInt256(0x0005b05b05b05b05uL, 0xb05b05b05b05b05buL, 0x05b05b05b05b05b0uL, 0x5add54c4cd78b30cuL), // c_5
    UInt256(0x0022222222222222uL, 0x2222222222222222uL, 0x2222222222222222uL, 0x22222936bf0f7f4auL), // c_4
    UInt256(0x00aaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaa9e774e45buL), // c_3
    UInt256(0x02aaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaab5d264uL), // c_2
    UInt256(0x07ffffffffffffffuL, 0xffffffffffffffffuL, 0xffffffffffffffffuL, 0xffffffffffffffbfuL), // c_1
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_0
)
