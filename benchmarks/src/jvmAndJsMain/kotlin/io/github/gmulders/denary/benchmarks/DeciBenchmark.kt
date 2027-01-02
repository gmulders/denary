package io.github.gmulders.denary.benchmarks

import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Blackhole
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State
import org.kimplify.deci.Deci
import org.kimplify.deci.RoundingMode
import org.kimplify.deci.math.sqrt

@State(Scope.Benchmark)
class DeciBenchmark {
    @Param("short", "long")
    var numbers: String = "short"

    private var texts: List<String> = emptyList()
    private var values: List<Deci> = emptyList()

    @Setup
    fun prepare() {
        texts = makeNumbers(numbers)
        values = texts.map { Deci(it) }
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
        for (i in 0 until COUNT) hole.consume(values[i].divide(values[i + 1], DIVISION_DIGITS - 1, RoundingMode.HALF_EVEN))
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
        for (i in 0 until COUNT) hole.consume(Deci(texts[i]))
    }

    @Benchmark
    fun parseAndPrint(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(Deci(texts[i]).toString())
    }
}

@State(Scope.Benchmark)
class DeciInvoice {
    private var lines: List<InvoiceLine<Deci>> = emptyList()

    @Setup
    fun prepare() {
        lines = makeInvoice { Deci(it) }
    }

    @Benchmark
    fun invoice(hole: Blackhole) {
        var total = Deci("0")
        for (line in lines) {
            val net = line.price * line.quantity
            val tax = (net * line.taxRate).setScale(2, RoundingMode.HALF_EVEN)
            total = total + net + tax
        }
        hole.consume(total)
    }
}

@State(Scope.Benchmark)
class DeciFunctions {
    private var amounts: List<Deci> = emptyList()

    @Setup
    fun prepare() {
        amounts = makeNumbers("short").map { Deci(it) }
    }

    @Benchmark
    fun sqrt(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(amounts[i].sqrt(DIVISION_DIGITS - 1))
    }
}
