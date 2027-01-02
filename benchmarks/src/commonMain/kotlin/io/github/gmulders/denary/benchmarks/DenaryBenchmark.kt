package io.github.gmulders.denary.benchmarks

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.div
import io.github.gmulders.denary.exp.exp
import io.github.gmulders.denary.log.ln
import io.github.gmulders.denary.plus
import io.github.gmulders.denary.power.compound
import io.github.gmulders.denary.power.pow
import io.github.gmulders.denary.power.sqrt
import io.github.gmulders.denary.quantize.quantize
import io.github.gmulders.denary.times
import io.github.gmulders.denary.trig.sin
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Blackhole
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State

@State(Scope.Benchmark)
class DenaryBenchmark {
    @Param("short", "long")
    var numbers: String = "short"

    private val cent = Decimal128.parse("0.01")
    private var texts: List<String> = emptyList()
    private var values: List<Decimal128> = emptyList()

    @Setup
    fun prepare() {
        texts = makeNumbers(numbers)
        values = texts.map { Decimal128.parse(it) }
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
        for (i in 0 until COUNT) hole.consume(values[i] / values[i + 1])
    }

    @Benchmark
    fun round(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(quantize(values[i], cent))
    }

    @Benchmark
    fun compare(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].compareTo(values[i + 1]))
    }

    @Benchmark
    fun parse(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(Decimal128.parse(texts[i]))
    }

    @Benchmark
    fun parseAndPrint(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(Decimal128.parse(texts[i]).toString())
    }
}

@State(Scope.Benchmark)
class DenaryInvoice {
    private val cent = Decimal128.parse("0.01")
    private var lines: List<InvoiceLine<Decimal128>> = emptyList()

    @Setup
    fun prepare() {
        lines = makeInvoice { Decimal128.parse(it) }
    }

    @Benchmark
    fun invoice(hole: Blackhole) {
        var total = Decimal128.ZERO
        for (line in lines) {
            val net = line.price * line.quantity
            val tax = quantize(net * line.taxRate, cent)
            total = total + net + tax
        }
        hole.consume(total)
    }
}

@State(Scope.Benchmark)
class DenaryFunctions {
    private var amounts: List<Decimal128> = emptyList()
    private var small: List<Decimal128> = emptyList()
    private var rates: List<Decimal128> = emptyList()
    private var months: List<Int> = emptyList()

    @Setup
    fun prepare() {
        amounts = makeNumbers("short").map { Decimal128.parse(it) }
        small = makeSmallNumbers().map { Decimal128.parse(it) }
        rates = makeRates().map { Decimal128.parse(it) }
        months = makeMonths()
    }

    @Benchmark
    fun sqrt(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(sqrt(amounts[i]))
    }

    @Benchmark
    fun compound(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(compound(rates[i], months[i]))
    }

    @Benchmark
    fun pow(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(pow(amounts[i], small[i]))
    }

    @Benchmark
    fun ln(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(ln(amounts[i]))
    }

    @Benchmark
    fun exp(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(exp(small[i]))
    }

    @Benchmark
    fun sin(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(sin(small[i]))
    }
}
