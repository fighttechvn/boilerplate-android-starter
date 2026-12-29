import java.util.Properties

plugins {
    id("com.android.application")
}

// Starter: the boilerplate every new app is copied from (tools/new_app.py). Onboarding, a home with demo items,
// a dashboard, the Pro paywall over Play Billing, settings, ads and analytics are wired and working; a new app
// replaces the demo content (core/Demo.kt, ui/HomeScreen.kt) and the look (ui/Skin.kt).
//
// The three values a new app changes first:
val appId = "vn.fighttech.starter"   // package on Play; also the Kotlin namespace
val brand = "starter"                // analytics brand, ads-ids.properties prefix, signing file prefix
val appVersion = "1.0.0"

// Firebase turns on once google-services.json next to this file lists the package.
val firebaseJson = file("google-services.json")
if (firebaseJson.exists() && firebaseJson.readText().contains("\"$appId\"")) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

// Release signing: .app_dist/<brand>-keystore.properties, or <BRAND>_KEYSTORE_PATH / _KEYSTORE_PASSWORD /
// _KEY_ALIAS / _KEY_PASSWORD in CI. Without either, release builds are signed with the debug key.
val keyProps = Properties().apply {
    val f = rootProject.file(".app_dist/$brand-keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun key(name: String, env: String): String? =
    keyProps.getProperty(name)?.takeIf { it.isNotBlank() } ?: System.getenv("${brand.uppercase()}_$env")?.takeIf { it.isNotBlank() }

android {
    namespace = appId
    compileSdk = 36

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = appId
        minSdk = 26
        targetSdk = 36
        versionCode = (findProperty("versionCode") as String?)?.toIntOrNull() ?: 1
        versionName = (findProperty("versionName") as String?) ?: appVersion
        // Store-screenshot builds only: -PdemoPro=true
        buildConfigField("boolean", "DEMO_PRO", (findProperty("demoPro") == "true").toString())
        buildConfigField("String", "BRAND", "\"$brand\"")
        // Play Console > Monetize > Monetization setup > Licensing. Empty keeps Pro locked rather than unverified.
        buildConfigField("String", "PLAY_LICENSE_KEY", "\"${(findProperty("licenseKey_$brand") as String?) ?: ""}\"")
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        generateLocaleConfig = false
    }

    signingConfigs {
        val store = key("storeFile", "KEYSTORE_PATH")
        if (store != null) {
            create("release") {
                storeFile = file(store).takeIf { it.exists() } ?: rootProject.file(".app_dist/" + File(store).name)
                storePassword = key("storePassword", "KEYSTORE_PASSWORD")
                keyAlias = key("keyAlias", "KEY_ALIAS")
                keyPassword = key("keyPassword", "KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug { buildConfigField("boolean", "TEST_ADS", "true") }
        release {
            buildConfigField("boolean", "TEST_ADS", "false")
            signingConfig = if (findProperty("unsigned") == "true") null
                else signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Release code (R8, shrunk resources) with Google's test ad units: the only release-like build for a QA phone.
        create("qa") {
            initWith(getByName("release"))
            buildConfigField("boolean", "TEST_ADS", "true")
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions { unitTests.isReturnDefaultValues = true }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    // AdMob mediates with Unity bidding only. Add an adapter back only together with its AdMob group, the privacy
    // page and the Data safety answers.
    implementation(project(":kit-ads")) {
        for (m in listOf("facebook", "applovin", "pangle", "mintegral")) exclude(group = "com.google.ads.mediation", module = m)
    }
    implementation(project(":kit-analytics"))
    implementation("androidx.core:core-ktx:1.18.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.android.billingclient:billing:9.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
}
