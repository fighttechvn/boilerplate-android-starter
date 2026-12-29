package vn.fighttech.starter.billing

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import vn.fighttech.starter.BuildConfig
import vn.fighttech.starter.ads.Ads
import vn.fighttech.starter.core.Prefs
import vn.fighttech.kit.ads.MainIdle
import vn.fighttech.kit.ads.TestLab
import vn.fighttech.kit.analytics.Analytics
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

enum class Plan(val id: String) { MONTHLY("monthly"), YEARLY("yearly"), LIFETIME("lifetime") }

class Offer(val plan: Plan, val details: ProductDetails, val token: String?, val price: String, val micros: Long, val currency: String, val trialDays: Int)

/**
 * Pro over Play Billing. Products to create in Play Console (the same ids as the repo's other apps):
 *   subscription `premium` with base plans `monthly` and `yearly` (the yearly one may carry a free-trial offer),
 *   one-time product `premium_lifetime`.
 * Purchases are verified against the Play license key (BuildConfig.PLAY_LICENSE_KEY, -PlicenseKey_<brand>=…) before
 * Pro unlocks or a purchase is acknowledged: a build without the key never unlocks. The entitlement is cached so
 * Pro does not flicker offline. Main thread only.
 */
object Billing : PurchasesUpdatedListener {
    const val SUB = "premium"
    const val LIFETIME = "premium_lifetime"

    private val main = Handler(Looper.getMainLooper())
    private lateinit var ctx: Context
    private var client: BillingClient? = null
    private val listeners = mutableListOf<() -> Unit>()
    val offers = LinkedHashMap<Plan, Offer>()
    var isPro = false; private set
    var busy = false; private set
    var ready = false; private set

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }
    private fun changed() = main.post { listeners.toList().forEach { it() } }

    fun init(context: Context) {
        ctx = context.applicationContext
        isPro = forced() || Prefs.proCache
        // Built and connected once the first screen is idle (start-up ANRs seen when done in Application.onCreate).
        MainIdle.run {
            client = runCatching {
                BillingClient.newBuilder(ctx).setListener(this)
                    .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                    .enableAutoServiceReconnection().build()
            }.getOrNull()
            connect()
        }
    }

    private fun connect() {
        val c = client ?: return
        runCatching {
            c.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(r: BillingResult) = main.post {
                    ready = r.responseCode == BillingClient.BillingResponseCode.OK
                    if (ready) { load(); refresh() }
                    changed()
                }.let { }
                override fun onBillingServiceDisconnected() { main.post { ready = false; changed() } }
            })
        }.onFailure { Analytics.error("billing_connect", it) }
    }

    fun load() {
        val c = client?.takeIf { it.isReady } ?: return
        offers.clear()
        for ((id, type) in listOf(SUB to BillingClient.ProductType.SUBS, LIFETIME to BillingClient.ProductType.INAPP)) {
            val p = QueryProductDetailsParams.newBuilder().setProductList(listOf(
                QueryProductDetailsParams.Product.newBuilder().setProductId(id).setProductType(type).build())).build()
            runCatching {
                c.queryProductDetailsAsync(p) { r, res ->
                    val list = if (r.responseCode == BillingClient.BillingResponseCode.OK) res.productDetailsList else emptyList()
                    main.post { list.forEach(::add); changed() }
                }
            }
        }
    }

    private fun add(d: ProductDetails) {
        if (d.productId == LIFETIME) {
            val o = d.oneTimePurchaseOfferDetails ?: return
            offers[Plan.LIFETIME] = Offer(Plan.LIFETIME, d, null, o.formattedPrice, o.priceAmountMicros, o.priceCurrencyCode, 0)
            return
        }
        for (o in d.subscriptionOfferDetails.orEmpty()) {
            val plan = when (o.basePlanId) { "monthly" -> Plan.MONTHLY; "yearly" -> Plan.YEARLY; else -> null } ?: continue
            val phases = o.pricingPhases.pricingPhaseList.takeIf { it.isNotEmpty() } ?: continue
            val rec = phases.last()
            val free = phases.firstOrNull { it.priceAmountMicros == 0L }
            val trial = free?.billingPeriod?.let { Regex("P(\\d+)D").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 0
            val cand = Offer(plan, d, o.offerToken, rec.formattedPrice, rec.priceAmountMicros, rec.priceCurrencyCode, trial)
            val cur = offers[plan]
            if (cur == null || cand.trialDays > cur.trialDays) offers[plan] = cand
        }
    }

    /** Asks Play what is owned now; keeps the cache when Play cannot answer. */
    fun refresh(done: (Boolean) -> Unit = {}) {
        val c = client?.takeIf { it.isReady } ?: run { done(isPro); return }
        val all = ArrayList<Purchase>(); var pending = 2; var failed = false
        for (type in listOf(BillingClient.ProductType.SUBS, BillingClient.ProductType.INAPP)) {
            c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(type).build()) { r, list ->
                main.post {
                    if (r.responseCode == BillingClient.BillingResponseCode.OK) all += list else failed = true
                    if (--pending == 0) {
                        if (!failed) {
                            val owned = all.filter { p -> p.purchaseState == Purchase.PurchaseState.PURCHASED && p.products.any { it == SUB || it == LIFETIME } && verified(p) }
                            owned.forEach(::ack)
                            setPro(owned.isNotEmpty())
                        }
                        done(isPro)
                    }
                }
            }
        }
    }

    fun buy(a: Activity, plan: Plan, source: String): Boolean {
        Analytics.event("pro_click", "plan" to plan.id, "source" to source)
        val offer = offers[plan]
        val c = client
        if (offer == null || c == null || !c.isReady || TestLab.active(a) || a.isFinishing) return false
        val pp = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(offer.details)
        offer.token?.let { pp.setOfferToken(it) }
        busy = true; changed()
        val r = runCatching { c.launchBillingFlow(a, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(pp.build())).build()) }.getOrNull()
        if (r?.responseCode != BillingClient.BillingResponseCode.OK) { busy = false; changed(); return false }
        return true
    }

    override fun onPurchasesUpdated(r: BillingResult, purchases: MutableList<Purchase>?) {
        main.post {
            busy = false
            when (r.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    val mine = purchases.orEmpty().filter { p -> p.products.any { it == SUB || it == LIFETIME } }
                    val ok = mine.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED && verified(it) }
                    if (ok.isNotEmpty()) {
                        ok.forEach(::ack); setPro(true)
                        Analytics.event("pro_purchase", "product" to ok.first().products.firstOrNull())
                    }
                }
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> refresh()
                BillingClient.BillingResponseCode.USER_CANCELED -> Analytics.event("pro_purchase_cancel")
                else -> Analytics.event("pro_purchase_error", "code" to r.responseCode)
            }
            changed()
        }
    }

    private fun ack(p: Purchase) {
        if (p.isAcknowledged) return
        client?.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { }
    }

    /** Pro without a purchase: store-screenshot builds (-PdemoPro=true) and the debug switch in Settings. */
    private fun forced() = BuildConfig.DEMO_PRO || (BuildConfig.DEBUG && Prefs.debugPro)

    private fun setPro(owned: Boolean) {
        Prefs.proCache = owned
        applyPro(owned || forced())
    }

    private fun applyPro(pro: Boolean) {
        if (pro == isPro) return
        isPro = pro
        Ads.proChanged(); changed()
    }

    /** Debug builds only: flips Pro without Play, to see both sides of every gate. */
    fun debugSetPro(on: Boolean) {
        if (!BuildConfig.DEBUG) return
        Prefs.debugPro = on
        applyPro(on || Prefs.proCache)
    }

    /** Signature check against the Play license key; a build without the key never unlocks. */
    private fun verified(p: Purchase): Boolean {
        val key = BuildConfig.PLAY_LICENSE_KEY
        if (key.isEmpty()) return false
        return runCatching {
            val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.decode(key, Base64.DEFAULT)))
            Signature.getInstance("SHA1withRSA").run {
                initVerify(pub); update(p.originalJson.toByteArray()); verify(Base64.decode(p.signature, Base64.DEFAULT))
            }
        }.getOrDefault(false)
    }
}
