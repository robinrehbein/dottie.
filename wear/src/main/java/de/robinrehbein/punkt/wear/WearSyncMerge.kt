package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.GamePhase
import de.robinrehbein.punkt.game.SceneId
import de.robinrehbein.punkt.game.ScenePaint
import de.robinrehbein.punkt.game.SoundBank
import de.robinrehbein.punkt.game.SoundSetId
import de.robinrehbein.punkt.game.SyncState
import de.robinrehbein.punkt.game.TrailId
import de.robinrehbein.punkt.game.TrailPaint

/**
 * Die Rechnung hinter [WearGameController.applySync], herausgezogen aus
 * den Prefs: Aus dem eigenen und dem hereingereichten Stand entstehen die
 * Stände, gegen die ein per Abgleich gewählter Skin geprüft wird.
 *
 * Zahlen wachsen nur (Maximum), Masken werden verodert — dieselbe Regel
 * wie SyncState.mergedWith in :core. Ein Monat oder ein Saison-Skin, den
 * nur eine Seite gesehen hat, darf beim Zusammenführen nicht
 * verlorengehen.
 */
internal object WearSyncMerge {

    fun mergedDaily(before: SyncState, incoming: SyncState): SyncState =
        before.mergedWith(incoming)

    /**
     * [patronOwned] kommt NICHT aus dem Austauschformat: Der Gönner-Kauf
     * hängt am Google-Konto und wird auf der Uhr über Play selbst
     * ermittelt (siehe [WearPatron]). Ein mitgeschicktes Flag wäre
     * fälschbar — hier gilt deshalb allein der lokale Spiegel.
     */
    fun skinStats(
        before: SyncState,
        incoming: SyncState,
        patronOwned: Boolean
    ): WearDotSkin.Stats {
        val dailyMerged = mergedDaily(before, incoming)
        return WearDotSkin.Stats(
            bestScore = maxOf(before.bestScore, incoming.bestScore),
            bestPerfectStreak = maxOf(before.bestPerfectStreak, incoming.bestPerfectStreak),
            // Die Daily-Serie zählt hier mit ihrem BESTWERT, nicht mit dem
            // laufenden Stand: Der fällt nach einer Lücke auf 1 zurück und
            // würde einen längst verdienten AURORA wieder wegnehmen. Dass der
            // Bestwert auch bei einer Gegenseite ohne dieses Feld nie unter
            // deren laufende Serie rutscht, stellt StatsSync beim Lesen sicher.
            bestDailyStreak = maxOf(
                before.bestDailyStreak,
                incoming.bestDailyStreak,
                dailyMerged.bestDailyStreak
            ),
            runCount = maxOf(before.runCount, incoming.runCount),
            totalScore = maxOf(before.totalScore, incoming.totalScore),
            daysPlayed = maxOf(before.daysPlayed, incoming.daysPlayed),
            // Stats will die ANZAHL verschiedener Monate, gespeichert ist die
            // Maske — also erst verodern, dann die Bits zählen.
            monthsPlayed = Integer.bitCount(before.monthsPlayed or incoming.monthsPlayed),
            // Aus dem Zusammengeführten: Die Tage beider Geräte zusammen
            // können den Saison-Skin gerade erst verdient haben.
            seasonEarned = dailyMerged.seasonEarned,
            patronOwned = patronOwned,
            // Die Besitz-Menge der Welten wird vereinigt, wie in
            // SyncState.mergedWith: Eine STADT, die das Telefon aus dem
            // Bestand behält, darf die Uhr nicht an der neuen Schwelle
            // abweisen.
            ownedScenes = before.ownedScenes + incoming.ownedScenes,
            missionsDone = maxOf(before.missionsDone, incoming.missionsDone),
            totalPerfects = maxOf(before.totalPerfects, incoming.totalPerfects),
            totalBlindHits = maxOf(before.totalBlindHits, incoming.totalBlindHits),
            dailyRuns = maxOf(before.dailyRuns, incoming.dailyRuns)
        )
    }

    fun skinToAdopt(
        before: SyncState,
        incoming: SyncState,
        patronOwned: Boolean,
        localChangedAt: Long = before.skinChangedAt
    ): WearDotSkin? {
        if (incoming.skin.isBlank() || incoming.skinChangedAt <= localChangedAt) return null
        val skin = WearDotSkin.entries.firstOrNull { it.name == incoming.skin } ?: return null
        val merged = skinStats(before, incoming, patronOwned)
        return if (skin.isUnlocked(merged)) skin else null
    }

    /**
     * Welche Kulisse applySync übernehmen soll — null heißt: keine, der
     * bestehende Stand (samt Zeitstempel) bleibt stehen. Gleiche Regel wie
     * beim Skin: Nur eine WIRKLICH neuere Wahl schlägt die bestehende, und
     * nur wenn die zusammengeführten Stände sie hergeben.
     *
     * Geprüft wird gegen die zusammengeführten Stände: Für WELTRAUM
     * ("alle anderen Welten gesammelt") zählen dieselben Achsen wie bei
     * den Skins, und die Uhr kennt sie hier oft eher, als die eigenen
     * Prefs sie schon zeigen. Die Besitz-Menge beider Seiten zählt mit
     * (Bestandsschutz der Welten-Leiter).
     */
    fun sceneToAdopt(
        before: SyncState,
        incoming: SyncState,
        patronOwned: Boolean,
        localChangedAt: Long = before.sceneChangedAt
    ): SceneId? {
        if (incoming.scene.isBlank() || incoming.sceneChangedAt <= localChangedAt) return null
        val scene = SceneId.entries.firstOrNull { it.name == incoming.scene } ?: return null
        val merged = skinStats(before, incoming, patronOwned).toSkinStats()
        return if (ScenePaint.isUnlocked(scene, merged)) scene else null
    }

    /**
     * Welches Ton-Set applySync übernehmen soll — dieselbe Regel wie bei
     * der Welt: nur eine wirklich neuere Wahl, und nur wenn sie mit den
     * zusammengeführten Ständen verdient ist. null heißt: nichts
     * übernehmen, Zeitstempel bleibt stehen.
     */
    fun soundToAdopt(
        before: SyncState,
        incoming: SyncState,
        patronOwned: Boolean,
        localChangedAt: Long = before.soundChangedAt
    ): SoundSetId? {
        if (incoming.sound.isBlank() || incoming.soundChangedAt <= localChangedAt) return null
        val set = SoundSetId.entries.firstOrNull { it.name == incoming.sound } ?: return null
        val merged = skinStats(before, incoming, patronOwned).toSkinStats()
        return if (SoundBank.isUnlocked(set, merged)) set else null
    }

    fun trailToAdopt(
        before: SyncState,
        incoming: SyncState,
        patronOwned: Boolean,
        localChangedAt: Long = before.trailChangedAt
    ): TrailId? {
        if (incoming.trail.isBlank() || incoming.trailChangedAt <= localChangedAt) return null
        val trail = TrailId.entries.firstOrNull { it.name == incoming.trail } ?: return null
        val merged = skinStats(before, incoming, patronOwned).toSkinStats()
        return if (TrailPaint.isUnlocked(trail, merged)) trail else null
    }

    fun leaderboardNameToAdopt(
        incoming: SyncState,
        localChangedAt: Long
    ): String? {
        if (incoming.leaderboardName.isBlank() || incoming.leaderboardNameChangedAt <= localChangedAt) return null
        return incoming.leaderboardName.trim()
    }

    fun nextSelectionTimestamp(nowMillis: Long, previousStamp: Long): Long {
        val floor = nowMillis.coerceAtLeast(1L)
        val next = if (previousStamp >= Long.MAX_VALUE) Long.MAX_VALUE else previousStamp.coerceAtLeast(0L) + 1L
        return maxOf(floor, next)
    }

    fun shareableSkin(skin: WearDotSkin, stats: WearDotSkin.Stats, changedAt: Long): Pair<String, Long> =
        if (skin.isUnlocked(stats)) skin.name to changedAt.coerceAtLeast(0L) else "" to 0L

    fun shareableScene(scene: SceneId, stats: WearDotSkin.Stats, changedAt: Long): Pair<String, Long> =
        if (ScenePaint.isUnlocked(scene, stats.toSkinStats())) scene.name to changedAt.coerceAtLeast(0L) else "" to 0L

    fun shareableSound(sound: SoundSetId, stats: WearDotSkin.Stats, changedAt: Long): Pair<String, Long> =
        if (SoundBank.isUnlocked(sound, stats.toSkinStats())) sound.name to changedAt.coerceAtLeast(0L) else "" to 0L

    fun shareableTrail(trail: TrailId, stats: WearDotSkin.Stats, changedAt: Long): Pair<String, Long> =
        if (TrailPaint.isUnlocked(trail, stats.toSkinStats())) trail.name to changedAt.coerceAtLeast(0L) else "" to 0L

    data class RecordReconciliation(
        val recordCelebrated: Boolean,
        val isNewRecord: Boolean,
        val recomputeTaunt: Boolean
    )

    fun reconcileRecordState(
        phase: GamePhase,
        runScore: Int,
        previousBestScore: Int,
        syncedBestScore: Int,
        recordCelebrated: Boolean,
        isNewRecord: Boolean
    ): RecordReconciliation = when (phase) {
        GamePhase.RUNNING -> RecordReconciliation(
            recordCelebrated = if (syncedBestScore >= runScore) false else recordCelebrated,
            isNewRecord = isNewRecord,
            recomputeTaunt = false
        )
        GamePhase.DYING, GamePhase.OVER -> {
            val superseded = syncedBestScore > runScore
            RecordReconciliation(
                recordCelebrated = recordCelebrated,
                isNewRecord = if (superseded) false else isNewRecord,
                recomputeTaunt = superseded && (isNewRecord || syncedBestScore > previousBestScore)
            )
        }
        GamePhase.READY -> RecordReconciliation(
            recordCelebrated = false,
            isNewRecord = false,
            recomputeTaunt = false
        )
    }
}
