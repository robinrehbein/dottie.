package de.robinrehbein.punkt

import de.robinrehbein.punkt.share.ScoreCard
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoreCardWriteTest {

    @Test
    fun writeAtomicallyCreatesMissingDirsWritesPayloadAndLeavesNoTempFile() {
        val root = Files.createTempDirectory("scorecard-test").toFile()
        try {
            val dir = File(root, "nested/share")
            assertFalse(dir.exists())

            val payload = byteArrayOf(1, 2, 3, 4, 5)
            val result = ScoreCard.writeAtomically(dir, "punkt-score.png") { tmp ->
                tmp.writeBytes(payload)
            }

            assertTrue(result.exists())
            assertEquals(File(dir, "punkt-score.png"), result)
            assertArrayEquals(payload, result.readBytes())
            assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun writeAtomicallyPreservesExistingFileAndDeletesTempOnFailure() {
        val root = Files.createTempDirectory("scorecard-test").toFile()
        try {
            val dir = File(root, "share").apply { mkdirs() }
            val existing = File(dir, "punkt-score.png")
            val original = byteArrayOf(9, 8, 7)
            existing.writeBytes(original)

            var caught = false
            try {
                ScoreCard.writeAtomically(dir, "punkt-score.png") { tmp ->
                    tmp.writeBytes(byteArrayOf(0, 1))
                    throw IllegalStateException("disk full")
                }
            } catch (_: IllegalStateException) {
                caught = true
            }

            assertTrue(caught)
            assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
            assertArrayEquals(original, existing.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun writeAtomicallyHandlesConcurrentWritesWithoutTempLeaks() {
        val root = Files.createTempDirectory("scorecard-concurrent-test").toFile()
        try {
            val dir = File(root, "share")
            val payloadA = ByteArray(128) { 0x11 }
            val payloadB = ByteArray(128) { 0x22 }
            val start = CountDownLatch(1)
            val errors = CopyOnWriteArrayList<Throwable>()
            val threads = listOf(payloadA, payloadB).map { payload ->
                Thread {
                    try {
                        start.await()
                        repeat(25) {
                            ScoreCard.writeAtomically(dir, "punkt-score.png") { tmp ->
                                tmp.writeBytes(payload)
                            }
                        }
                    } catch (t: Throwable) {
                        errors += t
                    }
                }
            }
            threads.forEach { it.start() }
            start.countDown()
            threads.forEach { it.join() }

            assertTrue("Unerwartete Fehler: $errors", errors.isEmpty())
            assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
            val finalBytes = File(dir, "punkt-score.png").readBytes()
            assertTrue(finalBytes.contentEquals(payloadA) || finalBytes.contentEquals(payloadB))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun tryBeginShareBlocksConcurrentCallsUntilEndShare() {
        ScoreCard.endShare()
        try {
            assertTrue(ScoreCard.tryBeginShare())
            assertFalse(ScoreCard.tryBeginShare())
            ScoreCard.endShare()
            assertTrue(ScoreCard.tryBeginShare())
        } finally {
            ScoreCard.endShare()
        }
    }

    @Test
    fun resolveShareLaunchModeHandlesAliveDeadAndNonActivityContexts() {
        assertEquals(
            ScoreCard.ShareLaunchMode.ACTIVITY,
            ScoreCard.resolveShareLaunchMode(hasActivity = true, activityAlive = true)
        )
        assertEquals(
            ScoreCard.ShareLaunchMode.SKIP,
            ScoreCard.resolveShareLaunchMode(hasActivity = true, activityAlive = false)
        )
        assertEquals(
            ScoreCard.ShareLaunchMode.NEW_TASK,
            ScoreCard.resolveShareLaunchMode(hasActivity = false, activityAlive = false)
        )
    }
}
