rootProject.name = "mesademando-wwii"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

include(":core")
include(":online")
include(":services")
include(":ui")
include(":androidApp")
include(":desktopApp")
include(":webApp")
include(":mapeditor")
