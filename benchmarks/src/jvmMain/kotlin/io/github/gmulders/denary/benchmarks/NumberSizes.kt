package io.github.gmulders.denary.benchmarks

import io.github.artificialpb.bignum.bigDecimalOf
import io.github.gmulders.denary.Decimal128
import io.github.kormium.decimal.Decimal
import org.kimplify.deci.Deci
import java.io.File
import com.ionspin.kotlin.bignum.decimal.BigDecimal as Bignum

private const val AMOUNT = 100_000

private val LIBRARIES = mapOf<String, (String) -> Any>(
    "Denary" to { Decimal128.parse(it) },
    "Bignum" to { Bignum.parseString(it) },
    "Kormium" to { Decimal.parse(it) },
    "BignumKt" to { bigDecimalOf(it) },
    "Deci" to { Deci(it) },
)

/** Measures how much memory is used by a number in a given library. */
fun main(args: Array<String>) {
    val lines = LIBRARIES
        .flatMap { (name, parse) ->
            listOf("short", "long").map { kind -> Triple(name, kind, parse) }
        }
        .map { (name, kind, parse) -> "\"$name $kind\": ${bytesPerNumber(kind, parse)}" }
    val report = File(args[0])
    report.absoluteFile.parentFile.mkdirs()
    report.writeText(lines.joinToString(",\n", "{\n", "\n}\n"))
}

private fun bytesPerNumber(kind: String, parse: (String) -> Any): Double {
    val texts = makeNumbers(kind, AMOUNT)
    // Load the library first, so its own tables don't count.
    texts.take(1_000).forEach { parse(it) }

    val numbers = arrayOfNulls<Any>(AMOUNT)
    val before = usedMemory()
    for (i in numbers.indices) numbers[i] = parse(texts[i])
    val after = usedMemory()

    // Using both here keeps them in memory until after the measurement.
    check(numbers.size == texts.size && numbers.last() != null)
    return (after - before).toDouble() / AMOUNT
}

private fun usedMemory(): Long {
    repeat(3) { System.gc() }
    val runtime = Runtime.getRuntime()
    return runtime.totalMemory() - runtime.freeMemory()
}
