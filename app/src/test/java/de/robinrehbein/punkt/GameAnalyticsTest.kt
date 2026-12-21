package de.robinrehbein.punkt

import de.robinrehbein.punkt.analytics.analyticsStorageGranted
import de.robinrehbein.punkt.analytics.shouldActivateStoredConsent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameAnalyticsTest {

    @Test
    fun storedConsentOnlyActivatesWhenExplicitlyGranted() {
        assertFalse(shouldActivateStoredConsent(null))
        assertFalse(shouldActivateStoredConsent(false))
        assertTrue(shouldActivateStoredConsent(true))
    }

    @Test
    fun analyticsStorageMirrorsConsentFlag() {
        assertFalse(analyticsStorageGranted(false))
        assertTrue(analyticsStorageGranted(true))
    }
}
