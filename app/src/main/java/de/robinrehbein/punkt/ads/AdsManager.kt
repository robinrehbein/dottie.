package de.robinrehbein.punkt.ads

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import de.robinrehbein.punkt.R
import de.robinrehbein.punkt.ui.data.AndroidKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Alles rund um AdMob an einer Stelle: UMP-Consent, ein Rewarded-Spot
 * für den Skin-Tagespass und gelegentliche Interstitials.
 *
 * Die Integration ist hart feature-geflaggt, genau wie die
 * Play-Games-Bestenlisten: Solange in res/values/ads.xml eine der drei
 * IDs leer ist, wird das SDK NIE initialisiert — kein Consent-Dialog,
 * keine Requests, kein Google-Kontakt. Die App verhält sich dann exakt
 * wie ohne die Abhängigkeit. Das ist die wichtigste Eigenschaft hier:
 * Werbung entsteht ausschließlich durch bewusstes Eintragen echter IDs
 * (Anleitung in PUBLISHING.md).
 *
 * Zweite Abschaltung: der Kauf "Werbung entfernen" ([GameStore.adsRemoved]).
 *
 * Fehler werden grundsätzlich geschluckt und nur geloggt. Werbung ist
 * Beiwerk — sie darf einen Lauf nie blockieren und erst recht nicht die
 * App abstürzen lassen. Im Zweifel erscheint einfach keine Anzeige.
 */
class AdsManager(
    activity: Activity?,
    private val store: GameStore,
    private val onInterstitialShown: (deathsInSession: Int) -> Unit = {}
) {

    private val activityRef: WeakReference<Activity>? = activity?.let(::WeakReference)
    private val appContext = activity?.applicationContext

    @Volatile
    private var released = false

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val appId: String = activity?.getString(R.string.admob_app_id).orEmpty()
    private val rewardedId: String = activity?.getString(R.string.admob_rewarded_id).orEmpty()
    private val interstitialId: String =
        activity?.getString(R.string.admob_interstitial_id).orEmpty()

    /**
     * Sind überhaupt AdMob-IDs hinterlegt? Getrennt von [enabled], weil
     * auch der "Werbung entfernen"-Kauf daran hängt: Ohne Werbung im
     * Spiel gibt es nichts zu entfernen — und damit auch keinen
     * BillingClient.
     */
    val configured: Boolean = activity != null &&
        appId.isNotBlank() && rewardedId.isNotBlank() && interstitialId.isNotBlank()

    /**
     * Darf Werbung laufen? Beobachtbar, weil der Kauf sie mitten in der
     * Sitzung dauerhaft abschaltet und die UI ihre Buttons sofort
     * verstecken muss.
     */
    var enabled by mutableStateOf(configured && !store.adsRemoved)
        private set

    /** Liegt ein Rewarded-Spot bereit? Gate für das Tagespass-Angebot. */
    var rewardedReady by mutableStateOf(false)
        private set

    /**
     * Muss die App einen dauerhaften Weg zurück ins Einwilligungs-Formular
     * anbieten? Googles UMP beantwortet das je nach Region: In der EU ist
     * eine einmal erteilte Einwilligung ohne Widerrufsmöglichkeit
     * wertlos, außerhalb gibt es oft gar kein Formular. Beobachtbar, weil
     * die Antwort erst nach dem Netzabruf feststeht — der Startscreen
     * blendet die Zeile dann nach.
     */
    var privacyOptionsRequired by mutableStateOf(false)
        private set

    /**
     * Klartext-Zustand für die versteckte Diagnose-Zeile (langer Druck auf
     * den Titel). Von außen sieht "keine Einwilligung" genauso aus wie
     * "keine Anzeige verfügbar" — nämlich nach gar nichts. Ohne Rechner
     * und Logcat ist das sonst nicht auseinanderzuhalten, und genau daran
     * ist beim Gerätetest schon zweimal eine Stunde draufgegangen.
     */
    var status by mutableStateOf(if (activity == null) "keine Activity" else "nicht gestartet")
        private set

    private var rewarded: RewardedAd? = null
    private var interstitial: InterstitialAd? = null
    private var pendingInterstitialAd: InterstitialAd? = null
    private var pendingInterstitialRunnable: Runnable? = null
    private var started = false
    private var consentFlowCompleted = false
    private var consentInformation: ConsentInformation? = null

    /**
     * Ist das SDK hochgefahren? Ohne das darf nichts geladen werden — und
     * seit das Nachladen auch aus dem Spiel heraus angestoßen wird
     * (Game-Over, Skin-Sammlung), ist das nicht mehr allein durch den
     * Aufrufweg sichergestellt.
     */
    private var sdkReady = false
    private var sdkInitializing = false
    private val consentGate = ConsentFlowGate()
    private val privacyFormInFlight = AtomicBoolean(false)

    /** Frequenz-Deckel für Interstitials (siehe [InterstitialGate]). */
    private val gate = InterstitialGate { monotonicMillis() }

    /** Entscheidet, wann der dezente "Werbung entfernen"-Hinweis erscheint. */
    private val nudgeGate = RemoveAdsNudgeGate()

    /** Soll im Game-Over-Screen der "Werbung entfernen"-Hinweis erscheinen? */
    var showRemoveAdsNudge by mutableStateOf(false)
        private set

    /** Läuft gerade ein Vollbild-Interstitial? Verhindert gleichzeitige Overlays (z. B. Play-Review). */
    var interstitialShowing: Boolean = false
        private set

    /** Aktive Gate-Schwellen als Kurztext für die versteckte Diagnose-Zeile. */
    var gateConfigSummary by mutableStateOf(formatGateConfig())
        private set

    /** Bremsen fürs Nachladen, eine je Anzeigenart (siehe [AdLoadRetry]). */
    private val rewardedRetry = AdLoadRetry { monotonicMillis() }
    private val interstitialRetry = AdLoadRetry { monotonicMillis() }

    /**
     * Einmal beim Start aufrufen. Ohne konfigurierte IDs ein No-op —
     * hier entscheidet sich, ob Google überhaupt kontaktiert wird.
     */
    fun start() {
        if (released) return
        if (!configured) { status = "aus — keine IDs"; return }
        if (store.adsRemoved) { status = "aus — gekauft"; return }
        val act = liveActivity() ?: return
        if (!enabled || started) return
        started = true
        status = "frage Einwilligung ab"

        try {
            requestConsentThenInitialize(act)
        } catch (t: Throwable) {
            consentGate.invalidate()
            started = false
            consentFlowCompleted = false
            status = "Ads-Start fehlgeschlagen"
            Log.w(TAG, "Ads-Start fehlgeschlagen — es bleibt werbefrei", t)
        }
    }

    /** Löst Referenzen auf geladene Anzeigen und blockiert spätere Async-Callbacks. */
    fun release() {
        released = true
        cancelPendingInterstitial(restoreAd = false)
        consentGate.invalidate()
        started = false
        consentFlowCompleted = false
        sdkInitializing = false
        privacyOptionsRequired = false
        endPrivacyOptions()
        activityRef?.clear()
        rewarded = null
        interstitial = null
        endInterstitialPresentation()
        rewardedReady = false
        nudgeGate.dismiss()
        showRemoveAdsNudge = false
    }

    /**
     * Consent zuerst: Vor dem ersten Request muss klar sein, ob wir in
     * der EU personalisierte (oder überhaupt) Anzeigen ausliefern
     * dürfen. Jeder Fehlerpfad endet gleich — wir fragen [canRequestAds]
     * und lassen es sonst bleiben.
     */
    private fun Activity.isAlive(): Boolean = !isFinishing && !isDestroyed

    private fun liveActivity(): Activity? =
        if (released) null else activityRef?.get()?.takeIf { it.isAlive() }

    internal fun shouldServeAds(consentAllowed: Boolean): Boolean = !released && enabled && consentAllowed

    private fun canServeAds(): Boolean =
        shouldServeAds(consentInformation?.canRequestAds() == true)

    private fun requestConsentThenInitialize(activity: Activity) {
        val ctx = appContext ?: return
        val attempt = consentGate.begin()
        val info = UserMessagingPlatform.getConsentInformation(ctx)
        consentInformation = info
        val params = ConsentRequestParameters.Builder().build()
        info.requestConsentInfoUpdate(
            activity,
            params,
            {
                if (!consentGate.isCurrent(attempt)) return@requestConsentInfoUpdate
                val act = liveActivity() ?: return@requestConsentInfoUpdate
                if (!enabled) {
                    started = false
                    consentFlowCompleted = false
                    return@requestConsentInfoUpdate
                }
                try {
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(act) { formError ->
                        if (!consentGate.isCurrent(attempt)) return@loadAndShowConsentFormIfRequired
                        if (!enabled) {
                            started = false
                            consentFlowCompleted = false
                            return@loadAndShowConsentFormIfRequired
                        }
                        if (released || liveActivity() == null) return@loadAndShowConsentFormIfRequired
                        if (formError != null) {
                            Log.w(TAG, "Consent-Formular: ${formError.message}")
                            handleConsentFormError(formError.message, activityAlive = true)
                        }
                        consentFlowCompleted = true
                        updatePrivacyOptionsRequired()
                        initializeIfAllowed()
                    }
                } catch (t: Throwable) {
                    if (!consentGate.isCurrent(attempt)) return@requestConsentInfoUpdate
                    Log.w(TAG, "Consent-Formular fehlgeschlagen", t)
                    consentFlowCompleted = true
                    updatePrivacyOptionsRequired()
                    initializeIfAllowed()
                }
            },
            { requestError ->
                if (!consentGate.isCurrent(attempt)) return@requestConsentInfoUpdate
                if (!enabled) {
                    started = false
                    consentFlowCompleted = false
                    return@requestConsentInfoUpdate
                }
                if (released || liveActivity() == null) return@requestConsentInfoUpdate
                Log.w(TAG, "Consent-Abfrage: ${requestError.message}")
                handleConsentRequestError(requestError.message, activityAlive = true)
                consentFlowCompleted = true
                updatePrivacyOptionsRequired()
                initializeIfAllowed()
            }
        )
    }

    private fun updatePrivacyOptionsRequired() {
        privacyOptionsRequired = consentInformation?.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    /**
     * Öffnet Googles Einwilligungs-Formular erneut, damit sich eine
     * einmal getroffene Wahl auch wieder ändern lässt. Ohne diesen Weg
     * wäre die Einwilligung nach DSGVO nicht widerrufbar — und Google
     * verlangt ihn ausdrücklich, sobald [privacyOptionsRequired] gilt.
     */
    internal fun tryBeginPrivacyOptions(canShow: Boolean): Boolean =
        !released && canShow && privacyFormInFlight.compareAndSet(false, true)

    internal fun endPrivacyOptions() {
        privacyFormInFlight.set(false)
    }

    fun showPrivacyOptions(activity: Activity) {
        if (!tryBeginPrivacyOptions(enabled && activity.isAlive())) return
        try {
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                endPrivacyOptions()
                if (released || !enabled || liveActivity() == null) return@showPrivacyOptionsForm
                if (formError != null) {
                    Log.w(TAG, "Datenschutz-Formular: ${formError.message}")
                    return@showPrivacyOptionsForm
                }
                // Ein Widerruf kann die Auslieferung beenden — dann laufen die
                // bereits geladenen Spots ins Leere. Neu bewerten statt raten.
                updatePrivacyOptionsRequired()
                if (consentInformation?.canRequestAds() != true) {
                    clearOnConsentRevoked()
                } else {
                    // Ueber initializeIfAllowed statt direkt: Wurde die
                    // Einwilligung beim Start verweigert, ist das SDK nie
                    // hochgefahren — dann muss das jetzt zuerst passieren.
                    initializeIfAllowed()
                }
            }
        } catch (t: Throwable) {
            endPrivacyOptions()
            Log.w(TAG, "Datenschutz-Formular fehlgeschlagen", t)
        }
    }

    internal fun handleConsentFormError(message: String, activityAlive: Boolean) {
        if (released || !enabled || !activityAlive) return
        status = "Consent-Formular: $message"
    }

    internal fun handleConsentRequestError(message: String, activityAlive: Boolean) {
        if (released || !enabled || !activityAlive) return
        status = "Consent-Abfrage fehlgeschlagen: $message"
    }

    internal fun handleRewardedLoadFailed(
        message: String,
        code: Int,
        canServe: Boolean,
        activityAlive: Boolean
    ) {
        rewardedRetry.onFailed()
        rewarded = null
        rewardedReady = false
        if (released || !canServe || !activityAlive) return
        // "No fill" (Code 3) heisst: alles richtig eingebaut,
        // Google hat nur gerade keine Anzeige. Bei frischen
        // Anzeigenbloecken stundenlang der Normalfall.
        status = "Spot: $message (Code $code)"
    }

    internal fun clearOnConsentRevoked(isConfigured: Boolean = configured) {
        cancelPendingInterstitial(restoreAd = false)
        rewarded = null
        rewardedReady = false
        interstitial = null
        endInterstitialPresentation()
        nudgeGate.dismiss()
        showRemoveAdsNudge = false
        if (isConfigured) status = "keine Einwilligung — Werbung aus"
    }

    internal fun applyRevocationSdkReadyState(
        canLoadNow: Boolean,
        consentAllowed: Boolean,
        isConfigured: Boolean = configured
    ): Boolean {
        if (released || !isConfigured) return false
        if (canLoadNow) {
            status = "SDK bereit"
            return true
        }
        if (!consentAllowed) {
            clearOnConsentRevoked(isConfigured = true)
        }
        return false
    }

    internal fun markSdkInitializingStatus(isConfigured: Boolean = configured) {
        statusForSdkInitializing(released, enabled, isConfigured)?.let { status = it }
    }

    private fun initializeIfAllowed() {
        if (released || !enabled || liveActivity() == null) return
        val ctx = appContext ?: return
        if (consentInformation?.canRequestAds() != true) {
            Log.i(TAG, "Kein Consent für Anzeigen — es bleibt werbefrei")
            // Der haeufigste Stolperstein: In AdMob fehlt eine
            // veroeffentlichte DSGVO-Mitteilung, dann gibt es kein
            // Formular, der Status bleibt "erforderlich" und das SDK
            // startet nie — auch das Anzeigenprueftool reagiert dann nicht.
            status = "keine Einwilligung — SDK nicht gestartet"
            return
        }
        if (sdkReady) {
            if (canLoad()) {
                status = "SDK bereit"
                loadRewarded()
                loadInterstitial()
            }
            return
        }
        if (sdkInitializing) {
            markSdkInitializingStatus()
            return
        }
        try {
            sdkInitializing = true
            status = "SDK startet"
            MobileAds.initialize(ctx) {
                mainHandler.post {
                    sdkInitializing = false
                    if (released || liveActivity() == null) return@post
                    sdkReady = true
                    if (!canLoad()) return@post
                    status = "SDK bereit"
                    loadRewarded()
                    loadInterstitial()
                }
            }
        } catch (t: Throwable) {
            sdkInitializing = false
            Log.w(TAG, "MobileAds-Init fehlgeschlagen", t)
            status = "SDK-Start fehlgeschlagen"
        }
    }

    /**
     * Darf überhaupt eine Anfrage rausgehen? Die Einwilligung steht hier
     * bewusst noch einmal, obwohl [initializeIfAllowed] sie schon prüft:
     * Nachgeladen wird jetzt auch aus dem Spiel heraus, und ein Widerruf
     * über das Datenschutz-Formular darf nicht durch die Hintertür
     * wieder Anfragen auslösen.
     */
    private fun canLoad(): Boolean = !released &&
        canServeAds() &&
        liveActivity() != null &&
        sdkReady

    // ===== Rewarded: Skin-Tagespass =====

    /**
     * Anstoß von außen: Vor dem Öffnen der Skin-Sammlung nachsehen, ob
     * sich inzwischen ein Spot laden lässt. Ohne das bliebe das
     * Tagespass-Angebot nach einem einzigen fehlgeschlagenen Ladeversuch
     * — kein Netz beim Start, "no fill" — die ganze Sitzung aus, denn
     * nachgeladen wurde bisher nur nach einem GEZEIGTEN Spot.
     */
    fun ensureRewarded() {
        loadRewarded()
    }

    private fun loadRewarded() {
        val ctx = appContext ?: return
        if (!canLoad() || rewarded != null) return
        // Kein Dauerfeuer: laufende Anfrage nicht verdoppeln, nach einem
        // Fehlschlag erst nach einer Wartezeit wieder anklopfen.
        if (!rewardedRetry.shouldStart()) return
        try {
            RewardedAd.load(
                ctx,
                rewardedId,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedRetry.onLoaded()
                        if (released || !canServeAds() || liveActivity() == null) return
                        rewarded = ad
                        rewardedReady = true
                        status = "Spot bereit"
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        handleRewardedLoadFailed(
                            message = error.message,
                            code = error.code,
                            canServe = canServeAds(),
                            activityAlive = !released && liveActivity() != null
                        )
                        Log.i(TAG, "Rewarded nicht geladen: ${error.message}")
                    }
                }
            )
        } catch (t: Throwable) {
            rewardedRetry.onFailed()
            rewarded = null
            rewardedReady = false
            status = "Spot-Ladefehler"
            Log.w(TAG, "Rewarded-Ladevorgang fehlgeschlagen", t)
        }
    }

    /**
     * Zeigt den Rewarded-Spot. [onReward] läuft nur, wenn Google die
     * Belohnung wirklich bestätigt — ein Abbruch führt zu gar nichts,
     * der Skin bleibt dann einfach gesperrt.
     */
    fun showRewarded(activity: Activity, onReward: () -> Unit) {
        if (released || !canServeAds() || !activity.isAlive()) return
        val ad = rewarded ?: return
        rewarded = null
        rewardedReady = false
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                // Nächsten Spot vorladen, damit das Angebot beim nächsten
                // Blick in die Skins wieder sofort bereitsteht.
                if (released) return
                loadRewarded()
                if (earned) onReward()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.i(TAG, "Rewarded nicht gezeigt: ${error.message}")
                if (!released) loadRewarded()
            }
        }
        try {
            ad.show(activity) { earned = true }
        } catch (t: Throwable) {
            Log.w(TAG, "Rewarded-Anzeige fehlgeschlagen", t)
            if (!released) loadRewarded()
        }
    }

    // ===== Interstitial: gelegentlich beim Game-Over =====

    private fun loadInterstitial() {
        val ctx = appContext ?: return
        if (!canLoad() || interstitial != null) return
        if (!interstitialRetry.shouldStart()) return
        try {
            InterstitialAd.load(
                ctx,
                interstitialId,
                AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        interstitialRetry.onLoaded()
                        if (released || !canServeAds() || liveActivity() == null) return
                        interstitial = ad
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        interstitialRetry.onFailed()
                        interstitial = null
                        Log.i(TAG, "Interstitial nicht geladen: ${error.message}")
                    }
                }
            )
        } catch (t: Throwable) {
            interstitialRetry.onFailed()
            interstitial = null
            Log.w(TAG, "Interstitial-Ladevorgang fehlgeschlagen", t)
        }
    }

    /**
     * Bricht ein verzögert eingeplantes Interstitial ab (z. B. wenn die
     * App in den Hintergrund geht, Werbung entfernt wurde oder die Activity
     * endet). Mit [restoreAd] bleibt die geladene Anzeige für das nächste
     * Game-Over erhalten, ohne neu geladen werden zu müssen.
     */
    fun cancelPendingInterstitial(restoreAd: Boolean = true) {
        val pending = pendingInterstitialRunnable
        pendingInterstitialRunnable = null
        if (pending != null) {
            runCatching { mainHandler.removeCallbacks(pending) }
            val ad = pendingInterstitialAd
            pendingInterstitialAd = null
            if (restoreAd && ad != null && interstitial == null && !released && enabled) {
                interstitial = ad
            }
            endInterstitialPresentation()
        } else {
            pendingInterstitialAd = null
        }
    }

    /**
     * Meldet ein Game-Over und zeigt ggf. ein Interstitial nach kurzer
     * Schutz-Verzögerung ([INTERSTITIAL_DELAY_MILLIS]), damit schnelle
     * Reflex-Taps beim Sterben nie als versehentlicher Werbeklick landen
     * (Schutz vor Invalid Traffic). Jeder Tod ist endgültig — die Häufigkeit
     * regelt allein [InterstitialGate].
     */
    fun onGameOver(activity: Activity) {
        if (released) return
        cancelPendingInterstitial(restoreAd = true)
        dismissRemoveAdsNudge()
        endInterstitialPresentation()
        if (!canServeAds() || !activity.isAlive()) return
        // Erst nachladen, dann fragen: Ein fehlgeschlagener Ladeversuch
        // (kein Netz beim Start, "no fill") hielt sonst die ganze Sitzung
        // an — geladen wurde bisher nur nach einem GEZEIGTEN Spot. Der
        // Anstoß kostet nichts, wenn schon etwas bereitliegt, und bremst
        // sich selbst (siehe [AdLoadRetry]).
        loadInterstitial()
        if (!gate.onDeathShouldShow()) return
        // Nichts da: Der Ladeversuch von eben läuft noch oder wartet. Das
        // Zeitfenster des Gates bleibt unangetastet, es wurde ja nichts
        // gezeigt.
        val ad = interstitial ?: return
        interstitial = null
        pendingInterstitialAd = ad
        beginInterstitialPresentation()
        val runnable = object : Runnable {
            override fun run() {
                if (pendingInterstitialRunnable !== this) return
                pendingInterstitialRunnable = null
                val scheduledAd = pendingInterstitialAd ?: run {
                    endInterstitialPresentation()
                    return
                }
                pendingInterstitialAd = null
                val act = liveActivity()
                if (released || !canServeAds() || act == null) {
                    if (!released && enabled && interstitial == null) {
                        interstitial = scheduledAd
                    }
                    endInterstitialPresentation()
                    return
                }
                presentInterstitial(act, scheduledAd)
            }
        }
        pendingInterstitialRunnable = runnable
        mainHandler.postDelayed(runnable, INTERSTITIAL_DELAY_MILLIS)
    }

    private fun presentInterstitial(activity: Activity, ad: InterstitialAd) {
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                if (!released) recordInterstitialShown()
            }

            override fun onAdDismissedFullScreenContent() {
                endInterstitialPresentation()
                if (!released) loadInterstitial()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.i(TAG, "Interstitial nicht gezeigt: ${error.message}")
                endInterstitialPresentation()
                if (!released) loadInterstitial()
            }
        }
        try {
            ad.show(activity)
        } catch (t: Throwable) {
            endInterstitialPresentation()
            Log.w(TAG, "Interstitial-Anzeige fehlgeschlagen", t)
            if (!released) loadInterstitial()
        }
    }

    internal fun beginInterstitialPresentation() {
        interstitialShowing = true
    }

    internal fun endInterstitialPresentation() {
        interstitialShowing = false
    }

    internal fun recordInterstitialShown() {
        gate.markShown()
        showRemoveAdsNudge = nudgeGate.onInterstitialShown()
        onInterstitialShown(gate.deathCount)
    }

    /** Blendet den aktuellen "Werbung entfernen"-Hinweis sauber aus. */
    fun dismissRemoveAdsNudge() {
        nudgeGate.dismiss()
        showRemoveAdsNudge = false
    }

    /** Übernimmt Remote-Config-Schwellen in das aktive [InterstitialGate]. */
    fun applyRemoteConfig(minDeaths: Int, minIntervalMillis: Long) {
        gate.updateConfig(minDeaths, minIntervalMillis)
        gateConfigSummary = formatGateConfig()
    }

    private fun formatGateConfig(): String =
        "${gate.minDeaths} Tode / ${gate.minIntervalMillis / 1000L}s"

    /**
     * Nach dem Kauf "Werbung entfernen": alles Geladene verwerfen und
     * nichts Neues mehr anfordern. Der Kauf wirkt damit sofort, nicht
     * erst beim nächsten App-Start.
     */
    fun disableAfterPurchase() {
        enabled = false
        cancelPendingInterstitial(restoreAd = false)
        consentGate.invalidate()
        if (!consentFlowCompleted) started = false
        endPrivacyOptions()
        rewardedReady = false
        rewarded = null
        interstitial = null
        endInterstitialPresentation()
        nudgeGate.dismiss()
        showRemoveAdsNudge = false
        if (configured) status = "aus — gekauft"
    }

    /**
     * Gegenstück zu [disableAfterPurchase]: Der Kauf wurde erstattet oder
     * storniert (siehe BillingManager.revokeMissing). Werbung darf wieder
     * laufen — sofern überhaupt IDs hinterlegt sind.
     */
    fun enableAfterRevocation() {
        when (revocationRecoveryAction(released, configured, started, consentFlowCompleted, sdkReady)) {
            RevocationRecovery.NOOP -> return
            RevocationRecovery.START_CONSENT -> {
                enabled = true
                started = false
                consentFlowCompleted = false
                start()
            }
            RevocationRecovery.LOAD_ADS -> {
                enabled = true
                updatePrivacyOptionsRequired()
                if (applyRevocationSdkReadyState(
                        canLoadNow = canLoad(),
                        consentAllowed = consentInformation?.canRequestAds() == true
                    )
                ) {
                    loadRewarded()
                    loadInterstitial()
                }
            }
            RevocationRecovery.INITIALIZE_SDK -> {
                enabled = true
                updatePrivacyOptionsRequired()
                initializeIfAllowed()
            }
        }
    }

    internal companion object {
        const val TAG = "AdsManager"
        /** Schutz-Verzögerung nach Game-Over gegen versehentliche Werbeklicks. */
        const val INTERSTITIAL_DELAY_MILLIS = 750L
        private fun monotonicMillis(): Long = System.nanoTime() / 1_000_000L
    }
}

internal enum class RevocationRecovery { NOOP, START_CONSENT, LOAD_ADS, INITIALIZE_SDK }

internal fun revocationRecoveryAction(
    released: Boolean,
    configured: Boolean,
    started: Boolean,
    consentFlowCompleted: Boolean,
    sdkReady: Boolean
): RevocationRecovery = when {
    released || !configured -> RevocationRecovery.NOOP
    !started || !consentFlowCompleted -> RevocationRecovery.START_CONSENT
    sdkReady -> RevocationRecovery.LOAD_ADS
    else -> RevocationRecovery.INITIALIZE_SDK
}

internal fun statusForSdkInitializing(
    released: Boolean,
    enabled: Boolean,
    configured: Boolean
): String? = if (!released && enabled && configured) "SDK startet" else null

internal class ConsentFlowGate {
    private var generation = 0
    private var active = false

    @Synchronized
    fun begin(): Int {
        generation++
        active = true
        return generation
    }

    @Synchronized
    fun invalidate() {
        generation++
        active = false
    }

    @Synchronized
    fun isCurrent(token: Int): Boolean = active && token == generation
}
