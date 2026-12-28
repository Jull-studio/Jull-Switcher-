package com.example.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccountBackupManagerTest {

    @Test
    fun exportToJson_containsOnlySafeFieldsAndExcludesSensitiveData() {
        val app = WebAppEntity(id = 1L, name = "Muse", url = "https://muse.ai")
        val account = AccountEntity(
            id = 10L,
            appId = 1L,
            displayName = "Pribadi",
            profileName = "acct_secret_profile_id_123",
            label = "Kuliah",
            colorHex = "#7da2ff",
            lastUrl = "https://muse.ai/login?token=super_secret_token",
            usagePercent = 80,
            usageResetText = "Thu 9:00 AM",
            usageRemainingTokens = "1200",
        )
        val raw = AccountBackupManager.exportToJson(listOf(AppWithAccounts(app, listOf(account))))

        val root = JSONObject(raw)
        val appJson = root.getJSONArray("apps").getJSONObject(0)
        val acctJson = appJson.getJSONArray("accounts").getJSONObject(0)

        assertEquals(setOf("displayName", "label", "colorHex"), acctJson.keys().asSequence().toSet())
        assertEquals(setOf("name", "url", "accounts"), appJson.keys().asSequence().toSet())
        assertFalse(raw.contains("acct_secret_profile_id_123"))
        assertFalse(raw.contains("super_secret_token"))
        assertFalse(raw.contains("password", ignoreCase = true))
        assertFalse(raw.contains("cookie", ignoreCase = true))
        assertEquals("#7DA2FF", acctJson.getString("colorHex"))
    }

    @Test
    fun parseFromJson_roundTripsAndSanitizesColorsAndUrls() {
        val json = """
            {
              "format": "session_switcher_backup",
              "version": 1,
              "apps": [
                {
                  "name": "Muse",
                  "url": "https://muse.ai",
                  "accounts": [
                    { "displayName": "Utama", "label": "Proyek", "colorHex": "#5ce1c6" },
                    { "displayName": "Cadangan", "label": "Kuliah", "colorHex": "not-a-color" }
                  ]
                },
                {
                  "name": "Insecure",
                  "url": "http://example.com",
                  "accounts": [
                    { "displayName": "SkipMe", "label": "", "colorHex": "#FFFFFF" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = AccountBackupManager.parseFromJson(json)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.apps.size)
        assertEquals(2, parsed.totalAccounts)
        assertEquals("#5CE1C6", parsed.apps[0].accounts[0].colorHex)
        assertEquals("#7DA2FF", parsed.apps[0].accounts[1].colorHex)
    }

    @Test
    fun parseFromJson_rejectsInvalidFormatVersionOrMalformedJson() {
        assertNull(AccountBackupManager.parseFromJson("not json"))
        assertNull(AccountBackupManager.parseFromJson("""{"format":"other","version":1,"apps":[]}"""))
        assertNull(AccountBackupManager.parseFromJson("""{"format":"session_switcher_backup","version":99,"apps":[]}"""))
        assertNull(AccountBackupManager.parseFromJson("""{"format":"session_switcher_backup","version":1}"""))
    }

    @Test
    fun readStreamWithLimit_andParseFromJson_rejectOversizedPayload() {
        val small = """{"format":"session_switcher_backup","version":1,"apps":[]}"""
        assertEquals(
            small,
            AccountBackupManager.readStreamWithLimit(small.byteInputStream(Charsets.UTF_8), maxBytes = 1024),
        )
        val oversized = "a".repeat(AccountBackupManager.MAX_BACKUP_BYTES + 1)
        assertNull(AccountBackupManager.readStreamWithLimit(oversized.byteInputStream(Charsets.UTF_8)))
        assertNull(AccountBackupManager.parseFromJson(oversized))
    }
}
