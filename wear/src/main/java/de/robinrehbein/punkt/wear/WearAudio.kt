package de.robinrehbein.punkt.wear

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import de.robinrehbein.punkt.game.ChipSynth
import de.robinrehbein.punkt.game.SoundSetId
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/**
 * Chiptune-Soundeffekte für die Uhr — dieselbe Synthese wie am Phone
 * (ChipSynth in :core), damit beide Apps identisch klingen. Schlanke
 * Variante von GameAudio in :app: dieselben acht Ereignisse, moderate
 * Lautstärke für den kleinen Uhren-Lautsprecher.
 *
 * Die WAVs landen einmalig im Cache und laufen über einen SoundPool
 * (niedrige Latenz). Synthese, Datei-I/O und das Laden passieren auf
 * einem Hintergrund-Thread, damit App-Start und Frame-Loop nie darauf
 * warten — bis dahin sind die Sounds einfach noch stumm.
 *
 * Seit den Ton-Sets liegen alle Sets im Pool. Gewählt wird auf dem
 * Telefon; die Uhr bekommt die Wahl über den Abgleich und muss sie
 * sofort spielen können — Nachladen hieße, dass der erste Treffer nach
 * dem Abgleich noch im alten Set klingt.
 */
class WearAudio(
    context: Context,
    initialSet: SoundSetId = SoundSetId.KLASSIK
) {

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

    /** Set → Name → SoundPool-Id; der Lade-Thread befüllt die Map einmalig. */
    @Volatile
    private var soundIds: Map<SoundSetId, Map<String, Int>> = emptyMap()

    /**
     * Das gewählte Ton-Set. Die Uhr wählt es nicht selbst — der
     * Controller setzt es aus den Prefs und aus dem, was der Abgleich
     * vom Telefon bringt.
     */
    @Volatile
    var soundSet: SoundSetId = initialSet

    /** Stumm geschaltet? Der Controller hält das mit den Prefs synchron. */
    @Volatile
    var muted: Boolean = false
        set(value) {
            field = value
            if (value) stopActiveStreams()
        }

    private val poolLock = Any()

    private val activeStreams = WearActiveStreamRing(MAX_STREAMS)
    private val previewStream = WearPreviewStreamTracker()

    @Volatile
    private var released = false

    init {
        thread(name = "wear-sfx-init", isDaemon = true) {
            // Der Cache-Ordner ist versioniert wie am Phone: Ändert sich
            // die Synthese, Namen hochzählen — sonst spielen alte
            // Dateien. v2 trennt die Sets in eigene Dateinamen.
            val dir = try {
                File(appContext.cacheDir, "sfx-v2").apply { mkdirs() }
            } catch (_: Throwable) {
                return@thread
            }
            val ids = HashMap<SoundSetId, Map<String, Int>>()
            for (set in soundSetLoadOrder(initialSet)) {
                if (released) return@thread
                val files = Array(WEAR_EFFECTS.size) { i ->
                    File(dir, "${set.name}-${WEAR_EFFECTS[i]}.wav")
                }
                val valid = validateWearWavFiles(files)
                val effects = if (valid.any { !it }) ChipSynth.effects(set) else null
                val proSet = HashMap<String, Int>()
                for (i in WEAR_EFFECTS.indices) {
                    if (released) return@thread
                    val name = WEAR_EFFECTS[i]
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

    /** Lauf-Start ohne Treffer (Sofort-Neustart aus dem Game-Over). */
    fun start() = play("start")

    /** Treffer-Blip; die Tonhöhe klettert pro 5er-Stufe eine Pentatonik hoch. */
    fun hit(score: Int) = play("hit", rate = ChipSynth.hitRate(score))

    /** Münz-Sound; jede Serien-Stufe klingt zwei Halbtöne höher. */
    fun perfect(streak: Int) = play("perfect", rate = ChipSynth.perfectRate(streak))

    /** Folge-Zone der KETTE. */
    fun chain() = play("chain")

    /** Fanfare für neue Twists und jede 5er-Stufe. */
    fun unlock() = play("unlock")

    /** Fallender Sweep plus Rausch-Burst beim Tod. */
    fun death() = play("death")

    /** Rekord-Jingle. */
    fun newRecord() = play("record")

    /** Aufschlag, wenn das Ergebnis feststeht (ohne neuen Rekord). */
    fun thud() = play("thud")

    /**
     * Hörprobe im Ton-Wähler: die Fanfare des Sets [set], auch wenn es
     * noch nicht festgeschrieben ist — wie preview am Telefon.
     */
    fun preview(set: SoundSetId) {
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
                        val streamId = soundPool.play(id, VOLUME, VOLUME, 1, 0, 1f)
                        activeStreams.record(streamId)
                        streamId
                    } catch (_: Throwable) {
                        0
                    }
                }
            )
        }
    }

    fun pause() {
        synchronized(poolLock) {
            if (released) return
            previewStream.clear()
            pauseWearSoundPool(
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

    fun resume() {
        if (muted) return
        synchronized(poolLock) {
            if (released || muted) return
            try {
                soundPool.autoResume()
            } catch (_: Throwable) {
            }
        }
    }

    fun release() {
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
                val streamId = soundPool.play(id, VOLUME, VOLUME, 1, 0, rate.coerceIn(0.5f, 2f))
                activeStreams.record(streamId)
            } catch (_: Throwable) {
            }
        }
    }

    private companion object {
        const val MAX_STREAMS = 3

        /** Moderat statt voll aufgedreht — Uhren-Lautsprecher sitzen nah am Ohr. */
        const val VOLUME = 0.8f

        /**
         * Alle acht Ereignisse eines Ton-Sets, wie am Telefon: Ein Set, das
         * auf der Uhr den Start, die Kette oder den Aufschlag verschluckt,
         * klänge dort anders als gewählt (README, „Ton-Sets“).
         */
        val WEAR_EFFECTS = listOf("start", "hit", "perfect", "chain", "unlock", "record", "death", "thud")
    }
}

internal class WearActiveStreamRing(capacity: Int) {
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

internal class WearPreviewStreamTracker {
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

internal fun validateWearWavFiles(files: Array<File>): BooleanArray =
    BooleanArray(files.size) { i -> isValidWavCache(files[i]) }

internal fun pauseWearSoundPool(
    activeStreams: WearActiveStreamRing,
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
