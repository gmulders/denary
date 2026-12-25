package io.github.gmulders.denary.props

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Context
import io.github.gmulders.denary.Decimal128Exception
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.comparison.compareTotal
import io.github.gmulders.denary.props.support.arbFinite
import io.github.gmulders.denary.props.support.arbSpecial
import io.github.gmulders.denary.props.support.arbZero
import io.github.gmulders.denary.props.support.checkProp
import io.github.gmulders.denary.props.support.valueEq
import io.github.gmulders.denary.props.support.valueLe
import io.github.gmulders.denary.quantize.roundToIntegral
import io.github.gmulders.denary.quantize.toDouble
import io.github.gmulders.denary.quantize.toByteOrThrow
import io.github.gmulders.denary.quantize.toFloat
import io.github.gmulders.denary.quantize.toIntOrThrow
import io.github.gmulders.denary.quantize.toLongOrThrow
import io.github.gmulders.denary.quantize.toShortOrThrow
import io.github.gmulders.denary.quantize.toUByteOrThrow
import io.github.gmulders.denary.quantize.toUIntOrThrow
import io.github.gmulders.denary.quantize.toULongOrThrow
import io.github.gmulders.denary.quantize.toUShortOrThrow
import io.github.gmulders.denary.string.toPlainString
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.choose
import io.kotest.property.arbitrary.double
import io.kotest.property.arbitrary.filter
import io.kotest.property.arbitrary.float
import io.kotest.property.arbitrary.long
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Laws for the conversions to and from strings, encodings, doubles and integers. */
class ConversionPropertyTest {

    private val arbAny: Arb<Decimal128> = Arb.choose(
        8 to arbFinite(),
        1 to arbZero,
        1 to arbSpecial,
    )

    // Whole numbers at and around the limits of the integer types, now and
    // then with a half added. Random finite values almost never land there.
    private val arbNearAnIntegerLimit: Arb<Decimal128> = arbitrary { rs ->
        val conversion = exactConversions[rs.random.nextInt(exactConversions.size)]
        val limit = if (rs.random.nextBoolean()) conversion.min else conversion.max
        val whole = add(limit, Decimal128.fromInt(rs.random.nextInt(5) - 2))
        if (rs.random.nextInt(4) == 0) add(whole, HALF) else whole
    }

    @Test
    fun stringRoundTrips() = checkProp(arbAny) { x ->
        assertEquals(0, compareTotal(Decimal128.parse(x.toString()), x), "scientific round trip of $x")
        // The plain form writes out every zero, so we only check it while the
        // string stays short.
        if (x.isFinite && x.adjustedExponent in -110..110) {
            val plain = Decimal128.parse(x.toPlainString())
            // The plain form pads integer values with zeros, so a positive
            // exponent can't survive the trip; those compare by value.
            if (x.exponent <= 0) {
                assertEquals(0, compareTotal(plain, x), "plain round trip of $x")
            } else {
                assertTrue(valueEq(plain, x), "plain round trip of $x gave ${x.toPlainString()}")
            }
        }
    }

    @Test
    fun bitsRoundTrips() = checkProp(arbAny) { x ->
        val (hi, lo) = x.toBits()
        assertEquals(x.toBits(), Decimal128.fromBits(hi, lo).toBits(), "BID round trip of $x")
        val (dHi, dLo) = x.toDpdBits()
        assertEquals(x.toBits(), Decimal128.fromDpdBits(dHi, dLo).toBits(), "DPD round trip of $x")
    }

    // A double needs at most 17 digits to come back unchanged, and a float 9,
    // so with 34 digits both round trips give the same bits back.
    @Test
    fun doubleRoundTrips() = checkProp(Arb.double().filter { it.isFinite() }) { d ->
        val back = Decimal128.fromDouble(d).toDouble()
        assertEquals(d.toRawBits(), back.toRawBits(), "double round trip of $d gave $back")
    }

    @Test
    fun floatRoundTrips() = checkProp(Arb.float().filter { it.isFinite() }) { f ->
        val back = Decimal128.fromFloat(f).toFloat()
        assertEquals(f.toRawBits(), back.toRawBits(), "float round trip of $f gave $back")
    }

    @Test
    fun toDoubleIsMonotone() = checkProp(arbFinite(), arbFinite()) { x, y ->
        val (lo, hi) = if (valueLe(x, y)) x to y else y to x
        assertTrue(lo.toDouble() <= hi.toDouble(), "toDouble not monotone: $lo, $hi")
    }

    @Test
    fun toDoubleDirectedRounding() = checkProp(arbFinite()) { x ->
        val sUp = Decimal128Status()
        val dUp = x.toDouble(Decimal128Context(roundingMode = RoundingMode.TOWARD_POSITIVE), sUp)
        val sDn = Decimal128Status()
        val dDn = x.toDouble(Decimal128Context(roundingMode = RoundingMode.TOWARD_NEGATIVE), sDn)
        val differ = dUp != dDn
        assertEquals(differ, sUp.isRaised(Signal.INEXACT), "toDouble($x): INEXACT(up) vs $dDn..$dUp")
        assertEquals(differ, sDn.isRaised(Signal.INEXACT), "toDouble($x): INEXACT(down) vs $dDn..$dUp")
        if (differ) {
            assertEquals(Math.nextUp(dDn), dUp, "toDouble($x): directed doubles $dDn and $dUp not adjacent")
        }
    }

    @Test
    fun integerRoundTrips() = checkProp(Arb.long()) { n ->
        assertEquals(n, Decimal128.fromLong(n).toLongOrThrow(), "long round trip of $n")
        assertEquals(n.toInt(), Decimal128.fromInt(n.toInt()).toIntOrThrow(), "int round trip of ${n.toInt()}")
        assertEquals(n.toShort(), Decimal128.fromInt(n.toShort().toInt()).toShortOrThrow(), "short round trip of ${n.toShort()}")
        assertEquals(n.toByte(), Decimal128.fromInt(n.toByte().toInt()).toByteOrThrow(), "byte round trip of ${n.toByte()}")
        assertEquals(n.toULong(), Decimal128.fromULong(n.toULong()).toULongOrThrow(), "ulong round trip of ${n.toULong()}")
        assertEquals(n.toUInt(), Decimal128.fromUInt(n.toUInt()).toUIntOrThrow(), "uint round trip of ${n.toUInt()}")
        assertEquals(n.toUShort(), Decimal128.fromUInt(n.toUShort().toUInt()).toUShortOrThrow(), "ushort round trip of ${n.toUShort()}")
        assertEquals(n.toUByte(), Decimal128.fromUInt(n.toUByte().toUInt()).toUByteOrThrow(), "ubyte round trip of ${n.toUByte()}")
    }

    @Test
    fun exactConversionGivesTheValueOrThrows() =
        checkProp(Arb.choose(1 to arbAny, 1 to arbNearAnIntegerLimit)) { x ->
            val integral = x.isFinite && valueEq(x, roundToIntegral(x, RoundingMode.HALF_EVEN))
            for (conversion in exactConversions) {
                val inRange = x.isFinite && conversion.min.compareTo(x) <= 0 && x.compareTo(conversion.max) <= 0
                val back = try {
                    conversion.convert(x)
                } catch (e: Decimal128Exception) {
                    null
                }
                assertEquals(integral && inRange, back != null, "${conversion.name}($x): threw=${back == null}")
                if (back != null) assertTrue(valueEq(back, x), "${conversion.name}($x) = $back")
            }
        }

    /** [convert] gives the integer back as a Decimal128. */
    private class ExactConversion(
        val name: String,
        val min: Decimal128,
        val max: Decimal128,
        val convert: (Decimal128) -> Decimal128,
    )

    private companion object {
        val HALF: Decimal128 = Decimal128.parse("0.5")

        val exactConversions: List<ExactConversion> = listOf(
            ExactConversion(
                "toByteOrThrow", Decimal128.fromInt(Byte.MIN_VALUE.toInt()), Decimal128.fromInt(Byte.MAX_VALUE.toInt()),
            ) { Decimal128.fromInt(it.toByteOrThrow().toInt()) },
            ExactConversion(
                "toUByteOrThrow", Decimal128.ZERO, Decimal128.fromUInt(UByte.MAX_VALUE.toUInt()),
            ) { Decimal128.fromUInt(it.toUByteOrThrow().toUInt()) },
            ExactConversion(
                "toShortOrThrow", Decimal128.fromInt(Short.MIN_VALUE.toInt()), Decimal128.fromInt(Short.MAX_VALUE.toInt()),
            ) { Decimal128.fromInt(it.toShortOrThrow().toInt()) },
            ExactConversion(
                "toUShortOrThrow", Decimal128.ZERO, Decimal128.fromUInt(UShort.MAX_VALUE.toUInt()),
            ) { Decimal128.fromUInt(it.toUShortOrThrow().toUInt()) },
            ExactConversion(
                "toIntOrThrow", Decimal128.fromInt(Int.MIN_VALUE), Decimal128.fromInt(Int.MAX_VALUE),
            ) { Decimal128.fromInt(it.toIntOrThrow()) },
            ExactConversion(
                "toUIntOrThrow", Decimal128.ZERO, Decimal128.fromUInt(UInt.MAX_VALUE),
            ) { Decimal128.fromUInt(it.toUIntOrThrow()) },
            ExactConversion(
                "toLongOrThrow", Decimal128.fromLong(Long.MIN_VALUE), Decimal128.fromLong(Long.MAX_VALUE),
            ) { Decimal128.fromLong(it.toLongOrThrow()) },
            ExactConversion(
                "toULongOrThrow", Decimal128.ZERO, Decimal128.fromULong(ULong.MAX_VALUE),
            ) { Decimal128.fromULong(it.toULongOrThrow()) },
        )
    }
}
