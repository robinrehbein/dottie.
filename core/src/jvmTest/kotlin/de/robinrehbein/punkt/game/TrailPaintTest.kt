package de.robinrehbein.punkt.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class TrailPaintTest {

    private val zoneGreens = listOf(0xFF74BF2EL, 0xFF9DE85AL)

    private fun distance(a: Long, b: Long): Float {
        var sum = 0f
        for (shift in intArrayOf(16, 8, 0)) {
            val d = (((a shr shift) and 0xFF) - ((b shr shift) and 0xFF)).toFloat()
            sum += d * d
        }
        return sqrt(sum)
    }

    @Test
    fun `KEINE ist immer offen, alle anderen genau an ihrer Schwelle`() {
        val empty = SkinStats(0, 0, 0)
        assertTrue(TrailPaint.isUnlocked(TrailId.KEINE, empty))
        TrailId.entries.filter { it != TrailId.KEINE }.forEach {
            assertFalse("$it darf leer nicht offen sein", TrailPaint.isUnlocked(it, empty))
        }
        assertEquals(1, TrailPaint.unlockedCount(empty))

        val max = SkinStats(
            bestScore = 999,
            bestPerfectStreak = 99,
            bestDailyStreak = 99,
            runCount = 9_999,
            totalScore = 999_999,
            daysPlayed = 365,
            monthsPlayed = 12,
            totalPerfects = 9_999,
            totalBlindHits = 999,
            dailyRuns = 365
        )
        assertEquals(TrailId.entries.size, TrailPaint.unlockedCount(max))
    }

    @Test
    fun `alle Schweif-Farben sind deckend und fern vom Zonengrün`() {
        TrailId.entries.forEach { id ->
            val style = TrailPaint.of(id)
            TrailPaint.chips(id).forEach { color ->
                assertEquals("$id nicht deckend", 0xFFL, (color shr 24) and 0xFF)
                zoneGreens.forEach { z ->
                    assertTrue(
                        "$id Farbe ${color.toString(16)} zu nah an Zielzone: ${distance(color, z)}",
                        distance(color, z) >= 60f
                    )
                }
            }
            for (step in 0 until maxOf(1, style.steps)) {
                for (t in 0..20) {
                    val c = TrailPaint.stepColor(id, step, t * 0.25f)
                    assertEquals("$id step $step nicht deckend", 0xFFL, (c shr 24) and 0xFF)
                    zoneGreens.forEach { z ->
                        assertTrue(
                            "$id step $step t=${t * 0.25f} Farbe ${c.toString(16)} zu nah an Zone: ${distance(c, z)}",
                            distance(c, z) >= 60f
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `fromName faellt auf KEINE zurueck`() {
        TrailId.entries.forEach { assertEquals(it, TrailPaint.fromName(it.name)) }
        assertEquals(TrailId.KEINE, TrailPaint.fromName(null))
        assertEquals(TrailId.KEINE, TrailPaint.fromName("UNBEKANNT"))
    }
}
