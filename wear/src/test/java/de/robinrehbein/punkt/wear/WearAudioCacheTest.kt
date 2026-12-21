package de.robinrehbein.punkt.wear

import de.robinrehbein.punkt.game.ChipSynth
import de.robinrehbein.punkt.game.SoundSetId
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WearAudioCacheTest {

    private fun withTempDir(block: (File) -> Unit) {
        val dir = createTempDirectory("wear-audio-cache-test").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun validHitWav(): ByteArray =
        ChipSynth.toWav(ChipSynth.effects(SoundSetId.KLASSIK).getValue("hit"))

    @Test
    fun acceptsValidSynthesizedWav() = withTempDir { dir ->
        val wav = validHitWav()
        val file = File(dir, "KLASSIK-hit.wav")
        file.writeBytes(wav)
        assertTrue(isValidWavCache(file))
    }

    @Test
    fun rejectsMissingEmptyHeaderOnlyTruncatedAndCorruptedWavs() = withTempDir { dir ->
        val wav = validHitWav()

        val missing = File(dir, "missing.wav")
        assertFalse(isValidWavCache(missing))

        val empty = File(dir, "empty.wav").apply { writeBytes(ByteArray(0)) }
        assertFalse(isValidWavCache(empty))

        val headerOnly = File(dir, "header-only.wav").apply { writeBytes(wav.copyOf(44)) }
        assertFalse(isValidWavCache(headerOnly))

        val truncated = File(dir, "truncated.wav").apply { writeBytes(wav.copyOf(wav.size - 4)) }
        assertFalse(isValidWavCache(truncated))

        val wrongMagic = File(dir, "wrong-magic.wav").apply {
            val bad = wav.copyOf()
            bad[0] = 'X'.code.toByte()
            writeBytes(bad)
        }
        assertFalse(isValidWavCache(wrongMagic))

        val badDataSize = File(dir, "bad-data-size.wav").apply {
            val bad = wav.copyOf()
            bad[40] = (bad[40].toInt() xor 0x04).toByte()
            writeBytes(bad)
        }
        assertFalse(isValidWavCache(badDataSize))
    }

    @Test
    fun writeWavAtomicallyReplacesCorruptFilesAndLeavesNoTempFile() = withTempDir { dir ->
        val wav = validHitWav()
        val target = File(dir, "KLASSIK-hit.wav")

        assertTrue(writeWavAtomically(target, wav))
        assertTrue(isValidWavCache(target))
        assertArrayEquals(wav, target.readBytes())
        assertFalse(File(dir, "${target.name}.tmp").exists())

        // Replace 0-byte corrupt file
        target.writeBytes(ByteArray(0))
        assertFalse(isValidWavCache(target))
        assertTrue(writeWavAtomically(target, wav))
        assertTrue(isValidWavCache(target))
        assertFalse(File(dir, "${target.name}.tmp").exists())

        // Replace truncated corrupt file
        target.writeBytes(wav.copyOf(wav.size - 8))
        assertFalse(isValidWavCache(target))
        assertTrue(writeWavAtomically(target, wav))
        assertTrue(isValidWavCache(target))
        assertArrayEquals(wav, target.readBytes())
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun soundSetLoadOrderPrioritizesPreferredWithoutDuplicates() {
        for (preferred in SoundSetId.entries) {
            val order = soundSetLoadOrder(preferred)
            assertEquals(preferred, order.first())
            assertEquals(SoundSetId.entries.size, order.size)
            assertEquals(SoundSetId.entries.toSet(), order.toSet())
        }
    }

    @Test
    fun writeWavAtomicallyHandlesConcurrentWritesWithoutTempLeaks() = withTempDir { dir ->
        val wav = validHitWav()
        val target = File(dir, "KLASSIK-hit.wav")
        val threads = 6
        val writesPerThread = 12
        val ready = CountDownLatch(threads)
        val start = CountDownLatch(1)
        val failed = AtomicBoolean(false)

        val workers = (0 until threads).map {
            thread {
                ready.countDown()
                start.await()
                repeat(writesPerThread) {
                    if (!writeWavAtomically(target, wav)) {
                        failed.set(true)
                    }
                }
            }
        }
        ready.await()
        start.countDown()
        workers.forEach { it.join() }

        assertFalse(failed.get())
        assertTrue(isValidWavCache(target))
        assertArrayEquals(wav, target.readBytes())
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun wearActiveStreamRingRecordsWrapsIgnoresZeroAndClearsOnDrain() {
        val ring = WearActiveStreamRing(3)
        ring.record(0)
        ring.record(-1)
        ring.record(1)
        ring.record(2)
        ring.record(3)
        ring.record(4) // overwrites slot 0 (1)

        val stopped = mutableListOf<Int>()
        ring.drain { stopped.add(it) }
        assertEquals(listOf(4, 2, 3), stopped)

        val secondDrain = mutableListOf<Int>()
        ring.drain { secondDrain.add(it) }
        assertTrue(secondDrain.isEmpty())

        ring.record(9)
        ring.clear()
        ring.drain { secondDrain.add(it) }
        assertTrue(secondDrain.isEmpty())
    }

    @Test
    fun pauseWearSoundPoolStopsActiveStreamsBeforeAutoPauseAndDrainsRing() {
        val ring = WearActiveStreamRing(3)
        ring.record(4)
        ring.record(6)
        val events = mutableListOf<String>()

        pauseWearSoundPool(
            activeStreams = ring,
            stopStream = { events.add("stop:$it") },
            autoPause = { events.add("autoPause") }
        )
        assertEquals(listOf("stop:4", "stop:6", "autoPause"), events)

        events.clear()
        pauseWearSoundPool(
            activeStreams = ring,
            stopStream = { events.add("stop:$it") },
            autoPause = { events.add("autoPause") }
        )
        assertEquals(listOf("autoPause"), events)
    }

    @Test
    fun validateWearWavFilesChecksValidMissingAndCorruptEntriesInSinglePass() = withTempDir { dir ->
        val validFile = File(dir, "valid.wav").apply { writeBytes(validHitWav()) }
        val missingFile = File(dir, "missing.wav")
        val corruptFile = File(dir, "corrupt.wav").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        val result = validateWearWavFiles(arrayOf(validFile, missingFile, corruptFile))
        assertArrayEquals(booleanArrayOf(true, false, false), result)
    }

    @Test
    fun wearActiveStreamRingRemoveClearsMatchingEntryAndIgnoresNonPositive() {
        val ring = WearActiveStreamRing(4)
        ring.record(10)
        ring.record(20)
        ring.record(30)
        ring.record(20)

        ring.remove(0)
        ring.remove(-5)
        ring.remove(20)

        val stopped = mutableListOf<Int>()
        ring.drain { stopped.add(it) }
        assertEquals(listOf(10, 30), stopped)
    }

    @Test
    fun wearPreviewStreamTrackerStopsPreviousBeforeStartingNextAndHandlesZeroAndClear() {
        val tracker = WearPreviewStreamTracker()
        val events = mutableListOf<String>()

        assertEquals(
            11,
            tracker.replace(
                stopPrevious = { events.add("stop:$it") },
                startNew = {
                    events.add("start:11")
                    11
                }
            )
        )
        assertEquals(listOf("start:11"), events)

        events.clear()
        assertEquals(
            22,
            tracker.replace(
                stopPrevious = { events.add("stop:$it") },
                startNew = {
                    events.add("start:22")
                    22
                }
            )
        )
        assertEquals(listOf("stop:11", "start:22"), events)

        events.clear()
        assertEquals(
            0,
            tracker.replace(
                stopPrevious = { events.add("stop:$it") },
                startNew = {
                    events.add("start:0")
                    0
                }
            )
        )
        assertEquals(listOf("stop:22", "start:0"), events)

        events.clear()
        assertEquals(
            33,
            tracker.replace(
                stopPrevious = { events.add("stop:$it") },
                startNew = {
                    events.add("start:33")
                    33
                }
            )
        )
        assertEquals(listOf("start:33"), events)

        tracker.clear()
        events.clear()
        assertEquals(
            44,
            tracker.replace(
                stopPrevious = { events.add("stop:$it") },
                startNew = {
                    events.add("start:44")
                    44
                }
            )
        )
        assertEquals(listOf("start:44"), events)
    }
}
