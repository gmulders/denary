import kotlinx.benchmark.gradle.JsBenchmarkTarget
import kotlinx.benchmark.gradle.JsBenchmarksExecutor
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi

plugins {
    kotlin("multiplatform") version "2.4.0"
    kotlin("plugin.allopen") version "2.4.0"
    id("org.jetbrains.kotlinx.benchmark") version "0.5.0"
}

repositories {
    // We pull from a mavenLocal because we are measuring a denary version that
    // isn't released yet.
    mavenLocal {
        content { includeGroup("io.github.gmulders") }
    }
    mavenCentral()
}

kotlin {
    jvm()
    js {
        nodejs()
    }
    linuxX64()
    macosArm64()

    // We define jvmAndJs as a source set for bignum-kt and Deci. They don't
    // run on Linux native.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmAndJs") {
                withJvm()
                withJs()
            }
        }
    }

    sourceSets {
        commonMain {
            dependencies {
                implementation("org.jetbrains.kotlinx:kotlinx-benchmark-runtime:0.5.0")

                // report.py reads these versions, so keep each one on its own line.
                implementation("io.github.gmulders:denary:${property("denaryVersion")}")
                implementation("com.ionspin.kotlin:bignum:0.4.0")
                implementation("io.github.kormium:decimal:0.1.0")
            }
        }
        maybeCreate("jvmAndJsMain").apply {
            dependencies {
                implementation("io.github.artificialpb:bignum:1.0.6")
                implementation("org.kimplify:deci:0.3.0")
            }
        }
    }
}

// JMH can only measure open classes.
allOpen {
    annotation("org.openjdk.jmh.annotations.State")
}

// JMH can measure memory, but kotlinx-benchmark has no setting for it. So we
// run the jar it builds ourselves.
val benchmarkJar = files(fileTree(layout.buildDirectory.dir("benchmarks/jvm/jars")) { include("*.jar") })
val memoryReports = layout.buildDirectory.dir("reports/memory")

val allocations by tasks.registering(JavaExec::class) {
    description = "Measures how many bytes each operation allocates on the JVM"
    dependsOn("jvmBenchmarkJar")
    classpath = benchmarkJar
    mainClass = "org.openjdk.jmh.Main"
    val report = memoryReports.get().file("allocations.json").asFile
    args("-prof", "gc", "-bm", "avgt", "-tu", "ns", "-f", "1")
    args("-wi", "3", "-w", "500ms", "-i", "3", "-r", "500ms")
    args("-rf", "json", "-rff", report.path)
    outputs.upToDateWhen { false }
    doFirst { report.parentFile.mkdirs() }
}

val numberSizes by tasks.registering(JavaExec::class) {
    description = "Measures how many bytes one number takes on the JVM"
    dependsOn("jvmBenchmarkJar")
    classpath = benchmarkJar
    mainClass = "io.github.gmulders.denary.benchmarks.NumberSizesKt"
    // The serial GC gives the most stable memory measurementsd. The
    // MarkSweepAlwaysCompactCount=1 option tells the GC to do a complete
    // compaction of the entire heap every single collection cycle, so that we
    // have cleaner measurements. The -UseTLAB argument tells it to not hand
    // out memory in advance, which clutters the measurement.
    jvmArgs("-XX:+UseSerialGC", "-Xmx2g", "-XX:MarkSweepAlwaysCompactCount=1", "-XX:-UseTLAB")
    args(memoryReports.get().file("sizes.json").asFile.path)
    outputs.upToDateWhen { false }
}

tasks.register("memoryBenchmark") {
    group = "benchmark"
    description = "Measures memory use on the JVM"
    dependsOn(allocations, numberSizes)
}

benchmark {
    targets {
        register("jvm")
        register("js") {
            this as JsBenchmarkTarget
            jsBenchmarksExecutor = JsBenchmarksExecutor.BuiltIn
        }
        register("linuxX64")
        register("macosArm64")
    }
    configurations {
        named("main") {
            warmups = 5
            iterations = 5
            iterationTime = 1
            iterationTimeUnit = "s"
            mode = "avgt"
            outputTimeUnit = "ns"
        }
        // Only checks that everything runs. The times mean nothing.
        register("smoke") {
            warmups = 1
            iterations = 1
            iterationTime = 50
            iterationTimeUnit = "ms"
            mode = "avgt"
            outputTimeUnit = "ns"
        }
    }
}
