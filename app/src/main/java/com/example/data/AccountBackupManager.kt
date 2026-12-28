package com.example.data

import java.io.ByteArrayOutputStream
import java.io.InputStream
import org.json.JSONArray
import org.json.JSONObject

data class BackupAccountRecord(
    val displayName: String,
    val label: String,
    val colorHex: String,
)

data class BackupAppRecord(
    val name: String,
    val url: String,
    val accounts: List<BackupAccountRecord>,
    val loginDomains: String = "",
)

data class BackupDocument(
    val apps: List<BackupAppRecord>,
    val totalAccounts: Int,
)

data class BackupImportSummary(
    val addedApps: Int,
    val addedAccounts: Int,
    val skippedCount: Int,
)

/**
 * Serializes and parses Session Switcher JSON backups containing ONLY:
 * app name, HTTPS URL, account displayName, label, and colorHex.
 * Passwords, cookies, and WebView profile data are strictly excluded.
 */
object AccountBackupManager {
    private const val FORMAT_ID = "session_switcher_backup"
    private const val FORMAT_VERSION = 1
    const val MAX_BACKUP_BYTES = 2 * 1024 * 1024 // 2 MB
    const val MAX_BACKUP_APPS = 200
    const val MAX_BACKUP_ACCOUNTS = 1000
    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

    /**
     * Reads UTF-8 backup JSON strictly capped at [maxBytes] to prevent OOM on oversized files.
     * Returns null if the stream exceeds [maxBytes].
     */
    fun readStreamWithLimit(inputStream: InputStream, maxBytes: Int = MAX_BACKUP_BYTES): String? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) return null
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    fun exportToJson(groups: List<AppWithAccounts>): String {
        val appsArray = JSONArray()
        for (group in groups) {
            val accountsArray = JSONArray()
            for (account in group.accounts) {
                val acctObj = JSONObject().apply {
                    put("displayName", account.displayName)
                    put("label", account.label)
                    put("colorHex", sanitizeColorHex(account.colorHex))
                }
                accountsArray.put(acctObj)
            }
            val appObj = JSONObject().apply {
                put("name", group.app.name)
                put("url", group.app.url)
                if (group.app.loginDomains.isNotBlank()) {
                    put("loginDomains", group.app.loginDomains)
                }
                put("accounts", accountsArray)
            }
            appsArray.put(appObj)
        }

        val root = JSONObject().apply {
            put("format", FORMAT_ID)
            put("version", FORMAT_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("apps", appsArray)
        }
        return root.toString(2)
    }

    fun parseFromJson(rawJson: String): BackupDocument? {
        if (rawJson.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) return null
        return runCatching {
            val root = JSONObject(rawJson)
            if (root.optString("format") != FORMAT_ID) return null
            if (root.optInt("version", -1) != FORMAT_VERSION) return null

            val appsArray = root.optJSONArray("apps") ?: return null
            val appCount = appsArray.length().coerceAtMost(MAX_BACKUP_APPS)
            val parsedApps = ArrayList<BackupAppRecord>(appCount)
            var totalAccounts = 0

            for (i in 0 until appCount) {
                val appObj = appsArray.optJSONObject(i) ?: continue
                val name = appObj.optString("name").trim()
                val normalizedUrl = UrlValidator.normalizeAndValidate(appObj.optString("url"))
                if (name.isEmpty() || normalizedUrl == null) continue

                val accountsArray = appObj.optJSONArray("accounts") ?: JSONArray()
                val parsedAccounts = ArrayList<BackupAccountRecord>()

                for (j in 0 until accountsArray.length()) {
                    if (totalAccounts >= MAX_BACKUP_ACCOUNTS) break
                    val acctObj = accountsArray.optJSONObject(j) ?: continue
                    val displayName = acctObj.optString("displayName").trim()
                    if (displayName.isEmpty()) continue
                    val label = acctObj.optString("label").trim().take(20)
                    val colorHex = sanitizeColorHex(acctObj.optString("colorHex"))
                    parsedAccounts.add(
                        BackupAccountRecord(
                            displayName = displayName,
                            label = label,
                            colorHex = colorHex,
                        ),
                    )
                    totalAccounts++
                }

                val loginDomains = com.example.security.SessionCookieDomainPolicy
                    .formatRegisteredLoginDomains(
                        com.example.security.SessionCookieDomainPolicy
                            .parseRegisteredLoginDomains(appObj.optString("loginDomains")),
                    )
                parsedApps.add(
                    BackupAppRecord(
                        name = name,
                        url = normalizedUrl,
                        accounts = parsedAccounts,
                        loginDomains = loginDomains,
                    ),
                )
            }

            BackupDocument(apps = parsedApps, totalAccounts = totalAccounts)
        }.getOrNull()
    }

    private fun sanitizeColorHex(raw: String?): String {
        val candidate = raw?.trim().orEmpty()
        return if (HEX_COLOR_REGEX.matches(candidate)) candidate.uppercase() else "#7DA2FF"
    }
}
