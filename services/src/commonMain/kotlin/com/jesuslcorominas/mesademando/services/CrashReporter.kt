package com.jesuslcorominas.mesademando.services

/** Reports errors of the app to a crash service, or nowhere. Never throws. */
interface CrashReporter {
    /** Records an error the app recovered from. */
    fun recordException(error: Throwable)

    /** Adds a line to the trail sent with the next report. */
    fun log(message: String)

    /** Sets a key sent with every later report. */
    fun setKey(
        key: String,
        value: String,
    )
}

/** Drops everything: the reporter of the app without a crash service. */
object NoOpCrashReporter : CrashReporter {
    override fun recordException(error: Throwable) = Unit

    override fun log(message: String) = Unit

    override fun setKey(
        key: String,
        value: String,
    ) = Unit
}
