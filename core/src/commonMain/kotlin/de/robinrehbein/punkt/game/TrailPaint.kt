package de.robinrehbein.punkt.game

/**
 * Schweife (Trails) — die fünfte Sammlung neben Skins, Kulissen, Ton-Sets
 * und Kartenrahmen. Alle Farben sind frei von Zonengrün (RGB-Abstand >= 60).
 */
enum class TrailId {
    KEINE, FUNKEN, SCHATTEN, STERNE, FEUER, EIS, BLITZ, HERZEN, REGENBOGEN, KOSMOS
}

enum class TrailShape {
    NONE, SPARK, GHOST, STAR, FLAME, CRYSTAL, BOLT, HEART, PRISM, NEBULA
}

data class TrailStyle(
    val shape: TrailShape,
    val primary: Long,
    val secondary: Long,
    val accent: Long,
    val steps: Int,
    val spacing: Float
)

object TrailPaint {

    val ORDER: List<TrailId> = TrailId.entries.toList()

    private val STYLES: Map<TrailId, TrailStyle> = mapOf(
        TrailId.KEINE to TrailStyle(TrailShape.NONE, 0xFFD9D2C5, 0xFFAFA79A, 0xFFFFFFFF, 0, 0f),
        TrailId.FUNKEN to TrailStyle(TrailShape.SPARK, 0xFFFFD847, 0xFFFF8A2B, 0xFFFFF3B8, 8, 0.095f),
        TrailId.SCHATTEN to TrailStyle(TrailShape.GHOST, 0xFF7B5EA4, 0xFF422C62, 0xFFDCCCF8, 7, 0.105f),
        TrailId.STERNE to TrailStyle(TrailShape.STAR, 0xFFFFE95E, 0xFF7FD8FF, 0xFFFFFFFF, 8, 0.105f),
        TrailId.FEUER to TrailStyle(TrailShape.FLAME, 0xFFFF5A24, 0xFFFFB84A, 0xFFFFF3B8, 9, 0.092f),
        TrailId.EIS to TrailStyle(TrailShape.CRYSTAL, 0xFF8CEEFF, 0xFF3F88C8, 0xFFFFFFFF, 8, 0.098f),
        TrailId.BLITZ to TrailStyle(TrailShape.BOLT, 0xFFFFF3B8, 0xFFFFD23F, 0xFF70A8FF, 7, 0.105f),
        TrailId.HERZEN to TrailStyle(TrailShape.HEART, 0xFFFF6FA8, 0xFFFFC0D8, 0xFFE0306C, 7, 0.112f),
        TrailId.REGENBOGEN to TrailStyle(TrailShape.PRISM, 0xFFFF5E9C, 0xFFFFC847, 0xFF4EC0CA, 10, 0.088f),
        TrailId.KOSMOS to TrailStyle(TrailShape.NEBULA, 0xFF7CE8FF, 0xFFFF6FD8, 0xFFFFE07A, 10, 0.092f)
    )

    fun of(id: TrailId): TrailStyle = STYLES.getValue(id)

    /** Drei Vorschaufarben für die Kachel in der Sammlung. */
    fun chips(id: TrailId): List<Long> = of(id).let { listOf(it.primary, it.secondary, it.accent) }

    /**
     * Farbe für Schritt [step] (0 = nächst am Vogel) zur Zeit [elapsed].
     * Für [TrailId.REGENBOGEN] wird der Grünbereich (70..155°) übersprungen.
     */
    fun stepColor(id: TrailId, step: Int, elapsed: Float): Long {
        val style = of(id)
        return when (id) {
            TrailId.REGENBOGEN -> {
                var h = ((elapsed * 120f) + step * 38f) % 275f
                if (h < 0f) h += 275f
                if (h >= 70f) h += 85f
                SkinPaint.hsl(h, 0.85f, 0.60f)
            }
            TrailId.KOSMOS -> when (step % 3) {
                0 -> style.primary
                1 -> style.secondary
                else -> style.accent
            }
            else -> if (step == 0) style.accent else if (step % 2 == 1) style.primary else style.secondary
        }
    }

    /**
     * Freischalt-Schwellen (bewusst kollisionsfrei gegenüber allen Ton-Sets).
     */
    fun isUnlocked(id: TrailId, stats: SkinStats): Boolean = when (id) {
        TrailId.KEINE -> true
        TrailId.FUNKEN -> stats.runCount >= 15
        TrailId.SCHATTEN -> stats.bestPerfectStreak >= 5
        TrailId.STERNE -> stats.bestScore >= 35
        TrailId.FEUER -> stats.totalPerfects >= 100
        TrailId.EIS -> stats.daysPlayed >= 14
        TrailId.BLITZ -> stats.totalBlindHits >= 15
        TrailId.HERZEN -> stats.dailyRuns >= 10
        TrailId.REGENBOGEN -> stats.totalScore >= 15_000
        TrailId.KOSMOS -> stats.totalPerfects >= 2_000
    }

    fun unlockedCount(stats: SkinStats): Int = TrailId.entries.count { isUnlocked(it, stats) }

    fun fromName(name: String?): TrailId =
        TrailId.entries.firstOrNull { it.name == name } ?: TrailId.KEINE
}
