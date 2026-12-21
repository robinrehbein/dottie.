package de.robinrehbein.punkt.game

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import de.robinrehbein.punkt.ui.platform.GameSounds
import java.io.File
import java.util.concurrent.atomic.AtomicLong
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
class GameAudio(
    context: Context,
    initialSet: SoundSetId = SoundSetId.KLASSIK
) : GameSounds {

    private val appContext = context.applicationContext

    private val soundPool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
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

    private val activeStreams = ActiveStreamRing(MAX_STREAMS)
    private val previewStream = PreviewStreamTracker()

    @Volatile
    private var released: Boolean = false

    /** Stumm geschaltet? Der Screen hält das mit dem GameStore synchron. */
    @Volatile
    override var muted: Boolean = false
        set(value) {
            field = value
            if (value) stopActiveStreams()
        }

    /**
     * Das gewählte Ton-Set. Der Screen hält es mit dem GameStore
     * synchron; ein noch nicht verdientes Set kommt hier gar nicht an
     * (die Auswahl lässt es nicht antippen).
     */
    @Volatile
    override var soundSet: SoundSetId = initialSet

    init {
        thread(name = "phone-sfx-init", isDaemon = true) {
            // Der Cache-Ordner ist versioniert: Ändert sich die Synthese,
            // Namen hochzählen — sonst spielen alte Dateien weiter. v2 trennt
            // die Sets in eigene Dateinamen.
            val dir = try {
                File(appContext.cacheDir, "sfx-v2").apply { mkdirs() }
            } catch (_: Throwable) {
                return@thread
            }
            val eventNames = SoundBank.EVENTS.map { it.name.lowercase() }
            val ids = HashMap<SoundSetId, Map<String, Int>>()
            for (set in soundSetLoadOrder(initialSet)) {
                if (released) return@thread
                val proSet = HashMap<String, Int>()
                val files = Array(eventNames.size) { i ->
                    File(dir, "${set.name}-${eventNames[i]}.wav")
                }
                val valid = validateWavFiles(files)
                val effects = if (valid.any { !it }) ChipSynth.effects(set) else null
                for (i in eventNames.indices) {
                    if (released) return@thread
                    val name = eventNames[i]
                    val file = files[i]
                    if (!valid[i]) {
                        val samples = effects?.get(name) ?: continue
                        if (!writeWavAtomically(file, ChipSynth.toWav(samples))) continue
                    }
                    val soundId = synchronized(poolLock) {
                        if (released) return@thread
                        try {
                            soundPool.load(file.path, 1)
                        } catch (_: Throwable) {
                            0
                        }
                    }
                    if (soundId != 0) proSet[name] = soundId
                }
                if (proSet.isNotEmpty()) {
                    ids[set] = proSet
                    if (!released) soundIds = HashMap(ids)
                }
            }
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
    override fun preview(set: SoundSetId) {
        if (muted || released) return
        val id = soundIds[set]?.get("unlock") ?: return
        synchronized(poolLock) {
            if (released || muted) return
            previewStream.replace(
                stopPrevious = { prev ->
                    activeStreams.remove(prev)
                    try {
                        soundPool.stop(prev)
                    } catch (_: Throwable) {
                    }
                },
                startNew = {
                    try {
                        val streamId = soundPool.play(id, 1f, 1f, 1, 0, 1f)
                        activeStreams.record(streamId)
                        streamId
                    } catch (_: Throwable) {
                        0
                    }
                }
            )
        }
    }

    override fun pause() {
        synchronized(poolLock) {
            if (released) return
            previewStream.clear()
            pauseSoundPool(
                activeStreams = activeStreams,
                stopStream = { id ->
                    try {
                        soundPool.stop(id)
                    } catch (_: Throwable) {
                    }
                },
                autoPause = {
                    try {
                        soundPool.autoPause()
                    } catch (_: Throwable) {
                    }
                }
            )
        }
    }

    override fun resume() {
        if (muted) return
        synchronized(poolLock) {
            if (released || muted) return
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
            previewStream.clear()
            activeStreams.clear()
            try {
                soundPool.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun stopActiveStreams() {
        synchronized(poolLock) {
            if (released) return
            previewStream.clear()
            activeStreams.drain { id ->
                try {
                    soundPool.stop(id)
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun play(name: String, rate: Float = 1f, set: SoundSetId = soundSet) {
        if (muted || released) return
        val id = soundIds[set]?.get(name) ?: return
        synchronized(poolLock) {
            if (released || muted) return
            try {
                val streamId = soundPool.play(id, 1f, 1f, 1, 0, rate.coerceIn(0.5f, 2f))
                activeStreams.record(streamId)
            } catch (_: Throwable) {
            }
        }
    }

    private companion object {
        const val MAX_STREAMS = 4
    }
}

internal class ActiveStreamRing(capacity: Int) {
    private val slots = IntArray(capacity)
    private var cursor = 0

    fun record(streamId: Int) {
        if (streamId <= 0) return
        slots[cursor] = streamId
        cursor = (cursor + 1) % slots.size
    }

    fun drain(onStop: (Int) -> Unit) {
        for (i in slots.indices) {
            val id = slots[i]
            if (id != 0) {
                slots[i] = 0
                onStop(id)
            }
        }
        cursor = 0
    }

    fun remove(streamId: Int) {
        if (streamId <= 0) return
        for (i in slots.indices) {
            if (slots[i] == streamId) slots[i] = 0
        }
    }

    fun clear() {
        slots.fill(0)
        cursor = 0
    }
}

internal class PreviewStreamTracker {
    private var currentStreamId: Int = 0

    fun replace(stopPrevious: (Int) -> Unit, startNew: () -> Int): Int {
        val previous = currentStreamId
        currentStreamId = 0
        if (previous > 0) stopPrevious(previous)
        val started = startNew()
        if (started > 0) currentStreamId = started
        return started
    }

    fun clear() {
        currentStreamId = 0
    }
}

internal fun validateWavFiles(files: Array<File>): BooleanArray =
    BooleanArray(files.size) { i -> isValidWavCache(files[i]) }

internal fun pauseSoundPool(
    activeStreams: ActiveStreamRing,
    stopStream: (Int) -> Unit,
    autoPause: () -> Unit
) {
    activeStreams.drain(stopStream)
    autoPause()
}

internal fun isValidWavCache(file: File): Boolean {
    if (!file.isFile) return false
    val length = file.length()
    if (length <= 44L) return false
    val header = ByteArray(44)
    val read = try {
        file.inputStream().use { input ->
            var offset = 0
            while (offset < header.size) {
                val n = input.read(header, offset, header.size - offset)
                if (n <= 0) break
                offset += n
            }
            offset
        }
    } catch (_: Throwable) {
        return false
    }
    if (read != 44) return false
    if (header[0] != 'R'.code.toByte() ||
        header[1] != 'I'.code.toByte() ||
        header[2] != 'F'.code.toByte() ||
        header[3] != 'F'.code.toByte()
    ) return false
    if (header[8] != 'W'.code.toByte() ||
        header[9] != 'A'.code.toByte() ||
        header[10] != 'V'.code.toByte() ||
        header[11] != 'E'.code.toByte()
    ) return false
    if (header[36] != 'd'.code.toByte() ||
        header[37] != 'a'.code.toByte() ||
        header[38] != 't'.code.toByte() ||
        header[39] != 'a'.code.toByte()
    ) return false
    val riffSize = readLeUInt32(header, 4)
    val dataSize = readLeUInt32(header, 40)
    return dataSize > 0L && riffSize == 36L + dataSize && length == 44L + dataSize
}

private val wavTempSeq = AtomicLong(0L)

internal fun soundSetLoadOrder(preferred: SoundSetId): List<SoundSetId> =
    buildList(SoundSetId.entries.size) {
        add(preferred)
        for (set in SoundSetId.entries) {
            if (set != preferred) add(set)
        }
    }

internal fun writeWavAtomically(target: File, wav: ByteArray): Boolean {
    val parent = target.parentFile ?: return false
    val tmp = File(parent, "${target.name}.${wavTempSeq.incrementAndGet()}.tmp")
    return try {
        if (!parent.exists() && !parent.mkdirs() && !parent.isDirectory) return false
        tmp.writeBytes(wav)
        if (tmp.renameTo(target)) return true
        if (target.delete() && tmp.renameTo(target)) return true
        tmp.delete()
        false
    } catch (_: Throwable) {
        try {
            tmp.delete()
        } catch (_: Throwable) {
        }
        false
    }
}

private fun readLeUInt32(bytes: ByteArray, offset: Int): Long =
    (bytes[offset].toLong() and 0xFFL) or
        ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
        ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
        ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
