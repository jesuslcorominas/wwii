// Applied by the launchers. Fails when the app ships a Maven module that the credits do not list for
// its platform: ui lists its own runtime graph and, by hand (ui/licenses/), what only the launchers
// add. A dependency added to a launcher without its entry there shows up as a missing module. The
// launcher sets `licenseCoverageConfiguration` (its runtime graph) and `licenseCoveragePlatform` (its
// platform in the list) before applying this script.

abstract class CheckLicenseCoverage : DefaultTask() {
    @get:Input
    abstract val graph: Property<ResolvedComponentResult>

    @get:Input
    abstract val platform: Property<String>

    /** The list that ui generates, a single file. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val libraryLicenses: ConfigurableFileCollection

    @TaskAction
    fun check() {
        @Suppress("UNCHECKED_CAST")
        val libraries =
            (groovy.json.JsonSlurper().parse(libraryLicenses.singleFile) as Map<String, Any?>)["libraries"]
                as List<Map<String, Any?>>
        val platformsOf = libraries.associate { it["uniqueId"] as String to it["platforms"] as List<*> }

        val shipped = sortedSetOf<String>()
        // Gradle resolves a multiplatform module to the one of the platform (ui to ui-desktop), and the
        // list has the first: this goes back from the second to the first.
        val rootsOf = mutableMapOf<String, MutableSet<String>>()
        val seen = mutableSetOf<ResolvedComponentResult>()
        val pending = ArrayDeque(listOf(graph.get()))
        while (pending.isNotEmpty()) {
            val component = pending.removeFirst()
            if (!seen.add(component)) continue
            val module = (component.id as? ModuleComponentIdentifier)?.let { "${it.group}:${it.module}" }
            if (module != null && !isBom(component)) {
                shipped += module
                component.variants
                    .mapNotNull { it.externalVariant.orElse(null)?.owner as? ModuleComponentIdentifier }
                    .forEach { rootsOf.getOrPut("${it.group}:${it.module}") { mutableSetOf() } += module }
            }
            component.dependencies
                .filterIsInstance<ResolvedDependencyResult>()
                .forEach { pending += it.selected }
        }

        fun withRoots(module: String): Set<String> =
            setOf(module) + rootsOf[module].orEmpty().flatMap { withRoots(it) }

        val problems =
            shipped.mapNotNull { module ->
                val names = withRoots(module) + withRoots(module.replace(SYSTEM_SUFFIX, ""))
                val listedFor = names.mapNotNull { platformsOf[it] }.flatten().toSet()
                when {
                    platform.get() in listedFor -> null
                    listedFor.isEmpty() -> "$module is not listed"
                    else -> "$module is listed only for other platforms (${listedFor.joinToString(", ")})"
                }
            }
        if (problems.isNotEmpty()) {
            throw GradleException(
                "The app ships modules the credits do not list for ${platform.get()} (add them to ui/licenses/):\n" +
                    problems.joinToString("\n"),
            )
        }
    }

    /** A BOM only sets versions: it ships nothing. */
    private fun isBom(component: ResolvedComponentResult): Boolean =
        component.variants.isNotEmpty() &&
            component.variants.all { variant ->
                val category = variant.attributes.keySet().find { it.name == Category.CATEGORY_ATTRIBUTE.name }
                category?.let { variant.attributes.getAttribute(it).toString() } in
                    setOf(Category.REGULAR_PLATFORM, Category.ENFORCED_PLATFORM)
            }

    private companion object {
        // Compose Desktop and Skiko name some modules after the system that builds the app, and the graph
        // does not relate them to a common one. The list has them without the suffix. A system or an
        // architecture that is not here fails the check.
        val SYSTEM_SUFFIX = Regex("-(linux|macos|windows)-(x64|arm64)$")
    }
}

val licenseCoverageConfiguration: String by extra
val licenseCoveragePlatform: String by extra

// The list comes as an artifact of ui (libraryLicensesElements), which brings the task that writes it.
val libraryLicenses = configurations.dependencyScope("libraryLicenses")
val libraryLicensesFile =
    configurations.resolvable("libraryLicensesFile") {
        extendsFrom(libraryLicenses.get())
        attributes {
            attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.DOCUMENTATION))
            attribute(DocsType.DOCS_TYPE_ATTRIBUTE, objects.named("library-licenses"))
        }
    }
dependencies.add(libraryLicenses.name, dependencies.project(mapOf("path" to ":ui")))

val checkLicenseCoverage =
    tasks.register<CheckLicenseCoverage>("checkLicenseCoverage") {
        group = "verification"
        description = "Checks that the credits list every Maven module in $licenseCoverageConfiguration."
        graph.set(
            configurations.named(licenseCoverageConfiguration).flatMap { it.incoming.resolutionResult.rootComponent },
        )
        platform.set(licenseCoveragePlatform)
        libraryLicenses.from(libraryLicensesFile)
    }

tasks.named("check") {
    dependsOn(checkLicenseCoverage)
}
