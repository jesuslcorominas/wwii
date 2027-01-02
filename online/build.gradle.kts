plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.kover)
}

// Online game (docs/online.md): interfaces, types and errors, the replay that judges a game, and an in-memory
// repository and account for the screens and the tests. Only commonMain, on top of core: the implementation
// with the Firebase SDK lives in a module of its own.
kotlin {
    jvmToolchain(17)

    jvm()

    android {
        namespace = "com.jesuslcorominas.mesademando.online"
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
            // Both are in the signatures of the interfaces.
            api(projects.core)
            api(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// The whole games of the JVM tests are played with the real data of the repo root, like core's.
val gameDataDir = rootProject.layout.projectDirectory.dir("data")

tasks.named<Test>("jvmTest") {
    inputs.dir(gameDataDir).withPropertyName("gameData")
    systemProperty("wwii.dataDir", gameDataDir.asFile.absolutePath)
}
