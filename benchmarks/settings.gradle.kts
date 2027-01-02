// This is a separate build, so the other libraries and their Kotlin version stay
// out of the main one.
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "denary-benchmarks"
