plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.kotlinSerialization) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidKmpLibrary) apply false
    alias(libs.plugins.aboutLibraries) apply false
    alias(libs.plugins.ktlint)
    alias(libs.plugins.kover)
}

// Kotlin/Native links run inside the Gradle daemon and share its heap. With the configuration
// cache, Gradle runs tasks of the same project in parallel, so the debug and release framework
// links (release with LTO) can all start at once and run out of memory. This service lets only one
// link run at a time; every other task keeps running in parallel.
abstract class KotlinNativeLinkLimit : BuildService<BuildServiceParameters.None>

val kotlinNativeLinkLimit =
    gradle.sharedServices.registerIfAbsent("kotlinNativeLinkLimit", KotlinNativeLinkLimit::class) {
        maxParallelUsages.set(1)
    }

subprojects {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")

    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink>().configureEach {
        usesService(kotlinNativeLinkLimit)
    }
}

// Coverage is measured on the game engine and on the module that judges the online games.
dependencies {
    kover(projects.core)
    kover(projects.online)
}
