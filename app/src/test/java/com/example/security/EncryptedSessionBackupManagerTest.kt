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
@Config(sdk = [34])
class EncryptedSessionBackupManagerTest {

    private fun samplePayload(): EncryptedSessionPayload = EncryptedSessionPayload(
        exportedAtMs = 1_735_000_000_000L,
        apps = listOf(
            EncryptedAppSessionGroup(
                name = "Claude",
                url = "https://claude.ai",
                accounts = listOf(
                    EncryptedAccountSession(
                        displayName = "Kerja",
                        label = "Pro",
                        colorHex = "#5CE1C6",
                        desktopMode = true,
                        cookieBuckets = listOf(
                            EncryptedCookieBucket(
                                originUrl = "https://claude.ai",
                                cookies = listOf("sessionKey=abc123; theme=dark"),
                            ),
                            EncryptedCookieBucket(
                                originUrl = "https://accounts.google.com",
                                cookies = listOf("SID=sso_cookie_value"),
                            ),
                            // Disallowed third-party domain must be dropped on encrypt AND decrypt.
                            EncryptedCookieBucket(
                                originUrl = "https://evil-tracker.example.com",
                                cookies = listOf("track=999"),
                            ),
                            // Non-HTTPS origin must be dropped.
                            EncryptedCookieBucket(
                                originUrl = "http://claude.ai",
                                cookies = listOf("insecure=1"),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    @Test
    fun encryptAndDecrypt_roundtripPreservesAllowedCookiesAndFiltersDisallowedDomains() {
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
        assertEquals(1, payload.apps.size)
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
        assertEquals(listOf("sessionKey=abc123", "theme=dark"), acct.cookieBuckets[0].cookies)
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

        // Short passphrase (< 12 chars)
        assertEquals(
            EncryptedBackupDecryptResult.InvalidPassphraseLength,
            EncryptedSessionBackupManager.decrypt(encrypted, "short123".toCharArray()),
        )

        // Wrong passphrase (>= 12 chars)
        assertEquals(
            EncryptedBackupDecryptResult.WrongPassphraseOrCorrupted,
            EncryptedSessionBackupManager.decrypt(encrypted, "WrongPassphrase123!".toCharArray()),
        )

        // Tampered ciphertext byte
        val tamperedCt = JSONObject(encrypted).apply {
            val ctBytes = Base64.getDecoder().decode(getString("ciphertext"))
            ctBytes[0] = (ctBytes[0].toInt() xor 0xFF).toByte()
            put("ciphertext", Base64.getEncoder().encodeToString(ctBytes))
        }.toString()
        assertEquals(
            EncryptedBackupDecryptResult.WrongPassphraseOrCorrupted,
            EncryptedSessionBackupManager.decrypt(tamperedCt, pass.copyOf()),
        )

        // Tampered AAD metadata (iterations changed)
        val tamperedAad = JSONObject(encrypted).apply {
            put("iterations", EncryptedSessionBackupManager.MIN_PBKDF2_ITERATIONS + 1)
        }.toString()
        assertEquals(
            EncryptedBackupDecryptResult.WrongPassphraseOrCorrupted,
            EncryptedSessionBackupManager.decrypt(tamperedAad, pass.copyOf()),
        )

        // Malformed JSON / wrong format ID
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
    fun cookieDomainPolicy_enforcesHttpsAndStrictHostBoundaries() {
        assertTrue(SessionCookieDomainPolicy.isAllowedCookieUrl("https://app.claude.ai/chat", "https://claude.ai"))
        assertTrue(SessionCookieDomainPolicy.isAllowedCookieUrl("https://accounts.google.com", "https://claude.ai"))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://notclaude.ai", "https://claude.ai"))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("http://claude.ai", "https://claude.ai"))
        assertFalse(SessionCookieDomainPolicy.isAllowedCookieUrl("https://claude.ai.evil.com", "https://claude.ai"))

        val sanitized = SessionCookieDomainPolicy.sanitizeCookieHeaderToEntries(
            "a=1; bad\r\nheader=2; =novalue; b=2; null\u0000byte=3",
        )
        assertEquals(listOf("a=1", "b=2"), sanitized)
    }

    @Test
    fun readStreamWithLimit_rejectsOversizedStreams() {
        val small = ByteArrayInputStream("hello".toByteArray(Charsets.UTF_8))
        assertEquals("hello", EncryptedSessionBackupManager.readStreamWithLimit(small, maxBytes = 10))

        val oversized = ByteArrayInputStream(ByteArray(25) { 'x'.code.toByte() })
        assertNull(EncryptedSessionBackupManager.readStreamWithLimit(oversized, maxBytes = 10))
    }
}
