plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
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
            implementation(libs.kotlinx.serialization.json)
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            // Renders the board off screen (ImageComposeScene) to check it draws the movement layers.
            implementation(compose.desktop.currentOs)
        }
    }
}

// The board reads the game data and the design tokens as Compose resources. data/ and
// docs/diseno/tokens/ stay the only sources: the build copies just the files the board needs into a
// generated resource directory, so no copy is checked in. A custom directory replaces the source
// set's own composeResources, so ui's resources (relief tiles, strings, board style) go in too.
val ownResources = layout.projectDirectory.dir("src/commonMain/composeResources")
val boardDataFiles =
    listOf(
        "maps/europe-1939.json",
        "catalogs/europe-1939.json",
        "setup/europe-1939.json",
        "rulesets/europe-1939-classic.json",
    )
val gameDataDir = rootProject.layout.projectDirectory.dir("data")
val tokensFile = rootProject.layout.projectDirectory.file("docs/diseno/tokens/tokens.json")

val syncWwiiData by tasks.registering(Sync::class) {
    into(layout.buildDirectory.dir("generated/wwiiData"))
    from(ownResources)
    from(gameDataDir) {
        include(boardDataFiles)
        into("files/data")
    }
    from(tokensFile) {
        into("files/tokens")
    }
}

compose.resources {
    packageOfResClass = "com.jesuslcorominas.wwii.ui.resources"
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = layout.dir(syncWwiiData.map { it.destinationDir }),
    )
}

// The JVM tests read the real data and tokens from the repo, as core's do.
tasks.named<Test>("jvmTest") {
    inputs.dir(gameDataDir).withPropertyName("gameData")
    inputs.file(tokensFile).withPropertyName("tokens")
    systemProperty("wwii.dataDir", gameDataDir.asFile.absolutePath)
    systemProperty("wwii.tokensFile", tokensFile.asFile.absolutePath)
    systemProperty("wwii.uiResourcesDir", ownResources.asFile.absolutePath)
}

// The Res class and resource collectors are generated into build/: not ours to lint.
tasks.withType<org.jlleitschuh.gradle.ktlint.tasks.BaseKtLintCheckTask>().configureEach {
    exclude { it.file.path.contains("/build/generated/") }
    exclude("**/com/jesuslcorominas/wwii/ui/resources/**")
}

// ui has no Wasm UI tests yet, and the Compose guard fails `build` when a wasmJs library
// target declares no executable binary (CMP-4906). Re-enable it, together with
// binaries.executable(), when Compose UI tests for Wasm are added.
tasks.matching { it.name == "checkComposeUiTestConfigurationForWasmJs" }.configureEach {
    enabled = false
}
