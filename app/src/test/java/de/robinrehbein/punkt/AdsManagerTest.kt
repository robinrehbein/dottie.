package de.robinrehbein.punkt

import de.robinrehbein.punkt.ads.AdsManager
import de.robinrehbein.punkt.ads.ConsentFlowGate
import de.robinrehbein.punkt.ads.RevocationRecovery
import de.robinrehbein.punkt.ads.revocationRecoveryAction
import de.robinrehbein.punkt.ads.statusForSdkInitializing
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.KeyValueEditor
import de.robinrehbein.punkt.ui.data.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdsManagerTest {

    private class MemoryStore : KeyValueStore {
        private val map = HashMap<String, Any>()

        override fun int(key: String, fallback: Int): Int = map[key] as? Int ?: fallback
        override fun long(key: String, fallback: Long): Long = map[key] as? Long ?: fallback
        override fun boolean(key: String, fallback: Boolean): Boolean = map[key] as? Boolean ?: fallback
        override fun string(key: String): String? = map[key] as? String

        override fun edit(block: KeyValueEditor.() -> Unit) {
            val editor = object : KeyValueEditor {
                override fun putInt(key: String, value: Int) { map[key] = value }
                override fun putLong(key: String, value: Long) { map[key] = value }
                override fun putBoolean(key: String, value: Boolean) { map[key] = value }
                override fun putString(key: String, value: String) { map[key] = value }
                override fun remove(key: String) { map.remove(key) }
            }
            editor.block()
        }
    }

    @Test
    fun withoutActivityIsSafeNoOp() {
        val store = GameStore(MemoryStore())
        val manager = AdsManager(activity = null, store = store)

        assertFalse(manager.configured)
        assertFalse(manager.enabled)
        assertFalse(manager.rewardedReady)
        assertEquals("keine Activity", manager.status)

        manager.start()
        manager.ensureRewarded()
        manager.disableAfterPurchase()
        manager.enableAfterRevocation()

        assertFalse(manager.enabled)
        assertFalse(manager.rewardedReady)
        assertFalse(manager.showRemoveAdsNudge)
        assertEquals("aus — keine IDs", manager.status)
    }

    @Test
    fun shouldServeAdsRespectsEnabledAndConsent() {
        val store = GameStore(MemoryStore())
        val manager = AdsManager(activity = null, store = store)

        assertFalse(manager.shouldServeAds(consentAllowed = false))
        assertFalse(manager.shouldServeAds(consentAllowed = true))

        manager.disableAfterPurchase()
        assertFalse(manager.enabled)
        assertFalse(manager.rewardedReady)
        assertFalse(manager.showRemoveAdsNudge)
        assertFalse(manager.shouldServeAds(consentAllowed = true))
    }

    @Test
    fun recordInterstitialShownUpdatesNudgeCallbackAndClearsOnPurchase() {
        val store = GameStore(MemoryStore())
        val shownDeaths = mutableListOf<Int>()
        val manager = AdsManager(
            activity = null,
            store = store,
            onInterstitialShown = { shownDeaths += it }
        )

        manager.recordInterstitialShown()
        assertEquals(1, shownDeaths.size)
        assertFalse(manager.showRemoveAdsNudge)

        manager.recordInterstitialShown()
        assertEquals(2, shownDeaths.size)
        assertTrue(manager.showRemoveAdsNudge)

        manager.disableAfterPurchase()
        assertFalse(manager.showRemoveAdsNudge)
    }

    @Test
    fun clearOnConsentRevokedClearsNudgeAndRewardedReady() {
        val store = GameStore(MemoryStore())
        val manager = AdsManager(activity = null, store = store)

        manager.recordInterstitialShown()
        manager.recordInterstitialShown()
        assertTrue(manager.showRemoveAdsNudge)

        manager.clearOnConsentRevoked()
        assertFalse(manager.showRemoveAdsNudge)
        assertFalse(manager.rewardedReady)
    }

    @Test
    fun rewardedLoadFailureDoesNotOverwriteStatusWhenDisabledOrInactive() {
        val store = GameStore(MemoryStore())
        val manager = AdsManager(activity = null, store = store)

        manager.disableAfterPurchase()
        val purchasedStatus = manager.status
        manager.handleRewardedLoadFailed(
            message = "no fill",
            code = 3,
            canServe = false,
            activityAlive = true
        )
        assertEquals(purchasedStatus, manager.status)
        assertFalse(manager.rewardedReady)

        manager.handleRewardedLoadFailed(
            message = "no fill",
            code = 3,
            canServe = true,
            activityAlive = false
        )
        assertEquals(purchasedStatus, manager.status)

        manager.clearOnConsentRevoked()
        val revokedStatus = manager.status
        manager.handleRewardedLoadFailed(
            message = "no fill",
            code = 3,
            canServe = false,
            activityAlive = true
        )
        assertEquals(revokedStatus, manager.status)

        manager.handleRewardedLoadFailed(
            message = "no fill",
            code = 3,
            canServe = true,
            activityAlive = true
        )
        assertEquals("Spot: no fill (Code 3)", manager.status)
        assertFalse(manager.rewardedReady)
    }

    @Test
    fun consentCallbackErrorsDoNotOverwriteStatusWhenDisabledOrInactive() {
        val store = GameStore(MemoryStore())
        val manager = AdsManager(activity = null, store = store)

        manager.disableAfterPurchase()
        val purchasedStatus = manager.status

        manager.handleConsentFormError(message = "form timeout", activityAlive = true)
        assertEquals(purchasedStatus, manager.status)

        manager.handleConsentRequestError(message = "network error", activityAlive = true)
        assertEquals(purchasedStatus, manager.status)

        manager.handleConsentFormError(message = "form timeout", activityAlive = false)
        assertEquals(purchasedStatus, manager.status)

        manager.handleConsentRequestError(message = "network error", activityAlive = false)
        assertEquals(purchasedStatus, manager.status)
    }

    @Test
    fun releaseClearsTransientStateAndBlocksCallbacks() {
        val store = GameStore(MemoryStore())
        val manager = AdsManager(activity = null, store = store)

        manager.recordInterstitialShown()
        manager.recordInterstitialShown()
        assertTrue(manager.showRemoveAdsNudge)
        val statusBefore = manager.status

        manager.release()

        assertFalse(manager.rewardedReady)
        assertFalse(manager.showRemoveAdsNudge)
        assertFalse(manager.shouldServeAds(consentAllowed = true))

        manager.handleRewardedLoadFailed(
            message = "no fill",
            code = 3,
            canServe = true,
            activityAlive = true
        )
        manager.handleConsentFormError(message = "form error", activityAlive = true)
        manager.handleConsentRequestError(message = "request error", activityAlive = true)
        manager.enableAfterRevocation()

        assertEquals(statusBefore, manager.status)
        assertFalse(manager.enabled)
        assertFalse(manager.rewardedReady)
        assertFalse(manager.showRemoveAdsNudge)
    }

    @Test
    fun revocationRecoveryActionRestartsConsentWhenInterruptedMidFlight() {
        assertEquals(
            RevocationRecovery.NOOP,
            revocationRecoveryAction(
                released = true,
                configured = true,
                started = true,
                consentFlowCompleted = true,
                sdkReady = true
            )
        )
        assertEquals(
            RevocationRecovery.NOOP,
            revocationRecoveryAction(
                released = false,
                configured = false,
                started = false,
                consentFlowCompleted = false,
                sdkReady = false
            )
        )
        assertEquals(
            RevocationRecovery.START_CONSENT,
            revocationRecoveryAction(
                released = false,
                configured = true,
                started = false,
                consentFlowCompleted = false,
                sdkReady = false
            )
        )
        assertEquals(
            RevocationRecovery.START_CONSENT,
            revocationRecoveryAction(
                released = false,
                configured = true,
                started = true,
                consentFlowCompleted = false,
                sdkReady = false
            )
        )
        assertEquals(
            RevocationRecovery.INITIALIZE_SDK,
            revocationRecoveryAction(
                released = false,
                configured = true,
                started = true,
                consentFlowCompleted = true,
                sdkReady = false
            )
        )
        assertEquals(
            RevocationRecovery.LOAD_ADS,
            revocationRecoveryAction(
                released = false,
                configured = true,
                started = true,
                consentFlowCompleted = true,
                sdkReady = true
            )
        )
    }

    @Test
    fun tryBeginPrivacyOptionsPreventsConcurrentFormLaunchesAndResetsOnCleanup() {
        val manager = AdsManager(activity = null, store = GameStore(MemoryStore()))
        assertFalse(manager.tryBeginPrivacyOptions(canShow = false))

        assertTrue(manager.tryBeginPrivacyOptions(canShow = true))
        assertFalse(manager.tryBeginPrivacyOptions(canShow = true))

        manager.endPrivacyOptions()
        assertTrue(manager.tryBeginPrivacyOptions(canShow = true))

        manager.disableAfterPurchase()
        assertTrue(manager.tryBeginPrivacyOptions(canShow = true))

        manager.release()
        assertFalse(manager.tryBeginPrivacyOptions(canShow = true))
    }

    @Test
    fun consentFlowGateInvalidatesStaleAttemptsAcrossPurchaseAndRevocation() {
        val gate = ConsentFlowGate()
        val first = gate.begin()
        assertTrue(gate.isCurrent(first))

        gate.invalidate()
        assertFalse(gate.isCurrent(first))

        val second = gate.begin()
        assertTrue(gate.isCurrent(second))
        assertFalse(gate.isCurrent(first))

        gate.invalidate()
        assertFalse(gate.isCurrent(first))
        assertFalse(gate.isCurrent(second))
    }

    @Test
    fun applyRevocationSdkReadyStateUpdatesStatusForConsentDeniedAndReady() {
        val manager = AdsManager(activity = null, store = GameStore(MemoryStore()))
        manager.recordInterstitialShown()
        manager.recordInterstitialShown()
        assertTrue(manager.showRemoveAdsNudge)

        manager.disableAfterPurchase()
        assertFalse(
            manager.applyRevocationSdkReadyState(
                canLoadNow = false,
                consentAllowed = false,
                isConfigured = true
            )
        )
        assertEquals("keine Einwilligung — Werbung aus", manager.status)
        assertFalse(manager.showRemoveAdsNudge)
        assertFalse(manager.rewardedReady)

        assertTrue(
            manager.applyRevocationSdkReadyState(
                canLoadNow = true,
                consentAllowed = true,
                isConfigured = true
            )
        )
        assertEquals("SDK bereit", manager.status)

        val readyStatus = manager.status
        manager.release()
        assertFalse(
            manager.applyRevocationSdkReadyState(
                canLoadNow = false,
                consentAllowed = false,
                isConfigured = true
            )
        )
        assertEquals(readyStatus, manager.status)
    }

    @Test
    fun markSdkInitializingStatusRefreshesOnlyWhenActiveAndEnabled() {
        assertEquals("SDK startet", statusForSdkInitializing(released = false, enabled = true, configured = true))
        assertEquals(null, statusForSdkInitializing(released = true, enabled = true, configured = true))
        assertEquals(null, statusForSdkInitializing(released = false, enabled = false, configured = true))
        assertEquals(null, statusForSdkInitializing(released = false, enabled = true, configured = false))

        val manager = AdsManager(activity = null, store = GameStore(MemoryStore()))
        val before = manager.status
        manager.markSdkInitializingStatus(isConfigured = true)
        assertEquals(before, manager.status)
    }

    @Test
    fun dismissRemoveAdsNudgeHidesActiveNudgeWithoutBreakingLaterTriggers() {
        val manager = AdsManager(activity = null, store = GameStore(MemoryStore()))

        manager.recordInterstitialShown()
        assertFalse(manager.showRemoveAdsNudge)

        manager.recordInterstitialShown()
        assertTrue(manager.showRemoveAdsNudge)

        manager.dismissRemoveAdsNudge()
        assertFalse(manager.showRemoveAdsNudge)

        manager.recordInterstitialShown()
        assertFalse(manager.showRemoveAdsNudge)

        manager.recordInterstitialShown()
        assertFalse(manager.showRemoveAdsNudge)

        manager.recordInterstitialShown()
        assertTrue(manager.showRemoveAdsNudge)

        manager.dismissRemoveAdsNudge()
        assertFalse(manager.showRemoveAdsNudge)
    }

    @Test
    fun interstitialShowingClearsOnDismissConsentRevocationPurchaseAndRelease() {
        val manager = AdsManager(activity = null, store = GameStore(MemoryStore()))

        assertFalse(manager.interstitialShowing)

        manager.beginInterstitialPresentation()
        assertTrue(manager.interstitialShowing)

        manager.endInterstitialPresentation()
        assertFalse(manager.interstitialShowing)

        manager.beginInterstitialPresentation()
        manager.clearOnConsentRevoked()
        assertFalse(manager.interstitialShowing)

        manager.beginInterstitialPresentation()
        manager.disableAfterPurchase()
        assertFalse(manager.interstitialShowing)

        manager.beginInterstitialPresentation()
        manager.release()
        assertFalse(manager.interstitialShowing)
    }

    @Test
    fun cancelPendingInterstitialIsSafeNoOpWithoutPendingAdAndDelayIsConfigured() {
        val manager = AdsManager(activity = null, store = GameStore(MemoryStore()))

        assertEquals(750L, AdsManager.INTERSTITIAL_DELAY_MILLIS)
        manager.cancelPendingInterstitial(restoreAd = true)
        manager.cancelPendingInterstitial(restoreAd = false)
        assertFalse(manager.interstitialShowing)
    }
}
