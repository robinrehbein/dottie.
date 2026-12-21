package de.robinrehbein.punkt.billing

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import de.robinrehbein.punkt.ui.data.AndroidKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import java.lang.ref.WeakReference

/**
 * Play Billing für die beiden einmaligen Käufe: "Werbung entfernen"
 * ([PRODUCT_ID]) und das Gönner-Paket ([PATRON_ID]) — beide
 * non-consumable.
 *
 * Der Kauf hängt bewusst NICHT mehr an der Werbe-Konfiguration. Solange
 * es nur "Werbung entfernen" gab, war die Kopplung richtig: ohne Werbung
 * nichts zu entfernen. Mit dem Gönner-Paket stimmt sie nicht mehr — drei
 * Skins sind auch ohne eine einzige Anzeige verkäuflich, und ein leeres
 * ads.xml hätte das Produkt sonst unerreichbar gemacht, ohne dass
 * irgendwo ein Fehler erscheint.
 *
 * Ein eigener Schalter ist dafür nicht nötig: Der BillingClient ist von
 * selbst harmlos, wenn nichts da ist. Ohne Play-Dienste scheitert der
 * Verbindungsaufbau, ohne angelegtes Produkt bleibt die Antwort leer —
 * und in beiden Fällen erscheint schlicht keine Kauf-Zeile.
 *
 * Beim Start läuft eine Wiederherstellung ([queryPurchases]): Die Käufe
 * hängen am Google-Konto, nicht am Gerät. Nach einer Neuinstallation ist
 * die App dadurch von selbst wieder werbefrei und die Gönner-Skins sind
 * zurück, ohne "Kauf wiederherstellen"-Knopf.
 *
 * Fehler werden geschluckt und nur geloggt: Ein kaputter Billing-Dienst
 * darf das Spiel nicht behindern. Sichtbar wird ein Angebot erst, wenn
 * Google tatsächlich ein kaufbares Produkt liefert ([priceLabel],
 * [patronPriceLabel]) — ein Knopf, der ins Leere greift, ist schlimmer
 * als gar keiner. Das gilt pro Produkt: Fehlt in der Play Console nur
 * das Gönner-Paket, bleibt der Rest unverändert kaufbar.
 */
class BillingManager(
    activity: Activity?,
    private val store: GameStore,
    private val onAdsRemoved: () -> Unit,
    private val onPatronOwned: () -> Unit = {},
    private val onAdsRestored: () -> Unit = {},
    private val onPurchaseCompleted: (productId: String) -> Unit = {},
    private val runOnMain: (() -> Unit) -> Unit = ::defaultMainRunner
) {

    private val activityRef: WeakReference<Activity>? = activity?.let(::WeakReference)
    private val appContext = activity?.applicationContext

    private var client: BillingClient? = null
    private var productDetails: ProductDetails? = null
    private var patronDetails: ProductDetails? = null
    private val connection = BillingConnectionTracker()

    @Volatile
    private var released = false

    internal fun dispatchMain(block: () -> Unit) {
        if (released) return
        runOnMain {
            if (!released) block()
        }
    }

    /**
     * Der von Google formatierte Preis ("0,99 €"), sobald das Produkt
     * abrufbar ist — sonst null. Doppelte Aufgabe: Er ist die Bedingung
     * dafür, dass das Angebot überhaupt erscheint, und zugleich der Text
     * daneben. Der Preis kommt bewusst von Google und steht nirgends im
     * Code: Er hängt an Land, Währung und Steuersatz und würde als feste
     * Zeichenkette in der Hälfte der Welt falsch dastehen.
     */
    var priceLabel by mutableStateOf<String?>(null)
        private set

    /** Wie [priceLabel], nur für das Gönner-Paket. */
    var patronPriceLabel by mutableStateOf<String?>(null)
        private set

    /** Klartext-Zustand für die versteckte Diagnose-Zeile. */
    var status by mutableStateOf("nicht verbunden")
        private set

    private val purchasesUpdated = PurchasesUpdatedListener { result, purchases ->
        dispatchMain {
            if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
                purchases.forEach { handlePurchase(it, fromPurchaseUpdate = true) }
            } else {
                // Abbruch durch die Nutzerin ist der Normalfall, kein Fehler.
                Log.i(TAG, "Kauf nicht abgeschlossen: ${result.responseCode}")
            }
        }
    }

    /** Einmal beim Start und bei Rückkehr (ON_START) aufrufen; ohne Activity ein No-op. */
    fun connect() {
        released = false
        val act = activityRef?.get()
        val ctx = appContext
        if (act == null || ctx == null || act.isFinishing || act.isDestroyed) return
        when (connection.requestConnect(clientReady = client?.isReady == true)) {
            ConnectAction.QUERY_EXISTING -> {
                if (productDetails == null || patronDetails == null) queryProduct()
                queryPurchases()
                return
            }
            ConnectAction.NOOP -> return
            ConnectAction.START_NEW -> Unit
        }
        closeClient()
        try {
            val billing = BillingClient.newBuilder(ctx)
                .setListener(purchasesUpdated)
                .enablePendingPurchases(
                    PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
                )
                .build()
            client = billing
            billing.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    dispatchMain {
                        if (client !== billing) return@dispatchMain
                        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                            connection.onSetupFinished(false)
                            closeClient()
                            Log.i(TAG, "Billing-Verbindung: ${result.responseCode}")
                            // Code 3 (BILLING_UNAVAILABLE) heisst fast immer:
                            // App nicht ueber Play installiert.
                            status = "keine Play-Verbindung (Code ${result.responseCode})"
                            return@dispatchMain
                        }
                        connection.onSetupFinished(true)
                        queryProduct()
                        queryPurchases()
                    }
                }

                override fun onBillingServiceDisconnected() {
                    dispatchMain {
                        if (client !== billing) return@dispatchMain
                        // Kein Reconnect-Karussell: Der nächste ON_START
                        // baut eine frische Verbindung auf.
                        connection.onDisconnected()
                        closeClient()
                        Log.i(TAG, "Billing-Verbindung getrennt")
                        status = "Verbindung getrennt"
                    }
                }
            })
        } catch (t: Throwable) {
            connection.onSetupFinished(false)
            closeClient()
            Log.w(TAG, "Billing-Start fehlgeschlagen", t)
        }
    }

    /**
     * Preise und Angebote laden — ohne Details lässt sich nichts kaufen.
     * Beide Produkte wandern in EINE Abfrage: Google beantwortet sie
     * zusammen, und was fehlt, fehlt eben einzeln.
     */
    private fun queryProduct() {
        val billing = client ?: return
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(PRODUCT_ID, PATRON_ID).map { id ->
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(id)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                }
            )
            .build()
        try {
            billing.queryProductDetailsAsync(params) { result, queryResult ->
                dispatchMain {
                    if (client !== billing) return@dispatchMain
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        val details = queryResult.productDetailsList
                        val found = details.firstOrNull { it.productId == PRODUCT_ID }
                        val offerPrice = normalizedFormattedPrice(
                            found?.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice
                        )
                        productDetails = if (offerPrice != null) found else null
                        priceLabel = offerPrice
                        val patron = details.firstOrNull { it.productId == PATRON_ID }
                        val patronPrice = normalizedFormattedPrice(
                            patron?.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice
                        )
                        patronDetails = if (patronPrice != null) patron else null
                        patronPriceLabel = patronPrice
                        status = formatProductStatus(
                            hasRemoveAds = found != null,
                            removeAdsPrice = priceLabel,
                            hasPatron = patron != null,
                            patronPrice = patronPriceLabel
                        )
                    } else {
                        if (result.responseCode == BillingClient.BillingResponseCode.SERVICE_DISCONNECTED) {
                            connection.onDisconnected()
                            closeClient()
                        }
                        // Produkt in der Play Console nicht angelegt, App nicht
                        // über Play installiert, kein Play-Dienst: In allen drei
                        // Fällen bleibt das Angebot unsichtbar statt tot.
                        Log.i(TAG, "Produkt nicht gefunden: ${result.responseCode}")
                        // Frisch angelegte Produkte brauchen Stunden, bis sie
                        // ueber diese Abfrage auffindbar sind.
                        status = "Produkt nicht gefunden (Code ${result.responseCode})"
                        productDetails = null
                        priceLabel = null
                        patronDetails = null
                        patronPriceLabel = null
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Produktabfrage fehlgeschlagen", t)
        }
    }

    /**
     * Wiederherstellung: Was Google als gekauft kennt, gilt — auch nach
     * Geräte- oder Neuinstallation. Und umgekehrt: Was Google NICHT mehr
     * kennt (erstattet, storniert), wird auch lokal zurückgenommen. Der
     * Spiegel in [GameStore] ist nur ein Cache; ohne diesen Abgleich
     * bliebe eine erstattete App für immer werbefrei.
     *
     * Zurückgenommen wird nur auf eine erfolgreiche Antwort hin — ein
     * Netz- oder Dienstfehler darf einen echten Kauf nicht löschen.
     */
    private fun queryPurchases() {
        val billing = client ?: return
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        try {
            billing.queryPurchasesAsync(params) { result, purchases ->
                dispatchMain {
                    if (client !== billing) return@dispatchMain
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        purchases.forEach { handlePurchase(it, fromPurchaseUpdate = false) }
                        revokeMissing(purchases)
                    } else if (result.responseCode == BillingClient.BillingResponseCode.SERVICE_DISCONNECTED) {
                        connection.onDisconnected()
                        closeClient()
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Kaufabfrage fehlgeschlagen", t)
        }
    }

    /**
     * Setzt lokale Freischaltungen zurück, zu denen Play keinen gültigen
     * Kauf mehr liefert. Das Gönner-Paket enthält "Werbung entfernen" —
     * die Werbung kommt also nur zurück, wenn KEINES von beiden besteht.
     */
    private fun revokeMissing(purchases: List<Purchase>) {
        val owned = purchases
            .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            .flatMap { it.products }
            .toSet()
        val patron = PATRON_ID in owned
        val removeAds = patron || PRODUCT_ID in owned

        if (!patron && store.patronOwned) {
            Log.i(TAG, "Gönner-Paket nicht mehr gekauft — zurückgenommen")
            store.patronOwned = false
        }
        if (!removeAds && store.adsRemoved) {
            Log.i(TAG, "Werbung entfernen nicht mehr gekauft — zurückgenommen")
            store.adsRemoved = false
            onAdsRestored()
        }
    }

    /** Startet den Kaufdialog für "Werbung entfernen". */
    fun purchase(activity: Activity) = launchFlow(activity, productDetails)

    /** Startet den Kaufdialog für das Gönner-Paket. */
    fun purchasePatron(activity: Activity) = launchFlow(activity, patronDetails)

    internal fun canLaunchFlow(hasDetails: Boolean, activityAlive: Boolean): Boolean =
        !released && hasDetails && activityAlive

    private fun launchFlow(activity: Activity, details: ProductDetails?) {
        if (!canLaunchFlow(hasDetails = details != null, activityAlive = !activity.isFinishing && !activity.isDestroyed)) return
        val product = details ?: return
        val billing = client
        if (billing == null || !connection.isConnected || !billing.isReady) {
            connect()
            return
        }
        val offer = product.oneTimePurchaseOfferDetailsList?.firstOrNull() ?: return
        try {
            val flowParams = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(product)
                            .apply { offer.offerToken?.let { setOfferToken(it) } }
                            .build()
                    )
                )
                .build()
            val flowResult = billing.launchBillingFlow(activity, flowParams)
            if (flowResult.responseCode == BillingClient.BillingResponseCode.SERVICE_DISCONNECTED) {
                connection.onDisconnected()
                closeClient()
                connect()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Kaufdialog fehlgeschlagen", t)
        }
    }

    /**
     * Schaltet frei, was der Kauf enthält, und bestätigt ihn. Ohne
     * Acknowledge innerhalb von drei Tagen erstattet Google automatisch
     * zurück — deshalb passiert es hier bei jedem Auftauchen des Kaufs,
     * nicht nur direkt nach dem Kaufdialog.
     */
    private fun handlePurchase(purchase: Purchase, fromPurchaseUpdate: Boolean) {
        if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) return
        val patron = PATRON_ID in purchase.products
        val removeAds = PRODUCT_ID in purchase.products
        if (!patron && !removeAds) return

        val newlyGrantedPatron = patron && !store.patronOwned
        if (newlyGrantedPatron) {
            store.patronOwned = true
            onPatronOwned()
        }

        // Das Gönner-Paket enthält "Werbung entfernen" — wer es kauft,
        // soll nicht zweimal zahlen, um in Ruhe gelassen zu werden.
        val newlyGrantedAdsRemoved = !store.adsRemoved
        if (newlyGrantedAdsRemoved) {
            store.adsRemoved = true
            onAdsRemoved()
        }

        // Nur echte neue In-Session-Käufe melden — keine stumme
        // Wiederherstellung beim App-Start via queryPurchases().
        if (fromPurchaseUpdate) {
            val completedId = when {
                newlyGrantedPatron -> PATRON_ID
                removeAds && newlyGrantedAdsRemoved -> PRODUCT_ID
                else -> null
            }
            if (completedId != null) {
                onPurchaseCompleted(completedId)
            }
        }

        if (purchase.isAcknowledged) return
        val billing = client ?: return
        try {
            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billing.acknowledgePurchase(params) { result ->
                if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                    Log.i(TAG, "Acknowledge: ${result.responseCode}")
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Acknowledge fehlgeschlagen", t)
        }
    }

    private fun closeClient() {
        val current = client
        client = null
        if (current != null) {
            try {
                current.endConnection()
            } catch (t: Throwable) {
                Log.w(TAG, "Billing-Ende fehlgeschlagen", t)
            }
        }
    }

    /** Verbindung schließen, wenn der Screen verschwindet. */
    fun release() {
        released = true
        connection.onRelease()
        closeClient()
        productDetails = null
        patronDetails = null
    }

    companion object {
        /** Einmalige, nicht verbrauchbare Käufe (Play Console). */
        const val PRODUCT_ID = "remove_ads"
        const val PATRON_ID = "patron_pack"
        private const val TAG = "BillingManager"
    }
}

internal fun normalizedFormattedPrice(raw: String?): String? =
    raw?.trim()?.takeIf { it.isNotEmpty() }

internal fun formatProductStatus(
    hasRemoveAds: Boolean,
    removeAdsPrice: String?,
    hasPatron: Boolean,
    patronPrice: String?
): String = when {
    !hasRemoveAds && !hasPatron -> "Produkt ${BillingManager.PRODUCT_ID} nicht in der Antwort"
    !hasRemoveAds -> "ohne ${BillingManager.PRODUCT_ID}, Gönner ${patronPrice ?: "ohne Preis"}"
    removeAdsPrice == null -> "Produkt da, aber ohne Preis" +
        (patronPrice?.let { ", Gönner $it" } ?: "")
    else -> "kaufbar für $removeAdsPrice" +
        (patronPrice?.let { ", Gönner $it" } ?: ", ohne Gönner-Paket")
}

internal enum class ConnectAction { START_NEW, QUERY_EXISTING, NOOP }

internal class BillingConnectionTracker {
    private enum class State { DISCONNECTED, CONNECTING, CONNECTED }

    private var state: State = State.DISCONNECTED

    val isConnected: Boolean get() = state == State.CONNECTED

    fun requestConnect(clientReady: Boolean = true): ConnectAction = when (state) {
        State.DISCONNECTED -> {
            state = State.CONNECTING
            ConnectAction.START_NEW
        }
        State.CONNECTING -> ConnectAction.NOOP
        State.CONNECTED -> if (clientReady) {
            ConnectAction.QUERY_EXISTING
        } else {
            state = State.CONNECTING
            ConnectAction.START_NEW
        }
    }

    fun onSetupFinished(ok: Boolean) {
        state = if (ok) State.CONNECTED else State.DISCONNECTED
    }

    fun onDisconnected() {
        state = State.DISCONNECTED
    }

    fun onRelease() {
        state = State.DISCONNECTED
    }
}

private fun defaultMainRunner(block: () -> Unit) {
    val looper = Looper.getMainLooper()
    if (looper == null || Looper.myLooper() == looper) {
        block()
    } else {
        Handler(looper).post(block)
    }
}
