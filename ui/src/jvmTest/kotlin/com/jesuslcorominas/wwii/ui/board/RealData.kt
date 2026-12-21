package com.jesuslcorominas.wwii.ui.board

import kotlinx.coroutines.runBlocking
import java.io.File

/** The real data, tokens and relief manifest of the repo, read as the app reads its resources. */
object RealData {
    private fun dir(property: String): File =
        File(requireNotNull(System.getProperty(property)) { "$property is not set" })

    private val dataDir by lazy { dir("wwii.dataDir") }
    private val tokensFile by lazy { dir("wwii.tokensFile") }
    private val resourcesDir by lazy { dir("wwii.uiResourcesDir") }

    /** The text of a resource path, as `Res.readBytes` would give it in the app. */
    fun read(path: String): String =
        when {
            path.startsWith(DATA) -> File(dataDir, path.removePrefix(DATA)).readText()
            path == BoardResources.TOKENS -> tokensFile.readText()
            else -> File(resourcesDir, path).readText()
        }

    val board: BoardData by lazy { runBlocking { BoardData.load(SampleCampaign.ids) { read(it) } } }

    /** The test scenario of the data: a short game on part of the map. */
    val scenarioBoard: BoardData by lazy {
        runBlocking { BoardData.load(SampleCampaign.ids.copy(setup = TEST_SCENARIO)) { read(it) } }
    }

    val manifest: ReliefManifest get() = board.manifest

    val tokens: DesignTokens by lazy { DesignTokens.parse(read(BoardResources.TOKENS)) }

    private const val DATA = "files/data/"

    const val TEST_SCENARIO = "prueba-frente-oeste"
}
