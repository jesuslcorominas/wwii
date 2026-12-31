package com.jesuslcorominas.mesademando.ui.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SettingsRepositoryTest {
    @Test
    fun emptyStoreGivesDefaults() {
        assertEquals(AppSettings(), SettingsRepository(InMemoryKeyValueStore()).settings.value)
    }

    @Test
    fun savedSettingsAreReadBackByANewRepository() {
        val store = InMemoryKeyValueStore()
        val changed =
            AppSettings(
                soundEffects = false,
                volume = 35,
                music = true,
                vibration = false,
                animations = AnimationLevel.NONE,
                otherTurnPace = OtherTurnPace.STEP,
                language = AppLanguage.ENGLISH,
                textScalePercent = 120,
                sideHatching = true,
                confirmPhaseWithPending = false,
                confirmPhaseWithUnplaced = false,
                tutorialFurthestStep = 4,
                tutorialCompleted = true,
            )
        SettingsRepository(store).update { changed }
        assertEquals(changed, SettingsRepository(store).settings.value)
    }

    @Test
    fun unreadableOrOutOfRangeValuesFallBackToDefaults() {
        val store = InMemoryKeyValueStore()
        store.putString("settings.soundEffects", "maybe")
        store.putString("settings.volume", "250")
        store.putString("settings.animations", "SLOW")
        store.putString("settings.language", "")
        store.putString("settings.textScale", "40")
        store.putString("settings.sideHatching", "true")
        store.putString("settings.confirmPhaseWithPending", "never")
        store.putString("settings.confirmPhaseWithUnplaced", "")
        assertEquals(AppSettings(sideHatching = true), SettingsRepository(store).settings.value)
    }

    @Test
    fun theOtherTurnPaceIsKeptAndAMissingOrUnknownOneIsNormal() {
        val store = InMemoryKeyValueStore()
        // Settings saved before the pace existed: everything else reads the same.
        store.putString("settings.animations", "FAST")
        store.putString("settings.sideHatching", "true")
        assertEquals(
            AppSettings(animations = AnimationLevel.FAST, sideHatching = true),
            SettingsRepository(store).settings.value,
        )
        store.putString("settings.otherTurnPace", "FASTEST")
        assertEquals(OtherTurnPace.NORMAL, SettingsRepository(store).settings.value.otherTurnPace)
        for (pace in OtherTurnPace.entries) {
            SettingsRepository(store).update { it.copy(otherTurnPace = pace) }
            assertEquals(pace, SettingsRepository(store).settings.value.otherTurnPace)
            assertEquals(AnimationLevel.FAST, SettingsRepository(store).settings.value.animations)
        }
    }

    @Test
    fun missingUnreadableOrNegativeTutorialProgressFallsBackToNotStarted() {
        val store = InMemoryKeyValueStore()
        assertEquals(0, SettingsRepository(store).settings.value.tutorialFurthestStep)
        assertEquals(false, SettingsRepository(store).settings.value.tutorialCompleted)
        store.putString("settings.tutorialFurthestStep", "-3")
        store.putString("settings.tutorialCompleted", "yes")
        assertEquals(AppSettings(), SettingsRepository(store).settings.value)
        store.putString("settings.tutorialFurthestStep", "two")
        assertEquals(AppSettings(), SettingsRepository(store).settings.value)
    }

    @Test
    fun updatePublishesTheNewSettings() {
        val repository = SettingsRepository(InMemoryKeyValueStore())
        repository.update { it.copy(music = true) }
        assertEquals(true, repository.settings.value.music)
    }

    @Test
    fun rangesAreEnforced() {
        assertFailsWith<IllegalArgumentException> { AppSettings(volume = 101) }
        assertFailsWith<IllegalArgumentException> { AppSettings(textScalePercent = 84) }
        assertEquals(85, AppSettings.textScaleOf(70f))
        assertEquals(130, AppSettings.textScaleOf(140f))
        assertEquals(115, AppSettings.textScaleOf(113.4f))
        assertEquals(0, AppSettings.volumeOf(-3f))
        assertEquals(1.15f, AppSettings(textScalePercent = 115).textScale)
    }

    @Test
    fun effectiveLanguageFollowsTheSystemWhenSupported() {
        assertEquals("es", AppLanguage.SYSTEM.effectiveCode("es-ES"))
        assertEquals("en", AppLanguage.SYSTEM.effectiveCode("en_GB"))
        assertEquals("en", AppLanguage.SYSTEM.effectiveCode("EN"))
        assertEquals("es", AppLanguage.SYSTEM.effectiveCode("fr-FR"))
        assertEquals("es", AppLanguage.SYSTEM.effectiveCode(""))
        assertEquals("en", AppLanguage.ENGLISH.effectiveCode("es-ES"))
        assertEquals("es", AppLanguage.SPANISH.effectiveCode("en-US"))
    }
}
