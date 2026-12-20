package de.robinrehbein.punkt.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class GameHapticsTest {

    @Test
    fun cachesPresentHardwareLazilyAndOnce() {
        var fetchCalls = 0
        var checkCalls = 0
        val vibrator = Any()
        val cache = CachedVibrator(
            fetch = {
                fetchCalls++
                vibrator
            },
            hasHardware = {
                checkCalls++
                true
            }
        )

        assertEquals(0, fetchCalls)
        assertEquals(0, checkCalls)

        assertSame(vibrator, cache.getOrNull())
        assertSame(vibrator, cache.getOrNull())
        assertEquals(1, fetchCalls)
        assertEquals(1, checkCalls)
    }

    @Test
    fun cachesNullAndMissingHardwareOnce() {
        var nullFetchCalls = 0
        var nullCheckCalls = 0
        val nullCache = CachedVibrator<Any>(
            fetch = {
                nullFetchCalls++
                null
            },
            hasHardware = {
                nullCheckCalls++
                true
            }
        )
        assertNull(nullCache.getOrNull())
        assertNull(nullCache.getOrNull())
        assertEquals(1, nullFetchCalls)
        assertEquals(0, nullCheckCalls)

        var absentFetchCalls = 0
        var absentCheckCalls = 0
        val absentCache = CachedVibrator(
            fetch = {
                absentFetchCalls++
                Any()
            },
            hasHardware = {
                absentCheckCalls++
                false
            }
        )
        assertNull(absentCache.getOrNull())
        assertNull(absentCache.getOrNull())
        assertEquals(1, absentFetchCalls)
        assertEquals(1, absentCheckCalls)
    }

    @Test
    fun cachesFailureFromFetchOrHardwareCheckOnce() {
        var fetchThrowCalls = 0
        val fetchThrowCache = CachedVibrator<Any>(
            fetch = {
                fetchThrowCalls++
                throw SecurityException("no vibrator access")
            },
            hasHardware = { true }
        )
        assertNull(fetchThrowCache.getOrNull())
        assertNull(fetchThrowCache.getOrNull())
        assertEquals(1, fetchThrowCalls)

        var checkThrowCalls = 0
        val checkThrowCache = CachedVibrator(
            fetch = { Any() },
            hasHardware = {
                checkThrowCalls++
                throw IllegalStateException("binder dead")
            }
        )
        assertNull(checkThrowCache.getOrNull())
        assertNull(checkThrowCache.getOrNull())
        assertEquals(1, checkThrowCalls)
    }
}
