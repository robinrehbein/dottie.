package de.robinrehbein.punkt.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.robinrehbein.punkt.BuildConfig
import de.robinrehbein.punkt.ads.AdsManager
import de.robinrehbein.punkt.ads.RemoteAdConfig
import de.robinrehbein.punkt.analytics.GameAnalytics
import de.robinrehbein.punkt.billing.BillingManager
import de.robinrehbein.punkt.game.GameAudio
import de.robinrehbein.punkt.game.GameHaptics
import de.robinrehbein.punkt.notify.DailyReminder
import de.robinrehbein.punkt.play.Leaderboards
import de.robinrehbein.punkt.review.ReviewGate
import de.robinrehbein.punkt.review.ReviewManager
import de.robinrehbein.punkt.share.ScoreCard
import de.robinrehbein.punkt.R
import de.robinrehbein.punkt.sync.StatsSync
import de.robinrehbein.punkt.ui.data.AndroidKeyValueStore
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.PublicLeaderboardClient
import de.robinrehbein.punkt.ui.data.deviceCalendar
import de.robinrehbein.punkt.ui.platform.PlatformHooks
import de.robinrehbein.punkt.ui.platform.Telemetry
import de.robinrehbein.punkt.ui.resources.Res
import de.robinrehbein.punkt.ui.resources.share_chooser
import org.jetbrains.compose.resources.stringResource

/**
 * Die Android-Schale um [GameScreen].
 *
 * Das Spiel selbst steht seit v2.24 in `:ui` und laeuft dort auf beiden
 * Plattformen. Hier bleibt nur, was es auf dem iPhone nicht gibt:
 * Werbung, Kauf, Bestenlisten, der Abgleich mit der Uhr, die
 * Benachrichtigungs-Berechtigung und das Teilen — plus die drei Dienste,
 * die Android anders baut (Speicher, Klang, Haptik).
 *
 * Diese Datei ist die einzige der Oberflaeche, die noch `Activity` und
 * `LocalLifecycleOwner` kennt. Genau das war der Sinn der Uebung.
 */
@Composable
fun TimingGameScreen(
    modifier: Modifier = Modifier,
    openedFromReminder: String? = null,
    reminderLaunchSeq: Int = 0
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val keyValueStore = remember { AndroidKeyValueStore(context) }
    val store = remember { GameStore(keyValueStore) }
    // Der Titel des Share-Dialogs steht seit v2.26 bei den anderen
    // Karten-Texten in :ui — gelesen wird er hier, weil nur Android
    // ueberhaupt einen Chooser hat.
    val chooserTitle = stringResource(Res.string.share_chooser)
    val sounds = remember { GameAudio(context, initialSet = store.selectedSound) }
    val feedback = remember { GameHaptics(context) }

    // Nutzungsstatistik: ohne Firebase-Projekt komplett inaktiv, mit
    // Projekt erst nach der Einwilligung im Spiel (siehe GameAnalytics).
    val analytics = remember { GameAnalytics(context, store) }
    LaunchedEffect(Unit) { analytics.applyStoredConsent() }
    LaunchedEffect(store.syncRevision) {
        val today = deviceCalendar().epochDay
        if (shouldDismissReminderOnSync(store.syncRevision, store.dailyDayAsOf(today), today)) {
            DailyReminder.dismissNotification(context)
        }
    }

    val leaderboards = remember { Leaderboards(activity) }
    val publicLeaderboard = remember {
        PublicLeaderboardClient(
            store = store,
            platform = "android",
            projectId = context.getString(R.string.project_id)
                .ifBlank { PublicLeaderboardClient.DEFAULT_FIREBASE_PROJECT_ID },
            apiKey = context.getString(R.string.google_api_key)
                .ifBlank { PublicLeaderboardClient.DEFAULT_FIREBASE_API_KEY }
        )
    }
    // Werbung, Remote Config, In-App-Review und Kauf haengen an der
    // Activity bzw. Play-Diensten — ohne IDs/Play-Store komplett harmlos.
    val ads = remember {
        AdsManager(
            activity = activity,
            store = store,
            onInterstitialShown = { deaths ->
                analytics.log(Telemetry.adInterstitialShown(deaths))
            }
        )
    }
    val remoteAdConfig = remember {
        RemoteAdConfig(context) { minDeaths, minIntervalMillis ->
            ads.applyRemoteConfig(minDeaths, minIntervalMillis)
        }
    }
    val statsSync = remember {
        StatsSync(
            context = context,
            // Erst die Uhr klären: Ein fremder Stand darf sich nie mit einem
            // mischen, der gleich beiseitegelegt oder zurückgeholt wird.
            read = {
                store.settleClock(deviceCalendar().epochDay)
                store.syncState()
            },
            write = {
                store.settleClock(deviceCalendar().epochDay)
                store.applySync(it)
            }
        )
    }
    val billing = remember {
        BillingManager(
            activity = activity,
            store = store,
            onAdsRemoved = { ads.disableAfterPurchase() },
            onPatronOwned = { statsSync.pullAndPublish() },
            onAdsRestored = { ads.enableAfterRevocation() },
            onPurchaseCompleted = { productId ->
                analytics.log(Telemetry.iapPurchased(productId))
            }
        )
    }
    val reviewGate = remember { ReviewGate(keyValueStore) }
    val reviewManager = remember {
        ReviewManager(
            activity = activity,
            prefs = keyValueStore,
            onReviewRequested = { trigger ->
                analytics.log(Telemetry.reviewRequested(trigger))
            },
            gate = reviewGate
        )
    }

    // Ab Android 13 braucht die Erinnerung die Notification-Permission.
    // Der Rueckruf traegt das Ergebnis zurueck in den Bildschirm: Ein
    // aktivierter Schalter ohne Zustellung waere eine Luege.
    val pendingReminder = remember { PendingReminderCallback() }
    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val active = resolveReminderPermissionResult(
            granted = granted,
            canNotify = DailyReminder.canNotify(context),
            onSchedule = { DailyReminder.schedule(context) },
            onCancel = { DailyReminder.cancel(context) }
        )
        pendingReminder.complete(active)
    }

    LaunchedEffect(Unit) { leaderboards.connect() }
    LaunchedEffect(Unit) {
        remoteAdConfig.fetch()
        ads.start()
    }
    DisposableEffect(Unit) {
        onDispose {
            pendingReminder.clear()
            leaderboards.release()
            remoteAdConfig.release()
            ads.release()
            reviewManager.release()
            billing.release()
        }
    }

    // Der Abgleich haengt am Lebenszyklus statt an der Composition: Beim
    // Zurueckkehren in die App soll er neu ziehen, und im Hintergrund
    // soll kein Listener offen bleiben.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    statsSync.start()
                    billing.connect()
                    leaderboards.refreshAuth()
                    reconcileReminderPreference(
                        enabled = store.reminderEnabled,
                        canNotify = DailyReminder.canNotify(context),
                        onSchedule = { DailyReminder.schedule(context) },
                        onRevoke = {
                            DailyReminder.cancel(context)
                            store.reminderEnabled = false
                        }
                    )
                    val today = deviceCalendar().epochDay
                    if (shouldDismissReminderOnStart(store.dailyDayAsOf(today), today)) {
                        DailyReminder.dismissNotification(context)
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    ads.cancelPendingInterstitial(restoreAd = true)
                    statsSync.stop()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            statsSync.stop()
        }
    }

    GameScreen(
        store = store,
        sounds = sounds,
        feedback = feedback,
        publicLeaderboard = publicLeaderboard,
        modifier = modifier,
        hooks = PlatformHooks(
            adsEnabled = ads.enabled,
            onRunEnded = { activity?.let { ads.onGameOver(it) } },
            rewardedReady = ads.rewardedReady,
            onSkinsOpened = { ads.ensureRewarded() },
            onWatchAdFor = { _, onEarned ->
                activity?.let { ads.showRewarded(it) { onEarned() } }
            },
            onWatchAdForScene = { _, onEarned ->
                activity?.let { ads.showRewarded(it) { onEarned() } }
            },
            onWatchAdForSound = { _, onEarned ->
                activity?.let { ads.showRewarded(it) { onEarned() } }
            },
            onWatchAdForTrail = { _, onEarned ->
                activity?.let { ads.showRewarded(it) { onEarned() } }
            },
            // Derselbe belohnte Spot wie beim Tagespass, nur eine andere
            // Belohnung: ein Serien-Joker statt eines geliehenen Skins.
            onWatchAdForJoker = { onEarned ->
                activity?.let { ads.showRewarded(it) { onEarned() } }
            },
            onRewardedNeeded = { ads.ensureRewarded() },
            showRemoveAdsNudge = ads.showRemoveAdsNudge,
            onDismissRemoveAdsNudge = { ads.dismissRemoveAdsNudge() },
            privacyVisible = ads.enabled && ads.privacyOptionsRequired,
            onPrivacy = { activity?.let { ads.showPrivacyOptions(it) } },
            removeAdsPrice = if (ads.enabled) billing.priceLabel else null,
            onRemoveAds = { activity?.let { billing.purchase(it) } },
            patronPrice = billing.patronPriceLabel,
            onPatron = { activity?.let { billing.purchasePatron(it) } },
            leaderboardAvailable = leaderboards.available,
            playGamesConfigured = leaderboards.configured,
            onShowLeaderboard = {
                leaderboards.signInAndShow(
                    bestScore = store.bestScore,
                    dailyBest = store.dailyBestFor(deviceCalendar().epochDay)
                )
            },
            onSubmitBest = { leaderboards.submitBest(it) },
            onSubmitDaily = {
                DailyReminder.dismissNotification(context)
                leaderboards.submitDaily(it)
            },
            onPublishSync = { statsSync.publish() },
            reminderSupported = true,
            setReminder = { wanted, onResult ->
                when {
                    !wanted -> {
                        pendingReminder.clear()
                        DailyReminder.cancel(context)
                        onResult(false)
                    }
                    Build.VERSION.SDK_INT >= 33 && DailyReminder.needsPermission(context) -> {
                        pendingReminder.set(onResult)
                        try {
                            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } catch (_: Throwable) {
                            DailyReminder.cancel(context)
                            pendingReminder.complete(false)
                        }
                    }
                    !DailyReminder.canNotify(context) -> {
                        DailyReminder.cancel(context)
                        onResult(false)
                    }
                    else -> {
                        DailyReminder.schedule(context)
                        onResult(true)
                    }
                }
            },
            onSyncReminder = { onResult ->
                reconcileReminderPreference(
                    enabled = store.reminderEnabled,
                    canNotify = DailyReminder.canNotify(context),
                    onSchedule = {},
                    onRevoke = {
                        DailyReminder.cancel(context)
                        store.reminderEnabled = false
                    }
                )
                onResult(store.reminderEnabled)
            },
            // Gezeichnet ist die Karte da schon (in :ui, fuer beide
            // Plattformen) — hier bleibt nur, was wirklich nur Android
            // kann: PNG in den Cache, FileProvider, ACTION_SEND.
            analyticsSupported = analytics.available,
            setAnalyticsConsent = { analytics.setConsent(it) },
            onAnalytics = { analytics.log(it) },
            openedFromReminder = openedFromReminder,
            openedFromReminderSeq = reminderLaunchSeq,
            onRunMilestone = { score, newRecord, dailyStreak, runCount ->
                if (shouldRequestReviewAfterRun(ads.interstitialShowing)) {
                    reviewManager.onRunMilestone(score, newRecord, dailyStreak, runCount)
                }
            },
            onShare = { anfrage ->
                ScoreCard.share(context, anfrage.image, anfrage.text, chooserTitle)
            },
            diagnostics = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                "WERBUNG: ${ads.status}\n" +
                "REMOTE CONFIG: ${remoteAdConfig.status} (${ads.gateConfigSummary})\n" +
                "KAUF: ${billing.status}\n" +
                "REVIEW: ${reviewGate.requestCount}/${ReviewGate.MAX_REQUESTS}\n" +
                "PLAY GAMES: ${leaderboards.status}\n" +
                "STATISTIK: ${if (!analytics.available) "aus (kein Projekt)" else if (store.analyticsConsent == true) "an" else "ohne Einwilligung"}"
        )
    )
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    var steps = 0
    while (current is ContextWrapper && current !is Activity && steps++ < MAX_CONTEXT_UNWRAP_DEPTH) {
        val next = current.baseContext
        if (next == null || next === current) return null
        current = next
    }
    return current as? Activity
}

private const val MAX_CONTEXT_UNWRAP_DEPTH = 32

internal fun shouldDismissReminderOnStart(dailyDay: Long, today: Long): Boolean =
    dailyDay >= today

internal fun shouldDismissReminderOnSync(syncRevision: Int, dailyDay: Long, today: Long): Boolean =
    syncRevision > 0 && shouldDismissReminderOnStart(dailyDay, today)

internal fun shouldRequestReviewAfterRun(interstitialShowing: Boolean): Boolean =
    !interstitialShowing

internal fun reconcileReminderPreference(
    enabled: Boolean,
    canNotify: Boolean,
    onSchedule: () -> Unit,
    onRevoke: () -> Unit
) {
    if (!enabled) return
    if (canNotify) onSchedule() else onRevoke()
}

internal fun resolveReminderPermissionResult(
    granted: Boolean,
    canNotify: Boolean,
    onSchedule: () -> Unit,
    onCancel: () -> Unit
): Boolean = if (granted && canNotify) {
    onSchedule()
    true
} else {
    onCancel()
    false
}

internal class PendingReminderCallback {
    private var pending: ((Boolean) -> Unit)? = null

    fun set(onResult: (Boolean) -> Unit) {
        pending = onResult
    }

    fun complete(granted: Boolean) {
        val callback = pending
        pending = null
        callback?.invoke(granted)
    }

    fun clear() {
        pending = null
    }
}
