package com.jesuslcorominas.wwii.core.ruleset

import com.jesuslcorominas.wwii.core.ruleset.json.RulesJson
import java.io.File

/** The real presets of the Europe 1939 campaign, read from `data/rulesets/`. */
object Europe1939Rulesets {
    private val dataDir: File by lazy {
        File(requireNotNull(System.getProperty("wwii.dataDir")) { "wwii.dataDir is not set" })
    }

    val classic: RulesPreset by lazy { load("classic") }
    val advanced: RulesPreset by lazy { load("advanced") }
    val all: List<RulesPreset> get() = listOf(classic, advanced)

    fun text(id: String): String = File(dataDir, "rulesets/$id.json").readText()

    private fun load(id: String): RulesPreset = RulesJson.decode(text(id))
}
