package io.github.gmulders.denary.log

import io.github.gmulders.denary.internal.UInt256

// Minimax polynomial coefficients for computing ln(1+u)/u.
// The polynomial approximates g(u) = ln(1+u)/u over the interval [-0.1, 0.1]
// using 47 terms, with a maximum error of ~3.5e-63. The interval is two-sided
// because the polynomial is evaluated for both ln(1+u) and ln(1-u).
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
//
// Generated using Wolfram MiniMaxApproximation.
internal val LN_MINIMAX_COEFFS = arrayOf(
    UInt256(0x0061d1595ef02bbcuL, 0xac8bab88037881e1uL, 0x55f811e58d26b863uL, 0xe24feead8e7dbd45uL), // c_46
    UInt256(0x0063b2e5d2aa499euL, 0x7f3b6c1763d185a4uL, 0x3d33c473a3102177uL, 0xe3ced776bd0050ecuL), // c_45 (neg)
    UInt256(0x005a68fa1305b45duL, 0xa4adda39bf298d76uL, 0x45f11875ce74a5dcuL, 0x25106a7a194f3326uL), // c_44
    UInt256(0x005c7e3b252e386auL, 0xc3cebecfce39a0ecuL, 0x3c0294ec9650d8bcuL, 0x2fe6478236acca60uL), // c_43 (neg)
    UInt256(0x005f47084d725c92uL, 0x7a90fa937065aa2euL, 0x28b449c2164ef35duL, 0x0ffbba584a00bf48uL), // c_42
    UInt256(0x00618b61d6e913d4uL, 0xe950f7f12fcb1f29uL, 0x671aeac3018e4e8buL, 0xe9ebb71ba8be1b23uL), // c_41 (neg)
    UInt256(0x0063e6e355454f47uL, 0x7a6e2c44a7e0ddeauL, 0xdbeb55e709adac65uL, 0xc720522a43a8c128uL), // c_40
    UInt256(0x00666645f1c59fd9uL, 0x3bf190e7424e4fc6uL, 0x905dd370cf4b1267uL, 0xda97703081d8f64fuL), // c_39 (neg)
    UInt256(0x006906910bb80fa4uL, 0x6331c2be815a65bfuL, 0x12ecd71214f0b62fuL, 0xaa9eaa487189bd3cuL), // c_38
    UInt256(0x006bca1b85b2e7a3uL, 0x57ce569539158e00uL, 0x613723ab98df5385uL, 0xa35546072902e81fuL), // c_37 (neg)
    UInt256(0x006eb3e450c097fduL, 0x896ed97dc5566aaauL, 0x8755c4c3f71eb499uL, 0x502dc020078b151buL), // c_36
    UInt256(0x0071c71c6fc7a66euL, 0x81d95563e4ea666fuL, 0x15949cfd220a6337uL, 0x2cc7ba8f597e080auL), // c_35 (neg)
    UInt256(0x00750750750db74fuL, 0x143ee6a07540e692uL, 0xe4c8503a768195bauL, 0x2df672f7dee7d553uL), // c_34
    UInt256(0x00787878787dea9fuL, 0xa59ded01e64f5131uL, 0x3c4748a6ce87c42auL, 0xacf4e144ecbf9ae8uL), // c_33 (neg)
    UInt256(0x007c1f07c1f06dbduL, 0x59eb5ba6eb81ba1duL, 0x124a788cae5aec6euL, 0xcec562630a1f297fuL), // c_32
    UInt256(0x007ffffffffff42fuL, 0x034803bcece57d33uL, 0x05291522d883f409uL, 0x627c75df845d08feuL), // c_31 (neg)
    UInt256(0x008421084210843buL, 0x108abf20c111e7d1uL, 0x5329aa73712b9bc2uL, 0xe60078b6609b6c31uL), // c_30
    UInt256(0x008888888888889duL, 0x201bbb6e8180c307uL, 0x6efb3cd13d387dd6uL, 0xdd8ac92812740b6fuL), // c_29 (neg)
    UInt256(0x008d3dcb08d3dcb0uL, 0x6714551506b6b0dfuL, 0x8727887ceb0c9e6euL, 0x25c4a9af0a9c278auL), // c_28
    UInt256(0x0092492492492492uL, 0x2c30521a499c98feuL, 0x00eb1b1fcecd1ed5uL, 0xe5e20f9df678487buL), // c_27 (neg)
    UInt256(0x0097b425ed097b42uL, 0x5efdf86a9a2108a2uL, 0xc7859dfb29105adauL, 0xac79da1c9548a870uL), // c_26
    UInt256(0x009d89d89d89d89duL, 0x89f97ec3904011ecuL, 0x285db24b3bed641duL, 0x6bb8ee435665548buL), // c_25 (neg)
    UInt256(0x00a3d70a3d70a3d7uL, 0x0a3d44f0b39d6596uL, 0x7a7699ca5758e7aduL, 0x179eb0754c01b7b3uL), // c_24
    UInt256(0x00aaaaaaaaaaaaaauL, 0xaaaa8c94f36d395duL, 0x6cd5d2038ae8dbc8uL, 0xfcccf54696cab008uL), // c_23 (neg)
    UInt256(0x00b21642c8590b21uL, 0x642c85b29f65bb2euL, 0x2c5a5adb43c15aceuL, 0x576c66815359c596uL), // c_22
    UInt256(0x00ba2e8ba2e8ba2euL, 0x8ba2e8d03d1e1e1duL, 0x39bb09021c0c73a4uL, 0xee336390648322ecuL), // c_21 (neg)
    UInt256(0x00c30c30c30c30c3uL, 0x0c30c30c1bb130c2uL, 0x51bd59c7ce1e33cbuL, 0xcfa04df5ed1fa8deuL), // c_20
    UInt256(0x00ccccccccccccccuL, 0xccccccccbff59ecfuL, 0xd67b391e9cdec502uL, 0x874f42ad1fd30d64uL), // c_19 (neg)
    UInt256(0x00d79435e50d7943uL, 0x5e50d79435ef6699uL, 0x7efc70a6b3007f4cuL, 0xcedf1e724f9f70d1uL), // c_18
    UInt256(0x00e38e38e38e38e3uL, 0x8e38e38e38e969efuL, 0xf6a59af516128723uL, 0x644bcb307db7b56auL), // c_17 (neg)
    UInt256(0x00f0f0f0f0f0f0f0uL, 0xf0f0f0f0f0f0ecfcuL, 0x21adbf657c62652fuL, 0xbc90a4f78e41c306uL), // c_16
    UInt256(0x00ffffffffffffffuL, 0xfffffffffffffdf1uL, 0x69683f26db7d9740uL, 0xba155ebb9441425cuL), // c_15 (neg)
    UInt256(0x0111111111111111uL, 0x1111111111111112uL, 0x381671d652237809uL, 0xf88e2fc134d45ec9uL), // c_14
    UInt256(0x0124924924924924uL, 0x9249249249249249uL, 0xaf66094d15dbaa8buL, 0x82376814effd7a69uL), // c_13 (neg)
    UInt256(0x013b13b13b13b13buL, 0x13b13b13b13b13b1uL, 0x3ad4198928b2f455uL, 0x32c6d65635a33812uL), // c_12
    UInt256(0x0155555555555555uL, 0x5555555555555555uL, 0x553ac5654a883b61uL, 0x6803dec658073473uL), // c_11 (neg)
    UInt256(0x01745d1745d1745duL, 0x1745d1745d1745d1uL, 0x745d2103cf35b732uL, 0x1999481b573523bcuL), // c_10
    UInt256(0x0199999999999999uL, 0x9999999999999999uL, 0x99999d1dbc133521uL, 0xa5d8aa6ddde03ad6uL), // c_9 (neg)
    UInt256(0x01c71c71c71c71c7uL, 0x1c71c71c71c71c71uL, 0xc71c71c61c28985euL, 0xde1ecf67d61e9c0auL), // c_8
    UInt256(0x01ffffffffffffffuL, 0xffffffffffffffffuL, 0xffffffffb32a6d31uL, 0x5e989ebbf2c61ae7uL), // c_7 (neg)
    UInt256(0x0249249249249249uL, 0x2492492492492492uL, 0x4924924924a277eauL, 0x5c55ec9ba8f31a1cuL), // c_6
    UInt256(0x02aaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaae7347uL, 0x163bd4d69a6a6ebbuL), // c_5 (neg)
    UInt256(0x0333333333333333uL, 0x3333333333333333uL, 0x33333333333332a8uL, 0x4e984e1e7de7b863uL), // c_4
    UInt256(0x03ffffffffffffffuL, 0xffffffffffffffffuL, 0xffffffffffffffe9uL, 0x73c03b8edcae974cuL), // c_3 (neg)
    UInt256(0x0555555555555555uL, 0x5555555555555555uL, 0x5555555555555555uL, 0x572f9d255d9d2a6cuL), // c_2
    UInt256(0x0800000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x002829ff087d70aduL), // c_1 (neg)
    UInt256(0x0fffffffffffffffuL, 0xffffffffffffffffuL, 0xffffffffffffffffuL, 0xfffffef296b7a48duL), // c_0
)

// The even- and odd-degree terms of the polynomial above. That array runs
// from c_46 down to c_0, so the even-degree coefficients sit at the even
// positions.
internal val LN_EVEN_COEFFS = arrayOf(
    LN_MINIMAX_COEFFS[0],  LN_MINIMAX_COEFFS[2],  LN_MINIMAX_COEFFS[4],
    LN_MINIMAX_COEFFS[6],  LN_MINIMAX_COEFFS[8],  LN_MINIMAX_COEFFS[10],
    LN_MINIMAX_COEFFS[12], LN_MINIMAX_COEFFS[14], LN_MINIMAX_COEFFS[16],
    LN_MINIMAX_COEFFS[18], LN_MINIMAX_COEFFS[20], LN_MINIMAX_COEFFS[22],
    LN_MINIMAX_COEFFS[24], LN_MINIMAX_COEFFS[26], LN_MINIMAX_COEFFS[28],
    LN_MINIMAX_COEFFS[30], LN_MINIMAX_COEFFS[32], LN_MINIMAX_COEFFS[34],
    LN_MINIMAX_COEFFS[36], LN_MINIMAX_COEFFS[38], LN_MINIMAX_COEFFS[40],
    LN_MINIMAX_COEFFS[42], LN_MINIMAX_COEFFS[44], LN_MINIMAX_COEFFS[46],
)

internal val LN_ODD_COEFFS = arrayOf(
    LN_MINIMAX_COEFFS[1],  LN_MINIMAX_COEFFS[3],  LN_MINIMAX_COEFFS[5],
    LN_MINIMAX_COEFFS[7],  LN_MINIMAX_COEFFS[9],  LN_MINIMAX_COEFFS[11],
    LN_MINIMAX_COEFFS[13], LN_MINIMAX_COEFFS[15], LN_MINIMAX_COEFFS[17],
    LN_MINIMAX_COEFFS[19], LN_MINIMAX_COEFFS[21], LN_MINIMAX_COEFFS[23],
    LN_MINIMAX_COEFFS[25], LN_MINIMAX_COEFFS[27], LN_MINIMAX_COEFFS[29],
    LN_MINIMAX_COEFFS[31], LN_MINIMAX_COEFFS[33], LN_MINIMAX_COEFFS[35],
    LN_MINIMAX_COEFFS[37], LN_MINIMAX_COEFFS[39], LN_MINIMAX_COEFFS[41],
    LN_MINIMAX_COEFFS[43], LN_MINIMAX_COEFFS[45],
)

// Precomputed ln(r) values in binary fixed-point at scale 2^252.
// 90 entries for r = 1.0, 1.1, 1.2, ..., 9.9. Index i corresponds to
// r = (10 + i) / 10.
internal val LN_TABLE_BIN = arrayOf(
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // ln(1.0)
    UInt256(0x018663f793c46c69uL, 0xbe23ca0e6f259cbcuL, 0x1ab673a4bf996778uL, 0xb44fd816744b4355uL), // ln(1.1)
    UInt256(0x02eaca023c92cec7uL, 0x28e859bd701d5417uL, 0x0b5bb153f339a161uL, 0x14299a39960de742uL), // ln(1.2)
    UInt256(0x0432a4def86e76f7uL, 0x5265e86667464185uL, 0xf9d2b2cce8d19860uL, 0x0796bad76393d9b2uL), // ln(1.3)
    UInt256(0x056230b644cd23e9uL, 0x7171cf1b91ec2ae5uL, 0x202e95da357bd11euL, 0xe2959e810f6e106auL), // ln(1.4)
    UInt256(0x067cc8fb2fe612fcuL, 0xada35d9bd0148860uL, 0x67d20ffb34547d7cuL, 0x2b38ad78ec59e3b6uL), // ln(1.5)
    UInt256(0x0785228689c9b365uL, 0x37e3375b2047fb21uL, 0x9798d58b260eaf47uL, 0xc191be36626eb32euL), // ln(1.6)
    UInt256(0x087d740c8a54c898uL, 0x43c982e697a192abuL, 0x24cd4a5e5d6a01a1uL, 0x28aa10270bde1cb3uL), // ln(1.7)
    UInt256(0x096792fd6c78e1c3uL, 0xd68bb7594031dc77uL, 0x732dc14f278e1edduL, 0x3f6247b28267caf8uL), // ln(1.8)
    UInt256(0x0a4508949ebc2ddeuL, 0x465f789c046c7281uL, 0x64ee9cc085ededaauL, 0xdd9c8e23d00135c0uL), // ln(1.9)
    UInt256(0x0b17217f7d1cf79auL, 0xbc9e3b39803f2f6auL, 0xf40f343267298b62uL, 0xd8a0d175b8baafa3uL), // ln(2.0)
    UInt256(0x0bdef9b174b336e6uL, 0x1f152cb76200b345uL, 0x8800a5d569d04e9buL, 0x0dce4bf9fbc7f420uL), // ln(2.1)
    UInt256(0x0c9d857710e16404uL, 0x7ac20547ef64cc27uL, 0x0ec5a7d726c2f2dbuL, 0x8cf0a98c2d05f2f8uL), // ln(2.2)
    UInt256(0x0d53988438bdb50cuL, 0x70764c59d543d97cuL, 0x4576e668106824c3uL, 0x7d5ae5bb34a2fa1euL), // ln(2.3)
    UInt256(0x0e01eb81b9afc661uL, 0xe58694f6f05c8381uL, 0xff6ae5865a632cc3uL, 0xecca6baf4ec896e4uL), // ln(2.4)
    UInt256(0x0ea9207870703bd0uL, 0x41593f17e03663b4uL, 0x508592d9a844677duL, 0xefafe4b50f06ac17uL), // ln(2.5)
    UInt256(0x0f49c65e758b6e92uL, 0x0f04239fe78570f0uL, 0xede1e6ff4ffb23c2uL, 0xe0378c4d1c4e8955uL), // ln(2.6)
    UInt256(0x0fe45bf89c5ef4c0uL, 0x842f14f5104664d7uL, 0xdaffd14a5be29c59uL, 0x6a9af52b6ec1aeaeuL), // ln(2.7)
    UInt256(0x10795235c1ea1b84uL, 0x2e100a55122b5a50uL, 0x143dca0c9ca55c81uL, 0xbb366ff6c828c00cuL), // ln(2.8)
    UInt256(0x11090e2031521275uL, 0x12ab8855d3b4da03uL, 0x184fd6be5e204af0uL, 0xd595dec028a59273uL), // ln(2.9)
    UInt256(0x1193ea7aad030a97uL, 0x6a4198d55053b7cbuL, 0x5be1442d9b7e08dfuL, 0x03d97eeea5149359uL), // ln(3.0)
    UInt256(0x121a3919b7ac88dcuL, 0x73c78ee5f9c2e59duL, 0x84a1f681cad24a79uL, 0xabca4999950c01e4uL), // ln(3.1)
    UInt256(0x129c440606e6aaffuL, 0xf4817294a0872a8cuL, 0x8ba809bd8d383aaauL, 0x9a328fac1b2962d1uL), // ln(3.2)
    UInt256(0x131a4e7240c77701uL, 0x286562e3bf795487uL, 0x7697b7d25b177057uL, 0xb8295705195fd6aeuL), // ln(3.3)
    UInt256(0x1394958c0771c033uL, 0x0067be2017e0c216uL, 0x18dc7e90c4938d04uL, 0x014ae19cc498cc56uL), // ln(3.4)
    UInt256(0x140b512eb53d5fb9uL, 0xb2cb0e3372228e99uL, 0x70b428b3ddc0389cuL, 0xd24583361e74bc81uL), // ln(3.5)
    UInt256(0x147eb47ce995d95euL, 0x9329f292c0710be2uL, 0x673cf5818eb7aa40uL, 0x180319283b227a9auL), // ln(3.6)
    UInt256(0x14eeee650ae54f69uL, 0x753d00b4df66779duL, 0x2b649a2e851ada65uL, 0x6d92cece890e7005uL), // ln(3.7)
    UInt256(0x155c2a141bd92579uL, 0x02fdb3d584aba1ecuL, 0x58fdd0f2ed17790duL, 0xb63d5f9988bbe563uL), // ln(3.8)
    UInt256(0x15c68f59a571818euL, 0xbca7813bb799f951uL, 0x55b3f6fa844fa13fuL, 0x0b7039c608a86d0buL), // ln(3.9)
    UInt256(0x162e42fefa39ef35uL, 0x793c7673007e5ed5uL, 0xe81e6864ce5316c5uL, 0xb141a2eb71755f45uL), // ln(4.0)
    UInt256(0x16936713b2ae7051uL, 0x9f2a401b932183cduL, 0xafad8e02e85b02c2uL, 0x4b9886f971bad0acuL), // ln(4.1)
    UInt256(0x16f61b30f1d02e80uL, 0xdbb367f0e23fe2b0uL, 0x7c0fda07d0f9d9fduL, 0xe66f1d6fb482a3c3uL), // ln(4.2)
    UInt256(0x17567cb4bf2df726uL, 0xffb3b935e28df9c4uL, 0x4322e0b8afa74fcbuL, 0xcf01b6216e3fa74auL), // ln(4.3)
    UInt256(0x17b4a6f68dfe5b9fuL, 0x376040816fa3fb92uL, 0x02d4dc098dec7e3euL, 0x65917b01e5c0a29buL), // ln(4.4)
    UInt256(0x1810b375dce91d94uL, 0x17e4f6712068402buL, 0xc3b35428cfd2865buL, 0x2f122c67916e770fuL), // ln(4.5)
    UInt256(0x186aba03b5daaca7uL, 0x2d148793558308e7uL, 0x39861a9a7791b026uL, 0x55fbb730ed5da9c1uL), // ln(4.6)
    UInt256(0x18c2d0e7b73741aduL, 0x5e4792d8af8c85ccuL, 0x880b31d8cd8994dcuL, 0x8f3486e5e798b654uL), // ln(4.7)
    UInt256(0x19190d0136ccbdfcuL, 0xa224d030709bb2ecuL, 0xf37a19b8c18cb826uL, 0xc56b3d2507834687uL), // ln(4.8)
    UInt256(0x196d81e4fa0a83a3uL, 0x243cdd4f040eb97euL, 0x90e2be8e133c09bbuL, 0xb4db21b72de2ccebuL), // ln(4.9)
    UInt256(0x19c041f7ed8d336auL, 0xfdf77a516075931fuL, 0x4494c70c0f6df2e0uL, 0xc850b62ac7c15bbauL), // ln(5.0)
    UInt256(0x1a115e873757d32fuL, 0xae0b1bbbe7f54a76uL, 0x80ae8e8bf8e80a80uL, 0x2c838f15b0f2b00cuL), // ln(5.1)
    UInt256(0x1a60e7ddf2a8662cuL, 0xcba25ed967c4a05buL, 0xe1f11b31b724af25uL, 0xb8d85dc2d50938f8uL), // ln(5.2)
    UInt256(0x1aaeed58d9cf2a63uL, 0x42b6215414870dd3uL, 0x7060c2825086f634uL, 0x8457e8c9189bbb86uL), // ln(5.3)
    UInt256(0x1afb7d78197bec5buL, 0x40cd502e90859442uL, 0xcf0f057cc30c27bcuL, 0x433bc6a1277c5e50uL), // ln(5.4)
    UInt256(0x1b46a5ef81519fd4uL, 0xbc1b445fcf9b2fdbuL, 0x5f4b3ab0cf075a59uL, 0x7ca08e413c0c9f0fuL), // ln(5.5)
    UInt256(0x1b9073b53f07131euL, 0xeaae458e926a89bbuL, 0x084cfe3f03cee7e4uL, 0x93d7416c80e36fafuL), // ln(5.6)
    UInt256(0x1bd8f30f4bbf3875uL, 0xb0a1117154c02a4cuL, 0xc0cfe0ee216bf689uL, 0xe1760d127515c919uL), // ln(5.7)
    UInt256(0x1c202f9fae6f0a0fuL, 0xcf49c38f53f4096euL, 0x0c5f0af0c549d653uL, 0xae36b035e1604215uL), // ln(5.8)
    UInt256(0x1c66346fb1fbb7d4uL, 0xd6a2a2b010136382uL, 0xad19865bfd3c4dd0uL, 0x9e510a306d4070fduL), // ln(5.9)
    UInt256(0x1cab0bfa2a200232uL, 0x26dfd40ed092e736uL, 0x4ff0786002a79441uL, 0xdc7a50645dcf42fcuL), // ln(6.0)
    UInt256(0x1ceec034df060881uL, 0x0861166816a28da3uL, 0x729f22db182cb91euL, 0xdff1aa12e3781ef1uL), // ln(6.1)
    UInt256(0x1d315a9934c98077uL, 0x3065ca1f7a021508uL, 0x78b12ab431fbd5dcuL, 0x846b1b0f4dc6b186uL), // ln(6.2)
    UInt256(0x1d72e42c21b6417duL, 0x8956c58cb2546b10uL, 0xe3e1ea03054e577auL, 0x11a7cae8a0dc8779uL), // ln(6.3)
    UInt256(0x1db365858403a29auL, 0xb11fadce20c659f7uL, 0x7fb73deff461c60duL, 0x72d36121d3e41274uL), // ln(6.4)
    UInt256(0x1df2e6d6e5fbaa62uL, 0x505d62b7c7bbd4a5uL, 0x3e6779d8f83f8b40uL, 0xcfe771022b55356cuL), // ln(6.5)
    UInt256(0x1e316ff1bde46e9buL, 0xe5039e1d3fb883f2uL, 0x6aa6ec04c240fbbauL, 0x90ca287ad21a8651uL), // ln(6.6)
    UInt256(0x1e6f084d359a8a7cuL, 0xe2c742dd93191b5buL, 0x4976ae0b1eeb9ed8uL, 0x7aa9d6008e1e3debuL), // ln(6.7)
    UInt256(0x1eabb70b848eb7cduL, 0xbd05f959981ff181uL, 0x0cebb2c32bbd1866uL, 0xd9ebb3127d537bf8uL), // ln(6.8)
    UInt256(0x1ee782fee5c0bfa3uL, 0xdab7e52f25979147uL, 0xa1582a95abe62da2uL, 0x813464a9d9b78d77uL), // ln(6.9)
    UInt256(0x1f2272ae325a5754uL, 0x6f69496cf261be04uL, 0x64c35ce644e9c3ffuL, 0xaae654abd72f6c24uL), // ln(7.0)
    UInt256(0x1f5c8c5928b0f8d1uL, 0x01dcd077e470a671uL, 0x29adbc12e19b530fuL, 0x517e731c16752cd6uL), // ln(7.1)
    UInt256(0x1f95d5fc66b2d0f9uL, 0x4fc82dcc40b03b4duL, 0x5b4c29b3f5e135a2uL, 0xf0a3ea9df3dd2a3duL), // ln(7.2)
    UInt256(0x1fce55551e156dc7uL, 0x840ddd16391c2bbcuL, 0x04828dc8c49a26fcuL, 0xfadfd28a3ca59267uL), // ln(7.3)
    UInt256(0x20060fe488024704uL, 0x31db3bee5fa5a708uL, 0x1f73ce60ec4465c8uL, 0x4633a04441c91fa8uL), // ln(7.4)
    UInt256(0x203d0af31d734667uL, 0xab9ad7ed308a1b7fuL, 0xac66d70743c2705cuL, 0xf38963a3b41b3f70uL), // ln(7.5)
    UInt256(0x20734b9398f61d13uL, 0xbf9bef0f04ead157uL, 0x4d0d052554410470uL, 0x8ede310f41769506uL), // ln(7.6)
    UInt256(0x20a8d6a5c61ec3beuL, 0x2d8d137b61875ac0uL, 0x7f79d08b04832b78uL, 0x5f362cc24b7aaf79uL), // ln(7.7)
    UInt256(0x20ddb0d9228e7929uL, 0x7945bc7537d928bcuL, 0x49c32b2ceb792ca1uL, 0xe4110b3bc1631caeuL), // ln(7.8)
    UInt256(0x2111deaf541ba0f5uL, 0xcaebb0f51a65136duL, 0xf652c98a51b29022uL, 0x1a358fd4341ad182uL), // ln(7.9)
    UInt256(0x2145647e7756e6d0uL, 0x35dab1ac80bd8e40uL, 0xdc2d9c97357ca228uL, 0x89e274612a300ee8uL), // ln(8.0)
    UInt256(0x217846734961ff57uL, 0xee70adca609a1ca3uL, 0x36e11577f760a538uL, 0x6e74741a13d64207uL), // ln(8.1)
    UInt256(0x21aa88932fcb67ecuL, 0x5bc87b551360b338uL, 0xa3bcc2354f848e25uL, 0x2439586f2a75804euL), // ln(8.2)
    UInt256(0x21dc2ebe20e7db72uL, 0x8e1d95d43cc96820uL, 0x5dba98ebd4f8f3f0uL, 0xe0b19b3f9b873c34uL), // ln(8.3)
    UInt256(0x220d3cb06eed261buL, 0x9851a32a627f121buL, 0x701f0e3a38236560uL, 0xbf0feee56d3d5365uL), // ln(8.4)
    UInt256(0x223db60477e1fc03uL, 0x41c0fd37f81725cauL, 0x6962116a6cd7f481uL, 0xf0fac651d39f786duL), // ln(8.5)
    UInt256(0x226d9e343c4aeec1uL, 0xbc51f46f62cd292fuL, 0x373214eb16d0db2euL, 0xa7a2879726fa56eduL), // ln(8.6)
    UInt256(0x229cf89ade551d0cuL, 0x7ced212b240891ceuL, 0x74311aebf99e53cfuL, 0xd96f5daecdba25cbuL), // ln(8.7)
    UInt256(0x22cbc8760b1b5339uL, 0xf3fe7bbaefe32afcuL, 0xf6e4103bf51609a1uL, 0x3e324c779e7b523duL), // ln(8.8)
    UInt256(0x22fa10e74f81addduL, 0x236f06020b82bc32uL, 0x1e55a8e973bdd8cbuL, 0x94cd06e78294bbfcuL), // ln(8.9)
    UInt256(0x2327d4f55a06152euL, 0xd48331aaa0a76f96uL, 0xb7c2885b36fc11beuL, 0x07b2fddd4a2926b2uL), // ln(9.0)
    UInt256(0x2355178d2ac8ce4buL, 0xc1cf31d359a7ff8auL, 0x5e960fb32dbb5c5fuL, 0xb27d0f833ac345d6uL), // ln(9.1)
    UInt256(0x2381db8332f7a441uL, 0xe9b2c2ccd5c23852uL, 0x2d954eccdebb3b89uL, 0x2e9c88a6a6185964uL), // ln(9.2)
    UInt256(0x23ae239464af9373uL, 0xde0927bb4a169d68uL, 0xe0833aaf66505358uL, 0xafa3c8883a20953cuL), // ln(9.3)
    UInt256(0x23d9f26734543948uL, 0x1ae5ce122fcbb537uL, 0x7c1a660b34b3203fuL, 0x67d5585ba05365f7uL), // ln(9.4)
    UInt256(0x24054a8c8c496149uL, 0x4456f2ed64e205a0uL, 0xa98363cc955be08buL, 0xa5ed444e97c2917auL), // ln(9.5)
    UInt256(0x24302e80b3e9b597uL, 0x5ec30b69f0dae257uL, 0xe7894deb28b64389uL, 0x9e0c0e9ac03df62auL), // ln(9.6)
    UInt256(0x245aa0ac2a85b4feuL, 0x0333ab19ea1731b5uL, 0x91b3ccd25bca8a5cuL, 0x12090b8b8b4767c1uL), // ln(9.7)
    UInt256(0x2484a36477277b3duL, 0xe0db1888844de8e9uL, 0x84f1f2c07a65951euL, 0x8d7bf32ce69d7c8duL), // ln(9.8)
    UInt256(0x24ae38ecedca8198uL, 0x92a6fbb90fcd0c52uL, 0xd278fbfff6957936uL, 0xbc02d5f3be746a07uL), // ln(9.9)
)
