package com.jesuslcorominas.mesademando.ui.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Small persistent store of strings, one per platform: `SharedPreferences` (Android), `NSUserDefaults`
 * (iOS), `java.util.prefs` (desktop) and `localStorage` (web).
 */
interface KeyValueStore {
    fun getString(key: String): String?

    fun putString(
        key: String,
        value: String,
    )
}

/** A [KeyValueStore] in memory, for tests and for platforms without storage. */
class InMemoryKeyValueStore : KeyValueStore {
    private val values = mutableMapOf<String, String>()

    override fun getString(key: String): String? = values[key]

    override fun putString(
        key: String,
        value: String,
    ) {
        values[key] = value
    }
}

/**
 * Reads and writes [AppSettings] in a [KeyValueStore], one key per setting. A missing, unreadable or
 * out of range value gives the default one, so a damaged store never stops the app.
 */
class SettingsRepository(
    private val store: KeyValueStore,
) {
    private val state = MutableStateFlow(load())

    val settings: StateFlow<AppSettings> = state.asStateFlow()

    fun update(change: (AppSettings) -> AppSettings) {
        val next = change(state.value)
        save(next)
        state.value = next
    }

    private fun load(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            soundEffects = bool(SOUND_EFFECTS) ?: defaults.soundEffects,
            volume = int(VOLUME)?.takeIf { it in AppSettings.VOLUME_RANGE } ?: defaults.volume,
            music = bool(MUSIC) ?: defaults.music,
            vibration = bool(VIBRATION) ?: defaults.vibration,
            animations = enum<AnimationLevel>(ANIMATIONS) ?: defaults.animations,
            otherTurnPace = enum<OtherTurnPace>(OTHER_TURN_PACE) ?: defaults.otherTurnPace,
            language = enum<AppLanguage>(LANGUAGE) ?: defaults.language,
            textScalePercent =
                int(TEXT_SCALE)?.takeIf { it in AppSettings.TEXT_SCALE_RANGE } ?: defaults.textScalePercent,
            sideHatching = bool(SIDE_HATCHING) ?: defaults.sideHatching,
            confirmPhaseWithPending = bool(CONFIRM_PHASE) ?: defaults.confirmPhaseWithPending,
            confirmPhaseWithUnplaced = bool(CONFIRM_UNPLACED) ?: defaults.confirmPhaseWithUnplaced,
            tutorialFurthestStep = int(TUTORIAL_STEP)?.takeIf { it >= 0 } ?: defaults.tutorialFurthestStep,
            tutorialCompleted = bool(TUTORIAL_COMPLETED) ?: defaults.tutorialCompleted,
        )
    }

    private fun save(settings: AppSettings) {
        store.putString(SOUND_EFFECTS, settings.soundEffects.toString())
        store.putString(VOLUME, settings.volume.toString())
        store.putString(MUSIC, settings.music.toString())
        store.putString(VIBRATION, settings.vibration.toString())
        store.putString(ANIMATIONS, settings.animations.name)
        store.putString(OTHER_TURN_PACE, settings.otherTurnPace.name)
        store.putString(LANGUAGE, settings.language.name)
        store.putString(TEXT_SCALE, settings.textScalePercent.toString())
        store.putString(SIDE_HATCHING, settings.sideHatching.toString())
        store.putString(CONFIRM_PHASE, settings.confirmPhaseWithPending.toString())
        store.putString(CONFIRM_UNPLACED, settings.confirmPhaseWithUnplaced.toString())
        store.putString(TUTORIAL_STEP, settings.tutorialFurthestStep.toString())
        store.putString(TUTORIAL_COMPLETED, settings.tutorialCompleted.toString())
    }

    private fun bool(key: String): Boolean? = store.getString(key)?.toBooleanStrictOrNull()

    private fun int(key: String): Int? = store.getString(key)?.toIntOrNull()

    private inline fun <reified E : Enum<E>> enum(key: String): E? =
        store.getString(key)?.let { name -> enumValues<E>().firstOrNull { it.name == name } }

    private companion object {
        const val PREFIX = "settings."
        const val SOUND_EFFECTS = PREFIX + "soundEffects"
        const val VOLUME = PREFIX + "volume"
        const val MUSIC = PREFIX + "music"
        const val VIBRATION = PREFIX + "vibration"
        const val ANIMATIONS = PREFIX + "animations"
        const val OTHER_TURN_PACE = PREFIX + "otherTurnPace"
        const val LANGUAGE = PREFIX + "language"
        const val TEXT_SCALE = PREFIX + "textScale"
        const val SIDE_HATCHING = PREFIX + "sideHatching"
        const val CONFIRM_PHASE = PREFIX + "confirmPhaseWithPending"
        const val CONFIRM_UNPLACED = PREFIX + "confirmPhaseWithUnplaced"
        const val TUTORIAL_STEP = PREFIX + "tutorialFurthestStep"
        const val TUTORIAL_COMPLETED = PREFIX + "tutorialCompleted"
    }
}
