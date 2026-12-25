package io.github.gmulders.denary.internal

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.arithmetic.sum
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals

class ExactSumTest {

    // 9999999.99 lands in a single limb, so with every term it adds almost
    // 10^9 to the top limb. After 2^24 of them that limb is past 2^53, and a
    // double can no longer hold it exactly unless normalize carries it out.
    // This runs on the JVM only, because it takes millions of terms.
    @Test
    fun manyTermsInTheTopLimbStayExact() {
        for (text in listOf("9999999.99", "-9999999.99")) {
            val term = Decimal128.parse(text)
            val count = (1 shl 24) + 1
            val total = sum(generateSequence { term }.take(count).asIterable())
            val exact = BigDecimal(text).multiply(BigDecimal(count))
            assertEquals(exact.toString(), total.toString())
        }
    }
}
