package com.jesuslcorominas.mesademando.ui.saves

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.jesuslcorominas.mesademando.ui.components.sideNames
import com.jesuslcorominas.mesademando.ui.resources.Res
import com.jesuslcorominas.mesademando.ui.resources.save_deployment
import com.jesuslcorominas.mesademando.ui.resources.save_hotseat
import com.jesuslcorominas.mesademando.ui.resources.save_problem_damaged
import com.jesuslcorominas.mesademando.ui.resources.save_problem_full
import com.jesuslcorominas.mesademando.ui.resources.save_problem_invalid
import com.jesuslcorominas.mesademando.ui.resources.save_problem_missing
import com.jesuslcorominas.mesademando.ui.resources.save_problem_replay
import com.jesuslcorominas.mesademando.ui.resources.save_problem_storage
import com.jesuslcorominas.mesademando.ui.resources.save_problem_unknown_setup
import com.jesuslcorominas.mesademando.ui.resources.save_problem_version
import com.jesuslcorominas.mesademando.ui.resources.save_rules
import com.jesuslcorominas.mesademando.ui.resources.save_turn_of
import com.jesuslcorominas.mesademando.ui.resources.save_vs_ai
import com.jesuslcorominas.mesademando.ui.resources.save_you_play
import com.jesuslcorominas.mesademando.ui.resources.saved_days_ago
import com.jesuslcorominas.mesademando.ui.resources.saved_hours_ago
import com.jesuslcorominas.mesademando.ui.resources.saved_just_now
import com.jesuslcorominas.mesademando.ui.resources.saved_minutes_ago
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** How long ago a game was saved, in the unit the interface shows. */
sealed interface SavedAgo {
    data object JustNow : SavedAgo

    data class Minutes(
        val count: Int,
    ) : SavedAgo

    data class Hours(
        val count: Int,
    ) : SavedAgo

    data class Days(
        val count: Int,
    ) : SavedAgo

    companion object {
        private const val MINUTE = 60_000L
        private const val HOUR = 60 * MINUTE
        private const val DAY = 24 * HOUR

        /** From [at] to [now], in milliseconds since the epoch; a date in the future counts as now. */
        fun of(
            now: Long,
            at: Long,
        ): SavedAgo {
            val elapsed = (now - at).coerceAtLeast(0)
            return when {
                elapsed < MINUTE -> JustNow
                elapsed < HOUR -> Minutes((elapsed / MINUTE).toInt())
                elapsed < DAY -> Hours((elapsed / HOUR).toInt())
                else -> Days((elapsed / DAY).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }
        }
    }
}

/** The time now, in milliseconds since the epoch, updated every [periodMillis] while shown. */
@Composable
internal fun rememberNow(periodMillis: Long = 30_000L): Long {
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(periodMillis) {
        while (true) {
            delay(periodMillis)
            now = Clock.System.now().toEpochMilliseconds()
        }
    }
    return now
}

/** «Guardada hace 2 h». */
@Composable
internal fun savedAgoText(ago: SavedAgo): String =
    when (ago) {
        SavedAgo.JustNow -> stringResource(Res.string.saved_just_now)
        is SavedAgo.Minutes -> pluralStringResource(Res.plurals.saved_minutes_ago, ago.count, ago.count)
        is SavedAgo.Hours -> pluralStringResource(Res.plurals.saved_hours_ago, ago.count, ago.count)
        is SavedAgo.Days -> pluralStringResource(Res.plurals.saved_days_ago, ago.count, ago.count)
    }

/** «Turno 3 de 18 · Reglamento Clásico · contra la IA». */
@Composable
internal fun summaryFacts(summary: SaveSummary): String {
    val turn =
        if (summary.turn == 0) {
            stringResource(Res.string.save_deployment)
        } else {
            stringResource(Res.string.save_turn_of, summary.turn, summary.turns)
        }
    val parts =
        listOfNotNull(
            turn,
            stringResource(Res.string.save_rules, summary.rulesName),
            if (summary.aiSides.isNotEmpty()) stringResource(Res.string.save_vs_ai) else null,
        )
    return parts.joinToString(" · ")
}

/** «Juegas con el Eje», or «Hotseat · 2 jugadores» when several people play at the device. */
@Composable
internal fun summaryYourSides(summary: SaveSummary): String =
    if (summary.players > 1) {
        stringResource(Res.string.save_hotseat, summary.players)
    } else {
        stringResource(Res.string.save_you_play, sideNames(summary.yourSides))
    }

/** Why a saved game cannot be loaded, for players: the technical detail stays in [SaveProblem]. */
@Composable
internal fun problemText(problem: SaveProblem): String =
    when (problem) {
        SaveProblem.StorageFailed -> stringResource(Res.string.save_problem_storage)
        SaveProblem.StorageFull -> stringResource(Res.string.save_problem_full)
        SaveProblem.Missing -> stringResource(Res.string.save_problem_missing)
        SaveProblem.UnreadableHeader, SaveProblem.MalformedGame -> stringResource(Res.string.save_problem_damaged)
        is SaveProblem.UnsupportedVersion -> stringResource(Res.string.save_problem_version)
        is SaveProblem.UnknownSetup -> stringResource(Res.string.save_problem_unknown_setup)
        SaveProblem.InvalidContext -> stringResource(Res.string.save_problem_invalid)
        is SaveProblem.ReplayRejected -> stringResource(Res.string.save_problem_replay)
    }
