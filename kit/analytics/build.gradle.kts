plugins {
    id("com.android.library")
}

// GA4 + Crashlytics một cửa: Analytics.init/event/error, hằng số tên event (Ev/Par).
// Không có google-services.json ở module app thì mọi hàm là no-op im lặng.
android {
    namespace = "vn.fighttech.kit.analytics"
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
    // Firebase Analytics (GA4) + Crashlytics. `api` vì mọi app gọi thẳng FirebaseAnalytics
    // qua Analytics.* và cần plugin crashlytics upload mapping ở module app.
    // BoM giữ analytics/crashlytics cùng một thế hệ — đừng ghim version lẻ.
    api(platform("com.google.firebase:firebase-bom:35.2.0"))
    api("com.google.firebase:firebase-analytics")
    api("com.google.firebase:firebase-crashlytics")
    // Native Play in-app review for InAppReview.
    api("com.google.android.play:review-ktx:2.0.2")
    testImplementation("junit:junit:4.13.2")
}
