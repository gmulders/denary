package io.github.gmulders.denary.trig

import io.github.gmulders.denary.*
import io.github.gmulders.denary.arithmetic.*
import io.github.gmulders.denary.quantize.*
import io.github.gmulders.denary.internal.*

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TrigTest {

    private fun assertDecimalEquals(expected: String, actual: Decimal128, msg: String = "") {
        val exp = Decimal128.parse(expected)
        assertEquals(exp.toString(), actual.toString(), "$msg: expected=$expected actual=$actual")
    }

    @Test
    fun sinSpecialCases() {
        assertEquals(Decimal128.ZERO, sin(Decimal128.ZERO))
        assertEquals(Decimal128.NEGATIVE_ZERO, sin(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, sin(Decimal128.NaN).isNaN)
        assertEquals(true, sin(Decimal128.POSITIVE_INFINITY).isNaN)
        assertEquals(true, sin(Decimal128.NEGATIVE_INFINITY).isNaN)
    }

    @Test
    fun cosSpecialCases() {
        assertEquals(Decimal128.ONE, cos(Decimal128.ZERO))
        assertEquals(Decimal128.ONE, cos(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, cos(Decimal128.NaN).isNaN)
        assertEquals(true, cos(Decimal128.POSITIVE_INFINITY).isNaN)
        assertEquals(true, cos(Decimal128.NEGATIVE_INFINITY).isNaN)
    }

    @Test
    fun tanSpecialCases() {
        assertEquals(Decimal128.ZERO, tan(Decimal128.ZERO))
        assertEquals(Decimal128.NEGATIVE_ZERO, tan(Decimal128.NEGATIVE_ZERO))
        assertEquals(true, tan(Decimal128.NaN).isNaN)
        assertEquals(true, tan(Decimal128.POSITIVE_INFINITY).isNaN)
        assertEquals(true, tan(Decimal128.NEGATIVE_INFINITY).isNaN)
    }

    @Test
    fun sinBasicValues() {
        assertDecimalEquals("0.09983341664682815230681419841062203", sin(Decimal128.parse("0.1")), "sin(0.1)")
        assertDecimalEquals("0.4794255386042030002732879352155714", sin(Decimal128.parse("0.5")), "sin(0.5)")
        assertDecimalEquals("0.8414709848078965066525023216302990", sin(Decimal128.parse("1")), "sin(1)")
    }

    @Test
    fun cosBasicValues() {
        assertDecimalEquals("0.9950041652780257660955619878038703", cos(Decimal128.parse("0.1")), "cos(0.1)")
        assertDecimalEquals("0.8775825618903727161162815826038297", cos(Decimal128.parse("0.5")), "cos(0.5)")
        assertDecimalEquals("0.5403023058681397174009366074429766", cos(Decimal128.parse("1")), "cos(1)")
    }

    @Test
    fun tanBasicValues() {
        assertDecimalEquals("0.1003346720854505450580800457811115", tan(Decimal128.parse("0.1")), "tan(0.1)")
        assertDecimalEquals("0.5463024898437905132551794657802854", tan(Decimal128.parse("0.5")), "tan(0.5)")
        assertDecimalEquals("1.557407724654902230506974807458360", tan(Decimal128.parse("1")), "tan(1)")
    }

    @Test
    fun sinNegative() {
        val sinPos = sin(Decimal128.parse("1"))
        val sinNeg = sin(Decimal128.parse("-1"))
        assertEquals(sinPos.negate().toString(), sinNeg.toString(), "sin(-1) = -sin(1)")
    }

    @Test
    fun cosEven() {
        val cosPos = cos(Decimal128.parse("1"))
        val cosNeg = cos(Decimal128.parse("-1"))
        assertEquals(cosPos.toString(), cosNeg.toString(), "cos(-1) = cos(1)")
    }

    @Test
    fun sinLargerValues() {
        assertDecimalEquals("0.9092974268256816953960198659117448", sin(Decimal128.parse("2")), "sin(2)")
        assertDecimalEquals("0.1411200080598672221007448028081103", sin(Decimal128.parse("3")), "sin(3)")
    }

    @Test
    fun cosLargerValues() {
        assertDecimalEquals("-0.4161468365471423869975682295007622", cos(Decimal128.parse("2")), "cos(2)")
        assertDecimalEquals("-0.9899924966004454572715727947312613", cos(Decimal128.parse("3")), "cos(3)")
    }

    @Test
    fun atanBasicValues() {
        assertDecimalEquals("0.09966865249116202737844611987802059", atan(Decimal128.parse("0.1")), "atan(0.1)")
        assertDecimalEquals("0.7853981633974483096156608458198757", atan(Decimal128.parse("1")), "atan(1)")
        assertDecimalEquals("1.234567890123456789012345678901234E-17",
            atan(Decimal128.parse("1.234567890123456789012345678901234E-17")), "atan(34-digit at boundary)")
        assertDecimalEquals("1.234567890123456789012345678901228E-16",
            atan(Decimal128.parse("1.234567890123456789012345678901234E-16")), "atan(34-digit adj=-16)")
        assertDecimalEquals("1.234567890123456789012282956355489E-11",
            atan(Decimal128.parse("1.234567890123456789012345678901234E-11")), "atan(34-digit adj=-11)")
    }

    @Test
    fun asinBasicValues() {
        assertDecimalEquals("0.1001674211615597963455231794526933", asin(Decimal128.parse("0.1")), "asin(0.1)")
        assertDecimalEquals("0.5235987755982988730771072305465838", asin(Decimal128.parse("0.5")), "asin(0.5)")
    }

    @Test
    fun acosBasicValues() {
        assertDecimalEquals("1.470628905633336822885798512187058", acos(Decimal128.parse("0.1")), "acos(0.1)")
        assertDecimalEquals("0", acos(Decimal128.parse("1")), "acos(1)")
    }

    // A zero with a positive exponent is as far from 1 as any other zero.
    @Test
    fun acosOfAZeroWithAnExponentIsHalfPi() {
        for (zero in listOf("0", "-0", "0E+5", "-0E+5", "0E+6111", "0E-6176")) {
            assertDecimalEquals("1.570796326794896619231321691639751", acos(Decimal128.parse(zero)), "acos($zero)")
        }
    }

    @Test
    fun acosNegativeOneIsPi() {
        val s = Decimal128Status()
        val r = acos(Decimal128.NEGATIVE_ONE, Decimal128Context.DEFAULT, s)
        assertDecimalEquals("3.141592653589793238462643383279503", r, "acos(-1) = π")
        assertEquals(true, s.isRaised(Signal.INEXACT), "acos(-1) raises INEXACT")
    }

    // For a short x around 1E-15 the first two terms of the series can be a
    // Decimal128 or a tie exactly, and then the third term decides the
    // rounding. sin(1.5E-15) is x - x^3/6 = 1.4999...4375E-15 plus x^5/120,
    // so just above a tie, and tan(3E-16) is just above x + x^3/3.
    @Test
    fun sinAndTanOfAShortSmallXSeeTheThirdTerm() {
        assertEquals("1.499999999999999999999999999999438E-15", sin(Decimal128.parse("1.5E-15")).toString())
        val up = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
        val down = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
        val x = Decimal128.parse("3E-16")
        assertEquals("3.000000000000000000000000000000091E-16", tan(x, up).toString())
        assertEquals("3.000000000000000000000000000000090E-16", tan(x, down).toString())
    }

    // Just below 1, acos is sqrt(2ε) times a series in ε = 1 - x. The first
    // case is next to a tie. In the second sqrt(2ε) is 1.2E-6 exactly and the
    // first three terms of the series end within 34 digits, so only the
    // fourth term says that the result is not exact.
    @Test
    fun acosJustBelowOneKeepsEnoughDigitsToRound() {
        val nearest = acos(Decimal128.parse("0.9999999999777"))
        assertEquals("0.000006678323142838010600163921905250863", nearest.toString())
        val up = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
        val down = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
        val x = Decimal128.parse("0.99999999999928")
        assertEquals("0.000001200000000000072000000000011664001", acos(x, up).toString())
        assertEquals("0.000001200000000000072000000000011664000", acos(x, down).toString())
    }

    @Test
    fun acosNearNegativeOneGeneralPath() {
        // An x near -1 still goes through the general formula
        // 2 * atan(sqrt((1 - x)/(1 + x))).
        assertDecimalEquals("3.096867566421059807212947150607952", acos(Decimal128.parse("-0.999")), "acos(-0.999)")
    }

    @Test
    fun acosTinyNegativeRoundsUpOneUlp() {
        // π/2 rounds down to ...751, because the digits after the 34th are only
        // 0.442 of a unit. acos(-9E-35) is π/2 + 9E-35, and those 0.09 of a unit
        // take it past halfway, so it rounds up to ...752.
        assertDecimalEquals("1.570796326794896619231321691639752",
            acos(Decimal128.parse("-9E-35")), "acos(-9E-35)")
    }

    @Test
    fun acosTinyPositiveRoundsDownOneUlp() {
        assertDecimalEquals("1.570796326794896619231321691639750",
            acos(Decimal128.parse("9.5E-34")), "acos(9.5E-34)")
    }

    // acos falls as x grows, and rounding must keep that order.
    @Test
    fun acosTinyMonotonic() {
        assertDecimalEquals("1.570796326794896619231321691639751", acos(Decimal128.parse("3E-34")), "acos(3E-34)")
        assertDecimalEquals("1.570796326794896619231321691639751", acos(Decimal128.parse("6E-34")), "acos(6E-34)")
        assertDecimalEquals("1.570796326794896619231321691639750", acos(Decimal128.parse("9.5E-34")), "acos(9.5E-34)")
    }

    @Test
    fun atanSmallRaisesInexact() {
        val status = Decimal128Status()
        val result = atan(Decimal128.parse("1E-33"), Decimal128Context.DEFAULT, status)
        assertEquals("1.000000000000000000000000000000000E-33", result.toString())
        assertEquals(true, status.isRaised(Signal.INEXACT), "INEXACT should be raised for atan(1E-33)")
        assertEquals(true, status.isRaised(Signal.ROUNDED), "ROUNDED should be raised for atan(1E-33)")
    }

    @Test
    fun pythagoreanIdentity() {
        val x = Decimal128.parse("0.7")
        val s = sin(x)
        val c = cos(x)
        val s2 = multiply(s, s)
        val c2 = multiply(c, c)
        val sum = add(s2, c2)
        val reduced = trim(sum)
        assertEquals("1", reduced.toString(),
            "sin^2(0.7) + cos^2(0.7) should round to 1")
    }

    @Test
    fun atan2WithDefaultArgs() {
        val result = atan2(Decimal128.ONE, Decimal128.ONE)
        assertEquals("0.7853981633974483096156608458198757", result.toString())
    }

    // When x is negative and y is tiny, atan2 is π minus a very small atan. π
    // rounded to 34 digits ends in ...503, because its digits go on as ...50288
    // and that rounds up. Taking even a little away from π can bring it below
    // halfway, and then it rounds to ...502. The expected values come from
    // mpmath.
    private fun testAtan2(yStr: String, xStr: String, expected: String) {
        val result = atan2(Decimal128.parse(yStr), Decimal128.parse(xStr))
        assertEquals(expected, result.toString(), "atan2($yStr, $xStr)")
    }

    @Test fun atan2NearPiMisround5em34() =
        testAtan2("5E-34", "-1", "3.141592653589793238462643383279502")
    @Test fun atan2NearPiMisround8em34() =
        testAtan2("8E-34", "-1", "3.141592653589793238462643383279502")
    @Test fun atan2NearPiMisround9em34() =
        testAtan2("9E-34", "-1", "3.141592653589793238462643383279502")

    // For a smaller y the result stays above halfway, and still rounds to ...503.
    @Test fun atan2NearPiBelowBoundary1em34() =
        testAtan2("1E-34", "-1", "3.141592653589793238462643383279503")
    @Test fun atan2NearPiBelowBoundary1em35() =
        testAtan2("1E-35", "-1", "3.141592653589793238462643383279503")
    @Test fun atan2NearPiBelowBoundary1em36() =
        testAtan2("1E-36", "-1", "3.141592653589793238462643383279503")

    @Test
    fun atan2SmallRatioGuardDigits() {
        // Here the ratio y/x has more than 34 digits, and it must not be rounded
        // before atan is taken. The expected values come from mpmath.
        testAtan2("3861697452691679980304956052594525E-39", "3", "0.000001287232484229849025984748423992216")
        testAtan2("8807804438966682686682128816543891E-39", "3", "0.000002935934812980458590181237595920369")
        testAtan2("4446067163425755404416167281820665E-39", "3", "0.000001482022387807500101577766418047808")
        testAtan2("5539633449004110027397692746915992E-39", "3", "0.000001846544482999271271896477536793337")
        // Larger ratios that take the same path.
        testAtan2("1.234567890123456789012345678901234E-4", "3", "0.00004115226298088465382582292344851348")
        testAtan2("2.5E-3", "7", "0.0003571428419582130182611344806463775")
        testAtan2("0.0123456789", "1", "0.01234505173189593026327510167343652")
        testAtan2("0.099", "1", "0.09867845576557521002145106161366648")
    }

    @Test
    fun atan2SubnormalRatio() {
        // For a subnormal ratio r, atan(r) lies just below r. So a ratio exactly
        // halfway between two subnormals, like 3E-6176 / 2, rounds down to
        // nearest, and an exact ratio like 2E-6176 / 2 is inexact.
        val cases = listOf(
            Triple("3E-6176", "2", listOf("1E-6176", "1E-6176", "1E-6176", "2E-6176", "1E-6176")),
            Triple("-3E-6176", "2", listOf("-1E-6176", "-1E-6176", "-1E-6176", "-1E-6176", "-2E-6176")),
            Triple("2E-6176", "2", listOf("1E-6176", "1E-6176", "0E-6176", "1E-6176", "0E-6176")),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((y, x, expected) in cases) {
            for ((mode, value) in modes.zip(expected)) {
                val status = Decimal128Status()
                val result = atan2(Decimal128.parse(y), Decimal128.parse(x), Decimal128Context(mode), status)
                assertEquals(value, result.toString(), "atan2($y, $x) in $mode")
                assertTrue(status.isRaised(Signal.UNDERFLOW), "UNDERFLOW for atan2($y, $x) in $mode")
                assertTrue(status.isRaised(Signal.INEXACT), "INEXACT for atan2($y, $x) in $mode")
            }
        }
    }

    @Test
    fun atan2TinyRatioNextToABoundary() {
        // For a tiny ratio r, atan(r) = r - r^3/3 + ..., so the result lies
        // just below y/x. In the first three cases y/x lies only just more
        // than r^3/3 above a 34-digit number or a tie, so the result still
        // lands above it. In the fourth case y/x is exactly a tie, so the
        // result lands below it, and in the last one y/x lies as close above
        // a 34-digit number as a ratio below 1E-35 can. Expected values come
        // from mpmath.
        val cases = listOf(
            Triple(
                "1057182254802993386864106882942033E-33", "1145787202438401874087454734619161",
                listOf(
                    "9.226689323751877599943322907148677E-34", "9.226689323751877599943322907148677E-34",
                    "9.226689323751877599943322907148677E-34", "9.226689323751877599943322907148678E-34",
                    "9.226689323751877599943322907148677E-34",
                ),
            ),
            Triple(
                "1005680578484564793044246094916415E-33", "2604456729696932937881290421296961",
                listOf(
                    "3.861383324274274286079017226315680E-34", "3.861383324274274286079017226315680E-34",
                    "3.861383324274274286079017226315679E-34", "3.861383324274274286079017226315680E-34",
                    "3.861383324274274286079017226315679E-34",
                ),
            ),
            Triple(
                "-2217580734324361987635174474882167E-33", "4923283804114636237529931891094589",
                listOf(
                    "-4.504271584894248994841509819677537E-34", "-4.504271584894248994841509819677537E-34",
                    "-4.504271584894248994841509819677536E-34", "-4.504271584894248994841509819677536E-34",
                    "-4.504271584894248994841509819677537E-34",
                ),
            ),
            Triple(
                "3000000000000000000000000000000003E-70", "2",
                listOf(
                    "1.500000000000000000000000000000001E-37", "1.500000000000000000000000000000001E-37",
                    "1.500000000000000000000000000000001E-37", "1.500000000000000000000000000000002E-37",
                    "1.500000000000000000000000000000001E-37",
                ),
            ),
            Triple(
                "9068290477196931805764055478357789E-35", "9932451284383095044738619311533741",
                listOf(
                    "9.129962199215723309705196043410139E-36", "9.129962199215723309705196043410139E-36",
                    "9.129962199215723309705196043410139E-36", "9.129962199215723309705196043410140E-36",
                    "9.129962199215723309705196043410139E-36",
                ),
            ),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((y, x, expected) in cases) {
            for ((mode, value) in modes.zip(expected)) {
                val result = atan2(Decimal128.parse(y), Decimal128.parse(x), Decimal128Context(mode))
                assertEquals(value, result.toString(), "atan2($y, $x) in $mode")
            }
        }
    }

    @Test
    fun compare512CoversAllBranches() {
        val one = UInt256(0uL, 0uL, 0uL, 1uL)
        val two = UInt256(0uL, 0uL, 0uL, 2uL)
        assertEquals(1, compare512(two, one, one, one))
        assertEquals(-1, compare512(one, one, two, one))
        assertEquals(0, compare512(one, one, one, one))
        assertEquals(1, compare512(one, two, one, one))
        assertEquals(-1, compare512(one, one, one, two))
    }

    @Test
    fun sub256WithBorrowCoversAllBranches() {
        val ten = UInt256(0uL, 0uL, 0uL, 10uL)
        val three = UInt256(0uL, 0uL, 0uL, 3uL)
        val (r1, b1) = sub256WithBorrow(ten, three)
        assertEquals(UInt256(0uL, 0uL, 0uL, 7uL), r1)
        assertEquals(false, b1)
        val (r2, b2) = sub256WithBorrow(three, ten)
        assertEquals(true, b2)
    }

    @Test
    fun atanLargeInputDoesNotOverflowWorkingScale() {
        // This x is about 1.27E+38. At the scale atan works at it would need 79
        // digits, more than a UInt256 holds.
        val x = Decimal128.parse("1273712981610478219485857693302784E+5")
        val result = atan(x)
        assertDecimalEquals("1.570796326794896619231321691639751", result,
            "atan(~1.27e38)")
    }

    @Test
    fun atanPiLargeInputDoesNotOverflowWorkingScale() {
        // The same x in atanPi. The true value lies 2.5E-39 below 0.5, so it
        // rounds to 0.5.
        val x = Decimal128.parse("1273712981610478219485857693302784E+5")
        assertEquals("0.5000000000000000000000000000000000", atanPi(x).toString())
    }

    @Test
    fun atanPiLargeXDirectedRounding() {
        // atanPi(x) for large x approaches 0.5 from below. Under TOWARD_ZERO
        // the result must be 0.4999...9, not exactly 0.5.
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_ZERO)
        val result = atanPi(Decimal128.parse("1E+37"), ctx)
        assertDecimalEquals("0.4999999999999999999999999999999999", result, "atanPi(1E+37) TOWARD_ZERO")
    }

    @Test
    fun atanPiNegativeLargeXDirectedRounding() {
        // atanPi(-x) approaches -0.5 from above (toward zero). Under
        // TOWARD_POSITIVE the magnitude must round down to 0.4999...9.
        val ctx = Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE)
        val result = atanPi(Decimal128.parse("-1E+37"), ctx)
        assertDecimalEquals("-0.4999999999999999999999999999999999", result, "atanPi(-1E+37) TOWARD_POSITIVE")
    }

    @Test
    fun cosTanNearPoleFullPrecision() {
        // These x come from continued fractions of π/2 and lie about 1E-34 below
        // an odd multiple of it. So cos(x) is about 1E-34, and every digit of it
        // depends on the reduced argument. Cody-Waite gives up that close to a
        // multiple of π/2, so the reduction falls back to Payne-Hanek.
        val x1 = Decimal128.parse("1043072920988677064537135720540002E-13")
        val x2 = Decimal128.parse("3129218762966031193611407161620006E-13")
        assertDecimalEquals("-1.000000000000000000000000000000000", sin(x1), "sin(x1)")
        assertDecimalEquals("1.000000000000000000000000000000000", sin(x2), "sin(x2)")
        assertDecimalEquals("-2.792128454762921007951589295018096E-34", cos(x1), "cos(x1)")
        assertDecimalEquals("8.376385364288763023854767885054289E-34", cos(x2), "cos(x2)")
        assertDecimalEquals("3581497113050659313447075326303668", tan(x1), "tan(x1)")
        assertDecimalEquals("1193832371016886437815691775434556", tan(x2), "tan(x2)")
    }

    @Test
    fun sinAtEminNormalInputNoSpuriousUnderflow() {
        // sin(x) lies just below x, but 5E-6143 is far enough above the smallest
        // normal number, 1E-6143, that the result stays normal. So there is no
        // UNDERFLOW and no SUBNORMAL.
        val status = Decimal128Status()
        sin(Decimal128.parse("5E-6143"), Decimal128Context.DEFAULT, status)
        assertEquals(false, status.isRaised(Signal.UNDERFLOW), "spurious UNDERFLOW for sin(5E-6143)")
        assertEquals(false, status.isRaised(Signal.SUBNORMAL), "spurious SUBNORMAL for sin(5E-6143)")
    }

    @Test
    fun atanAtEminNormalInputNoSpuriousUnderflow() {
        val status = Decimal128Status()
        atan(Decimal128.parse("5E-6143"), Decimal128Context.DEFAULT, status)
        assertEquals(false, status.isRaised(Signal.UNDERFLOW), "spurious UNDERFLOW for atan(5E-6143)")
        assertEquals(false, status.isRaised(Signal.SUBNORMAL), "spurious SUBNORMAL for atan(5E-6143)")
    }

    @Test
    fun tanhAtEminNormalInputNoSpuriousUnderflow() {
        val status = Decimal128Status()
        tanh(Decimal128.parse("5E-6143"), Decimal128Context.DEFAULT, status)
        assertEquals(false, status.isRaised(Signal.UNDERFLOW), "spurious UNDERFLOW for tanh(5E-6143)")
        assertEquals(false, status.isRaised(Signal.SUBNORMAL), "spurious SUBNORMAL for tanh(5E-6143)")
    }

    @Test
    fun sinAtEminPowerOf10DoesUnderflow() {
        // 1E-6143 is the smallest normal number, and sin(1E-6143) lies just
        // below it. So the result is tiny, and UNDERFLOW is right.
        val status = Decimal128Status()
        sin(Decimal128.parse("1E-6143"), Decimal128Context.DEFAULT, status)
        assertEquals(true, status.isRaised(Signal.UNDERFLOW), "missing UNDERFLOW for sin(1E-6143)")
        assertEquals(true, status.isRaised(Signal.SUBNORMAL), "missing SUBNORMAL for sin(1E-6143)")
    }

    @Test
    fun tinyXCutoffTopOfDecade() {
        // At the top of this decade, at 9.99...9E-17, the cubic term is still
        // worth about 33 units in the last digit for atan and atanh, and 17 for
        // asin and sinh. So these x can't take the path for a tiny x.
        val x = Decimal128.parse("9.999999999999999999999999999999999E-17")
        assertDecimalEquals("9.999999999999999999999999999999966E-17", atan(x), "atan")
        assertDecimalEquals("1.000000000000000000000000000000002E-16", asin(x), "asin")
        assertDecimalEquals("1.000000000000000000000000000000002E-16", sinh(x), "sinh")
        assertDecimalEquals("1.000000000000000000000000000000003E-16", atanh(x), "atanh")
        assertDecimalEquals("3.183098861837906715377675267450276E-17", atanPi(x), "atanPi")
        assertDecimalEquals("3.183098861837906715377675267450292E-17", asinPi(x), "asinPi")
    }

    // For x = a + a^3/24 the terms in a^4 cancel, and cos(x) = 1 - a^2/2 +
    // a^6/213 + ... lies far closer to a 34-digit number than 76 digits can
    // show. The expected results are for HALF_EVEN, HALF_AWAY, TOWARD_ZERO,
    // TOWARD_POSITIVE and TOWARD_NEGATIVE.
    @Test
    fun cosOfASmallArgumentNextToARoundingBoundary() {
        val cases = listOf(
            "1.200000000000000000000000072E-12" to listOf(
                "0.9999999999999999999999992800000000", "0.9999999999999999999999992800000000",
                "0.9999999999999999999999992800000000", "0.9999999999999999999999992800000001",
                "0.9999999999999999999999992800000000",
            ),
            "9.00000000000000000000000030375E-13" to listOf(
                "0.9999999999999999999999995950000000", "0.9999999999999999999999995950000000",
                "0.9999999999999999999999995950000000", "0.9999999999999999999999995950000001",
                "0.9999999999999999999999995950000000",
            ),
            "3.000000000000000000000000000001125E-15" to listOf(
                "0.9999999999999999999999999999955000", "0.9999999999999999999999999999955000",
                "0.9999999999999999999999999999955000", "0.9999999999999999999999999999955001",
                "0.9999999999999999999999999999955000",
            ),
            "6.00000000000000000000000000000009E-16" to listOf(
                "0.9999999999999999999999999999998200", "0.9999999999999999999999999999998200",
                "0.9999999999999999999999999999998200", "0.9999999999999999999999999999998201",
                "0.9999999999999999999999999999998200",
            ),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((x, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val result = cos(Decimal128.parse(x), Decimal128Context(roundingMode = mode))
                assertEquals(want, result.toString(), "cos($x) in $mode")
            }
        }
    }

    // These x are so large that the digits of π/2 past the 76th decide which
    // way the result rounds. The first three also lie a little below a
    // multiple of π/2. The expected results are for HALF_EVEN, HALF_AWAY,
    // TOWARD_ZERO, TOWARD_POSITIVE and TOWARD_NEGATIVE, and come from mpmath.
    @Test
    fun sinCosTanOfAHugeArgumentNextToARoundingBoundary() {
        val cases = listOf(
            Triple("tan", "7023291E30", listOf(
                "60.32888403596761553197194079925122", "60.32888403596761553197194079925122",
                "60.32888403596761553197194079925121", "60.32888403596761553197194079925122",
                "60.32888403596761553197194079925121",
            )),
            Triple("sin", "7748755781003504756455369398483687E3", listOf(
                "-0.06026603606845910252002351488449248", "-0.06026603606845910252002351488449248",
                "-0.06026603606845910252002351488449247", "-0.06026603606845910252002351488449247",
                "-0.06026603606845910252002351488449248",
            )),
            Triple("sin", "9184488690204867497334328680611164E3", listOf(
                "-0.001821386450776203472941164101675190", "-0.001821386450776203472941164101675190",
                "-0.001821386450776203472941164101675189", "-0.001821386450776203472941164101675189",
                "-0.001821386450776203472941164101675190",
            )),
            Triple("cos", "3573177E30", listOf(
                "-0.8402488898121334611833438099709425", "-0.8402488898121334611833438099709425",
                "-0.8402488898121334611833438099709424", "-0.8402488898121334611833438099709424",
                "-0.8402488898121334611833438099709425",
            )),
            Triple("tan", "3612560E30", listOf(
                "4.021158213045080023842587587130016", "4.021158213045080023842587587130016",
                "4.021158213045080023842587587130016", "4.021158213045080023842587587130017",
                "4.021158213045080023842587587130016",
            )),
            Triple("sin", "6418234E30", listOf(
                "-0.5985188954498800614102197260504019", "-0.5985188954498800614102197260504019",
                "-0.5985188954498800614102197260504019", "-0.5985188954498800614102197260504019",
                "-0.5985188954498800614102197260504020",
            )),
            Triple("cos", "2243552231828989021954395318966450E2", listOf(
                "0.7124388948458484425316768622653570", "0.7124388948458484425316768622653570",
                "0.7124388948458484425316768622653570", "0.7124388948458484425316768622653571",
                "0.7124388948458484425316768622653570",
            )),
        )
        val modes = listOf(
            RoundingMode.HALF_EVEN, RoundingMode.HALF_AWAY, RoundingMode.TOWARD_ZERO,
            RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE,
        )
        for ((op, x, expected) in cases) {
            for ((mode, want) in modes.zip(expected)) {
                val ctx = Decimal128Context(roundingMode = mode)
                val result = when (op) {
                    "sin" -> sin(Decimal128.parse(x), ctx)
                    "cos" -> cos(Decimal128.parse(x), ctx)
                    else -> tan(Decimal128.parse(x), ctx)
                }
                assertEquals(want, result.toString(), "$op($x) in $mode")
            }
        }
    }

    // y/x = 1.7372278414847076514373993253087610116...E-36, so it lies just
    // above a number of 34 digits.
    @Test
    fun atan2TinyRatioNudgesDirectedModes() {
        val y = Decimal128.parse("4.963793272069145565405641154E-14")
        val x = Decimal128.parse("2.857307E+22")
        val sUp = Decimal128Status()
        val up = atan2(y, x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), sUp)
        val down = atan2(y, x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertTrue(sUp.isRaised(Signal.INEXACT), "atan2($y, $x): INEXACT missing")
        assertEquals("1.737227841484707651437399325308761E-36", down.toString())
        assertEquals("1.737227841484707651437399325308762E-36", up.toString())
    }

    // These x are close to 1, but too far from it for the series acos uses
    // next to 1. The expected values come from mpmath.
    @Test
    fun acosStaysAccurateNearOne() {
        val cases = listOf(
            "0.99999" to "0.004472139681787927172339666304852682",
            "0.999" to "0.04472508716873343124969623267155107",
            "0.937109379204088000000" to "0.3565420307523254027652781682715493",
        )
        for ((x, expected) in cases) {
            assertEquals(expected, acos(Decimal128.parse(x)).toString(), "acos($x)")
        }
    }

    // atan(9E-16) is 9E-16 - 2.43E-46 + 1.18E-76 - ..., and the first two
    // terms fit in 34 digits, so only the third decides the directed modes.
    @Test
    fun atanKeepsTheQuinticNudge() {
        val x = Decimal128.parse("9E-16")
        val up = atan(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        val down = atan(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("8.999999999999999999999999999997570E-16", down.toString())
        assertEquals("8.999999999999999999999999999997571E-16", up.toString())
    }

    // Next to 1, the 1 - x^2 in asin(x) = atan(x / sqrt(1 - x^2)) loses
    // digits to cancellation.
    @Test
    fun asinStaysAccurateNearOne() {
        val x = Decimal128.parse("0.999999999999999999999")
        assertEquals("1.570796326750175259681325897711564", asin(x).toString())
        assertEquals("0.4999999999857647491316564588304636", asinPi(x).toString())
        assertEquals("-1.570796326750175259681325897711564", asin(x.negate()).toString())
        assertEquals("-0.4999999999857647491316564588304636", asinPi(x.negate()).toString())
    }

    @Test
    fun atan2KeepsPrecisionForSmallRatios() {
        val y = Decimal128.parse("-1.900E+7")
        val x = Decimal128.parse("6.594205491690947066033E+31")
        val r = atan2(y, x, Decimal128Context(roundingMode = RoundingMode.HALF_AWAY), null)
        // The true value is -2.88131754825369334152658023118...E-25.
        assertEquals("-2.881317548253693341526580231182562E-25", r.toString())
    }

    // y/x lies 1.1E-95 above 9.999999999999999999999999999999989E-30, and
    // the cubic term of atan(r) = r - r^3/3 takes 3.3E-88 off it. So the
    // true angle lies just below that number.
    @Test
    fun atan2WeighsTheCubicAgainstTheQuotientsLeftovers() {
        val y = Decimal128.parse("9.999999999999999999999999999999999E-30")
        val x = Decimal128.parse("1.000000000000000000000000000000001")
        val up = atan2(y, x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        val down = atan2(y, x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("9.999999999999999999999999999999989E-30", up.toString())
        assertEquals("9.999999999999999999999999999999988E-30", down.toString())
    }

    // The same pair a few decades down: y/x lies 1.1E-98 above the number,
    // and the cubic takes 3.3E-97 off, only thirty times as much.
    @Test
    fun atan2SizesTheCubicFromTheRatiosLeadingDigits() {
        val y = Decimal128.parse("9.999999999999999999999999999999999E-33")
        val x = Decimal128.parse("1.000000000000000000000000000000001")
        val up = atan2(y, x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        val down = atan2(y, x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("9.999999999999999999999999999999989E-33", up.toString())
        assertEquals("9.999999999999999999999999999999988E-33", down.toString())
    }

    // The true acos(0.7) is 0.79539883018414355549096833892476432854....
    @Test
    fun acosOfAnOrdinaryArgumentIsCorrectlyRounded() {
        val x = Decimal128.parse("0.7")
        val even = acos(x, Decimal128Context(roundingMode = RoundingMode.HALF_EVEN), null)
        val up = acos(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), null)
        val down = acos(x, Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), null)
        assertEquals("0.7953988301841435554909683389247643", even.toString())
        assertEquals("0.7953988301841435554909683389247644", up.toString())
        assertEquals("0.7953988301841435554909683389247643", down.toString())
    }
}
