pluginManagement {
    repositories {
        google()
        mavenCentral()
    }
    plugins {
        id("com.android.application") version "9.5.3"
        id("com.chaquo.python") version "17.2.0"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Mintegral's Android SDK, for its AdMob mediation adapter (Phase 3, android/MEDIATION.md).
        // maven {
        //     url = uri("https://dl-maven-android.mintegral.com/repository/mbridge_android_sdk_oversea")
        // }
    }
}

rootProject.name = "gpx-link-android"
include(":app")
