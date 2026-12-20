package de.robinrehbein.punkt.game

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import de.robinrehbein.punkt.ui.platform.GameSounds
import java.io.File
import kotlin.concurrent.thread

/**
 * Chiptune-Soundeffekte für das Spiel — zur Laufzeit aus Rechteckwellen
 * synthetisiert (ChipSynth), keine Audio-Assets im Repo. Die fertigen
 * WAVs landen einmalig im Cache und laufen über einen SoundPool, damit
 * die Latenz für ein Timing-Spiel niedrig genug ist.
 *
 * Seit den Ton-Sets liegen ALLE Sets im Pool, nicht nur das gewählte:
 * Alle Sets sind zusammen klein, und ein Wechsel muss sofort hörbar sein —
 * mit Nachladen käme die Hörprobe in der Auswahl erst, wenn der Finger
 * längst weg ist. Synthese, Datei-I/O und das Laden laufen wie auf der Uhr
 * (WearAudio) auf einem Hintergrund-Thread, damit der erste Frame ohne
 * Start-Ruckler erscheint.
 */
class GameAudio(context: Context) : GameSounds {

    private val appContext = context.applicationContext

    private val soundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    /** Ton-Set → Ereignisname → SoundPool-Id; der Lade-Thread befüllt die Map einmalig. */
    @Volatile
    private var soundIds: Map<SoundSetId, Map<String, Int>> = emptyMap()

    private val poolLock = Any()

    @Volatile
    private var released: Boolean = false

    /** Stumm geschaltet? Der Screen hält das mit dem GameStore synchron. */
    @Volatile
    override var muted: Boolean = false

    /**
     * Das gewählte Ton-Set. Der Screen hält es mit dem GameStore
     * synchron; ein noch nicht verdientes Set kommt hier gar nicht an
     * (die Auswahl lässt es nicht antippen).
     */
    @Volatile
    override var soundSet: SoundSetId = SoundSetId.KLASSIK

    init {
        thread(name = "phone-sfx-init", isDaemon = true) {
            // Der Cache-Ordner ist versioniert: Ändert sich die Synthese,
            // Namen hochzählen — sonst spielen alte Dateien weiter. v2 trennt
            // die Sets in eigene Dateinamen.
            val dir = File(appContext.cacheDir, "sfx-v2").apply { mkdirs() }
            val ids = HashMap<SoundSetId, Map<String, Int>>()
            for (set in SoundSetId.entries) {
                val proSet = HashMap<String, Int>()
                val missing = SoundBank.EVENTS.any { event ->
                    !File(dir, "${set.name}-${event.name.lowercase()}.wav").exists()
                }
                val effects = if (missing) ChipSynth.effects(set) else null
                for (event in SoundBank.EVENTS) {
                    val name = event.name.lowercase()
                    val file = File(dir, "${set.name}-$name.wav")
                    if (!file.exists()) {
                        val samples = effects?.get(name) ?: continue
                        file.writeBytes(ChipSynth.toWav(samples))
                    }
                    val soundId = synchronized(poolLock) {
                        if (released) return@thread
                        try {
                            soundPool.load(file.path, 1)
                        } catch (_: Throwable) {
                            return@thread
                        }
                    }
                    proSet[name] = soundId
                }
                ids[set] = proSet
            }
            soundIds = ids
        }
    }

    override fun start() = play("start")

    /** Treffer-Blip; die Tonhöhe klettert pro 5er-Stufe eine Pentatonik hoch. */
    override fun hit(score: Int) = play("hit", rate = ChipSynth.hitRate(score))

    /** Münz-Sound; jede Serien-Stufe klingt zwei Halbtöne höher. */
    override fun perfect(streak: Int) = play("perfect", rate = ChipSynth.perfectRate(streak))

    override fun chain() = play("chain")
    override fun unlock() = play("unlock")
    override fun death() = play("death")
    override fun thud() = play("thud")
    override fun newRecord() = play("record")

    /**
     * Hörprobe für die Auswahl: die Fanfare des angetippten Sets, auch
     * wenn es gerade nicht das gewählte ist. Ein Ton-Set ohne Probe wäre
     * eine Kachel, die man kaufen soll, ohne sie gesehen zu haben — und
     * die Fanfare zeigt vom Set am meisten: Lage, Länge und Anschlag.
     */
    override fun preview(set: SoundSetId) = play("unlock", set = set)

    override fun pause() {
        synchronized(poolLock) {
            if (released) return
            try {
                soundPool.autoPause()
            } catch (_: Throwable) {
            }
        }
    }

    override fun resume() {
        synchronized(poolLock) {
            if (released) return
            try {
                soundPool.autoResume()
            } catch (_: Throwable) {
            }
        }
    }

    override fun release() {
        synchronized(poolLock) {
            if (released) return
            released = true
            try {
                soundPool.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun play(name: String, rate: Float = 1f, set: SoundSetId = soundSet) {
        if (muted || released) return
        val id = soundIds[set]?.get(name) ?: return
        synchronized(poolLock) {
            if (released) return
            try {
                soundPool.play(id, 1f, 1f, 1, 0, rate.coerceIn(0.5f, 2f))
            } catch (_: Throwable) {
            }
        }
    }
}
