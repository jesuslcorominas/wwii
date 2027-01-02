package com.jesuslcorominas.mesademando.ui.settings

import com.jesuslcorominas.mesademando.ui.settings.LibraryPlatform.ANDROID
import com.jesuslcorominas.mesademando.ui.settings.LibraryPlatform.DESKTOP
import com.jesuslcorominas.mesademando.ui.settings.LibraryPlatform.IOS
import com.jesuslcorominas.mesademando.ui.settings.LibraryPlatform.WEB
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The list of libraries the build generates for the credits (files/licenses/libraries.json). */
class LibraryLicensesTest {
    private val list =
        LibraryLicenses.parse(
            File(System.getProperty("wwii.libraryLicensesFile") ?: error("wwii.libraryLicensesFile is not set"))
                .readText(),
        )
    private val byId = list.libraries.associateBy { it.uniqueId }

    private fun library(id: String) = byId[id] ?: error("$id is not in the list")

    private fun assertLibrary(
        id: String,
        license: String,
        vararg platforms: LibraryPlatform,
    ) {
        val library = library(id)
        assertEquals(listOf(license), library.licenses, id)
        assertEquals(platforms.toList(), library.shippedPlatforms, id)
    }

    @Test
    fun runtimeLibrariesOfEveryTargetAreListedWithTheirPlatforms() {
        val everywhere = arrayOf(ANDROID, IOS, DESKTOP, WEB)
        assertLibrary("org.jetbrains.kotlin:kotlin-stdlib", "Apache-2.0", *everywhere)
        assertLibrary("org.jetbrains.kotlinx:kotlinx-coroutines-core", "Apache-2.0", *everywhere)
        assertLibrary("org.jetbrains.kotlinx:kotlinx-serialization-json", "Apache-2.0", *everywhere)
        assertLibrary("org.jetbrains.compose.foundation:foundation", "Apache-2.0", *everywhere)
        assertLibrary("org.jetbrains.compose.ui:ui", "Apache-2.0", *everywhere)
        assertLibrary("org.jetbrains.compose.material3:material3", "Apache-2.0", *everywhere)
        assertLibrary("org.jetbrains.skiko:skiko", "Apache-2.0", IOS, DESKTOP, WEB)
        assertLibrary("androidx.activity:activity", "Apache-2.0", ANDROID)
    }

    @Test
    fun testOnlyDependenciesAreLeftOut() {
        assertTrue(list.libraries.none { "hot-reload" in it.uniqueId }, "hot reload only runs in the tests")
    }

    @Test
    fun everyLibraryHasALicenseWithItsText() {
        assertEquals(emptyList(), list.problems())
        assertTrue(list.libraries.isNotEmpty())
    }

    @Test
    fun aLibraryWithoutLicenseOrALicenseWithoutTextIsReported() {
        val broken =
            LibraryLicenses.parse(
                """
                {"libraries": [
                  {"uniqueId": "a:none", "name": "A", "platforms": ["web"], "licenses": []},
                  {"uniqueId": "b:empty", "name": "B", "platforms": ["web"], "licenses": ["X"]},
                  {"uniqueId": "c:unknown", "name": "C", "platforms": ["web"], "licenses": ["Y"]}
                ], "licenses": {"X": {"name": "X", "content": " "}}}
                """.trimIndent(),
            )
        assertEquals(
            listOf("a:none has no license", "b:empty: license X has no text", "c:unknown: license Y has no text"),
            broken.problems(),
        )
    }

    @Test
    fun dependenciesThatOnlyTheLaunchersAddAreListed() {
        assertTrue(ANDROID in library("androidx.navigationevent:navigationevent").shippedPlatforms)
        assertTrue(ANDROID in library("androidx.navigationevent:navigationevent-compose").shippedPlatforms)
        assertLibrary("org.jetbrains.compose.desktop:desktop", "Apache-2.0", DESKTOP)
        assertLibrary("org.jetbrains.compose.material:material", "Apache-2.0", DESKTOP)
        assertLibrary("org.jetbrains.compose.ui:ui-tooling-preview", "Apache-2.0", DESKTOP)
        assertLibrary("org.jetbrains.skiko:skiko-awt-runtime", "Apache-2.0", DESKTOP)
    }

    @Test
    fun skiaAndWhatSkikoCompilesWithItAreListed() {
        val native = arrayOf(IOS, DESKTOP, WEB)
        assertLibrary("native:skia", "BSD-3-Clause-Skia", *native)
        assertTrue("Google" in list.licenses.getValue("BSD-3-Clause-Skia").content)
        assertTrue("Skiko" in library("native:skia").notice.orEmpty())
        assertLibrary("native:expat", "MIT-expat", *native)
        assertLibrary("native:freetype", "FTL", *native)
        assertLibrary("native:harfbuzz", "HarfBuzz", *native)
        assertLibrary("native:icu", "Unicode-3.0", *native)
        assertLibrary("native:libjpeg-turbo", "IJG-libjpeg-turbo", *native)
        assertLibrary("native:libpng", "libpng-2.0", *native)
        assertLibrary("native:libwebp", "BSD-3-Clause-libwebp", *native)
        assertLibrary("native:zlib", "Zlib", *native)
        assertLibrary("native:wuffs", "Apache-2.0", *native)
        assertLibrary("native:partition_alloc", "BSD-3-Clause-Chromium", *native)
        assertLibrary("native:piex", "Apache-2.0", IOS, DESKTOP)
        assertLibrary("native:dng_sdk", "DNG-SDK", IOS, DESKTOP)
        assertLibrary("native:perfetto", "Apache-2.0", DESKTOP)
    }

    @Test
    fun desktopJavaRuntimeIsListedWithItsSource() {
        assertLibrary("runtime:eclipse-temurin", "GPL-2.0-with-classpath-exception", DESKTOP)
        assertTrue(
            "CLASSPATH" in
                list.licenses
                    .getValue("GPL-2.0-with-classpath-exception")
                    .content
                    .uppercase(),
        )
        assertTrue("github.com/adoptium/jdk17u" in library("runtime:eclipse-temurin").notice.orEmpty())
    }

    @Test
    fun groupsPutTheMostUsedLicenseFirstAndListEachLibraryOncePerLicense() {
        val groups = list.groups()
        assertEquals("Apache-2.0", groups.first().id)
        assertEquals(list.licenses.keys, groups.map { it.id }.toSet())
        assertEquals(list.libraries.sumOf { it.licenses.size }, groups.sumOf { it.libraries.size })
    }
}
