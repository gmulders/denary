import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinMultiplatform
import com.vanniktech.maven.publish.SourcesJar
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

plugins {
    kotlin("multiplatform")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlinx.kover")
    id("org.jetbrains.dokka")
    id("com.vanniktech.maven.publish")
}

group = rootProject.group
version = rootProject.version

// The module is called denary, not lib.
base {
    archivesName.set("denary")
}

repositories {
    mavenCentral()
}

// Checks the conformance tags and generates the API docs. It only sees commonMain,
// so a public declaration in a platform source set is not checked.
dependencies {
    add("kspCommonMainMetadata", project(":conforms-ksp"))
}

val copyApiDoc by tasks.registering(Copy::class) {
    dependsOn("kspCommonMainKotlinMetadata")
    from(layout.buildDirectory.file("generated/ksp/metadata/commonMain/resources/API.md"))
    from(layout.buildDirectory.file("generated/ksp/metadata/commonMain/resources/CONFORMANCE.md"))
    into(rootProject.layout.projectDirectory.dir("docs"))
}
tasks.named("build") { dependsOn(copyApiDoc) }

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
        testRuns["test"].executionTask.configure {
            useJUnitPlatform()
            maxHeapSize = "2g"
            maxParallelForks = Runtime.getRuntime().availableProcessors()
            testLogging {
                events("passed", "skipped", "failed")
            }
            // Iterations per property test. For a longer run: -Pd128.propIterations=20000
            systemProperty(
                "d128.propIterations",
                providers.gradleProperty("d128.propIterations").getOrElse("1000"),
            )
        }
    }

    linuxX64()
    linuxArm64()
    macosX64()
    macosArm64()
    mingwX64()

    iosX64()
    iosArm64()
    iosSimulatorArm64()

    js(IR) {
        browser {
            testTask { useMocha { timeout = "300s" } }
        }
        nodejs {
            testTask { useMocha { timeout = "300s" } }
        }
    }
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        nodejs()
    }

    // JS and Wasm ignore archivesName.
    targets.withType<org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget>().configureEach {
        compilations.named("main") {
            compileTaskProvider.configure {
                compilerOptions.freeCompilerArgs.add("-Xir-module-name=${project.group}:denary")
            }
        }
    }

    sourceSets {
        val commonMain by getting
        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(project(":test-runner"))
            }
        }
        val jvmTest by getting {
            dependencies {
                implementation("io.kotest:kotest-property:6.2.2")
            }
        }
    }
}

// These run in a browser, where the corpus tests can't read their files.
val filesystemlessTestTasks = setOf(
    "wasmJsBrowserTest",
)
tasks.withType<AbstractTestTask>().configureEach {
    if (name in filesystemlessTestTasks) {
        enabled = false
    }
}

// We end the build when a test task that is turned off is called by name so
// that it does not report as successful.
val requestedTasks = gradle.startParameter.taskNames.map { it.substringAfterLast(':') }
tasks.withType<AbstractTestTask>().configureEach {
    if (!enabled && name in requestedTasks) {
        val reason =
            if (name in filesystemlessTestTasks) "its tests can't read the corpus files"
            else "it can't run on this machine"
        throw GradleException("$name runs no tests, because $reason.")
    }
}

// Tell a simulator test where it can find the lib folder.
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    environment("SIMCTL_CHILD_DENARY_TEST_LIB_FOLDER", projectDir.absolutePath)
}

// Kover slows the tests down, so it is only on when you ask for a Kover task.
kover {
    currentProject {
        instrumentation {
            disabledForAll.set(gradle.startParameter.taskNames.none { "kover" in it.lowercase() })
        }
    }
}

dokka {
    moduleName.set("denary")
}

mavenPublishing {
    publishToMavenCentral()
    signAllPublications()
    configure(
        KotlinMultiplatform(
            javadocJar = JavadocJar.Dokka("dokkaGeneratePublicationHtml"),
            sourcesJar = SourcesJar.Sources(),
        )
    )
    coordinates(group.toString(), "denary", version.toString())
    pom {
        name = "denary"
        description = "IEEE 754 decimal128 for Kotlin Multiplatform"
        inceptionYear = "2024"
        url = "https://github.com/gmulders/denary"
        licenses {
            license {
                name = "Apache-2.0"
                url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
            }
        }
        developers {
            developer {
                id = "gmulders"
                name = "Geert Mulders"
                url = "https://github.com/gmulders"
            }
        }
        scm {
            url = "https://github.com/gmulders/denary"
            connection = "scm:git:https://github.com/gmulders/denary.git"
            developerConnection = "scm:git:ssh://git@github.com/gmulders/denary.git"
        }
    }
}
