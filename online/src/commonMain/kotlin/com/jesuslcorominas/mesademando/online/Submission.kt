package com.jesuslcorominas.mesademando.online

import com.jesuslcorominas.mesademando.core.game.PlayerId

enum class SubmissionKind { PLAY, LOST_TURN }

sealed interface Next {
    data object Same : Next

    data class Turn(
        val player: PlayerId,
    ) : Next

    data object Over : Next
}

/** Mirrors `submissions/{n}`. [actions] is the raw text: whoever judges it decodes it. */
data class Submission(
    val number: Int,
    val author: PlayerId,
    val kind: SubmissionKind,
    val actions: String,
    val next: Next,
    val key: String,
    /** Epoch milliseconds written by the rules; null in one still to be sent. */
    val at: Long? = null,
)
