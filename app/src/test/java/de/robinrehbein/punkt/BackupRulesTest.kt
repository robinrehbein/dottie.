package de.robinrehbein.punkt

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRulesTest {

    private fun projectRoot(): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        throw AssertionError("Project root not found (settings.gradle.kts)")
    }

    @Test
    fun backupRulesIncludeOnlyPunktScoresWithoutTodos() {
        val root = projectRoot()
        val backupXml = File(root, "app/src/main/res/xml/backup_rules.xml").readText()
        val extractionXml = File(root, "app/src/main/res/xml/data_extraction_rules.xml").readText()

        assertTrue("backup_rules.xml must include punkt_scores.xml", backupXml.contains("punkt_scores.xml"))
        assertFalse("backup_rules.xml must not contain TODO", backupXml.contains("TODO"))

        assertTrue("data_extraction_rules.xml must include punkt_scores.xml", extractionXml.contains("punkt_scores.xml"))
        assertTrue("data_extraction_rules.xml must define cloud-backup", extractionXml.contains("<cloud-backup>"))
        assertTrue("data_extraction_rules.xml must define device-transfer", extractionXml.contains("<device-transfer>"))
        assertFalse("data_extraction_rules.xml must not contain TODO", extractionXml.contains("TODO"))
    }
}
