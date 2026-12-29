pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("com.android.application") version "9.1.0" apply false
    id("com.android.library") version "9.1.0" apply false
    // AGP 9 compiles Kotlin itself (built-in Kotlin); this only pins the KGP version it uses.
    id("org.jetbrains.kotlin.android") version "2.4.0" apply false
    id("com.google.gms.google-services") version "4.5.0" apply false
    id("com.google.firebase.crashlytics") version "3.0.8" apply false
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // AdMob mediation partner SDKs that are not on Google Maven / Central (kit/ads lists the adapters).
        maven("https://artifact.bytedance.com/repository/pangle") { content { includeGroupByRegex("com\\.pangle.*") } }
        maven("https://dl-maven-android.mintegral.com/repository/mbridge_android_sdk_oversea/") { content { includeGroupByRegex("com\\.mbridge.*") } }
    }
}

rootProject.name = "android-starter"

// The ad and analytics kits every app here shares.
include(":kit-analytics", ":kit-ads")
project(":kit-analytics").projectDir = file("kit/analytics")
project(":kit-ads").projectDir = file("kit/ads")

// The boilerplate. tools/new_app.py copies it to <brand>/ and adds an include line below.
include(":starter")
