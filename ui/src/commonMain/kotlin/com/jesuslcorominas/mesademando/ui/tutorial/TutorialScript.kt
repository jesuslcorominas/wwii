package com.jesuslcorominas.mesademando.ui.tutorial

import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.tut_ai_body
import com.jesuslcorominas.mesademando.ui.resources.tut_ai_title
import com.jesuslcorominas.mesademando.ui.resources.tut_combat_body
import com.jesuslcorominas.mesademando.ui.resources.tut_combat_title
import com.jesuslcorominas.mesademando.ui.resources.tut_deploy_body
import com.jesuslcorominas.mesademando.ui.resources.tut_deploy_title
import com.jesuslcorominas.mesademando.ui.resources.tut_goal_body
import com.jesuslcorominas.mesademando.ui.resources.tut_goal_title
import com.jesuslcorominas.mesademando.ui.resources.tut_map_body
import com.jesuslcorominas.mesademando.ui.resources.tut_map_title
import com.jesuslcorominas.mesademando.ui.resources.tut_move_body
import com.jesuslcorominas.mesademando.ui.resources.tut_move_title
import com.jesuslcorominas.mesademando.ui.resources.tut_reinforce_body
import com.jesuslcorominas.mesademando.ui.resources.tut_reinforce_title
import com.jesuslcorominas.mesademando.ui.resources.tut_turn_body
import com.jesuslcorominas.mesademando.ui.resources.tut_turn_title
import com.jesuslcorominas.mesademando.ui.resources.tut_victory_body
import com.jesuslcorominas.mesademando.ui.resources.tut_victory_title
import com.jesuslcorominas.mesademando.ui.rulebook.ChapterId
import org.jetbrains.compose.resources.StringResource

/** What the person has to do for a practical step to be completed. */
enum class TutorialAction {
    DEPLOY,
    MOVE,
    COMBAT,
    REINFORCE,
}

/**
 * A step of the guide: the rulebook [chapter] that explains it and its texts. It is practical when it has an
 * [action], and explanatory otherwise.
 *
 * Every [body] is formatted with the same arguments, in this order: the name of the scenario, the name of the
 * side the person plays and the number of objective cities.
 */
data class TutorialStep(
    val chapter: ChapterId,
    val title: StringResource,
    val body: StringResource,
    val action: TutorialAction? = null,
)

/** The steps of the guide, the same for any scenario. The last one is explanatory. */
object TutorialScript {
    val steps: List<TutorialStep> =
        listOf(
            TutorialStep(
                ChapterId.SIDES,
                Res.string.tut_goal_title,
                Res.string.tut_goal_body,
            ),
            TutorialStep(
                ChapterId.MAP,
                Res.string.tut_map_title,
                Res.string.tut_map_body,
            ),
            TutorialStep(
                ChapterId.TURN,
                Res.string.tut_deploy_title,
                Res.string.tut_deploy_body,
                TutorialAction.DEPLOY,
            ),
            TutorialStep(
                ChapterId.TURN,
                Res.string.tut_turn_title,
                Res.string.tut_turn_body,
            ),
            TutorialStep(
                ChapterId.MOVEMENT,
                Res.string.tut_move_title,
                Res.string.tut_move_body,
                TutorialAction.MOVE,
            ),
            TutorialStep(
                ChapterId.COMBAT,
                Res.string.tut_combat_title,
                Res.string.tut_combat_body,
                TutorialAction.COMBAT,
            ),
            TutorialStep(
                ChapterId.TURN,
                Res.string.tut_ai_title,
                Res.string.tut_ai_body,
            ),
            TutorialStep(
                ChapterId.REINFORCEMENTS,
                Res.string.tut_reinforce_title,
                Res.string.tut_reinforce_body,
                TutorialAction.REINFORCE,
            ),
            TutorialStep(
                ChapterId.VICTORY,
                Res.string.tut_victory_title,
                Res.string.tut_victory_body,
            ),
        )
}
