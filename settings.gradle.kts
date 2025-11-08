pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }

    plugins {
        id("com.android.application") version "8.2.1"
        id("com.google.gms.google-services") version "4.4.0"
        id("org.jetbrains.kotlin.android") version "1.9.10" // Add Kotlin Android plugin here
        id("org.jetbrains.kotlin.jvm") version "1.9.10" // Optional if needed
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Newattendence"
include(":app")
