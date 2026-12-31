package com.jesuslcorominas.mesademando.ui.settings

import kotlin.math.roundToInt

/** How much the interface animates. [NONE] removes the animations that are not needed to follow the game. */
enum class AnimationLevel {
    FULL,
    FAST,
    NONE,
}

/**
 * How long each action of a side not played here stays on screen, apart from how it animates ([AnimationLevel]).
 * [NORMAL] keeps the pace of the animations; [SLOW] keeps each action that marks the map longer, also with no
 * animations; [STEP] holds each one until «next». It only decides when an action is shown, never which.
 */
enum class OtherTurnPace {
    NORMAL,
    SLOW,
    STEP,
}

/** Language of the interface; [SYSTEM] follows the device when it is one of [SUPPORTED_LANGUAGES]. */
enum class AppLanguage(
    /** ISO 639-1 code, or null for [SYSTEM]. */
    val code: String?,
) {
    SYSTEM(null),
    SPANISH("es"),
    ENGLISH("en"),
}

/** Languages the interface is translated to; the first one is the fallback. */
val SUPPORTED_LANGUAGES: List<String> = AppLanguage.entries.mapNotNull { it.code }

/**
 * The language the interface shows: the chosen one or, for [AppLanguage.SYSTEM], the device's
 * [systemTag] (`es`, `en-GB`, `es_ES`…) when it is supported, and the fallback otherwise.
 */
fun AppLanguage.effectiveCode(systemTag: String): String =
    code ?: systemTag
        .substringBefore('-')
        .substringBefore('_')
        .lowercase()
        .takeIf { it in SUPPORTED_LANGUAGES }
        ?: SUPPORTED_LANGUAGES.first()

/**
 * Settings of the app, kept between sessions on each device. Sound settings are kept now and take effect
 * when the game has audio. Values out of range are brought back to it on creation.
 */
data class AppSettings(
    val soundEffects: Boolean = true,
    /** Effects volume, in percent. */
    val volume: Int = DEFAULT_VOLUME,
    val music: Boolean = false,
    val vibration: Boolean = true,
    val animations: AnimationLevel = AnimationLevel.FULL,
    /** How the turn of the sides not played here goes by on screen. */
    val otherTurnPace: OtherTurnPace = OtherTurnPace.NORMAL,
    val language: AppLanguage = AppLanguage.SYSTEM,
    /** Size of all the text of the app, in percent of the system size. */
    val textScalePercent: Int = DEFAULT_TEXT_SCALE,
    /** Adds a hatch to each side's tint on the map, so sides do not depend on color alone. */
    val sideHatching: Boolean = false,
    /**
     * Asks before closing a phase with counters that have not moved and still can. The dialog itself can turn
     * it off («do not ask again»); Settings turns it back on.
     */
    val confirmPhaseWithPending: Boolean = true,
    /**
     * Asks before closing a phase with reinforcements not placed, which are lost. Apart from
     * [confirmPhaseWithPending], so turning one warning off does not silence the other.
     */
    val confirmPhaseWithUnplaced: Boolean = true,
    /** Furthest step of the tutorial reached, counted from 1; 0 if it was never started. */
    val tutorialFurthestStep: Int = 0,
    /** Whether the guide of the tutorial has been followed to its end. */
    val tutorialCompleted: Boolean = false,
) {
    init {
        require(volume in VOLUME_RANGE) { "Volume $volume out of $VOLUME_RANGE" }
        require(textScalePercent in TEXT_SCALE_RANGE) { "Text scale $textScalePercent out of $TEXT_SCALE_RANGE" }
    }

    /** Multiplier for the system font scale. */
    val textScale: Float get() = textScalePercent / 100f

    companion object {
        const val DEFAULT_VOLUME = 70
        const val DEFAULT_TEXT_SCALE = 100
        const val TEXT_SCALE_STEP = 5
        val VOLUME_RANGE = 0..100
        val TEXT_SCALE_RANGE = 85..130

        /** [percent] brought into [TEXT_SCALE_RANGE] and rounded to a [TEXT_SCALE_STEP]. */
        fun textScaleOf(percent: Float): Int =
            ((percent / TEXT_SCALE_STEP).roundToInt() * TEXT_SCALE_STEP)
                .coerceIn(TEXT_SCALE_RANGE)

        /** [percent] brought into [VOLUME_RANGE]. */
        fun volumeOf(percent: Float): Int = percent.roundToInt().coerceIn(VOLUME_RANGE)
    }
}
