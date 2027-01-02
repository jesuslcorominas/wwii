package com.jesuslcorominas.mesademando.services

/** Sends usage events to an analytics service, or nowhere. Never throws. */
interface Analytics {
    /** Logs the event [name] with its [params]. */
    fun logEvent(
        name: String,
        params: Map<String, String> = emptyMap(),
    )
}

/** Drops every event: the analytics of the app without an analytics service. */
object NoOpAnalytics : Analytics {
    override fun logEvent(
        name: String,
        params: Map<String, String>,
    ) = Unit
}
