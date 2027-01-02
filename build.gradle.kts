plugins {
    kotlin("multiplatform") version "2.3.20" apply false
    kotlin("jvm") version "2.3.20" apply false
    id("com.google.devtools.ksp") version "2.3.9" apply false
    id("org.jetbrains.kotlinx.kover") version "0.9.11" apply false
    id("org.jetbrains.dokka") version "2.3.1" apply false
    id("com.vanniktech.maven.publish") version "0.37.0" apply false
}

group = "io.github.gmulders"
version = "0.2.0-SNAPSHOT"
