package de.robinrehbein.punkt.wear

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WearBackupRulesTest {

    private fun projectRoot(): File {
        var dir: File? = File(".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        throw AssertionError("Project root not found (settings.gradle.kts)")
    }

    @Test
    fun backupRulesIncludeOnlyPunktWearAndAreReferencedByManifest() {
        val root = projectRoot()
        val backupXml = File(root, "wear/src/main/res/xml/backup_rules.xml").readText()
        val extractionXml = File(root, "wear/src/main/res/xml/data_extraction_rules.xml").readText()
        val manifestXml = File(root, "wear/src/main/AndroidManifest.xml").readText()

        assertTrue("backup_rules.xml must include punkt_wear.xml", backupXml.contains("punkt_wear.xml"))
        assertFalse("backup_rules.xml must not contain TODO", backupXml.contains("TODO"))

        assertTrue("data_extraction_rules.xml must include punkt_wear.xml", extractionXml.contains("punkt_wear.xml"))
        assertTrue("data_extraction_rules.xml must define cloud-backup", extractionXml.contains("<cloud-backup>"))
        assertTrue("data_extraction_rules.xml must define device-transfer", extractionXml.contains("<device-transfer>"))
        assertFalse("data_extraction_rules.xml must not contain TODO", extractionXml.contains("TODO"))

        assertTrue(
            "AndroidManifest.xml must reference @xml/backup_rules",
            manifestXml.contains("""android:fullBackupContent="@xml/backup_rules"""")
        )
        assertTrue(
            "AndroidManifest.xml must reference @xml/data_extraction_rules",
            manifestXml.contains("""android:dataExtractionRules="@xml/data_extraction_rules"""")
        )
    }
}
