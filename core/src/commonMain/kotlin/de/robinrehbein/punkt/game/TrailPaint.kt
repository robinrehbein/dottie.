package de.robinrehbein.punkt.game

/**
 * Spuren (Trails) — die fünfte Sammlung neben Skins, Kulissen, Ton-Sets
 * und Kartenrahmen. Alle Farben sind frei von Zonengrün (RGB-Abstand >= 60).
 */
enum class TrailId {
    KEINE, FUNKEN, SCHATTEN, STERNE, FEUER, EIS, BLITZ, HERZEN, REGENBOGEN, KOSMOS
}

/** Die drei Leitfarben einer Spur; was sich damit bewegt, steht in [TrailFx]. */
data class TrailStyle(
    val primary: Long,
    val secondary: Long,
    val accent: Long
)

object TrailPaint {

    val ORDER: List<TrailId> = TrailId.entries.toList()

    private val STYLES: Map<TrailId, TrailStyle> = mapOf(
        TrailId.KEINE to TrailStyle(0xFFD9D2C5, 0xFFAFA79A, 0xFFFFFFFF),
        TrailId.FUNKEN to TrailStyle(0xFFFFD847, 0xFFFF8A2B, 0xFFFFF3B8),
        TrailId.SCHATTEN to TrailStyle(0xFF7B5EA4, 0xFF422C62, 0xFFDCCCF8),
        TrailId.STERNE to TrailStyle(0xFFFFE95E, 0xFF7FD8FF, 0xFFFFFFFF),
        TrailId.FEUER to TrailStyle(0xFFFF5A24, 0xFFFFB84A, 0xFFFFF3B8),
        TrailId.EIS to TrailStyle(0xFF8CEEFF, 0xFF3F88C8, 0xFFFFFFFF),
        TrailId.BLITZ to TrailStyle(0xFFFFF3B8, 0xFFFFD23F, 0xFF70A8FF),
        TrailId.HERZEN to TrailStyle(0xFFFF6FA8, 0xFFFFC0D8, 0xFFE0306C),
        TrailId.REGENBOGEN to TrailStyle(0xFFFF5E9C, 0xFFFFC847, 0xFF4EC0CA),
        TrailId.KOSMOS to TrailStyle(0xFF7CE8FF, 0xFFFF6FD8, 0xFFFFE07A)
    )

    /**
     * Die Streifen des REGENBOGENs von außen nach innen. Ohne Grün: Das
     * gehört auf der Bahn allein der Zielzone.
     */
    val RAINBOW: LongArray = longArrayOf(
        0xFFFF4D5EL, 0xFFFF9A3CL, 0xFFFFE04DL, 0xFF4EB8FFL, 0xFFB06CFFL
    )

    fun of(id: TrailId): TrailStyle = STYLES.getValue(id)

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
