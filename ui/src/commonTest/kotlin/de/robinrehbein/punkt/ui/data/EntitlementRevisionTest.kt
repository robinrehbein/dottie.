package de.robinrehbein.punkt.ui.data

import kotlin.test.Test
import kotlin.test.assertEquals

class EntitlementRevisionTest {

    @Test
    fun patronAndAdsChangesBumpEntitlementRevisionOnlyOnActualChange() {
        val store = GameStore(FakeKeyValueStore())
        assertEquals(0, store.entitlementRevision)

        // Setting the same default value is a no-op.
        store.patronOwned = false
        store.adsRemoved = false
        assertEquals(0, store.entitlementRevision)

        // Granting patron bumps revision once.
        store.patronOwned = true
        assertEquals(1, store.entitlementRevision)
        store.patronOwned = true
        assertEquals(1, store.entitlementRevision)

        // Granting remove_ads bumps revision once.
        store.adsRemoved = true
        assertEquals(2, store.entitlementRevision)
        store.adsRemoved = true
        assertEquals(2, store.entitlementRevision)

        // Revoking bumps revision again so live UI reacts immediately.
        store.patronOwned = false
        assertEquals(3, store.entitlementRevision)
        store.adsRemoved = false
        assertEquals(4, store.entitlementRevision)
    }
}
