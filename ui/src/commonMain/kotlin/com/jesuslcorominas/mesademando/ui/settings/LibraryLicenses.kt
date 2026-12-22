package com.jesuslcorominas.mesademando.ui.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Resource the build writes with the libraries the app ships (generateLibraryLicenses in ui/build.gradle.kts). */
internal const val LIBRARY_LICENSES_PATH = "files/licenses/libraries.json"

/** Platforms a library ships on, as the build names them. */
internal enum class LibraryPlatform(
    val id: String,
) {
    ANDROID("android"),
    IOS("ios"),
    DESKTOP("desktop"),
    WEB("web"),
}

@Serializable
internal class LibraryLicenses(
    val libraries: List<Library>,
    val licenses: Map<String, License>,
) {
    @Serializable
    class Library(
        val uniqueId: String,
        val name: String,
        val version: String? = null,
        val platforms: List<String>,
        val licenses: List<String>,
        val notice: String? = null,
    ) {
        val shippedPlatforms: List<LibraryPlatform>
            get() = LibraryPlatform.entries.filter { it.id in platforms }
    }

    @Serializable
    class License(
        val name: String,
        val url: String? = null,
        val content: String,
    )

    /** A license with the libraries under it, as the credits list it. */
    class Group(
        val id: String,
        val license: License,
        val libraries: List<Library>,
    )

    /** One group per license, the most used first; the libraries of each by name. */
    fun groups(): List<Group> =
        licenses
            .map { (id, license) ->
                Group(id, license, libraries.filter { id in it.licenses }.sortedBy { it.name.lowercase() })
            }.filter { it.libraries.isNotEmpty() }
            .sortedWith(compareByDescending<Group> { it.libraries.size }.thenBy { it.license.name.lowercase() })

    /** What is wrong with the list: a library with no license, or a license with no text. Empty if nothing. */
    fun problems(): List<String> =
        libraries.flatMap { library ->
            if (library.licenses.isEmpty()) {
                listOf("${library.uniqueId} has no license")
            } else {
                library.licenses
                    .filter { licenses[it]?.content.isNullOrBlank() }
                    .map { "${library.uniqueId}: license $it has no text" }
            }
        }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): LibraryLicenses = json.decodeFromString(serializer(), text)
    }
}
