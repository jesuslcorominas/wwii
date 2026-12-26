plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.aboutLibraries)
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
        namespace = "com.jesuslcorominas.mesademando.ui"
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
            baseName = "MesaDeMandoUi"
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
            // Public in the signature of App, which the launchers call.
            api(projects.services)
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
        val file = outputDir.get().file("com/jesuslcorominas/mesademando/ui/AppVersion.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            "package com.jesuslcorominas.mesademando.ui\n\n" +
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

val syncGameData by tasks.registering(Sync::class) {
    into(layout.buildDirectory.dir("generated/gameData"))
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
    from(generateLibraryLicenses) {
        into("files/licenses")
    }
}

compose.resources {
    packageOfResClass = "com.jesuslcorominas.mesademando.ui.resources"
    publicResClass = false
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = layout.dir(syncGameData.map { it.destinationDir }),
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

// Licenses of the libraries the app ships (Credits screen). AboutLibraries reads the POMs of the
// dependency graph, offline: the license texts and the libraries that are not in the graph (Skia and
// what Skiko compiles with it, the desktop Java runtime) are in licenses/. Its export also takes the
// test dependencies, so generateLibraryLicenses keeps only what each target ships, adds the
// platforms and fails on a library with no known license or a module of the graph with no entry.
aboutLibraries {
    offlineMode = true
    collect {
        configPath = file("licenses")
        fetchRemoteLicense = false
        fetchRemoteFunding = false
    }
    export {
        outputFile = layout.buildDirectory.file("generated/aboutLibraries/libraries.json")
    }
    library {
        duplicationMode = com.mikepenz.aboutlibraries.plugin.DuplicateMode.MERGE
        mergePlatformArtifacts = true
    }
}

/** Runtime graph of each platform: the configurations of the targets that ship. */
val licensePlatformConfigurations =
    mapOf(
        "android" to listOf("androidRuntimeClasspath"),
        "desktop" to listOf("jvmRuntimeClasspath"),
        "web" to listOf("wasmJsRuntimeClasspath"),
        "ios" to listOf("iosArm64CompileKlibraries", "iosSimulatorArm64CompileKlibraries"),
    )

abstract class GenerateLibraryLicenses : DefaultTask() {
    @get:InputFile
    abstract val libraryDefinitions: RegularFileProperty

    @get:InputFile
    abstract val extras: RegularFileProperty

    @get:InputDirectory
    abstract val licenseConfig: DirectoryProperty

    /** Root of each resolved graph, keyed by platform and configuration ("android/androidRuntimeClasspath"). */
    @get:Input
    abstract val graphs: MapProperty<String, ResolvedComponentResult>

    @get:OutputFile
    abstract val output: RegularFileProperty

    @TaskAction
    fun generate() {
        @Suppress("UNCHECKED_CAST")
        val definitions = groovy.json.JsonSlurper().parse(libraryDefinitions.get().asFile) as Map<String, Any?>

        @Suppress("UNCHECKED_CAST")
        val extra = groovy.json.JsonSlurper().parse(extras.get().asFile) as Map<String, Map<String, Any?>>

        @Suppress("UNCHECKED_CAST")
        val libraries = definitions["libraries"] as List<Map<String, Any?>>

        @Suppress("UNCHECKED_CAST")
        val licenses = definitions["licenses"] as Map<String, Map<String, Any?>>

        @Suppress("UNCHECKED_CAST")
        val extraPlatforms = extra["platforms"].orEmpty() as Map<String, List<String>>

        @Suppress("UNCHECKED_CAST")
        val notices = extra["notices"].orEmpty() as Map<String, String>

        // Library to the module of the graph that has its version, for a library that is not in the graph.
        @Suppress("UNCHECKED_CAST")
        val versionFrom = extra["versionFrom"].orEmpty() as Map<String, String>
        val known =
            licenseConfig
                .get()
                .dir("licenses")
                .asFile
                .listFiles()
                .orEmpty()
                .map { it.nameWithoutExtension }
                .toSet()

        // Platform to the modules it ships, with their versions.
        val modulesByPlatform = mutableMapOf<String, MutableMap<String, String>>()
        // Gradle resolves a multiplatform module to the one of the platform (ui to ui-desktop), and
        // AboutLibraries defines the first: this goes back from the second to the first.
        val rootsOf = mutableMapOf<String, MutableSet<String>>()
        graphs.get().forEach { (key, root) ->
            val modules = modulesByPlatform.getOrPut(key.substringBefore('/')) { sortedMapOf() }
            val seen = mutableSetOf<ResolvedComponentResult>()
            val pending = ArrayDeque(listOf(root))
            while (pending.isNotEmpty()) {
                val component = pending.removeFirst()
                if (!seen.add(component)) continue
                val id = component.id as? ModuleComponentIdentifier
                if (id != null && !isBom(component)) {
                    val module = "${id.group}:${id.module}"
                    modules[module] = id.version
                    component.variants
                        .mapNotNull { it.externalVariant.orElse(null)?.owner as? ModuleComponentIdentifier }
                        .forEach { rootsOf.getOrPut("${it.group}:${it.module}") { mutableSetOf() } += module }
                }
                component.dependencies
                    .filterIsInstance<ResolvedDependencyResult>()
                    .forEach { pending += it.selected }
            }
        }

        val ids = libraries.map { it["uniqueId"] as String }.toSet()
        val problems = mutableListOf<String>()
        (extraPlatforms.keys + versionFrom.keys + notices.keys).filter { it !in ids }.forEach {
            problems += "licenses/extras.json names $it, which no library definition has"
        }
        val kept =
            libraries.mapNotNull { library ->
                val id = library["uniqueId"] as String
                val platforms =
                    (modulesByPlatform.filterValues { id in it }.keys + extraPlatforms[id].orEmpty()).sorted()
                if (platforms.isEmpty()) return@mapNotNull null

                val licenseIds = (library["licenses"] as List<*>?).orEmpty().map { it as String }
                if (licenseIds.isEmpty()) problems += "$id has no license"
                licenseIds
                    .filter { it !in known || (licenses[it]?.get("content") as String?).isNullOrBlank() }
                    .forEach { problems += "$id: license $it is not in licenses/licenses (add its text there)" }
                val version =
                    versionFrom[id]?.let { source ->
                        val versions = platforms.mapNotNull { modulesByPlatform[it]?.get(source) }.distinct()
                        if (versions.size != 1) problems += "$id takes its version from $source, which has $versions"
                        versions.firstOrNull()
                    } ?: library["artifactVersion"]
                buildMap<String, Any> {
                    put("uniqueId", id)
                    put("name", library["name"] ?: id)
                    version?.let { put("version", it) }
                    put("platforms", platforms)
                    put("licenses", licenseIds)
                    notices[id]?.let { put("notice", it) }
                }
            }
        val keptIds = kept.map { it["uniqueId"] as String }.toSet()

        fun isDefined(module: String): Boolean = module in keptIds || rootsOf[module].orEmpty().any { isDefined(it) }

        modulesByPlatform.forEach { (platform, modules) ->
            modules.keys
                .filterNot { isDefined(it) }
                .forEach { problems += "$it ($platform) has no library definition" }
        }
        if (problems.isNotEmpty()) throw GradleException("Library licenses:\n" + problems.joinToString("\n"))

        val used = kept.flatMap { (it["licenses"] as List<*>).map { license -> license as String } }.toSortedSet()
        val result =
            mapOf(
                "libraries" to kept.sortedBy { (it["name"] as String).lowercase() },
                "licenses" to
                    used.associateWith { id ->
                        val license = licenses.getValue(id)
                        mapOf("name" to license["name"], "url" to license["url"], "content" to license["content"])
                    },
            )
        output.get().asFile.writeText(groovy.json.JsonOutput.toJson(result))
    }

    /** A BOM only sets versions: it ships nothing. */
    private fun isBom(component: ResolvedComponentResult): Boolean =
        component.variants.isNotEmpty() &&
            component.variants.all { variant ->
                val category = variant.attributes.keySet().find { it.name == Category.CATEGORY_ATTRIBUTE.name }
                category?.let { variant.attributes.getAttribute(it).toString() } in
                    setOf(Category.REGULAR_PLATFORM, Category.ENFORCED_PLATFORM)
            }
}

val generateLibraryLicenses by tasks.registering(GenerateLibraryLicenses::class) {
    libraryDefinitions.set(
        tasks.named("exportLibraryDefinitions").map { _ ->
            layout.buildDirectory.file("generated/aboutLibraries/libraries.json").get()
        },
    )
    extras.set(layout.projectDirectory.file("licenses/extras.json"))
    licenseConfig.set(layout.projectDirectory.dir("licenses"))
    licensePlatformConfigurations.forEach { (platform, names) ->
        names.forEach { name ->
            graphs.put(
                "$platform/$name",
                configurations.named(name).flatMap { it.incoming.resolutionResult.rootComponent },
            )
        }
    }
    output.set(layout.buildDirectory.file("generated/licenses/libraries.json"))
}

// The launchers check the list against what they ship (gradle/license-coverage.gradle.kts).
configurations.consumable("libraryLicensesElements") {
    attributes {
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.DOCUMENTATION))
        attribute(DocsType.DOCS_TYPE_ATTRIBUTE, objects.named("library-licenses"))
    }
    outgoing.artifact(generateLibraryLicenses.flatMap { it.output })
}

// LibraryLicensesTest reads the generated list.
tasks.named<Test>("jvmTest") {
    val libraryLicenses = generateLibraryLicenses.flatMap { it.output }
    inputs.file(libraryLicenses).withPropertyName("libraryLicenses")
    jvmArgumentProviders +=
        CommandLineArgumentProvider {
            listOf("-Dwwii.libraryLicensesFile=${libraryLicenses.get().asFile.absolutePath}")
        }
}
