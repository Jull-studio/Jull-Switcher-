package com.example.security

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EncryptedSessionBackupManagerTest {

    private fun samplePayload(): EncryptedSessionPayload = EncryptedSessionPayload(
        exportedAtMs = 1_735_000_000_000L,
        cookieInfoSupported = true,
        apps = listOf(
            EncryptedAppSessionGroup(
                name = "Claude",
                url = "https://claude.ai",
                loginDomains = listOf("accounts.google.com"),
                accounts = listOf(
                    EncryptedAccountSession(
                        displayName = "Kerja",
                        label = "Pro",
                        colorHex = "#5CE1C6",
                        desktopMode = true,
                        cookieBuckets = listOf(
                            EncryptedCookieBucket(
                                originUrl = "https://claude.ai",
                                preserveAttributes = true,
                                cookies = listOf(
                                    "sessionKey=abc123; Domain=.claude.ai; Path=/; Expires=Wed, 21 Oct 2035 07:28:00 GMT; Secure; HttpOnly; SameSite=Lax",
                                    "spoof=bad; Domain=.evil.com; Path=/; Secure",
                                ),
                            ),
                            EncryptedCookieBucket(
                                originUrl = "https://accounts.google.com",
                                preserveAttributes = true,
                                cookies = listOf("SID=sso_cookie_value; Domain=.accounts.google.com; Path=/; Secure; HttpOnly"),
                            ),
                            // Disallowed third-party domain must be dropped on encrypt AND decrypt.
                            EncryptedCookieBucket(
                                originUrl = "https://evil-tracker.example.com",
                                preserveAttributes = true,
                                cookies = listOf("track=999"),
                            ),
                            // Another app's domain must be dropped.
                            EncryptedCookieBucket(
                                originUrl = "https://muse.ai",
                                preserveAttributes = true,
                                cookies = listOf("muse_sid=leak"),
                            ),
                            // Non-HTTPS origin must be dropped.
                            EncryptedCookieBucket(
                                originUrl = "http://claude.ai",
                                preserveAttributes = false,
                                cookies = listOf("insecure=1"),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    @Test
    fun encryptAndDecrypt_roundtripPreservesFullSetCookieAttributesAndFiltersDomains() {
        val pass = "SuperStrongPass!99".toCharArray()
        val encrypted = EncryptedSessionBackupManager.encrypt(
            payload = samplePayload(),
            passphrase = pass.copyOf(),
            iterations = EncryptedSessionBackupManager.MIN_PBKDF2_ITERATIONS,
        )

        // Plaintext cookie values and passphrase must never appear in the encrypted envelope.
        assertFalse(encrypted.contains("sessionKey=abc123"))
        assertFalse(encrypted.contains("sso_cookie_value"))
        assertFalse(encrypted.contains("SuperStrongPass!99"))

        val result = EncryptedSessionBackupManager.decrypt(encrypted, pass.copyOf())
        assertTrue(result is EncryptedBackupDecryptResult.Success)
        val payload = (result as EncryptedBackupDecryptResult.Success).payload
        assertTrue(payload.cookieInfoSupported)
        assertTrue(payload.hasFullCookieAttributes)
        assertEquals(1, payload.apps.size)
        assertEquals(listOf("accounts.google.com"), payload.apps[0].loginDomains)

        val acct = payload.apps[0].accounts[0]
        assertEquals("Kerja", acct.displayName)
        assertEquals("Pro", acct.label)
        assertEquals("#5CE1C6", acct.colorHex)
        assertTrue(acct.desktopMode)
        assertEquals(2, acct.cookieBuckets.size)
        assertEquals(
            listOf("https://claude.ai", "https://accounts.google.com"),
            acct.cookieBuckets.map { it.originUrl },
        )
        assertTrue(acct.cookieBuckets[0].preserveAttributes)
        // Full real attributes preserved verbatim, spoofed Domain=.evil.com dropped.
        assertEquals(
            listOf(
                "sessionKey=abc123; Domain=.claude.ai; Path=/; Expires=Wed, 21 Oct 2035 07:28:00 GMT; Secure; HttpOnly; SameSite=Lax",
            ),
            acct.cookieBuckets[0].cookies,
        )
    }

    @Test
    fun encryptAndDecrypt_fallbackWithoutCookieInfoDoesNotFabricateAttributes() {
        val pass = "FallbackPassphrase#7".toCharArray()
        val fallbackPayload = EncryptedSessionPayload(
            exportedAtMs = 1_735_000_000_000L,
            cookieInfoSupported = false,
            apps = listOf(
                EncryptedAppSessionGroup(
                    name = "Muse",
                    url = "https://muse.ai",
                    accounts = listOf(
                        EncryptedAccountSession(
                            displayName = "Utama",
                            label = "",
                            colorHex = "#7DA2FF",
                            cookieBuckets = listOf(
                                EncryptedCookieBucket(
                                    originUrl = "https://muse.ai",
                                    preserveAttributes = false,
                                    cookies = listOf("sid=raw_val; theme=dark"),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val encrypted = EncryptedSessionBackupManager.encrypt(
            payload = fallbackPayload,
            passphrase = pass.copyOf(),
            iterations = EncryptedSessionBackupManager.MIN_PBKDF2_ITERATIONS,
        )
        val result = EncryptedSessionBackupManager.decrypt(encrypted, pass.copyOf()) as EncryptedBackupDecryptResult.Success
        assertFalse(result.payload.cookieInfoSupported)
        assertFalse(result.payload.hasFullCookieAttributes)
        val cookies = result.payload.apps[0].accounts[0].cookieBuckets[0].cookies
        assertEquals(listOf("sid=raw_val", "theme=dark"), cookies)
        assertTrue(cookies.none { it.contains("HttpOnly", ignoreCase = true) || it.contains("Secure", ignoreCase = true) })
    }

    @Test
    fun encrypt_usesUniqueRandomSaltAndIvEveryTime() {
        val pass = "AnotherPassphrase#42".toCharArray()
        val first = JSONObject(
            EncryptedSessionBackupManager.encrypt(
                samplePayload(),
                pass.copyOf(),
                iterations = EncryptedSessionBackupManager.MIN_PBKDF2_ITERATIONS,
            ),
        )
        val second = JSONObject(
            EncryptedSessionBackupManager.encrypt(
                samplePayload(),
                pass.copyOf(),
                iterations = EncryptedSessionBackupManager.MIN_PBKDF2_ITERATIONS,
            ),
        )
        assertNotEquals(first.getString("salt"), second.getString("salt"))
        assertNotEquals(first.getString("iv"), second.getString("iv"))
        assertNotEquals(first.getString("ciphertext"), second.getString("ciphertext"))
    }

    @Test
    fun decrypt_rejectsShortPassphraseWrongPassphraseTamperedCiphertextAndBadAad() {
        val pass = "CorrectHorseBattery1!".toCharArray()
        val encrypted = EncryptedSessionBackupManager.encrypt(
            samplePayload(),
            pass.copyOf(),
            iterations = EncryptedSessionBackupManager.MIN_PBKDF2_ITERATIONS,
        )

        assertEquals(
            EncryptedBackupDecryptResult.InvalidPassphraseLength,
            EncryptedSessionBackupManager.decrypt(encrypted, "short123".toCharArray()),
        )
        assertEquals(
            EncryptedBackupDecryptResult.WrongPassphraseOrCorrupted,
            EncryptedSessionBackupManager.decrypt(encrypted, "WrongPassphrase123!".toCharArray()),
        )

        val tamperedCt = JSONObject(encrypted).apply {
            val ctBytes = Base64.getDecoder().decode(getString("ciphertext"))
            ctBytes[0] = (ctBytes[0].toInt() xor 0xFF).toByte()
            put("ciphertext", Base64.getEncoder().encodeToString(ctBytes))
        }.toString()
        assertEquals(
            EncryptedBackupDecryptResult.WrongPassphraseOrCorrupted,
            EncryptedSessionBackupManager.decrypt(tamperedCt, pass.copyOf()),
        )

        val tamperedAad = JSONObject(encrypted).apply {
            put("iterations", EncryptedSessionBackupManager.MIN_PBKDF2_ITERATIONS + 1)
        }.toString()
        assertEquals(
            EncryptedBackupDecryptResult.WrongPassphraseOrCorrupted,
            EncryptedSessionBackupManager.decrypt(tamperedAad, pass.copyOf()),
        )

        assertEquals(
            EncryptedBackupDecryptResult.InvalidFormat,
            EncryptedSessionBackupManager.decrypt("not json {{{", pass.copyOf()),
        )
        val wrongFormat = JSONObject(encrypted).apply { put("format", "plain_backup") }.toString()
        assertEquals(
            EncryptedBackupDecryptResult.InvalidFormat,
            EncryptedSessionBackupManager.decrypt(wrongFormat, pass.copyOf()),
        )
    }

    @Test
    fun cookieDomainPolicy_excludesGeneralSsoAndOtherAppsUnlessExplicitlyRegistered() {
        // Claude allows its own domain + first-party auth domain (anthropic.com)
        assertTrue(SessionCookieDomainPolicy.isAllowedCookieUrl("https://app.claude.ai/chat", "https://claude.ai"))
        assertTrue(SessionCookieDomainPolicy.isAllowedCookieUrl("https://auth.anthropic.com", "https://claude.ai"))

        // General SSO and other apps are BLOCKED unless explicitly registered for Claude
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://accounts.google.com", "https://claude.ai"))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://github.com", "https://claude.ai"))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://muse.ai", "https://claude.ai"))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://notclaude.ai", "https://claude.ai"))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("http://claude.ai", "https://claude.ai"))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://claude.ai.evil.com", "https://claude.ai"))

        // When explicitly registered for this app, ONLY that exact domain/subdomain is allowed
        val registered = listOf("accounts.google.com")
        assertTrue(SessionCookieDomainPolicy.isAllowedCookieUrl("https://accounts.google.com", "https://claude.ai", registered))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://mail.google.com", "https://claude.ai", registered))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://google.com", "https://claude.ai", registered))

        // Muse does NOT include Claude or Anthropic
        val museOrigins = SessionCookieDomainPolicy.candidateOriginsForApp("https://muse.ai")
        assertEquals(listOf("https://muse.ai"), museOrigins)
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://claude.ai", "https://muse.ai"))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://anthropic.com", "https://muse.ai"))

        // Parser rejects wildcards, non-HTTPS schemes, localhost, and IPs
        val parsed = SessionCookieDomainPolicy.parseRegisteredLoginDomains(
            "https://accounts.google.com/login, *.evil.com, http://insecure.com, localhost, 127.0.0.1, auth0.com",
        )
        assertEquals(listOf("accounts.google.com", "auth0.com"), parsed)

        val sanitized = SessionCookieDomainPolicy.sanitizeCookieHeaderToEntries(
            "a=1; bad\r\nheader=2; =novalue; b=2; null\u0000byte=3",
        )
        assertEquals(listOf("a=1", "b=2"), sanitized)

        // Set-Cookie domain spoof check
        assertNull(
            SessionCookieDomainPolicy.sanitizeSetCookieEntry(
                rawSetCookie = "sid=1; Domain=.muse.ai; Path=/; Secure",
                appUrl = "https://claude.ai",
            ),
        )
        assertEquals(
            "sid=1; Domain=.claude.ai; Path=/; Secure; HttpOnly; SameSite=None",
            SessionCookieDomainPolicy.sanitizeSetCookieEntry(
                rawSetCookie = "sid=1; Domain=.claude.ai; Path=/; Secure; HttpOnly; SameSite=None",
                appUrl = "https://claude.ai",
            ),
        )
    }

    @Test
    fun readStreamWithLimit_rejectsOversizedStreams() {
        val small = ByteArrayInputStream("hello".toByteArray(Charsets.UTF_8))
        assertEquals("hello", EncryptedSessionBackupManager.readStreamWithLimit(small, maxBytes = 10))

        val oversized = ByteArrayInputStream(ByteArray(25) { 'x'.code.toByte() })
        assertNull(EncryptedSessionBackupManager.readStreamWithLimit(oversized, maxBytes = 10))
    }
}
