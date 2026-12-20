package de.robinrehbein.punkt

import de.robinrehbein.punkt.billing.BillingConnectionTracker
import de.robinrehbein.punkt.billing.BillingManager
import de.robinrehbein.punkt.billing.ConnectAction
import de.robinrehbein.punkt.billing.formatProductStatus
import de.robinrehbein.punkt.billing.normalizedFormattedPrice
import de.robinrehbein.punkt.ui.data.GameStore
import de.robinrehbein.punkt.ui.data.KeyValueEditor
import de.robinrehbein.punkt.ui.data.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingManagerTest {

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
    fun connectIsSafeNoOpWithoutActivity() {
        val store = GameStore(MemoryStore())
        val manager = BillingManager(
            activity = null,
            store = store,
            onAdsRemoved = {},
            runOnMain = { it() }
        )

        manager.connect()

        assertEquals("nicht verbunden", manager.status)
        assertNull(manager.priceLabel)
        assertNull(manager.patronPriceLabel)
    }

    @Test
    fun releaseSuppressesQueuedAndSubsequentCallbacks() {
        val store = GameStore(MemoryStore())
        val queued = ArrayDeque<() -> Unit>()
        val manager = BillingManager(
            activity = null,
            store = store,
            onAdsRemoved = {},
            runOnMain = { queued.addLast(it) }
        )

        var executedBeforeRelease = false
        var executedAfterQueuedRelease = false
        var executedAfterRelease = false

        manager.dispatchMain { executedBeforeRelease = true }
        assertEquals(1, queued.size)
        queued.removeFirst().invoke()
        assertTrue(executedBeforeRelease)

        manager.dispatchMain { executedAfterQueuedRelease = true }
        assertEquals(1, queued.size)

        manager.release()
        queued.removeFirst().invoke()
        assertFalse(executedAfterQueuedRelease)

        manager.dispatchMain { executedAfterRelease = true }
        assertTrue(queued.isEmpty())
        assertFalse(executedAfterRelease)
    }

    @Test
    fun connectAfterReleaseReEnablesDispatch() {
        val store = GameStore(MemoryStore())
        val manager = BillingManager(
            activity = null,
            store = store,
            onAdsRemoved = {},
            runOnMain = { it() }
        )

        manager.release()
        var ranWhileReleased = false
        manager.dispatchMain { ranWhileReleased = true }
        assertFalse(ranWhileReleased)

        manager.connect()
        var ranAfterConnect = false
        manager.dispatchMain { ranAfterConnect = true }
        assertTrue(ranAfterConnect)
    }

    @Test
    fun connectionTrackerHandlesRetryDisconnectAndRelease() {
        val tracker = BillingConnectionTracker()
        assertFalse(tracker.isConnected)

        assertEquals(ConnectAction.START_NEW, tracker.requestConnect())
        assertFalse(tracker.isConnected)
        assertEquals(ConnectAction.NOOP, tracker.requestConnect())

        tracker.onSetupFinished(false)
        assertFalse(tracker.isConnected)
        assertEquals(ConnectAction.START_NEW, tracker.requestConnect())

        tracker.onSetupFinished(true)
        assertTrue(tracker.isConnected)
        assertEquals(ConnectAction.QUERY_EXISTING, tracker.requestConnect())

        tracker.onDisconnected()
        assertFalse(tracker.isConnected)
        assertEquals(ConnectAction.START_NEW, tracker.requestConnect())

        tracker.onRelease()
        assertFalse(tracker.isConnected)
        assertEquals(ConnectAction.START_NEW, tracker.requestConnect())
    }

    @Test
    fun formatProductStatusCoversAllProductCombinations() {
        assertEquals(
            "Produkt remove_ads nicht in der Antwort",
            formatProductStatus(
                hasRemoveAds = false,
                removeAdsPrice = null,
                hasPatron = false,
                patronPrice = null
            )
        )
        assertEquals(
            "ohne remove_ads, Gönner 2,99 €",
            formatProductStatus(
                hasRemoveAds = false,
                removeAdsPrice = null,
                hasPatron = true,
                patronPrice = "2,99 €"
            )
        )
        assertEquals(
            "ohne remove_ads, Gönner ohne Preis",
            formatProductStatus(
                hasRemoveAds = false,
                removeAdsPrice = null,
                hasPatron = true,
                patronPrice = null
            )
        )
        assertEquals(
            "Produkt da, aber ohne Preis",
            formatProductStatus(
                hasRemoveAds = true,
                removeAdsPrice = null,
                hasPatron = false,
                patronPrice = null
            )
        )
        assertEquals(
            "Produkt da, aber ohne Preis, Gönner 2,99 €",
            formatProductStatus(
                hasRemoveAds = true,
                removeAdsPrice = null,
                hasPatron = true,
                patronPrice = "2,99 €"
            )
        )
        assertEquals(
            "kaufbar für 0,99 €, ohne Gönner-Paket",
            formatProductStatus(
                hasRemoveAds = true,
                removeAdsPrice = "0,99 €",
                hasPatron = false,
                patronPrice = null
            )
        )
        assertEquals(
            "kaufbar für 0,99 €, Gönner 2,99 €",
            formatProductStatus(
                hasRemoveAds = true,
                removeAdsPrice = "0,99 €",
                hasPatron = true,
                patronPrice = "2,99 €"
            )
        )
    }

    @Test
    fun connectionTrackerReconnectsWhenClientIsNotReady() {
        val tracker = BillingConnectionTracker()
        assertEquals(ConnectAction.START_NEW, tracker.requestConnect())
        tracker.onSetupFinished(true)
        assertTrue(tracker.isConnected)

        assertEquals(ConnectAction.QUERY_EXISTING, tracker.requestConnect(clientReady = true))
        assertEquals(ConnectAction.START_NEW, tracker.requestConnect(clientReady = false))
        assertFalse(tracker.isConnected)
        assertEquals(ConnectAction.NOOP, tracker.requestConnect(clientReady = false))
    }

    @Test
    fun normalizedFormattedPriceRejectsNullAndBlank() {
        assertNull(normalizedFormattedPrice(null))
        assertNull(normalizedFormattedPrice(""))
        assertNull(normalizedFormattedPrice("   "))
        assertEquals("0,99 €", normalizedFormattedPrice(" 0,99 € "))
    }

    @Test
    fun canLaunchFlowBlocksReleasedMissingDetailsOrDeadActivity() {
        val manager = BillingManager(
            activity = null,
            store = GameStore(MemoryStore()),
            onAdsRemoved = {},
            runOnMain = { it() }
        )

        assertTrue(manager.canLaunchFlow(hasDetails = true, activityAlive = true))
        assertFalse(manager.canLaunchFlow(hasDetails = false, activityAlive = true))
        assertFalse(manager.canLaunchFlow(hasDetails = true, activityAlive = false))

        manager.release()
        assertFalse(manager.canLaunchFlow(hasDetails = true, activityAlive = true))

        manager.connect()
        assertTrue(manager.canLaunchFlow(hasDetails = true, activityAlive = true))
    }
}
