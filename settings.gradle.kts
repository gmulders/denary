plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
rootProject.name = "denary"

include(":lib", ":test-runner", ":conforms-ksp")
