package vn.fighttech.kit.ads

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.adsConsentStore by preferencesDataStore(name = "ads_consent")

/** The answer to "may we personalise your ads", as stored on the device. */
data class AdConsent(
    /** False until the user has actually answered the question once. */
    val asked: Boolean = false,
    val personalized: Boolean = false,
)

/**
 * GDPR/CCPA consent for ads, kept next to the entitlement cache.
 *
 * Nothing about ads starts before there is an answer here: ads are only initialised once
 * [AdConsent.asked] is true, so no ad request — and no advertising ID — leaves the phone
 * before the user has been asked. Declining is a real option: ads still run, they are just
 * non-personalised.
 *
 * This store is no longer the thing that *asks*. [AdsConsentGate] does, through the
 * Google-certified UMP form, to the users whose region requires it; what lands here is
 * [record]ed from that answer, so the settings toggle and a later restart of
 * [AdsController] replay a choice the certified flow made. An app that has not adopted the
 * gate yet still writes here directly through [set], and both paths end in the same place.
 */
object AdsConsent {

    private const val TAG = "AdsConsent"

    private val ASKED = booleanPreferencesKey("asked")
    private val PERSONALIZED = booleanPreferencesKey("personalized")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun consent(context: Context): Flow<AdConsent> =
        context.adsConsentStore.data.map {
            AdConsent(asked = it[ASKED] ?: false, personalized = it[PERSONALIZED] ?: false)
        }

    /** Stores the answer and hands it to Unity, which picks it up on the next request. */
    suspend fun set(context: Context, personalized: Boolean) {
        context.adsConsentStore.edit {
            it[ASKED] = true
            it[PERSONALIZED] = personalized
        }
        AdsController.setPersonalizedAds(context, personalized)
    }

    /**
     * Mirrors what the certified flow decided, off the caller's thread. A launch that only
     * confirms the stored answer writes nothing and reports nothing, so the one consent
     * analytics event still marks a real change of mind rather than every cold start.
     */
    fun record(context: Context, personalized: Boolean) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                val stored = consent(app).first()
                if (stored.asked && stored.personalized == personalized) return@runCatching
                set(app, personalized)
            }.onFailure { Log.w(TAG, "consent record failed: ${it.message}") }
        }
    }
}
