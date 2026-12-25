package io.github.gmulders.denary.props.support

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Decimal128Context
import io.github.gmulders.denary.Decimal128Status
import io.github.gmulders.denary.RoundingMode
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.comparison.compareTotal
import io.kotest.property.Arb
import io.kotest.property.PropertyContext
import io.kotest.property.checkAll
import kotlinx.coroutines.runBlocking
import kotlin.test.assertTrue

/**
 * Number of random samples per property. A soak run raises it with
 * `./gradlew jvmTest --tests "*PropertyTest*" -Pd128.propIterations=20000`.
 */
val PROP_ITERATIONS: Int = System.getProperty("d128.propIterations")?.toIntOrNull() ?: 1000

/** Run a one-generator property with the configured iteration count. */
fun <A> checkProp(
    arbA: Arb<A>,
    iterations: Int = PROP_ITERATIONS,
    fn: suspend PropertyContext.(A) -> Unit,
) {
    runBlocking { checkAll(iterations, arbA, fn) }
}

/** Run a two-generator property with the configured iteration count. */
fun <A, B> checkProp(
    arbA: Arb<A>,
    arbB: Arb<B>,
    iterations: Int = PROP_ITERATIONS,
    fn: suspend PropertyContext.(A, B) -> Unit,
) {
    runBlocking { checkAll(iterations, arbA, arbB, fn) }
}

/** Run a three-generator property with the configured iteration count. */
fun <A, B, C> checkProp(
    arbA: Arb<A>,
    arbB: Arb<B>,
    arbC: Arb<C>,
    iterations: Int = PROP_ITERATIONS,
    fn: suspend PropertyContext.(A, B, C) -> Unit,
) {
    runBlocking { checkAll(iterations, arbA, arbB, arbC, fn) }
}

/** Run a four-generator property with the configured iteration count. */
fun <A, B, C, D> checkProp(
    arbA: Arb<A>,
    arbB: Arb<B>,
    arbC: Arb<C>,
    arbD: Arb<D>,
    iterations: Int = PROP_ITERATIONS,
    fn: suspend PropertyContext.(A, B, C, D) -> Unit,
) {
    runBlocking { checkAll(iterations, arbA, arbB, arbC, arbD, fn) }
}

private val CONTEXTS: Map<RoundingMode, Decimal128Context> =
    RoundingMode.entries.associateWith { Decimal128Context(roundingMode = it) }

/** A shared context for the given rounding mode, so properties don't allocate one per sample. */
fun context(mode: RoundingMode): Decimal128Context = CONTEXTS.getValue(mode)

/** The rounding mode of java.math that rounds as [mode] does. */
fun javaMode(mode: RoundingMode): java.math.RoundingMode = when (mode) {
    RoundingMode.HALF_EVEN -> java.math.RoundingMode.HALF_EVEN
    RoundingMode.HALF_AWAY -> java.math.RoundingMode.HALF_UP
    RoundingMode.TOWARD_ZERO -> java.math.RoundingMode.DOWN
    RoundingMode.TOWARD_POSITIVE -> java.math.RoundingMode.CEILING
    RoundingMode.TOWARD_NEGATIVE -> java.math.RoundingMode.FLOOR
}

/** Run [block] against a fresh status and return the raised signal set. */
inline fun raisedBy(block: (Decimal128Status) -> Unit): Set<Signal> {
    val status = Decimal128Status()
    block(status)
    return status.raised()
}

/** `true` if the two values are numerically equal, where any two NaNs count as equal. */
fun valueEq(x: Decimal128, y: Decimal128): Boolean =
    if (x.isNaN || y.isNaN) x.isNaN && y.isNaN else x.compareTo(y) == 0

/** `true` if the two values are representation-identical (same value, quantum, and payload). */
fun repEq(x: Decimal128, y: Decimal128): Boolean = compareTotal(x, y) == 0

/** `true` if the two values have identical BID encodings. */
fun bitEq(x: Decimal128, y: Decimal128): Boolean = x.toBits() == y.toBits()

/** `true` if `x <= y` numerically; false when either is NaN. */
fun valueLe(x: Decimal128, y: Decimal128): Boolean =
    !x.isNaN && !y.isNaN && x.compareTo(y) <= 0

/**
 * Check that [f] doesn't go down from one of [arguments] to the next, or
 * doesn't go up when [rising] is not set. The arguments are in rising order.
 */
fun assertMonotone(
    name: String,
    mode: RoundingMode,
    rising: Boolean,
    arguments: List<Decimal128>,
    f: (Decimal128) -> Decimal128,
) {
    val results = arguments.map(f)
    for (k in 1 until arguments.size) {
        val ordered = if (rising) valueLe(results[k - 1], results[k]) else valueLe(results[k], results[k - 1])
        assertTrue(
            ordered,
            "$name [$mode] is not monotone: at ${arguments[k - 1]} it gives ${results[k - 1]}, " +
                "at ${arguments[k]} it gives ${results[k]}",
        )
    }
}

/**
 * Check that [f] is monotone across each of [lines], in every rounding mode.
 *
 * A line is a value where the code of [f] switches from one method to
 * another. We look at the four values below it, the line itself and the four
 * values above it.
 */
fun assertMonotoneAcross(
    name: String,
    f: (Decimal128, Decimal128Context, Decimal128Status?) -> Decimal128,
    rising: Boolean,
    vararg lines: String,
) {
    for (line in lines) for (mode in RoundingMode.entries) {
        assertMonotone(name, mode, rising, aroundLine(Decimal128.parse(line))) { f(it, context(mode), null) }
    }
}

/** Return [lines] followed by the same lines with a minus sign. */
fun bothSigns(vararg lines: String): Array<String> = arrayOf(*lines, *lines.map { "-$it" }.toTypedArray())

/** The argument with the largest magnitude. */
fun maxMagnitude(vararg values: Decimal128): Decimal128 =
    values.reduce { x, y -> if (valueLe(x.abs(), y.abs())) y else x }
