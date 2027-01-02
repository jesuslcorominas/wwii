package com.jesuslcorominas.mesademando.services

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

class AppServicesTest {
    @Test
    fun localUsesTheImplementationsWithoutNetwork() {
        val services = AppServices.local()

        assertSame(NoOpCrashReporter, services.crashReporter)
        assertSame(NoOpAnalytics, services.analytics)
        assertIs<LocalRemoteConfig>(services.remoteConfig)
        assertEquals(9L, services.remoteConfig[LongKey("any", 9)])
    }

    @Test
    fun localIsOneSharedInstance() {
        assertSame(AppServices.local(), AppServices.local())
    }

    @Test
    fun theNoOpServicesAcceptEveryCall() {
        val services = AppServices.local()

        services.crashReporter.recordException(IllegalStateException("ignored"))
        services.crashReporter.log("line")
        services.crashReporter.setKey("key", "value")
        services.analytics.logEvent("event")
        services.analytics.logEvent("event", mapOf("param" to "value"))
    }
}
