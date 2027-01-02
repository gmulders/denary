package io.github.gmulders.denary.benchmarks

import com.ionspin.kotlin.bignum.decimal.BigDecimal
import com.ionspin.kotlin.bignum.decimal.DecimalMode
import com.ionspin.kotlin.bignum.decimal.RoundingMode
import kotlinx.benchmark.Benchmark
import kotlinx.benchmark.Blackhole
import kotlinx.benchmark.Param
import kotlinx.benchmark.Scope
import kotlinx.benchmark.Setup
import kotlinx.benchmark.State

@State(Scope.Benchmark)
class BignumBenchmark {
    @Param("short", "long")
    var numbers: String = "short"

    private val mode = DecimalMode(DIVISION_DIGITS.toLong(), RoundingMode.ROUND_HALF_TO_EVEN)
    private var texts: List<String> = emptyList()
    private var values: List<BigDecimal> = emptyList()

    @Setup
    fun prepare() {
        texts = makeNumbers(numbers)
        values = texts.map { BigDecimal.parseString(it) }
    }

    @Benchmark
    fun add(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].add(values[i + 1], mode))
    }

    @Benchmark
    fun multiply(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].multiply(values[i + 1], mode))
    }

    @Benchmark
    fun divide(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].divide(values[i + 1], mode))
    }

    @Benchmark
    fun round(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].roundToDigitPositionAfterDecimalPoint(2, RoundingMode.ROUND_HALF_TO_EVEN))
    }

    @Benchmark
    fun compare(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(values[i].compareTo(values[i + 1]))
    }

    @Benchmark
    fun parse(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(BigDecimal.parseString(texts[i]))
    }

    @Benchmark
    fun parseAndPrint(hole: Blackhole) {
        for (i in 0 until COUNT) hole.consume(BigDecimal.parseString(texts[i]).toStringExpanded())
    }
}

@State(Scope.Benchmark)
class BignumInvoice {
    private val mode = DecimalMode(DIVISION_DIGITS.toLong(), RoundingMode.ROUND_HALF_TO_EVEN)
    private var lines: List<InvoiceLine<BigDecimal>> = emptyList()

    @Setup
    fun prepare() {
        lines = makeInvoice { BigDecimal.parseString(it) }
    }

    @Benchmark
    fun invoice(hole: Blackhole) {
        var total = BigDecimal.ZERO
        for (line in lines) {
            val net = line.price.multiply(line.quantity, mode)
            val tax = line.taxRate.multiply(net, mode)
                .roundToDigitPositionAfterDecimalPoint(2, RoundingMode.ROUND_HALF_TO_EVEN)
            total = total.add(net, mode).add(tax, mode)
        }
        hole.consume(total)
    }
}
