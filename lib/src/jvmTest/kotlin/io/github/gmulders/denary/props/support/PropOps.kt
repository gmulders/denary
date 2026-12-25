package io.github.gmulders.denary.props.support

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Context
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.arithmetic.add
import io.github.gmulders.denary.arithmetic.divide
import io.github.gmulders.denary.arithmetic.fma
import io.github.gmulders.denary.arithmetic.fmod
import io.github.gmulders.denary.arithmetic.multiply
import io.github.gmulders.denary.arithmetic.remainder
import io.github.gmulders.denary.arithmetic.subtract
import io.github.gmulders.denary.exp.exp
import io.github.gmulders.denary.exp.exp10m1
import io.github.gmulders.denary.exp.exp2m1
import io.github.gmulders.denary.exp.expm1
import io.github.gmulders.denary.log.ln
import io.github.gmulders.denary.log.log10
import io.github.gmulders.denary.log.log2
import io.github.gmulders.denary.log.log10p1
import io.github.gmulders.denary.log.log2p1
import io.github.gmulders.denary.log.logp1
import io.github.gmulders.denary.power.cbrt
import io.github.gmulders.denary.power.compound
import io.github.gmulders.denary.power.exp10
import io.github.gmulders.denary.power.exp2
import io.github.gmulders.denary.power.hypot
import io.github.gmulders.denary.power.pow
import io.github.gmulders.denary.power.pown
import io.github.gmulders.denary.power.powr
import io.github.gmulders.denary.power.rSqrt
import io.github.gmulders.denary.power.rootn
import io.github.gmulders.denary.power.sqrt
import io.github.gmulders.denary.quantize.logB
import io.github.gmulders.denary.quantize.quantize
import io.github.gmulders.denary.quantize.roundToIntegralExact
import io.github.gmulders.denary.quantize.scaleB
import io.github.gmulders.denary.quantize.trim
import io.github.gmulders.denary.trig.acos
import io.github.gmulders.denary.trig.acosPi
import io.github.gmulders.denary.trig.acosh
import io.github.gmulders.denary.trig.asin
import io.github.gmulders.denary.trig.asinPi
import io.github.gmulders.denary.trig.asinh
import io.github.gmulders.denary.trig.atan
import io.github.gmulders.denary.trig.atan2
import io.github.gmulders.denary.trig.atan2Pi
import io.github.gmulders.denary.trig.atanPi
import io.github.gmulders.denary.trig.atanh
import io.github.gmulders.denary.trig.cos
import io.github.gmulders.denary.trig.cosPi
import io.github.gmulders.denary.trig.cosh
import io.github.gmulders.denary.trig.sin
import io.github.gmulders.denary.trig.sinPi
import io.github.gmulders.denary.trig.sinh
import io.github.gmulders.denary.trig.tan
import io.github.gmulders.denary.trig.tanPi
import io.github.gmulders.denary.trig.tanh
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.map

/**
 * The operands of one call: the decimals, and the integer argument of pown,
 * rootn, compound and scaleB.
 */
class Operands(val xs: List<Decimal128>, val n: Int? = null) {
    fun with(index: Int, value: Decimal128): Operands =
        Operands(xs.toMutableList().also { it[index] = value }, n)

    override fun toString(): String =
        xs.joinToString(prefix = "[", postfix = "]") { "$it{q=${it.exponent}}" } +
            (n?.let { " n=$it" } ?: "")
}

/** One operation for the universal properties, with a generator for its operands. */
class PropOp(
    val name: String,
    val operands: Arb<Operands>,
    // The cohort law, that x written with another exponent gives the same
    // value, is checked for the operations with one decimal operand.
    val cohortInvariant: Boolean = false,
    val invoke: (Operands, Decimal128Context, Decimal128Status?) -> Decimal128,
) {
    override fun toString(): String = name
}

private fun unaryOp(
    name: String,
    gen: Arb<Decimal128> = arbAnyOperand,
    f: (Decimal128, Decimal128Context, Decimal128Status?) -> Decimal128,
): PropOp = PropOp(name, gen.map { Operands(listOf(it)) }, cohortInvariant = true) { o, c, s ->
    f(o.xs[0], c, s)
}

private fun binaryOp(
    name: String,
    f: (Decimal128, Decimal128, Decimal128Context, Decimal128Status?) -> Decimal128,
): PropOp = PropOp(name, Arb.bind(arbAnyOperand, arbAnyOperand) { x, y -> Operands(listOf(x, y)) }) { o, c, s ->
    f(o.xs[0], o.xs[1], c, s)
}

private fun intArgOp(
    name: String,
    genN: Arb<Int>,
    f: (Decimal128, Int, Decimal128Context, Decimal128Status?) -> Decimal128,
): PropOp = PropOp(
    name,
    Arb.bind(arbAnyOperand, genN) { x, n -> Operands(listOf(x), n) },
    cohortInvariant = true,
) { o, c, s -> f(o.xs[0], o.n!!, c, s) }

/** Every operation the universal properties run over. */
val ALL_OPS: List<PropOp> = listOf(
    binaryOp("add", ::add),
    binaryOp("subtract", ::subtract),
    binaryOp("multiply", ::multiply),
    binaryOp("divide", ::divide),
    PropOp("fma", Arb.bind(arbAnyOperand, arbAnyOperand, arbAnyOperand) { x, y, z ->
        Operands(listOf(x, y, z))
    }) { o, c, s -> fma(o.xs[0], o.xs[1], o.xs[2], c, s) },
    binaryOp("remainder", ::remainder),
    binaryOp("fmod", ::fmod),

    unaryOp("sqrt", f = ::sqrt),
    unaryOp("rSqrt", f = ::rSqrt),
    unaryOp("cbrt", f = ::cbrt),
    intArgOp("rootn", Arb.int(-10..10), ::rootn),
    binaryOp("hypot", ::hypot),

    unaryOp("exp", f = ::exp),
    unaryOp("expm1", f = ::expm1),
    unaryOp("exp2m1", f = ::exp2m1),
    unaryOp("exp10m1", f = ::exp10m1),
    unaryOp("exp2", f = ::exp2),
    unaryOp("exp10", f = ::exp10),
    unaryOp("ln", f = ::ln),
    unaryOp("logp1", f = ::logp1),
    unaryOp("log2p1", f = ::log2p1),
    unaryOp("log10p1", f = ::log10p1),
    unaryOp("log10", f = ::log10),
    unaryOp("log2", f = ::log2),

    binaryOp("pow", ::pow),
    binaryOp("powr", ::powr),
    intArgOp("pown", Arb.int(-130..130), ::pown),
    intArgOp("compound", Arb.int(-50..50), ::compound),

    unaryOp("sin", f = ::sin),
    unaryOp("cos", f = ::cos),
    unaryOp("tan", f = ::tan),
    unaryOp("asin", f = ::asin),
    unaryOp("acos", f = ::acos),
    unaryOp("atan", f = ::atan),
    binaryOp("atan2", ::atan2),
    unaryOp("sinPi", f = ::sinPi),
    unaryOp("cosPi", f = ::cosPi),
    unaryOp("tanPi", f = ::tanPi),
    unaryOp("asinPi", f = ::asinPi),
    unaryOp("acosPi", f = ::acosPi),
    unaryOp("atanPi", f = ::atanPi),
    binaryOp("atan2Pi", ::atan2Pi),
    unaryOp("sinh", f = ::sinh),
    unaryOp("cosh", f = ::cosh),
    unaryOp("tanh", f = ::tanh),
    unaryOp("asinh", f = ::asinh),
    unaryOp("acosh", f = ::acosh),
    unaryOp("atanh", f = ::atanh),

    unaryOp("roundToIntegralExact", f = ::roundToIntegralExact),
    unaryOp("trim", f = ::trim),
    unaryOp("logB", f = ::logB),
    intArgOp("scaleB", Arb.int(-6400..6400)) { x, n, c, s -> scaleB(x, n, c, s) },
    binaryOp("quantize", ::quantize),
)
