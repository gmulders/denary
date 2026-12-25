package io.github.gmulders.denary.trig

import io.github.gmulders.denary.internal.UInt256

// Minimax polynomial coefficients for computing inverse hyperbolic sine.
// The polynomial approximates asinh(sqrt(t))/sqrt(t) over the interval
// [0, 0.01] using 29 terms (degree 28), with a maximum error of ~2.2e-78.
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
//
// Generated using the Sollya remez() function.
private val ASINH_MINIMAX_COEFFS = arrayOf(
    UInt256(0x0006a66c24f8416fuL, 0xb714a6c02e9e5f5buL, 0x8bf0f58740eaa756uL, 0xa5dddeeb1628ce21uL), // c_28
    UInt256(0x0007fbb256ad4c54uL, 0xd2c20c99e57df212uL, 0x9f00ae5670728baduL, 0xe5ddf46ffd31d6e1uL), // c_27 (neg)
    UInt256(0x000881ddc48aa156uL, 0x2c91da46619336dbuL, 0xbf15cadd2ec75795uL, 0x43787bf06e0dff56uL), // c_26
    UInt256(0x000904640f6463a0uL, 0x91df022e0291b7ebuL, 0xbf563f3ab928c5bfuL, 0x5e19148c6b06e67cuL), // c_25 (neg)
    UInt256(0x000993aaa25b3824uL, 0xe2b7dbee89347fcbuL, 0xaef0bc0289446c65uL, 0xb9b0d5758f15fb25uL), // c_24
    UInt256(0x000a326049ef6dfeuL, 0x966be247cb6784e4uL, 0x74a4688dac5a9455uL, 0x7f87001af680f7a3uL), // c_23 (neg)
    UInt256(0x000ae2fab77b219buL, 0x0ba7468b9c80cb22uL, 0x5fd4799df195630cuL, 0xc2956ddf919c3866uL), // c_22
    UInt256(0x000ba86f326be188uL, 0xa881f0888b1a84c6uL, 0x1a4974bf0c122892uL, 0x4ca31dec0de58c3euL), // c_21 (neg)
    UInt256(0x000c865bbfb063d6uL, 0x6d913175d68afad6uL, 0xab164093a722a5dbuL, 0x3867082bd244d446uL), // c_20
    UInt256(0x000d8137abd89d89uL, 0xb6247fa2ec528205uL, 0x0695cd8c3b23c81auL, 0xb0fd73652fbb89efuL), // c_19 (neg)
    UInt256(0x000e9e954706eb3euL, 0x44f4808d7a5c5496uL, 0x16a73848dd98dfc2uL, 0xe8a8083aa6a7e374uL), // c_18
    UInt256(0x000fe57c7db6db6duL, 0xb6db164047f62d99uL, 0xfdfa5a9a4d87837fuL, 0xc44f24772b6d1a68uL), // c_17 (neg)
    UInt256(0x00115ee9d45d1745uL, 0xd1745cac016e4c6auL, 0x38e383e6bb2a28f8uL, 0x3b67f037bca6f3e2uL), // c_16
    UInt256(0x00131683bdef7bdeuL, 0xf7bdef7b707f3d6fuL, 0x7329018904229d0duL, 0x671f2248714fe856uL), // c_15 (neg)
    UInt256(0x00151ba308d3dcb0uL, 0x8d3dcb08d37d63c6uL, 0xe83c1522b99dcd06uL, 0xaf2d8538e353f7dbuL), // c_14
    UInt256(0x001782dda12f684buL, 0xda12f684bda0ead5uL, 0x526c938b7b087801uL, 0xbead7dfedeb259e5uL), // c_13 (neg)
    UInt256(0x001a6863d70a3d70uL, 0xa3d70a3d70a3d6e1uL, 0x55aaabd95b8126b0uL, 0xbef729405b008b77uL), // c_12
    UInt256(0x001df3bd37a6f4deuL, 0x9bd37a6f4de9bd37uL, 0x92e553f97c67a762uL, 0xffb290702e489e4auL), // c_11 (neg)
    UInt256(0x00225de79e79e79euL, 0x79e79e79e79e79e7uL, 0x9e71e75acb49c651uL, 0x8360a9f2687dab7fuL), // c_10
    UInt256(0x0027fbca1af286bcuL, 0xa1af286bca1af286uL, 0xbca1ac994371d63fuL, 0x17ad08f77dca2f38uL), // c_9 (neg)
    UInt256(0x002f50f0f0f0f0f0uL, 0xf0f0f0f0f0f0f0f0uL, 0xf0f0f0f04be10acfuL, 0xb045a2ba33f1467euL), // c_8
    UInt256(0x0039333333333333uL, 0x3333333333333333uL, 0x333333333313334fuL, 0xb064868d58f4cee1uL), // c_7 (neg)
    UInt256(0x004713b13b13b13buL, 0x13b13b13b13b13b1uL, 0x3b13b13b13b13672uL, 0xcd761a577bb4ae85uL), // c_6
    UInt256(0x005ba2e8ba2e8ba2uL, 0xe8ba2e8ba2e8ba2euL, 0x8ba2e8ba2e8ba2e8uL, 0x3f8e0437f06de681uL), // c_5 (neg)
    UInt256(0x007c71c71c71c71cuL, 0x71c71c71c71c71c7uL, 0x1c71c71c71c71c71uL, 0xc713e2c479a7c129uL), // c_4
    UInt256(0x00b6db6db6db6db6uL, 0xdb6db6db6db6db6duL, 0xb6db6db6db6db6dbuL, 0x6db6db0f5d3afd99uL), // c_3 (neg)
    UInt256(0x0133333333333333uL, 0x3333333333333333uL, 0x3333333333333333uL, 0x3333333331095278uL), // c_2
    UInt256(0x02aaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaa59buL), // c_1 (neg)
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_0
)

// The even- and odd-degree terms of the polynomial above. That array runs
// from c_28 down to c_0, so the even-degree coefficients sit at the even
// positions.
internal val ASINH_EVEN_COEFFS = arrayOf(
    ASINH_MINIMAX_COEFFS[0],  ASINH_MINIMAX_COEFFS[2],  ASINH_MINIMAX_COEFFS[4],
    ASINH_MINIMAX_COEFFS[6],  ASINH_MINIMAX_COEFFS[8],  ASINH_MINIMAX_COEFFS[10],
    ASINH_MINIMAX_COEFFS[12], ASINH_MINIMAX_COEFFS[14], ASINH_MINIMAX_COEFFS[16],
    ASINH_MINIMAX_COEFFS[18], ASINH_MINIMAX_COEFFS[20], ASINH_MINIMAX_COEFFS[22],
    ASINH_MINIMAX_COEFFS[24], ASINH_MINIMAX_COEFFS[26], ASINH_MINIMAX_COEFFS[28],
)

internal val ASINH_ODD_COEFFS = arrayOf(
    ASINH_MINIMAX_COEFFS[1],  ASINH_MINIMAX_COEFFS[3],  ASINH_MINIMAX_COEFFS[5],
    ASINH_MINIMAX_COEFFS[7],  ASINH_MINIMAX_COEFFS[9],  ASINH_MINIMAX_COEFFS[11],
    ASINH_MINIMAX_COEFFS[13], ASINH_MINIMAX_COEFFS[15], ASINH_MINIMAX_COEFFS[17],
    ASINH_MINIMAX_COEFFS[19], ASINH_MINIMAX_COEFFS[21], ASINH_MINIMAX_COEFFS[23],
    ASINH_MINIMAX_COEFFS[25], ASINH_MINIMAX_COEFFS[27],
)

// Minimax polynomial coefficients for computing inverse hyperbolic cosine.
// The polynomial approximates acosh(1+t)/sqrt(2t) over the interval
// [0, 0.1] using 41 terms (degree 40), with a maximum error of ~1.9e-78.
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
//
// Generated using the Sollya remez() function.
private val ACOSH_MINIMAX_COEFFS = arrayOf(
    UInt256(0x00000000000001b4uL, 0x65da9cf8ba1bc5dduL, 0x26011acd08619a6duL, 0xd247fb9a542de43fuL), // c_40
    UInt256(0x0000000000000709uL, 0x63fb5a0aaf8b6432uL, 0x1d09b129fa3941b7uL, 0xaaff12229b58a259uL), // c_39 (neg)
    UInt256(0x0000000000001214uL, 0xedfdea9b298e155auL, 0x6608099f63112783uL, 0xad5c9bae510549efuL), // c_38
    UInt256(0x00000000000027d0uL, 0x45556af4585e8ee1uL, 0x093452b101241364uL, 0x5e64a4116ce83b98uL), // c_37 (neg)
    UInt256(0x00000000000053eeuL, 0x3e07fc4e2cb323dauL, 0x1552d72c8f5d268cuL, 0x143fc195c6573f5fuL), // c_36
    UInt256(0x000000000000af5fuL, 0x427a69ae34b8f5c7uL, 0x52831728a2fe8543uL, 0xce2bbc167bafc258uL), // c_35 (neg)
    UInt256(0x0000000000016e3duL, 0x6a761ff5ed8bed0auL, 0x8776f0ffbfc1cf81uL, 0x7141efa7236be803uL), // c_34
    UInt256(0x000000000002fda0uL, 0x5f9043ba48e93aecuL, 0x83ee4504f54b6f19uL, 0x4b5854dd1e2461f8uL), // c_33 (neg)
    UInt256(0x00000000000642a7uL, 0xc535144974384a12uL, 0x7f3482eabe33d9dfuL, 0xede070370cccaa91uL), // c_32
    UInt256(0x00000000000d1f8fuL, 0x78bfed0eb4db5b38uL, 0x947c38818b54e7d2uL, 0x4fd225f852da0acfuL), // c_31 (neg)
    UInt256(0x00000000001b8d2euL, 0x5601e7fda2bda8e8uL, 0xb60a55f631e42dfduL, 0xeb01678c47130d66uL), // c_30
    UInt256(0x000000000039efbduL, 0x4b632719ea3080cbuL, 0xbd28106a080528f0uL, 0xd02e19308e761a7duL), // c_29 (neg)
    UInt256(0x00000000007a0af9uL, 0x83634ffdc4f8dabbuL, 0xac64953c36178e4buL, 0x59a99640e69004c7uL), // c_28
    UInt256(0x0000000001018f96uL, 0x3c2287d058e024b8uL, 0xfb99a11870e573f0uL, 0x791a65789bc38d9euL), // c_27 (neg)
    UInt256(0x000000000220a578uL, 0xbf52bfc839925d9auL, 0x4c50e7868665ab46uL, 0x050401daac8ed070uL), // c_26
    UInt256(0x00000000048234d5uL, 0xc2b96952981a9f28uL, 0x9ab58c39dab1951euL, 0xe56a2dcbd3f78381uL), // c_25 (neg)
    UInt256(0x000000000993aac3uL, 0x62f9782889251005uL, 0xdbbd733d72305a8euL, 0xaa22209d816e627fuL), // c_24
    UInt256(0x000000001464c095uL, 0x0f7d46ceeacf6ebeuL, 0x058f3702e491c865uL, 0x4b1e432ddf663b5buL), // c_23 (neg)
    UInt256(0x000000002b8beadduL, 0xf555555554a79cbcuL, 0xfb2dc5a52cb4a59buL, 0xc7cd2682b87d8a4buL), // c_22
    UInt256(0x000000005d437993uL, 0x5f417d05f411348cuL, 0x9502b74e76abcd97uL, 0x1a86d4d7b21bc6eeuL), // c_21 (neg)
    UInt256(0x00000000c865bbfbuL, 0x063e7063e70605b9uL, 0x5e43301129f6499euL, 0xebd4e8b765899ba1uL), // c_20
    UInt256(0x00000001b026f57buL, 0x13b13b13b13b1205uL, 0x3ee339e073b0723duL, 0x73a030f32876c4f9uL), // c_19 (neg)
    UInt256(0x00000003a7a551c1uL, 0xbacf914c1bacf909uL, 0xb1c744b7a5219c92uL, 0xcb6d596ebc93bf69uL), // c_18
    UInt256(0x00000007f2be3edbuL, 0x6db6db6db6db6db6uL, 0x9b78a1d263b1cc5cuL, 0xfc29ed9e007fc00fuL), // c_17 (neg)
    UInt256(0x000000115ee9d45duL, 0x1745d1745d1745d1uL, 0x731b6702d2522651uL, 0x72a97b96b11bf08buL), // c_16
    UInt256(0x000000262d077bdeuL, 0xf7bdef7bdef7bdefuL, 0x7bd97f829dd4b82buL, 0x5fb44abee8cc4c18uL), // c_15 (neg)
    UInt256(0x000000546e8c234fuL, 0x72c234f72c234f72uL, 0xc234e2b2bb453045uL, 0xc1853e75fb29a874uL), // c_14
    UInt256(0x000000bc16ed097buL, 0x425ed097b425ed09uL, 0x7b425e8f2dc95cbcuL, 0x84cc5baa226e4dd6uL), // c_13 (neg)
    UInt256(0x000001a6863d70a3uL, 0xd70a3d70a3d70a3duL, 0x70a3d7098ca92d1duL, 0xab2a636f10b9320fuL), // c_12
    UInt256(0x000003be77a6f4deuL, 0x9bd37a6f4de9bd37uL, 0xa6f4de9bd1eaad9cuL, 0x028f17a95c0430f4uL), // c_11 (neg)
    UInt256(0x0000089779e79e79uL, 0xe79e79e79e79e79euL, 0x79e79e79e79b8f51uL, 0x91d4012a6d2f72d6uL), // c_10
    UInt256(0x000013fde50d7943uL, 0x5e50d79435e50d79uL, 0x435e50d79435e0a0uL, 0x30b60c5b8948d1a1uL), // c_9 (neg)
    UInt256(0x00002f50f0f0f0f0uL, 0xf0f0f0f0f0f0f0f0uL, 0xf0f0f0f0f0f0f0ebuL, 0x962d2baae40b9e61uL), // c_8
    UInt256(0x0000726666666666uL, 0x6666666666666666uL, 0x6666666666666666uL, 0x615de7f72116d589uL), // c_7 (neg)
    UInt256(0x00011c4ec4ec4ec4uL, 0xec4ec4ec4ec4ec4euL, 0xc4ec4ec4ec4ec4ecuL, 0x4ec15d1345f788b4uL), // c_6
    UInt256(0x0002dd1745d1745duL, 0x1745d1745d1745d1uL, 0x745d1745d1745d17uL, 0x45d1728ccb8b388auL), // c_5 (neg)
    UInt256(0x0007c71c71c71c71uL, 0xc71c71c71c71c71cuL, 0x71c71c71c71c71c7uL, 0x1c71c71bd15936d2uL), // c_4
    UInt256(0x0016db6db6db6db6uL, 0xdb6db6db6db6db6duL, 0xb6db6db6db6db6dbuL, 0x6db6db6db6b9149auL), // c_3 (neg)
    UInt256(0x004cccccccccccccuL, 0xccccccccccccccccuL, 0xccccccccccccccccuL, 0xccccccccccccc8dfuL), // c_2
    UInt256(0x0155555555555555uL, 0x5555555555555555uL, 0x5555555555555555uL, 0x5555555555555555uL), // c_1 (neg)
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_0
)

// The even- and odd-degree terms of the polynomial above. That array runs
// from c_40 down to c_0, so the even-degree coefficients sit at the even
// positions.
internal val ACOSH_EVEN_COEFFS = arrayOf(
    ACOSH_MINIMAX_COEFFS[0],  ACOSH_MINIMAX_COEFFS[2],  ACOSH_MINIMAX_COEFFS[4],
    ACOSH_MINIMAX_COEFFS[6],  ACOSH_MINIMAX_COEFFS[8],  ACOSH_MINIMAX_COEFFS[10],
    ACOSH_MINIMAX_COEFFS[12], ACOSH_MINIMAX_COEFFS[14], ACOSH_MINIMAX_COEFFS[16],
    ACOSH_MINIMAX_COEFFS[18], ACOSH_MINIMAX_COEFFS[20], ACOSH_MINIMAX_COEFFS[22],
    ACOSH_MINIMAX_COEFFS[24], ACOSH_MINIMAX_COEFFS[26], ACOSH_MINIMAX_COEFFS[28],
    ACOSH_MINIMAX_COEFFS[30], ACOSH_MINIMAX_COEFFS[32], ACOSH_MINIMAX_COEFFS[34],
    ACOSH_MINIMAX_COEFFS[36], ACOSH_MINIMAX_COEFFS[38], ACOSH_MINIMAX_COEFFS[40],
)

internal val ACOSH_ODD_COEFFS = arrayOf(
    ACOSH_MINIMAX_COEFFS[1],  ACOSH_MINIMAX_COEFFS[3],  ACOSH_MINIMAX_COEFFS[5],
    ACOSH_MINIMAX_COEFFS[7],  ACOSH_MINIMAX_COEFFS[9],  ACOSH_MINIMAX_COEFFS[11],
    ACOSH_MINIMAX_COEFFS[13], ACOSH_MINIMAX_COEFFS[15], ACOSH_MINIMAX_COEFFS[17],
    ACOSH_MINIMAX_COEFFS[19], ACOSH_MINIMAX_COEFFS[21], ACOSH_MINIMAX_COEFFS[23],
    ACOSH_MINIMAX_COEFFS[25], ACOSH_MINIMAX_COEFFS[27], ACOSH_MINIMAX_COEFFS[29],
    ACOSH_MINIMAX_COEFFS[31], ACOSH_MINIMAX_COEFFS[33], ACOSH_MINIMAX_COEFFS[35],
    ACOSH_MINIMAX_COEFFS[37], ACOSH_MINIMAX_COEFFS[39],
)

// Minimax polynomial coefficients for computing inverse hyperbolic tangent.
// The polynomial approximates atanh(sqrt(t))/sqrt(t) over the interval
// [0, 0.01] using 29 terms (degree 28), with a maximum error of ~2.8e-77.
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
//
// Generated using the Sollya remez() function.
internal val ATANH_MINIMAX_COEFFS = arrayOf(
    UInt256(0x0052b59da4aeeecfuL, 0xfdfd7f63589c0ce6uL, 0x12b68a81ebae60d6uL, 0x5b07889237acea12uL), // c_28
    UInt256(0x0049b55702a7f5a9uL, 0x0af3788851523c05uL, 0x0297fd1f70bd6091uL, 0x73563a9707d9288euL), // c_27
    UInt256(0x004d510ad663ef1buL, 0x9cfb435e81aac8a7uL, 0xb7142273fd838478uL, 0xbab79c546ef64179uL), // c_26
    UInt256(0x0050500c525acdc8uL, 0x8e432d43f7bac6dfuL, 0x3c7918b299761745uL, 0x07a89a1f57feae02uL), // c_25
    UInt256(0x005397843106d77cuL, 0xdf034c768a5493e5uL, 0xc79f2d09d1fc95f1uL, 0xc58ec883e40ab493uL), // c_24
    UInt256(0x00572620a6f6b0bfuL, 0xb1b3b8f120e332d0uL, 0x5e4f5b281df7ce4duL, 0x1428786aa409d156uL), // c_23
    UInt256(0x005b05b05b20fa7auL, 0xc68ee5ab759f8b95uL, 0x65489f18f8ddec16uL, 0x31a8f08e580edf70uL), // c_22
    UInt256(0x005f417d05f3c507uL, 0xafad70409d7c531auL, 0x2d72bcd5ea78edfduL, 0xce4a65e7aac4df88uL), // c_21
    UInt256(0x0063e7063e7064b6uL, 0x41464885bff6a1b2uL, 0x991f5d43915fb4c9uL, 0xa4933bbd2fbb04cauL), // c_20
    UInt256(0x0069069069069067uL, 0x56ec2f467cb3bd1euL, 0xa0023c463853dee4uL, 0x3459acf2345e3e48uL), // c_19
    UInt256(0x006eb3e45306eb3euL, 0x482096fecd70f323uL, 0x13c8678eb1d9105duL, 0xbdf1c2e8ae9aeaebuL), // c_18
    UInt256(0x0075075075075075uL, 0x074c291dd373ed93uL, 0xa984ab97b1d7d086uL, 0x536c9f1253140eebuL), // c_17
    UInt256(0x007c1f07c1f07c1fuL, 0x07c1f5c36eef220cuL, 0xd56ff76b6de03854uL, 0xf42dc89480823e24uL), // c_16
    UInt256(0x0084210842108421uL, 0x0842107eaf3a2d6cuL, 0x7df55c50376a1463uL, 0x4ba955223a0b0da3uL), // c_15
    UInt256(0x008d3dcb08d3dcb0uL, 0x8d3dcb08d890ba74uL, 0x0ddd2cf505aaaf72uL, 0x1ee095273e7975b9uL), // c_14
    UInt256(0x0097b425ed097b42uL, 0x5ed097b425e9a609uL, 0x3fa3bc2cf6aa63d5uL, 0x5d68b2ceb85e0e50uL), // c_13
    UInt256(0x00a3d70a3d70a3d7uL, 0x0a3d70a3d70a3f76uL, 0xa93f514a0e26fd66uL, 0xad2fa729f521a917uL), // c_12
    UInt256(0x00b21642c8590b21uL, 0x642c8590b21642c7uL, 0x5abc7cef492ec2bbuL, 0x90669c0154098e0cuL), // c_11
    UInt256(0x00c30c30c30c30c3uL, 0x0c30c30c30c30c30uL, 0xc371b6ffe73de6b8uL, 0xea035f3b514ea93auL), // c_10
    UInt256(0x00d79435e50d7943uL, 0x5e50d79435e50d79uL, 0x435e3056fcbb7b3euL, 0xce073b930e360748uL), // c_9
    UInt256(0x00f0f0f0f0f0f0f0uL, 0xf0f0f0f0f0f0f0f0uL, 0xf0f0f0f922ff34bfuL, 0xfc32165f0f66d9beuL), // c_8
    UInt256(0x0111111111111111uL, 0x1111111111111111uL, 0x111111110f7a024fuL, 0x22653f5d81b82243uL), // c_7
    UInt256(0x013b13b13b13b13buL, 0x13b13b13b13b13b1uL, 0x3b13b13b13b175ffuL, 0xb0099cba59bfce99uL), // c_6
    UInt256(0x01745d1745d1745duL, 0x1745d1745d1745d1uL, 0x745d1745d1745d11uL, 0x2b9c3bdfe17e54abuL), // c_5
    UInt256(0x01c71c71c71c71c7uL, 0x1c71c71c71c71c71uL, 0xc71c71c71c71c71cuL, 0x723438613eb54cb2uL), // c_4
    UInt256(0x0249249249249249uL, 0x2492492492492492uL, 0x4924924924924924uL, 0x92491fdea5ff2552uL), // c_3
    UInt256(0x0333333333333333uL, 0x3333333333333333uL, 0x3333333333333333uL, 0x333333334ed1d6c3uL), // c_2
    UInt256(0x0555555555555555uL, 0x5555555555555555uL, 0x5555555555555555uL, 0x55555555555514aauL), // c_1
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_0
)

// Minimax polynomial coefficients for computing hyperbolic sine.
// The polynomial approximates sinh(sqrt(t))/sqrt(t) over the interval
// [0, 0.25] using 21 terms (degree 20), with a maximum error of ~4.4e-78.
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
//
// Generated using the Sollya remez() function.
internal val SINH_MINIMAX_COEFFS = arrayOf(
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000b335b0uL, 0x39893b7a4feb56c0uL), // c_20
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x000000047a64c12euL, 0xaa4bce87eeaebbafuL), // c_19
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x000019ec8d1cd1ecuL, 0x52b64ca6869fce81uL), // c_18
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x0086e2ce38b6a95cuL, 0x17877b4fa9969c1buL), // c_17
    UInt256(0x0000000000000000uL, 0x0000000000000002uL, 0x73024a9ba1aa42a2uL, 0xeabbc7b94837e6d4uL), // c_16
    UInt256(0x0000000000000000uL, 0x0000000000000a1auL, 0x6973c1fade216d86uL, 0x822a66e3bfab26f4uL), // c_15
    UInt256(0x0000000000000000uL, 0x000000000024b3f3uL, 0x1686b15af57c6292uL, 0x605c82640d65672cuL), // c_14
    UInt256(0x0000000000000000uL, 0x00000000746ac70buL, 0x733a8c82a6863c35uL, 0x5c9b9345946a8dfcuL), // c_13
    UInt256(0x0000000000000000uL, 0x0000013f3ccdd165uL, 0xfa8d4e44a4197773uL, 0xb5ac609d33b64aeduL), // c_12
    UInt256(0x0000000000000000uL, 0x0002ec368262c703uL, 0x3b2f70e09bafec4euL, 0xb06b53298457626cuL), // c_11
    UInt256(0x0000000000000000uL, 0x05c6e3bdb73d5c62uL, 0xfbc51bf3b9b91486uL, 0x1cf946e00f025c56uL), // c_10
    UInt256(0x0000000000000009uL, 0x7a4da340a0ab9265uL, 0x0f61dbdcb3a5abf5uL, 0xb955b040908ec19auL), // c_9
    UInt256(0x0000000000000ca9uL, 0x63b81856a5359302uL, 0x8cbbb8d7ff53ba46uL, 0x8d6b69d4bb6416a3uL), // c_8
    UInt256(0x00000000000d73f9uL, 0xf399dc0f88ec32b5uL, 0x8774657f48f5eaf6uL, 0x383e7e2976f7fa15uL), // c_7
    UInt256(0x000000000b092309uL, 0xd43684be51c198e9uL, 0x1d7b4269d9babdfauL, 0x238e3c232bd4e686uL), // c_6
    UInt256(0x00000006b99159fduL, 0x5138e3f9d1f92e0duL, 0xf71c7880adcbc46duL, 0xaaab1636c2a80078uL), // c_5
    UInt256(0x000002e3bc74aad8uL, 0xe671f5583911ca00uL, 0x2e3bc74aad8e671fuL, 0x5583911ccc06ff7duL), // c_4
    UInt256(0x0000d00d00d00d00uL, 0xd00d00d00d00d00duL, 0x00d00d00d00d00d0uL, 0x0d00d00d0074c1f7uL), // c_3
    UInt256(0x0022222222222222uL, 0x2222222222222222uL, 0x2222222222222222uL, 0x2222222222228669uL), // c_2
    UInt256(0x02aaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaa7fuL), // c_1
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL), // c_0
)

// Minimax polynomial coefficients for computing hyperbolic cosine.
// The polynomial approximates cosh(sqrt(t)) over the interval
// [0, 0.25] using 21 terms (degree 20), with a maximum error of ~1.4e-76.
//
// Each coefficient is a 256-bit fixed-point integer scaled by 2^252.
//
// Generated using the Sollya remez() function.
internal val COSH_MINIMAX_COEFFS = arrayOf(
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x000000001cb41e95uL, 0xb9ab675ba7f34082uL), // c_20
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x000000aea558290auL, 0x61ad5d7db96bdd35uL), // c_19
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x0003bf30652bc561uL, 0x2745a01c77e74219uL), // c_18
    UInt256(0x0000000000000000uL, 0x0000000000000000uL, 0x12710231c0f82a9buL, 0x6f808078214970cauL), // c_17
    UInt256(0x0000000000000000uL, 0x0000000000000050uL, 0xd34b9e0fd6f30edeuL, 0x81520591f076ac7auL), // c_16
    UInt256(0x0000000000000000uL, 0x0000000000013932uL, 0xc5047d60e60c1a00uL, 0x0b625c9c7012fae8uL), // c_15
    UInt256(0x0000000000000000uL, 0x0000000004286289uL, 0x8d42174dcf173545uL, 0xb884b072c9ed6581uL), // c_14
    UInt256(0x0000000000000000uL, 0x0000000c4742fe35uL, 0x272cd1c790285781uL, 0x6e2b850441f58863uL), // c_13
    UInt256(0x0000000000000000uL, 0x00001f2cf01972f5uL, 0x77cca4b4067caaa0uL, 0x5a0a013c1251ff44uL), // c_12
    UInt256(0x0000000000000000uL, 0x004338e5b6dfe14auL, 0x5143242dfcce3b07uL, 0xd59800aa3cabd1bcuL), // c_11
    UInt256(0x0000000000000000uL, 0x7950ae900808941euL, 0xa72b4afe3c2eaf01uL, 0x4f470d5de3d2fd80uL), // c_10
    UInt256(0x00000000000000b4uL, 0x13c31dcbecbbdd80uL, 0x24435161554bc33cuL, 0xb02bd494fe96d17euL), // c_9
    UInt256(0x000000000000d73fuL, 0x9f399dc0f88ec32buL, 0x58774657f48f5eafuL, 0x6513da334179e6e6uL), // c_8
    UInt256(0x0000000000c9cba5uL, 0x4603e4e905d6f8a2uL, 0xefd1f2754668c46duL, 0x4b9f6d4f44d8e20duL), // c_7
    UInt256(0x000000008f76c77fuL, 0xc6c4bdaa26d4c3d6uL, 0x7f425f600e7ba5b3uL, 0xce395a8e554c12f5uL), // c_6
    UInt256(0x00000049f93edde2uL, 0x7d71cbbc05b4fa99uL, 0x9e392d8777c170b6uL, 0x5559f2ba9fe0a07cuL), // c_5
    UInt256(0x00001a01a01a01a0uL, 0x1a01a01a01a01a01uL, 0xa01a01a01a01a01auL, 0x01a01a0904e9697duL), // c_4
    UInt256(0x0005b05b05b05b05uL, 0xb05b05b05b05b05buL, 0x05b05b05b05b05b0uL, 0x5b05b05af65a803auL), // c_3
    UInt256(0x00aaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaaaaaaaauL, 0xaaaaaaaaaabb82d9uL), // c_2
    UInt256(0x07ffffffffffffffuL, 0xffffffffffffffffuL, 0xffffffffffffffffuL, 0xfffffffffffff8a6uL), // c_1
    UInt256(0x1000000000000000uL, 0x0000000000000000uL, 0x0000000000000000uL, 0x0000000000000001uL), // c_0
)
