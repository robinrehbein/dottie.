package de.robinrehbein.punkt

import de.robinrehbein.punkt.share.ScoreCard
import java.io.File
import java.nio.file.Files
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
            assertFalse(File(dir, "punkt-score.png.tmp").exists())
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
            assertFalse(File(dir, "punkt-score.png.tmp").exists())
            assertArrayEquals(original, existing.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }
}
