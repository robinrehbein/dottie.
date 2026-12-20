package de.robinrehbein.punkt.wear

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class WearTauntTest {

    @Test
    fun returnsEmptyForEmptyPool() {
        assertEquals("", selectWearTaunt(emptyArray(), score = 5, previousBest = 10))
    }

    @Test
    fun selectsDeterministicallyWithWrapAround() {
        val pool = arrayOf("A", "B", "C")
        assertEquals("A", selectWearTaunt(pool, score = 1, previousBest = 2))
        assertEquals("B", selectWearTaunt(pool, score = 2, previousBest = 2))
        assertEquals("C", selectWearTaunt(pool, score = 0, previousBest = 5))
    }

    @Test
    fun normalizesNegativeSumWithoutCrashing() {
        val pool = arrayOf("A", "B", "C")
        assertEquals("C", selectWearTaunt(pool, score = -1, previousBest = 0))
        assertEquals("A", selectWearTaunt(pool, score = -3, previousBest = 0))
    }

    @Test
    fun replacesGapPlaceholder() {
        val pool = arrayOf("ONLY %1\$d AWAY")
        assertEquals("ONLY 2 AWAY", selectWearTaunt(pool, score = 8, previousBest = 10))
    }

    @Test
    fun replacesGapPlaceholderWithAsciiDigitsInArabicLocale() {
        val prev = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            val pool = arrayOf("ONLY %1\$d AWAY")
            assertEquals("ONLY 2 AWAY", selectWearTaunt(pool, score = 8, previousBest = 10))
        } finally {
            Locale.setDefault(prev)
        }
    }
}
