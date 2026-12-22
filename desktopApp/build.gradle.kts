import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(projects.ui)
    implementation(compose.desktop.currentOs)
}

val appVersionName: String = providers.gradleProperty("app.versionName").get()

/**
 * Version stamped into the Dmg and Msi installers: the app version with MAJOR + 1.
 *
 * jpackage rejects a MAJOR of 0 for Dmg and Msi. Adding 1 always, and not only while the app is on 0.x,
 * keeps the installer version increasing across 0.x → 1.0, so Windows can upgrade in place.
 * Deb takes the app version as it is.
 */
fun desktopInstallerVersion(versionName: String): String {
    val parts = versionName.split('.')
    require(parts.size == 3 && parts.all { part -> part.isNotEmpty() && part.all(Char::isDigit) }) {
        "app.versionName must be MAJOR.MINOR.PATCH, got '$versionName'"
    }
    return "${parts[0].toInt() + 1}.${parts[1]}.${parts[2]}"
}

val installerVersion = desktopInstallerVersion(appVersionName)

compose.desktop {
    application {
        mainClass = "com.jesuslcorominas.wwii.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "wwii"
            packageVersion = appVersionName
            // Also the version of the app image the Dmg and Msi wrap, which jpackage checks the same way.
            macOS {
                packageVersion = installerVersion
            }
            windows {
                packageVersion = installerVersion
            }
        }
    }
}

// Copies the installer built for the current OS to build/release-assets/ under a name that says what it
// is for: <packageName>-<app version>-<os>-<arch>.<ext>. The CI publishes whatever lands there.
val packageReleaseAssets by tasks.registering(Sync::class) {
    group = "distribution"
    description = "Packages the installer for the current OS and copies it to build/release-assets."

    val packageName = compose.desktop.application.nativeDistributions.packageName ?: project.name
    val osName = System.getProperty("os.name").lowercase()
    val arch = System.getProperty("os.arch").lowercase()
    val isArm = arch == "aarch64" || arch == "arm64"
    val (osLabel, archLabel) =
        when {
            osName.contains("mac") -> "macos" to if (isArm) "arm64" else "x64"
            osName.contains("windows") -> "windows" to if (isArm) "arm64" else "x64"
            else -> "linux" to if (isArm) "arm64" else "amd64"
        }
    // Local copies: the configuration cache cannot keep references to the script object.
    val appVersion = appVersionName
    val versionForLog = if (osLabel == "linux") appVersionName else installerVersion

    dependsOn("packageDistributionForCurrentOS")
    from(layout.buildDirectory.dir("compose/binaries/main")) {
        include("dmg/*.dmg", "msi/*.msi", "deb/*.deb")
        eachFile {
            path = "$packageName-$appVersion-$osLabel-$archLabel.${name.substringAfterLast('.')}"
        }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("release-assets"))
    doLast {
        logger.lifecycle("Installer version: $versionForLog (app version $appVersion)")
    }
}

/**
 * Fails when the desktop app ships a Maven group that the credits do not list: ui lists its own
 * runtime graph and, by hand (ui/licenses/), what only the launchers add. A dependency added here
 * without its entry there shows up as a group missing from the list.
 */
abstract class CheckLicenseCoverage : DefaultTask() {
    @get:Input
    abstract val graph: Property<ResolvedComponentResult>

    @get:InputFile
    abstract val libraryLicenses: RegularFileProperty

    @TaskAction
    fun check() {
        @Suppress("UNCHECKED_CAST")
        val libraries =
            (groovy.json.JsonSlurper().parse(libraryLicenses.get().asFile) as Map<String, Any?>)["libraries"]
                as List<Map<String, Any?>>
        val listed = libraries.map { (it["uniqueId"] as String).substringBefore(':') }.toSet()
        val shipped = sortedSetOf<String>()
        val seen = mutableSetOf<ResolvedComponentResult>()
        val pending = ArrayDeque(listOf(graph.get()))
        while (pending.isNotEmpty()) {
            val component = pending.removeFirst()
            if (!seen.add(component)) continue
            (component.id as? ModuleComponentIdentifier)?.let { shipped += it.group }
            component.dependencies
                .filterIsInstance<ResolvedDependencyResult>()
                .forEach { pending += it.selected }
        }
        val missing = shipped - listed
        if (missing.isNotEmpty()) {
            throw GradleException(
                "The desktop app ships groups the credits do not list (add them to ui/licenses/): " +
                    missing.joinToString(", "),
            )
        }
    }
}

val checkLicenseCoverage by tasks.registering(CheckLicenseCoverage::class) {
    group = "verification"
    description = "Checks that the credits list every Maven group the desktop app ships."
    graph.set(configurations.named("runtimeClasspath").flatMap { it.incoming.resolutionResult.rootComponent })
    libraryLicenses.set(rootProject.layout.projectDirectory.file("ui/build/generated/licenses/libraries.json"))
    dependsOn(":ui:generateLibraryLicenses")
}

tasks.named("check") {
    dependsOn(checkLicenseCoverage)
}
