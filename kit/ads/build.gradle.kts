plugins {
    id("com.android.library")
}

// AdMob (chính) + Unity Ads (dự phòng) + consent. Chỉ khởi động khi app bật cờ ads và người dùng đã trả lời consent.
android {
    namespace = "vn.fighttech.kit.ads"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":kit-analytics"))
    // Unity Ads — interstitial cho bản free, kèm câu hỏi consent quảng cáo cá nhân hoá.
    api("com.unity3d.ads:unity-ads:4.21.0")
    // AdMob là mạng chính, Unity là dự phòng khi AdMob không có fill (UMP 4.0.0 đi kèm).
    api("com.google.android.gms:play-services-ads:25.5.0")
    // play-services-ads 25.5.0 pulls hsdp 2.0.1, whose HsdpShimActivity throws "targetPackageName is null"
    // when re-created without extras. 2.2.0 finishes itself instead. Here, not in the app module, so every app
    // that ships ads gets it.
    api("com.google.android.play:hsdp:2.2.0")
    // AdMob mediation: the dashboard's mediation groups can only call a network whose adapter
    // ships in the APK. Newest adapters whose POM asks for play-services-ads <= 25.5.0.
    implementation("com.google.ads.mediation:facebook:6.22.0.1") {
        // Their POMs leak a code-coverage tool (JaCoCo + ASM) into the app runtime; nothing calls it.
        exclude(group = "org.jacoco"); exclude(group = "org.ow2.asm")
    }
    // Unity as an AdMob mediation source (bids in the same waterfall). The adapter's POM does not pull Unity Ads in,
    // so it rides on the unity-ads 4.20.0 above; 4.20.0.x is the line built for that SDK. The direct Unity
    // fallback in AdsController stays for when AdMob is off or returns no fill.
    implementation("com.google.ads.mediation:unity:4.20.0.2")
    implementation("com.google.ads.mediation:applovin:13.7.0.0")
    implementation("com.google.ads.mediation:pangle:8.4.0.5.0")
    implementation("com.google.ads.mediation:mintegral:17.2.21.0") {
        exclude(group = "org.jacoco"); exclude(group = "org.ow2.asm")
    }
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    testImplementation("junit:junit:4.13.2")
    // org.json trong android.jar chỉ là stub (gọi là throw), nên test JVM của AdFlags.parse
    // cần bản thật của Maven.
    testImplementation("org.json:json:20240303")
    constraints {
        implementation("com.squareup.okhttp3:okhttp:5.3.2") { // 5.5 needs compileSdk 37; the apps are on 36
            because("unity-ads 4.20.0 (bản mới nhất) vẫn ghim okhttp 3.12.13 — bản 2020")
        }
        implementation("androidx.fragment:fragment:1.8.6") {
            because("play-services-basement 18.9.0 pulls fragment 1.1.0, which Play's SDK Index flags as outdated (needs 1.2.1+)")
        }
    }
}
