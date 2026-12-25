# denary

`/ˈdɛnəri/` _(adj.)_ - based on ten.

Denary is an IEEE 754 decimal128 implementation for Kotlin Multiplatform.

In binary floating point, `0.1 + 0.2 = 0.30000000000000004`, because `0.1`, `0.2` and `0.3` cannot be represented
exactly in binary. Denary works in decimals, so it does not suffer from this problem.

A `Decimal128` has 34 significant digits, which makes it a good fit for money, tax and other work where decimal rounding
has to be right. For heavy numerical work on measured data, `Double` is faster.

- **Complete:** Implements all applicable operations of the standard, from `+` and `fma` to `sin`, `pow`
  and `sum`. See [docs/CONFORMANCE.md](docs/CONFORMANCE.md) for all 137.
- **Pure Kotlin:** Zero external dependencies, with no `java.math.BigDecimal` under the hood.
- **Multiplatform:** Targets JVM 11+, JS, WebAssembly, iOS, Linux, macOS and Windows.
- **Tested:** Verified against more than 600_000 test cases from other projects and generated with independent oracles.

## Add it to your project

Denary is on Maven Central. In a Kotlin Multiplatform project:

```kotlin
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation("io.github.gmulders:denary:0.1.0")
        }
    }
}
```

In a JVM project with Gradle:

```kotlin
dependencies {
    implementation("io.github.gmulders:denary:0.1.0")
}
```

With Maven, use the artifact `denary-jvm`.

## Quick start

```kotlin
import io.github.gmulders.denary.*
import io.github.gmulders.denary.power.sqrt

val price = "19.99".toDecimal128()
println(price * 3)                                     // 59.97
println("0.1".toDecimal128() + "0.2".toDecimal128())   // 0.3
println(sqrt(2.toDecimal128()))                        // 1.414213562373095048801688724209698
```

The operators and `toDecimal128()` are in package `io.github.gmulders.denary`. The functions are grouped in packages
underneath it, such as `io.github.gmulders.denary.arithmetic`, `io.github.gmulders.denary.power` or
`io.github.gmulders.denary.trig`. For the complete list, see [docs/API.md](docs/API.md).

## Three ways to calculate

The three ways differ in where you set the rounding mode: not at all, once for a block, or on every call.

### 1. Operators and functions

This is the simplest way. Results are rounded half to even, as the standard recommends.

```kotlin
val total = "19.99".toDecimal128() * 3 + "4.95".toDecimal128()   // 64.92
val perDay = total / 7                                           // 9.274285714285714285714285714285714
```

### 2. A `decimal { }` block

To give a whole calculation its own rounding mode, use a `decimal { }` block. Inside it, you don't need to import the
functions. A block can also take a status, which collects the signals of every operation in it.

```kotlin
// 21% VAT on five items of 12.50, rounded to cents.
val status = Decimal128Status()
val vat = decimal(Decimal128Context(RoundingMode.HALF_AWAY), status) {
    val net = parse("12.50") * 5                      // 62.50
    quantize(net * parse("0.21"), parse("0.01"))      // 13.125 rounds to 13.13
}
status.isRaised(Signal.INEXACT)                       // true
```

With the default rounding mode (half to even) the result would be 13.12.

### 3. A context and a status for each call

Every function that rounds also takes a context, which says how to round, and a status, which records what happened.
Use this when one step needs its own rounding, or when you want to know what a single operation did.

```kotlin
import io.github.gmulders.denary.arithmetic.divide

val context = Decimal128Context(RoundingMode.TOWARD_ZERO)
val status = Decimal128Status()
val share = divide(2.toDecimal128(), 3.toDecimal128(), context, status)   // 0.6666666666666666666666666666666666
status.isRaised(Signal.INEXACT)                                           // true
```

## Rounding modes and signals

The rounding modes are `HALF_EVEN`, `HALF_AWAY`, `TOWARD_ZERO`, `TOWARD_POSITIVE` and `TOWARD_NEGATIVE`.

A calculation never throws by default. Dividing by zero gives an infinity, for example, and raises a signal. To see the
signals, pass a `Decimal128Status` to a function or to a block, as in `decimal(status = status) { ... }`.

If you would rather have an exception, use `Decimal128Context.STRICT`. It throws a `Decimal128Exception` on an invalid
operation, a division by zero, an overflow and an underflow.

To pick the signals yourself, pass them as the `traps` of a context. This one throws whenever a result is not exact:

```kotlin
val exact = Decimal128Context(traps = setOf(Signal.INEXACT))

decimal(exact) { parse("1") / 4 }   // 0.25
decimal(exact) { parse("1") / 3 }   // throws a Decimal128Exception
```

## Good to know

- **Trailing zeros are kept.** `"1.00"` prints as `1.00`, but `==` compares values, so it equals `1`.
- **Convert from a string, not from a `Double`.** `0.1.toDecimal128()` gives `0.1000000000000000055511151231257827`,
  because that is what the `Double` holds. A string that is not a number throws a `NumberFormatException`, or gives
  `null` with `toDecimal128OrNull()`.
- **`%` works like it does on a `Double`**, so `-7 % 4` is `-3`. The function `remainder` is the one from the standard,
  which rounds the quotient to the nearest integer.
- **NaN equals NaN with `==`**, so that a `Decimal128` works in sets and as a map key. `ieeeEquals` follows the
  standard, where NaN equals nothing.
- **`toInt()` and `toLong()` never throw.** They round toward zero, and a value that doesn't fit becomes the largest or
  smallest `Int` or `Long`. `toIntOrThrow()` and `toLongOrThrow()` throw instead, and also when the value is not a whole
  number.

## Build and test

```bash
./gradlew build      # build and test every target
./gradlew jvmTest    # only the JVM tests
```

The tests run the case collections of Mike Cowlishaw, IBM and Intel, and our own cases, which were calculated with
Wolfram Engine, Python's `decimal` and mpmath. Where a collection disagrees with the standard, the standard wins, and
the test code says which clause decides.

IBM published its cases without a license, so they are not in this repository. Run `sh tools/fetch_fpgen.sh` once to
download them. Without them, that test runs nothing.

## License

Apache License 2.0, see [LICENSE](LICENSE). The test cases from other projects keep their own terms, which are listed in
[NOTICE](NOTICE). They are not part of the published library.
