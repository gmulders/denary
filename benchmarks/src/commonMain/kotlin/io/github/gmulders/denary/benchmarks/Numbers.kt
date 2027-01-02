package io.github.gmulders.denary.benchmarks

import kotlin.random.Random

/** Every benchmark runs the operation [COUNT] times to smooth out the noise. */
const val COUNT = 256

const val DIVISION_DIGITS = 34

fun makeNumbers(kind: String, amount: Int = COUNT + 1): List<String> {
    // We fix the seed, so every benchmark gets the same numbers.
    val random = Random(42)
    return List(amount) {
        when (kind) {
            "short" -> shortNumber(random)
            "long" -> longNumber(random)
            else -> error("Unknown kind of number: $kind")
        }
    }
}

private fun shortNumber(random: Random): String {
    val whole = random.nextInt(1, 100_000)
    val decimals = buildString {
        repeat(random.nextInt(2, 6)) { append('0' + random.nextInt(10)) }
        append('1' + random.nextInt(9))
    }
    return "$whole.$decimals"
}

private fun longNumber(random: Random): String {
    val digits = buildString {
        append('1' + random.nextInt(9))
        repeat(32) { append('0' + random.nextInt(10)) }
        append('1' + random.nextInt(9))
    }
    val point = random.nextInt(5, 25)
    return digits.substring(0, point) + "." + digits.substring(point)
}

class InvoiceLine<T>(val quantity: T, val price: T, val taxRate: T)

fun <T> makeInvoice(parse: (String) -> T): List<InvoiceLine<T>> {
    val random = Random(37)
    val taxRates = listOf(parse("0.21"), parse("0.09"), parse("0.055"))
    return List(COUNT) {
        val quantity = random.nextInt(1, 100).toString()
        val cents = random.nextInt(0, 100).toString().padStart(2, '0')
        val price = "${random.nextInt(0, 1_000)}.$cents"
        InvoiceLine(parse(quantity), parse(price), taxRates.random(random))
    }
}

/** Numbers between 0 and 10, for functions that grow or repeat quickly. */
fun makeSmallNumbers(): List<String> {
    val random = Random(11)
    return List(COUNT) { "${random.nextInt(0, 10)}.${random.nextInt(1_000, 10_000)}" }
}

/** Interest rates per month, such as 0.0042. */
fun makeRates(): List<String> {
    val random = Random(13)
    return List(COUNT) { "0.00${random.nextInt(10, 100)}" }
}

/** Loans of 1 month up to 30 years. */
fun makeMonths(): List<Int> {
    val random = Random(17)
    return List(COUNT) { random.nextInt(1, 361) }
}
