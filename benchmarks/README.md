# Benchmarks

Compares Denary with other decimal libraries for Kotlin Multiplatform. We differentiate short
numbers, long numbers, an invoice and functions such as `ln`. It measures speed on the JVM, on
JavaScript and on native, and memory use on the JVM.

This is a separate Gradle build. Run everything from the root of the repository.

First, check that it all works. This is quick, and the times mean nothing:

```bash
./gradlew -p benchmarks smokeBenchmark
```

Then measure. Close other programs, and keep a laptop plugged in:

```bash
./gradlew -p benchmarks benchmark
./gradlew -p benchmarks memoryBenchmark
python3 benchmarks/report.py
```

The python script writes [docs/BENCHMARKS.md](../docs/BENCHMARKS.md), and the plots
in `docs/benchmarks`.

Native only runs on the machine it is made for, so you get Linux native on Linux and
macOS native on a Mac.

## On Linux, without a Linux machine

Go to the Actions tab on GitHub, choose **Benchmarks** and press **Run workflow**. It
measures the code of the branch you pick, on the JVM, on JavaScript and on Linux
native. The finished page is in the `benchmarks` file at the bottom of the run.

Those machines are shared with others, so the times go up and down between runs. Only
compare numbers from the same run.

## Measure a version that isn't released yet

Publish it on your own machine, and pass on the version from the root
`build.gradle.kts`:

```bash
./gradlew :lib:publishToMavenLocal
./gradlew -p benchmarks benchmark -PdenaryVersion=0.2.0-SNAPSHOT
./gradlew -p benchmarks memoryBenchmark -PdenaryVersion=0.2.0-SNAPSHOT
python3 benchmarks/report.py 0.2.0-SNAPSHOT
```
