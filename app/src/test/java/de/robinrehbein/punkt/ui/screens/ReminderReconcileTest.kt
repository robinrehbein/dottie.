package de.robinrehbein.punkt.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderReconcileTest {

    @Test
    fun schedulesWhenEnabledAndPermitted() {
        var scheduled = 0
        var revoked = 0
        reconcileReminderPreference(
            enabled = true,
            canNotify = true,
            onSchedule = { scheduled++ },
            onRevoke = { revoked++ }
        )
        assertEquals(1, scheduled)
        assertEquals(0, revoked)
    }

    @Test
    fun revokesWhenEnabledAndPermissionMissing() {
        var scheduled = 0
        var revoked = 0
        reconcileReminderPreference(
            enabled = true,
            canNotify = false,
            onSchedule = { scheduled++ },
            onRevoke = { revoked++ }
        )
        assertEquals(0, scheduled)
        assertEquals(1, revoked)
    }

    @Test
    fun doesNothingWhenDisabled() {
        var scheduled = 0
        var revoked = 0
        reconcileReminderPreference(
            enabled = false,
            canNotify = true,
            onSchedule = { scheduled++ },
            onRevoke = { revoked++ }
        )
        reconcileReminderPreference(
            enabled = false,
            canNotify = false,
            onSchedule = { scheduled++ },
            onRevoke = { revoked++ }
        )
        assertEquals(0, scheduled)
        assertEquals(0, revoked)
    }

    @Test
    fun resolveReminderPermissionResultRequiresBothGrantedAndCanNotify() {
        var scheduled = 0
        var cancelled = 0

        assertEquals(
            true,
            resolveReminderPermissionResult(true, true, { scheduled++ }, { cancelled++ })
        )
        assertEquals(1, scheduled)
        assertEquals(0, cancelled)

        assertEquals(
            false,
            resolveReminderPermissionResult(true, false, { scheduled++ }, { cancelled++ })
        )
        assertEquals(
            false,
            resolveReminderPermissionResult(false, true, { scheduled++ }, { cancelled++ })
        )
        assertEquals(
            false,
            resolveReminderPermissionResult(false, false, { scheduled++ }, { cancelled++ })
        )
        assertEquals(1, scheduled)
        assertEquals(3, cancelled)
    }

    @Test
    fun shouldDismissReminderOnStartHandlesPastPresentAndBackwardClockSkew() {
        val today = 20_500L
        assertFalse(shouldDismissReminderOnStart(Long.MIN_VALUE, today))
        assertFalse(shouldDismissReminderOnStart(today - 1L, today))
        assertTrue(shouldDismissReminderOnStart(today, today))
        assertTrue(shouldDismissReminderOnStart(today + 1L, today))
    }

    @Test
    fun shouldDismissReminderOnSyncRequiresRevisionAndTodayOrLaterDaily() {
        val today = 20_500L
        assertFalse(shouldDismissReminderOnSync(syncRevision = 0, dailyDay = today, today = today))
        assertFalse(shouldDismissReminderOnSync(syncRevision = 0, dailyDay = today + 1L, today = today))
        assertFalse(shouldDismissReminderOnSync(syncRevision = 1, dailyDay = Long.MIN_VALUE, today = today))
        assertFalse(shouldDismissReminderOnSync(syncRevision = 1, dailyDay = today - 1L, today = today))
        assertTrue(shouldDismissReminderOnSync(syncRevision = 1, dailyDay = today, today = today))
        assertTrue(shouldDismissReminderOnSync(syncRevision = 2, dailyDay = today + 1L, today = today))
    }
}
