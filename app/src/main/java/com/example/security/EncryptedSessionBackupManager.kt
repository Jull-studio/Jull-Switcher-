package com.example.security

import com.example.data.UrlValidator
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.SecureRandom
import java.util.Arrays
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedCookieBucket(
    val originUrl: String,
    val cookies: List<String>,
    val preserveAttributes: Boolean = false,
)

data class EncryptedAccountSession(
    val displayName: String,
    val label: String,
    val colorHex: String,
    val desktopMode: Boolean = false,
    val cookieBuckets: List<EncryptedCookieBucket>,
)

data class EncryptedAppSessionGroup(
    val name: String,
    val url: String,
    val loginDomains: List<String> = emptyList(),
    val accounts: List<EncryptedAccountSession>,
)

data class EncryptedSessionPayload(
    val exportedAtMs: Long,
    val apps: List<EncryptedAppSessionGroup>,
    val cookieInfoSupported: Boolean = true,
) {
    val totalAccounts: Int
        get() = apps.sumOf { it.accounts.size }

    val hasFullCookieAttributes: Boolean
        get() = cookieInfoSupported && apps.flatMap { it.accounts }
            .flatMap { it.cookieBuckets }
            .all { it.preserveAttributes }
}

sealed interface EncryptedBackupDecryptResult {
    data class Success(val payload: EncryptedSessionPayload) : EncryptedBackupDecryptResult
    data object InvalidPassphraseLength : EncryptedBackupDecryptResult
    data object InvalidFormat : EncryptedBackupDecryptResult
    data object WrongPassphraseOrCorrupted : EncryptedBackupDecryptResult
}

/**
 * Encrypts and decrypts isolated WebView session backups using PBKDF2WithHmacSHA256 + AES-256-GCM
 * with a random salt, random IV, and authenticated envelope metadata (AAD).
 *
 * Security invariants:
 * - Passphrase must be at least [MIN_PASSPHRASE_LENGTH] characters and is NEVER stored or logged.
 * - Derived key bytes and PBEKeySpec password arrays are zeroed immediately after use.
 * - Decryption validates every app URL, registered login domain, and cookie domain strictly via
 *   [SessionCookieDomainPolicy].
 * - Full Set-Cookie attributes are preserved verbatim when [EncryptedCookieBucket.preserveAttributes]
 *   is true (from CookieManagerCompat.getCookieInfo). Attributes are NEVER fabricated.
 */
object EncryptedSessionBackupManager {
    private const val FORMAT_ID = "jull_encrypted_session_backup"
    private const val FORMAT_VERSION = 1
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    private const val SALT_BYTES = 32
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    const val MIN_PASSPHRASE_LENGTH = 12
    const val DEFAULT_PBKDF2_ITERATIONS = 120_000
    const val MIN_PBKDF2_ITERATIONS = 100_000
    const val MAX_PBKDF2_ITERATIONS = 1_000_000
    const val MAX_ENCRYPTED_BACKUP_BYTES = 4 * 1024 * 1024 // 4 MB
    private const val MAX_APPS = 200
    private const val MAX_ACCOUNTS = 1000
    private const val MAX_BUCKETS_PER_ACCOUNT = 50
    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

    fun isPassphraseValid(passphrase: CharArray): Boolean = passphrase.size >= MIN_PASSPHRASE_LENGTH

    fun readStreamWithLimit(
        inputStream: InputStream,
        maxBytes: Int = MAX_ENCRYPTED_BACKUP_BYTES,
    ): String? {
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

    fun encrypt(
        payload: EncryptedSessionPayload,
        passphrase: CharArray,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    ): String {
        require(isPassphraseValid(passphrase)) {
            "Passphrase must be at least $MIN_PASSPHRASE_LENGTH characters"
        }
        require(iterations in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
            "PBKDF2 iterations out of allowed bounds"
        }

        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        val ivB64 = Base64.getEncoder().encodeToString(iv)
        val aad = buildAad(FORMAT_ID, FORMAT_VERSION, iterations, saltB64, ivB64)

        val plainBytes = serializePayload(payload).toByteArray(Charsets.UTF_8)
        val keyBytes = deriveKey(passphrase, salt, iterations)
        val ciphertext = try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            cipher.doFinal(plainBytes)
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
            Arrays.fill(plainBytes, 0.toByte())
        }

        val envelope = JSONObject().apply {
            put("format", FORMAT_ID)
            put("version", FORMAT_VERSION)
            put("kdf", KDF_ALGORITHM)
            put("cipher", CIPHER_ALGORITHM)
            put("iterations", iterations)
            put("salt", saltB64)
            put("iv", ivB64)
            put("ciphertext", Base64.getEncoder().encodeToString(ciphertext))
        }
        return envelope.toString(2)
    }

    fun decrypt(
        rawEnvelope: String,
        passphrase: CharArray,
    ): EncryptedBackupDecryptResult {
        if (!isPassphraseValid(passphrase)) {
            return EncryptedBackupDecryptResult.InvalidPassphraseLength
        }
        if (rawEnvelope.toByteArray(Charsets.UTF_8).size > MAX_ENCRYPTED_BACKUP_BYTES) {
            return EncryptedBackupDecryptResult.InvalidFormat
        }

        val envelope = runCatching { JSONObject(rawEnvelope) }.getOrNull()
            ?: return EncryptedBackupDecryptResult.InvalidFormat
        if (envelope.optString("format") != FORMAT_ID) {
            return EncryptedBackupDecryptResult.InvalidFormat
        }
        if (envelope.optInt("version", -1) != FORMAT_VERSION) {
            return EncryptedBackupDecryptResult.InvalidFormat
        }
        if (envelope.optString("kdf") != KDF_ALGORITHM || envelope.optString("cipher") != CIPHER_ALGORITHM) {
            return EncryptedBackupDecryptResult.InvalidFormat
        }

        val iterations = envelope.optInt("iterations", -1)
        if (iterations !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
            return EncryptedBackupDecryptResult.InvalidFormat
        }

        val saltB64 = envelope.optString("salt")
        val ivB64 = envelope.optString("iv")
        val ciphertextB64 = envelope.optString("ciphertext")
        if (saltB64.isBlank() || ivB64.isBlank() || ciphertextB64.isBlank()) {
            return EncryptedBackupDecryptResult.InvalidFormat
        }

        val salt = runCatching { Base64.getDecoder().decode(saltB64) }.getOrNull()
            ?: return EncryptedBackupDecryptResult.InvalidFormat
        val iv = runCatching { Base64.getDecoder().decode(ivB64) }.getOrNull()
            ?: return EncryptedBackupDecryptResult.InvalidFormat
        val ciphertext = runCatching { Base64.getDecoder().decode(ciphertextB64) }.getOrNull()
            ?: return EncryptedBackupDecryptResult.InvalidFormat

        if (salt.size != SALT_BYTES || iv.size != IV_BYTES || ciphertext.size < 16) {
            return EncryptedBackupDecryptResult.InvalidFormat
        }

        val aad = buildAad(FORMAT_ID, FORMAT_VERSION, iterations, saltB64, ivB64)
        val keyBytes = deriveKey(passphrase, salt, iterations)
        val plainBytes = try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            cipher.doFinal(ciphertext)
        } catch (_: Exception) {
            return EncryptedBackupDecryptResult.WrongPassphraseOrCorrupted
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }

        return try {
            val jsonText = plainBytes.toString(Charsets.UTF_8)
            val payload = parseAndValidatePayload(jsonText)
                ?: return EncryptedBackupDecryptResult.InvalidFormat
            EncryptedBackupDecryptResult.Success(payload)
        } finally {
            Arrays.fill(plainBytes, 0.toByte())
        }
    }

    private fun serializePayload(payload: EncryptedSessionPayload): String {
        val appsArray = JSONArray()
        for (app in payload.apps) {
            val normalizedAppUrl = UrlValidator.normalizeAndValidate(app.url) ?: continue
            val loginDomains = app.loginDomains
                .mapNotNull { SessionCookieDomainPolicy.normalizeSingleLoginDomain(it) }
                .distinct()
            val accountsArray = JSONArray()
            for (acct in app.accounts) {
                val bucketsArray = JSONArray()
                for (bucket in acct.cookieBuckets) {
                    if (!SessionCookieDomainPolicy.isAllowedCookieUrl(bucket.originUrl, normalizedAppUrl, loginDomains)) {
                        continue
                    }
                    val safeCookies = validateBucketCookies(
                        cookies = bucket.cookies,
                        preserveAttributes = bucket.preserveAttributes,
                        appUrl = normalizedAppUrl,
                        loginDomains = loginDomains,
                    )
                    if (safeCookies.isEmpty()) continue
                    val cookiesJson = JSONArray()
                    safeCookies.forEach(cookiesJson::put)
                    bucketsArray.put(
                        JSONObject().apply {
                            put("origin", bucket.originUrl)
                            put("preserveAttributes", bucket.preserveAttributes)
                            put("cookies", cookiesJson)
                        },
                    )
                }
                accountsArray.put(
                    JSONObject().apply {
                        put("displayName", acct.displayName.trim())
                        put("label", acct.label.trim().take(20))
                        put("colorHex", sanitizeColorHex(acct.colorHex))
                        put("desktopMode", acct.desktopMode)
                        put("cookieBuckets", bucketsArray)
                    },
                )
            }
            val domainsArray = JSONArray()
            loginDomains.forEach(domainsArray::put)
            appsArray.put(
                JSONObject().apply {
                    put("name", app.name.trim())
                    put("url", normalizedAppUrl)
                    put("loginDomains", domainsArray)
                    put("accounts", accountsArray)
                },
            )
        }

        return JSONObject().apply {
            put("exportedAt", payload.exportedAtMs)
            put("cookieInfoSupported", payload.cookieInfoSupported)
            put("apps", appsArray)
        }.toString()
    }

    private fun parseAndValidatePayload(rawJson: String): EncryptedSessionPayload? {
        return runCatching {
            val root = JSONObject(rawJson)
            val exportedAt = root.optLong("exportedAt", 0L)
            // Legacy backups created before GET_COOKIE_INFO support omit this flag -> false.
            val cookieInfoSupported = root.optBoolean("cookieInfoSupported", false)
            val appsArray = root.optJSONArray("apps") ?: return null
            val appCount = appsArray.length().coerceAtMost(MAX_APPS)
            val parsedApps = ArrayList<EncryptedAppSessionGroup>(appCount)
            var totalAccounts = 0

            for (i in 0 until appCount) {
                val appObj = appsArray.optJSONObject(i) ?: continue
                val name = appObj.optString("name").trim()
                val normalizedUrl = UrlValidator.normalizeAndValidate(appObj.optString("url"))
                if (name.isEmpty() || normalizedUrl == null) continue

                val domainsArray = appObj.optJSONArray("loginDomains")
                val loginDomains = if (domainsArray != null) {
                    buildList {
                        for (d in 0 until domainsArray.length()) {
                            SessionCookieDomainPolicy.normalizeSingleLoginDomain(domainsArray.optString(d))
                                ?.let(::add)
                        }
                    }.distinct()
                } else {
                    emptyList()
                }

                val accountsArray = appObj.optJSONArray("accounts") ?: JSONArray()
                val parsedAccounts = ArrayList<EncryptedAccountSession>()

                for (j in 0 until accountsArray.length()) {
                    if (totalAccounts >= MAX_ACCOUNTS) break
                    val acctObj = accountsArray.optJSONObject(j) ?: continue
                    val displayName = acctObj.optString("displayName").trim()
                    if (displayName.isEmpty()) continue
                    val label = acctObj.optString("label").trim().take(20)
                    val colorHex = sanitizeColorHex(acctObj.optString("colorHex"))
                    val desktopMode = acctObj.optBoolean("desktopMode", false)

                    val bucketsArray = acctObj.optJSONArray("cookieBuckets") ?: JSONArray()
                    val bucketCount = bucketsArray.length().coerceAtMost(MAX_BUCKETS_PER_ACCOUNT)
                    val parsedBuckets = ArrayList<EncryptedCookieBucket>()

                    for (k in 0 until bucketCount) {
                        val bucketObj = bucketsArray.optJSONObject(k) ?: continue
                        val origin = bucketObj.optString("origin").trim()
                        if (!SessionCookieDomainPolicy.isAllowedCookieUrl(origin, normalizedUrl, loginDomains)) {
                            continue
                        }
                        val preserveAttributes = bucketObj.optBoolean("preserveAttributes", false)
                        val cookiesArray = bucketObj.optJSONArray("cookies") ?: continue
                        val rawCookies = ArrayList<String>(cookiesArray.length())
                        for (m in 0 until cookiesArray.length()) {
                            rawCookies.add(cookiesArray.optString(m))
                        }
                        val validatedCookies = validateBucketCookies(
                            cookies = rawCookies,
                            preserveAttributes = preserveAttributes,
                            appUrl = normalizedUrl,
                            loginDomains = loginDomains,
                        )
                        if (validatedCookies.isNotEmpty()) {
                            parsedBuckets.add(
                                EncryptedCookieBucket(
                                    originUrl = SessionCookieDomainPolicy.toHttpsOrigin(origin) ?: origin,
                                    cookies = validatedCookies,
                                    preserveAttributes = preserveAttributes,
                                ),
                            )
                        }
                    }

                    parsedAccounts.add(
                        EncryptedAccountSession(
                            displayName = displayName,
                            label = label,
                            colorHex = colorHex,
                            desktopMode = desktopMode,
                            cookieBuckets = parsedBuckets,
                        ),
                    )
                    totalAccounts++
                }

                parsedApps.add(
                    EncryptedAppSessionGroup(
                        name = name,
                        url = normalizedUrl,
                        loginDomains = loginDomains,
                        accounts = parsedAccounts,
                    ),
                )
            }

            EncryptedSessionPayload(
                exportedAtMs = exportedAt,
                apps = parsedApps,
                cookieInfoSupported = cookieInfoSupported,
            )
        }.getOrNull()
    }

    internal fun validateBucketCookies(
        cookies: List<String>,
        preserveAttributes: Boolean,
        appUrl: String,
        loginDomains: Collection<String>,
    ): List<String> {
        return if (preserveAttributes) {
            cookies.mapNotNull { entry ->
                SessionCookieDomainPolicy.sanitizeSetCookieEntry(entry, appUrl, loginDomains)
            }
        } else {
            cookies.flatMap { entry ->
                SessionCookieDomainPolicy.sanitizeCookieHeaderToEntries(entry)
            }
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val passCopy = passphrase.copyOf()
        val spec = PBEKeySpec(passCopy, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            Arrays.fill(passCopy, '\u0000')
        }
    }

    private fun buildAad(
        format: String,
        version: Int,
        iterations: Int,
        saltB64: String,
        ivB64: String,
    ): ByteArray {
        return "$format|$version|$iterations|$saltB64|$ivB64".toByteArray(Charsets.UTF_8)
    }

    private fun sanitizeColorHex(raw: String?): String {
        val candidate = raw?.trim().orEmpty()
        return if (HEX_COLOR_REGEX.matches(candidate)) candidate.uppercase() else "#7DA2FF"
    }
}
