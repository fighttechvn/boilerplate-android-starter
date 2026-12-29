// Top-level build file. Plugin versions live in settings.gradle.kts.

// Ad ids for the app modules listed in adModules.
// Debug and qa builds always use Google's sample ids, so nobody taps a real ad during development.
// Release reads ads-ids.properties (`<module>.appId`, `.banner`, `.interstitial`, `.appOpen`, `.rewarded`,
// `.unityGameId`; see ads-ids.properties.example); -P<key>=… wins over the file. A missing release unit stays
// empty, which drops AdMob for that format (Unity still fills when it has a game id).
val adIds = java.util.Properties().apply {
    rootProject.file("ads-ids.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val adModules = setOf("starter")
val sampleIds = mapOf(
    "appId" to "ca-app-pub-3940256099942544~3347511713",
    "banner" to "ca-app-pub-3940256099942544/9214589741",
    "interstitial" to "ca-app-pub-3940256099942544/1033173712",
    "appOpen" to "ca-app-pub-3940256099942544/9257395921",
    "rewarded" to "ca-app-pub-3940256099942544/5224354917",
    // Unity's own test mode is switched on in debug, so the real game id is fine there.
    "unityGameId" to "",
)

/** Google's sample publisher: allowed outside release only. */
val SAMPLE_PUB = "ca-app-pub-3940256099942544"

subprojects {
    if (name !in adModules) return@subprojects
    val module = name
    fun id(key: String, release: Boolean): String =
        (findProperty("$module.$key") as String?)
            ?: if (release) adIds.getProperty("$module.$key") ?: "" else if (key == "unityGameId") adIds.getProperty("$module.$key") ?: "" else sampleIds.getValue(key)
    pluginManager.withPlugin("com.android.application") {
        extensions.configure<com.android.build.api.dsl.ApplicationExtension> {
            defaultConfig.manifestPlaceholders["admobAppId"] = sampleIds.getValue("appId")
        }
        extensions.configure<com.android.build.api.variant.ApplicationAndroidComponentsExtension>("androidComponents") {
            onVariants { variant ->
                val release = variant.buildType == "release"
                if (release) id("appId", true).takeIf { it.isNotEmpty() }?.let {
                    if (it.contains(SAMPLE_PUB)) throw GradleException("$module.appId is the Google sample app id in a release build")
                    variant.manifestPlaceholders.put("admobAppId", it)
                }
                for ((field, key) in listOf(
                    "ADMOB_BANNER" to "banner", "ADMOB_INTERSTITIAL" to "interstitial", "ADMOB_APP_OPEN" to "appOpen",
                    "ADMOB_REWARDED" to "rewarded", "UNITY_GAME_ID" to "unityGameId",
                )) {
                    val v = id(key, release)
                    if (release && v.isEmpty()) logger.warn("w: ads-ids.properties has no $module.$key; $field is empty in release")
                    // A sample unit never ships.
                    if (release && v.contains(SAMPLE_PUB)) throw GradleException("$module.$key is a Google sample id in a release build")
                    variant.buildConfigFields?.put(field, com.android.build.api.variant.BuildConfigField("String", "\"$v\"", null))
                }
            }
        }
    }
}
