package com.jesuslcorominas.mesademando.core.ruleset.json

import com.jesuslcorominas.mesademando.core.ruleset.RulesPreset
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * Reads and writes ruleset presets (the files of `data/rulesets/`) in the format described in
 * `docs/reglamento.md`. The engine does not read files: callers pass the text.
 *
 * Decoding checks the format and the values; whether the nations, cities and specials it names exist is
 * checked against the map, catalog and setup by `RulesContextValidator` when a game is set up.
 */
object RulesJson {
    /** Version written by [encode] and the only one [decode] accepts. */
    const val FORMAT_VERSION = 2

    @OptIn(ExperimentalSerializationApi::class)
    private val compact =
        Json {
            encodeDefaults = false
            explicitNulls = false
        }

    @OptIn(ExperimentalSerializationApi::class)
    private val pretty =
        Json(compact) {
            prettyPrint = true
            prettyPrintIndent = "  "
        }

    /** Throws [InvalidRulesetException] when [text] is not a ruleset of a supported version with valid values. */
    fun decode(text: String): RulesPreset {
        val document =
            try {
                val root = compact.parseToJsonElement(text)
                if (root !is JsonObject) throw malformed("root must be a JSON object")
                val version =
                    (root["formatVersion"] as? JsonPrimitive)?.intOrNull
                        ?: throw malformed("missing integer formatVersion")
                if (version != FORMAT_VERSION) {
                    throw InvalidRulesetException(
                        listOf(RulesetIssue.UnsupportedFormatVersion(version, FORMAT_VERSION)),
                    )
                }
                compact.decodeFromJsonElement(RulesetDocument.serializer(), root)
            } catch (e: SerializationException) {
                throw malformed(e.message ?: "invalid JSON")
            }
        return try {
            RulesPreset(document.id, document.name, document.rules.toRulesConfig(), document.order)
        } catch (e: IllegalArgumentException) {
            throw malformed(e.message ?: "invalid value")
        }
    }

    /** Writes [preset] in the current format. Decoding the result gives back an equal preset. */
    fun encode(
        preset: RulesPreset,
        prettyPrint: Boolean = false,
    ): String =
        (if (prettyPrint) pretty else compact).encodeToString(
            RulesetDocument.serializer(),
            RulesetDocument(FORMAT_VERSION, preset.id, preset.name, preset.config.toRulesDto(), preset.order),
        )

    private fun malformed(detail: String) = InvalidRulesetException(listOf(RulesetIssue.MalformedDocument(detail)))
}

/** A problem found while loading a ruleset file. */
sealed class RulesetIssue {
    abstract val message: String

    override fun toString(): String = message

    data class UnsupportedFormatVersion(
        val found: Int,
        val supported: Int,
    ) : RulesetIssue() {
        override val message get() = "Unsupported ruleset formatVersion $found (supported: $supported)"
    }

    data class MalformedDocument(
        val detail: String,
    ) : RulesetIssue() {
        override val message get() = "Malformed ruleset document: $detail"
    }
}

/** Thrown when a ruleset file cannot be loaded. Lists every [issues] found. */
class InvalidRulesetException(
    val issues: List<RulesetIssue>,
) : IllegalArgumentException(
        "Invalid ruleset (${issues.size} issue(s)):\n" + issues.joinToString("\n") { "- ${it.message}" },
    )
