// Applied by the launchers. Fails when the app ships a Maven group that the credits do not list: ui
// lists its own runtime graph and, by hand (ui/licenses/), what only the launchers add. A dependency
// added to a launcher without its entry there shows up as a group missing from the list. The launcher
// sets `licenseCoverageConfiguration` (its runtime graph) before applying this script.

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
                "The app ships groups the credits do not list (add them to ui/licenses/): " +
                    missing.joinToString(", "),
            )
        }
    }
}

val licenseCoverageConfiguration: String by extra

val checkLicenseCoverage =
    tasks.register<CheckLicenseCoverage>("checkLicenseCoverage") {
        group = "verification"
        description = "Checks that the credits list every Maven group in $licenseCoverageConfiguration."
        graph.set(
            configurations.named(licenseCoverageConfiguration).flatMap { it.incoming.resolutionResult.rootComponent },
        )
        libraryLicenses.set(rootProject.layout.projectDirectory.file("ui/build/generated/licenses/libraries.json"))
        dependsOn(":ui:generateLibraryLicenses")
    }

tasks.named("check") {
    dependsOn(checkLicenseCoverage)
}
