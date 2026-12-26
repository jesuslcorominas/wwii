plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(17)
}

// Release signing comes from the environment or from Gradle properties, never from the repository
// (docs/publicacion.md). Each value is read from the environment variable first and then from the
// Gradle property. With all four the release is signed; with none it stays unsigned, as before; with
// only some, packaging a release fails and names the ones missing.
val releaseSigningSources =
    mapOf(
        "ANDROID_KEYSTORE_PATH" to "android.signing.storeFile",
        "ANDROID_KEYSTORE_PASSWORD" to "android.signing.storePassword",
        "ANDROID_KEY_ALIAS" to "android.signing.keyAlias",
        "ANDROID_KEY_PASSWORD" to "android.signing.keyPassword",
    )
val releaseSigning: Map<String, String?> =
    releaseSigningSources.mapValues { (variable, property) ->
        providers
            .environmentVariable(variable)
            .orElse(providers.gradleProperty(property))
            .orNull
            ?.takeIf { it.isNotBlank() }
    }
val missingReleaseSigning = releaseSigning.filterValues { it == null }.keys.toList()
val hasReleaseSigning = missingReleaseSigning.isEmpty()

android {
    namespace = "com.jesuslcorominas.mesademando.wwii.android"
    compileSdk =
        libs.versions.android.compileSdk
            .get()
            .toInt()

    defaultConfig {
        applicationId = "com.jesuslcorominas.mesademando.wwii"
        minSdk =
            libs.versions.android.minSdk
                .get()
                .toInt()
        targetSdk =
            libs.versions.android.targetSdk
                .get()
                .toInt()
        versionCode = providers.gradleProperty("app.versionCode").get().toInt()
        versionName = providers.gradleProperty("app.versionName").get()
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseSigning.getValue("ANDROID_KEYSTORE_PATH")!!)
                storePassword = releaseSigning.getValue("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = releaseSigning.getValue("ANDROID_KEY_ALIAS")
                keyPassword = releaseSigning.getValue("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // The release build signed with the local debug key, to measure the board as shipped
        // (docs/rendimiento-tablero.md). Never published.
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    buildFeatures {
        compose = true
    }
}

// A partial signing setup must not produce an unsigned release by mistake. The check runs only when a
// release is packaged, so `check`, the tests and the debug builds are not affected.
if (missingReleaseSigning.size in 1 until releaseSigningSources.size) {
    val missing =
        missingReleaseSigning.map { variable ->
            "$variable (o la propiedad ${releaseSigningSources.getValue(variable)})"
        }
    val verifyReleaseSigning =
        tasks.register("verifyReleaseSigning") {
            doLast {
                throw GradleException(
                    "Firma de release incompleta. Faltan: ${missing.joinToString(", ")}. " +
                        "Define las cuatro o ninguna (docs/publicacion.md).",
                )
            }
        }
    tasks
        .matching { it.name == "packageRelease" || it.name == "signReleaseBundle" }
        .configureEach { dependsOn(verifyReleaseSigning) }
}

dependencies {
    implementation(projects.ui)
    implementation(libs.androidx.activity.compose)
}

// The credits must list every Maven module the release ships (gradle/license-coverage.gradle.kts).
extra["licenseCoverageConfiguration"] = "releaseRuntimeClasspath"
extra["licenseCoveragePlatform"] = "android"
apply(from = rootProject.file("gradle/license-coverage.gradle.kts"))
