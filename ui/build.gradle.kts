plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(17)

    // The default hierarchy plus jvmAndAndroidMain, for the code that only the JVM targets share (the
    // file storage of saved games). Declaring the group here keeps the default source sets.
    applyDefaultHierarchyTemplate {
        common {
            group("jvmAndAndroid") {
                withJvm()
                // The Android library target of the AGP plugin is not a KotlinAndroidTarget, so
                // withAndroidTarget() misses it: match it by platform.
                withCompilations {
                    it.target.platformType == org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType.androidJvm
                }
            }
        }
    }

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
            // Skia for this OS, to render the screens off screen in the screenshot test.
            implementation(compose.desktop.currentOs)
        }
    }
}

// The app version (gradle.properties) as a constant of commonMain, for the menu and the credits.
val appVersionName = providers.gradleProperty("app.versionName")
val appVersionDir = layout.buildDirectory.dir("generated/appVersion/commonMain/kotlin")
val generateAppVersion by tasks.registering {
    inputs.property("version", appVersionName)
    outputs.dir(appVersionDir)
    val version = appVersionName
    val outputDir = appVersionDir
    doLast {
        val file = outputDir.get().file("com/jesuslcorominas/wwii/ui/AppVersion.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            "package com.jesuslcorominas.wwii.ui\n\n" +
                "/** Version of the app, from app.versionName in gradle.properties. */\n" +
                "internal const val APP_VERSION = \"${version.get()}\"\n",
        )
    }
}
kotlin.sourceSets.commonMain {
    kotlin.srcDir(generateAppVersion)
}

// The app reads the game data and the design tokens as Compose resources. data/ stays the only source: the build copies it
// into a generated resource directory, so no copy is checked in. A custom directory replaces the
// source set's own composeResources, so ui's resources (fonts, strings, relief tiles) go in too.
// Compose resources cannot be listed, so the build also writes files/data/index.json with the files
// of each data folder: the menus offer whatever the data hold, with no path written in the code.
val ownResources = layout.projectDirectory.dir("src/commonMain/composeResources")
val gameDataDir = rootProject.layout.projectDirectory.dir("data")
val designTokensFile = rootProject.layout.projectDirectory.file("docs/diseno/tokens/tokens.json")
val dataIndexDir = layout.buildDirectory.dir("generated/dataIndex")

val generateDataIndex by tasks.registering {
    inputs.dir(gameDataDir).withPropertyName("gameData")
    outputs.dir(dataIndexDir)
    val dataDir = gameDataDir.asFile
    val outputDir = dataIndexDir
    doLast {
        val folders =
            dataDir
                .listFiles { file -> file.isDirectory }
                .orEmpty()
                .sortedBy { it.name }
        val entries =
            folders.joinToString(",\n") { folder ->
                val names =
                    folder
                        .listFiles { file -> file.extension == "json" }
                        .orEmpty()
                        .map { it.name }
                        .sorted()
                "  \"${folder.name}\": [" + names.joinToString(", ") { "\"$it\"" } + "]"
            }
        val index = outputDir.get().file("index.json").asFile
        index.parentFile.mkdirs()
        index.writeText("{\n$entries\n}\n")
    }
}

val syncWwiiData by tasks.registering(Sync::class) {
    into(layout.buildDirectory.dir("generated/wwiiData"))
    from(ownResources)
    from(gameDataDir) {
        include("*/*.json")
        into("files/data")
    }
    from(generateDataIndex) {
        into("files/data")
    }
    from(designTokensFile) {
        into("files/tokens")
    }
}

compose.resources {
    packageOfResClass = "com.jesuslcorominas.wwii.ui.resources"
    publicResClass = false
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = layout.dir(syncWwiiData.map { it.destinationDir }),
    )
}

// The JVM tests read the real data (data/), the data only the tests use (data-test/) and the design
// tokens (docs/diseno/tokens/) from the repo.
val testDataDir = rootProject.layout.projectDirectory.dir("data-test")

tasks.named<Test>("jvmTest") {
    inputs.dir(gameDataDir).withPropertyName("gameData")
    inputs.dir(testDataDir).withPropertyName("testData")
    systemProperty("wwii.testDataDir", testDataDir.asFile.absolutePath)
    inputs.file(designTokensFile).withPropertyName("designTokens")
    systemProperty("wwii.dataDir", gameDataDir.asFile.absolutePath)
    systemProperty("wwii.tokensFile", designTokensFile.asFile.absolutePath)
    systemProperty("wwii.uiResourcesDir", ownResources.asFile.absolutePath)
}

// ui has no Wasm UI tests yet, and the Compose guard fails `build` when a wasmJs library
// target declares no executable binary (CMP-4906). Re-enable it, together with
// binaries.executable(), when Compose UI tests for Wasm are added.
tasks.matching { it.name == "checkComposeUiTestConfigurationForWasmJs" }.configureEach {
    enabled = false
}
