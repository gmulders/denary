package io.github.gmulders.denary.benchmarks

import io.github.kormium.decimal.Decimal
import io.github.kormium.decimal.RoundingMode
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Blackhole
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State

@State(Scope.Benchmark)
class KormiumBenchmark {
    @Param("short", "long")
    var numbers: String = "short"

    private var texts: List<String> = emptyList()
    private var values: List<Decimal> = emptyList()

    @Setup
    fun prepare() {
        texts = makeNumbers(numbers)
        values = texts.map { Decimal.parse(it) }
    }

    @Benchmark
    fun add(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i] + values[i + 1])
    }

    @Benchmark
    fun multiply(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i] * values[i + 1])
    }

    @Benchmark
    fun divide(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].div(values[i + 1], DIVISION_DIGITS - 1, RoundingMode.HALF_EVEN))
    }

    @Benchmark
    fun round(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].setScale(2, RoundingMode.HALF_EVEN))
    }

    @Benchmark
    fun compare(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].compareTo(values[i + 1]))
    }

    @Benchmark
    fun parse(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(Decimal.parse(texts[i]))
    }

    @Benchmark
    fun parseAndPrint(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(Decimal.parse(texts[i]).toString())
    }
}

@State(Scope.Benchmark)
class KormiumInvoice {
    private var lines: List<InvoiceLine<Decimal>> = emptyList()

    @Setup
    fun prepare() {
        lines = makeInvoice { Decimal.parse(it) }
    }

    @Benchmark
    fun invoice(hole: Blackhole) {
        var total = Decimal.parse("0")
        for (line in lines) {
            val net = line.price * line.quantity
            val tax = (net * line.taxRate).setScale(2, RoundingMode.HALF_EVEN)
            total = total + net + tax
        }
        hole.consume(total)
    }
}
