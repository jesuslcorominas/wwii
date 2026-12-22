package com.jesuslcorominas.wwii.services

/** The external services the app uses, chosen by each launcher. */
class AppServices(
    val crashReporter: CrashReporter,
    val analytics: Analytics,
    val remoteConfig: RemoteConfig,
) {
    companion object {
        /** Services that need no network and send nothing: what the app uses without Firebase. */
        fun local(): AppServices = AppServices(NoOpCrashReporter, NoOpAnalytics, LocalRemoteConfig())
    }
}
