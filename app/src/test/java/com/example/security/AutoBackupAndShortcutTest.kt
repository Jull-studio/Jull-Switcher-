package com.example.security

import android.content.Intent
import com.example.shortcut.AccountShortcutManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoBackupAndShortcutTest {

    @Test
    fun backupRulesAndDataExtractionRules_excludeAllSensitiveDomains() {
        val backupRules = File("src/main/res/xml/backup_rules.xml").readText()
        val extractionRules = File("src/main/res/xml/data_extraction_rules.xml").readText()

        listOf("root", "file", "database", "sharedpref", "external").forEach { domain ->
            assertTrue(
                "backup_rules.xml must exclude $domain",
                backupRules.contains("exclude domain=\"$domain\""),
            )
            assertTrue(
                "data_extraction_rules.xml must exclude $domain",
                extractionRules.contains("exclude domain=\"$domain\""),
            )
        }
        assertTrue(extractionRules.contains("<cloud-backup>"))
        assertTrue(extractionRules.contains("<device-transfer>"))
    }

    @Test
    fun accountShortcutManager_generatesStableIdsAndExtractsValidAccountId() {
        assertEquals("account_42", AccountShortcutManager.shortcutId(42L))

        val validIntent = Intent(AccountShortcutManager.ACTION_OPEN_ACCOUNT_SHORTCUT).apply {
            putExtra(AccountShortcutManager.EXTRA_SHORTCUT_ACCOUNT_ID, 42L)
        }
        assertEquals(42L, AccountShortcutManager.extractAccountId(validIntent))

        val wrongAction = Intent(Intent.ACTION_MAIN).apply {
            putExtra(AccountShortcutManager.EXTRA_SHORTCUT_ACCOUNT_ID, 42L)
        }
        assertNull(AccountShortcutManager.extractAccountId(wrongAction))

        val invalidId = Intent(AccountShortcutManager.ACTION_OPEN_ACCOUNT_SHORTCUT).apply {
            putExtra(AccountShortcutManager.EXTRA_SHORTCUT_ACCOUNT_ID, -1L)
        }
        assertNull(AccountShortcutManager.extractAccountId(invalidId))
        assertNull(AccountShortcutManager.extractAccountId(null))
    }
}
