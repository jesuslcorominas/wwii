plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvmToolchain(17)

    jvm()

    android {
        namespace = "com.jesuslcorominas.wwii.ui"
        compileSdk =
            libs.versions.android.compileSdk
                .get()
                .toInt()
        minSdk =
            libs.versions.android.minSdk
                .get()
                .toInt()
        // Packs composeResources (the relief tiles) into the app; the KMP library plugin leaves
        // Android resources off by default.
        androidResources {
            enable = true
        }
    }

    // Framework consumed by iosApp through embedAndSignAppleFrameworkForXcode.
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "WwiiUi"
            isStatic = true
        }
    }

    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.core)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.ui.backhandler)
            implementation(libs.kotlinx.serialization.json)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

compose.resources {
    packageOfResClass = "com.jesuslcorominas.wwii.ui.resources"
    publicResClass = false
}

// The JVM tests read the real data (data/) and design tokens (docs/diseno/tokens/) from the repo.
val gameDataDir = rootProject.layout.projectDirectory.dir("data")
val designTokensFile = rootProject.layout.projectDirectory.file("docs/diseno/tokens/tokens.json")

tasks.named<Test>("jvmTest") {
    inputs.dir(gameDataDir).withPropertyName("gameData")
    inputs.file(designTokensFile).withPropertyName("designTokens")
    systemProperty("wwii.dataDir", gameDataDir.asFile.absolutePath)
    systemProperty("wwii.tokensFile", designTokensFile.asFile.absolutePath)
}

// ui has no Wasm UI tests yet, and the Compose guard fails `build` when a wasmJs library
// target declares no executable binary (CMP-4906). Re-enable it, together with
// binaries.executable(), when Compose UI tests for Wasm are added.
tasks.matching { it.name == "checkComposeUiTestConfigurationForWasmJs" }.configureEach {
    enabled = false
}
