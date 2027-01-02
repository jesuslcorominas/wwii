package com.jesuslcorominas.mesademando.services

/** The external services the app uses, chosen by each launcher. */
class AppServices(
    val crashReporter: CrashReporter,
    val analytics: Analytics,
    val remoteConfig: RemoteConfig,
) {
    companion object {
        // The local services keep no state, so every caller shares one instance.
        private val LOCAL = AppServices(NoOpCrashReporter, NoOpAnalytics, LocalRemoteConfig())

        /**
         * Services that need no network and send nothing: what the app uses without Firebase. Always the same
         * instance.
         */
        fun local(): AppServices = LOCAL
    }
}
