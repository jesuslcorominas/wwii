plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.kover)
}

// Game engine: pure Kotlin. Only commonMain/commonTest; no Compose, AndroidX,
// Firebase or platform APIs. kotlinx.serialization is the only external library.
kotlin {
    jvmToolchain(17)

    jvm()

    android {
        namespace = "com.jesuslcorominas.mesademando.core"
        compileSdk =
            libs.versions.android.compileSdk
                .get()
                .toInt()
        minSdk =
            libs.versions.android.minSdk
                .get()
                .toInt()
    }

    iosArm64()
    iosSimulatorArm64()

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Game data at the repo root (data/). Only the JVM tests read it, to validate the real files; the
// engine itself always receives the text.
val gameDataDir = rootProject.layout.projectDirectory.dir("data")

// Data only the tests use (the test scenario), outside what the app ships.
val testDataDir = rootProject.layout.projectDirectory.dir("data-test")

tasks.named<Test>("jvmTest") {
    inputs.dir(gameDataDir).withPropertyName("gameData")
    inputs.dir(testDataDir).withPropertyName("testData")
    systemProperty("wwii.dataDir", gameDataDir.asFile.absolutePath)
    systemProperty("wwii.testDataDir", testDataDir.asFile.absolutePath)
}

// Balance of the campaign and the scenarios: many AI games per game and ruleset. Slow, so `check` leaves it out: without
// wwii.balance the test returns without playing. The report goes to build/reports/scenario-balance.md.
val scenarioBalance by tasks.registering(Test::class) {
    description = "Plays the campaign and every scenario of the data many times, AI against AI, and checks its balance."
    group = "verification"
    val jvmTest = tasks.named<Test>("jvmTest").get()
    testClassesDirs = jvmTest.testClassesDirs
    classpath = jvmTest.classpath
    filter { includeTestsMatching("*.ScenarioBalanceTest") }
    inputs.dir(gameDataDir).withPropertyName("gameData")
    systemProperty("wwii.dataDir", gameDataDir.asFile.absolutePath)
    systemProperty("wwii.testDataDir", testDataDir.asFile.absolutePath)
    systemProperty("wwii.balance", "true")
    providers.gradleProperty("balanceSeeds").orNull?.let { systemProperty("wwii.balanceSeeds", it) }
    providers.gradleProperty("balanceScenario").orNull?.let { systemProperty("wwii.balanceScenario", it) }
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
    maxHeapSize = "2g"
}
