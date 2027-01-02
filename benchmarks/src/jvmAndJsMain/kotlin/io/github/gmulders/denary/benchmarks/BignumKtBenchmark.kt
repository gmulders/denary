package io.github.gmulders.denary.benchmarks

import io.github.artificialpb.bignum.BigDecimal
import io.github.artificialpb.bignum.MathContext
import io.github.artificialpb.bignum.RoundingMode
import io.github.artificialpb.bignum.bigDecimalOf
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Blackhole
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State

@State(Scope.Benchmark)
class BignumKtBenchmark {
    @Param("short", "long")
    var numbers: String = "short"

    private val context = MathContext(DIVISION_DIGITS, RoundingMode.HALF_EVEN)
    private var texts: List<String> = emptyList()
    private var values: List<BigDecimal> = emptyList()

    @Setup
    fun prepare() {
        texts = makeNumbers(numbers)
        values = texts.map { bigDecimalOf(it) }
    }

    @Benchmark
    fun add(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].add(values[i + 1], context))
    }

    @Benchmark
    fun multiply(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].multiply(values[i + 1], context))
    }

    @Benchmark
    fun divide(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].divide(values[i + 1], context))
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
        for (i in 0 until COUNT) hole.consume(bigDecimalOf(texts[i]))
    }

    @Benchmark
    fun parseAndPrint(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(bigDecimalOf(texts[i]).toString())
    }
}

@State(Scope.Benchmark)
class BignumKtInvoice {
    private val context = MathContext(DIVISION_DIGITS, RoundingMode.HALF_EVEN)
    private var lines: List<InvoiceLine<BigDecimal>> = emptyList()

    @Setup
    fun prepare() {
        lines = makeInvoice { bigDecimalOf(it) }
    }

    @Benchmark
    fun invoice(hole: Blackhole) {
        var total = bigDecimalOf("0")
        for (line in lines) {
            val net = line.price.multiply(line.quantity, context)
            val tax = net.multiply(line.taxRate, context).setScale(2, RoundingMode.HALF_EVEN)
            total = total.add(net, context).add(tax, context)
        }
        hole.consume(total)
    }
}

@State(Scope.Benchmark)
class BignumKtFunctions {
    private val context = MathContext(DIVISION_DIGITS, RoundingMode.HALF_EVEN)
    private var amounts: List<BigDecimal> = emptyList()

    @Setup
    fun prepare() {
        amounts = makeNumbers("short").map { bigDecimalOf(it) }
    }

    @Benchmark
    fun sqrt(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(amounts[i].sqrt(context))
    }
}
