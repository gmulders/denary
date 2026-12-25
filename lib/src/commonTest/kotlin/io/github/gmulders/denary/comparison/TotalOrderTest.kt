package io.github.gmulders.denary.comparison

import io.github.gmulders.denary.Decimal128
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TotalOrderTest {
    private fun d(s: String) = Decimal128.parse(s)

    // The order IEEE 754-2019 section 5.10 spells out, lowest first.
    private val ascending = listOf(
        "-NaN7", "-NaN", "-sNaN", "-Infinity", "-10", "-1.0", "-1.00", "-0", "-0.00",
        "0.00", "0", "1.00", "1.0", "10", "Infinity", "sNaN", "NaN", "NaN7",
    ).map(::d)

    @Test fun totalOrderHoldsForEveryPairInOrder() {
        for (i in ascending.indices) {
            for (j in ascending.indices) {
                assertEquals(i <= j, totalOrder(ascending[i], ascending[j]), "${ascending[i]} vs ${ascending[j]}")
            }
        }
    }

    @Test fun theComparatorSortsIntoTheSameOrder() {
        val sorted = ascending.shuffled(kotlin.random.Random(7)).sortedWith(Decimal128.TotalOrder)
        assertEquals(ascending.map { it.toString() }, sorted.map { it.toString() })
    }

    @Test fun totalOrderTellsApartWhatCompareToCallsEqual() {
        assertEquals(0, d("1.0").compareTo(d("1.00")))
        assertTrue(totalOrder(d("1.00"), d("1.0")))
        assertFalse(totalOrder(d("1.0"), d("1.00")))
        assertFalse(totalOrder(d("0"), d("-0")))
    }

    @Test fun totalOrderMagIgnoresTheSign() {
        assertTrue(totalOrderMag(d("-1"), d("2")))
        assertFalse(totalOrderMag(d("-3"), d("2")))
        assertTrue(totalOrderMag(d("-0"), d("0")))
        assertTrue(totalOrderMag(d("0"), d("-0")))
        assertTrue(totalOrderMag(d("-Infinity"), d("sNaN")))
        assertEquals(0, Decimal128.TotalOrderMag.compare(d("-NaN7"), d("NaN7")))
        assertTrue(Decimal128.TotalOrderMag.compare(d("-5"), d("4")) > 0)
    }
}
