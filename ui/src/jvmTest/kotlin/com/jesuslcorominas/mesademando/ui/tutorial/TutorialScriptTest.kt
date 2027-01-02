package com.jesuslcorominas.mesademando.ui.tutorial

import com.jesuslcorominas.mesademando.ui.rulebook.ChapterId
import kotlin.test.Test
import kotlin.test.assertEquals

class TutorialScriptTest {
    @Test
    fun theNineStepsGoInOrderWithTheirChapters() {
        assertEquals(
            listOf(
                ChapterId.SIDES,
                ChapterId.MAP,
                ChapterId.TURN,
                ChapterId.TURN,
                ChapterId.MOVEMENT,
                ChapterId.COMBAT,
                ChapterId.TURN,
                ChapterId.REINFORCEMENTS,
                ChapterId.VICTORY,
            ),
            TutorialScript.steps.map { it.chapter },
        )
    }

    @Test
    fun onlyDeployingMovingFightingAndReinforcingArePractical() {
        val practical =
            TutorialScript.steps
                .withIndex()
                .mapNotNull { (index, step) -> step.action?.let { index + 1 to it } }
                .toMap()

        assertEquals(
            mapOf(
                3 to TutorialAction.DEPLOY,
                5 to TutorialAction.MOVE,
                6 to TutorialAction.COMBAT,
                8 to TutorialAction.REINFORCE,
            ),
            practical,
        )
    }

    @Test
    fun everyStepHasItsOwnTexts() {
        val texts = TutorialScript.steps.flatMap { listOf(it.title, it.body) }

        assertEquals(texts.size, texts.distinct().size)
    }
}
