package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlValidatorTest {

    @Test
    fun normalizeAndValidate_acceptsHttpsAndBareDomains() {
        assertEquals("https://muse.ai", UrlValidator.normalizeAndValidate("muse.ai"))
        assertEquals("https://claude.ai/chats", UrlValidator.normalizeAndValidate("  https://claude.ai/chats  "))
    }

    @Test
    fun normalizeAndValidate_rejectsHttpOtherSchemesAndInvalidHosts() {
        assertNull(UrlValidator.normalizeAndValidate(""))
        assertNull(UrlValidator.normalizeAndValidate("http://example.com"))
        assertNull(UrlValidator.normalizeAndValidate("javascript:alert(1)"))
        assertNull(UrlValidator.normalizeAndValidate("file:///etc/passwd"))
        assertNull(UrlValidator.normalizeAndValidate("localhost"))
        assertNull(UrlValidator.normalizeAndValidate("https://has space.com"))
    }

    @Test
    fun extractFirstHttpsUrl_extractsFromSentenceAndTrimsPunctuation() {
        assertEquals(
            "https://muse.ai/login?code=abc123",
            UrlValidator.extractFirstHttpsUrl("Silakan buka tautan ini: https://muse.ai/login?code=abc123."),
        )
        assertEquals(
            "https://example.com/path",
            UrlValidator.extractFirstHttpsUrl("Lihat (https://example.com/path), terima kasih!"),
        )
        assertEquals(
            "https://en.wikipedia.org/wiki/Android_(operating_system)",
            UrlValidator.extractFirstHttpsUrl("Baca https://en.wikipedia.org/wiki/Android_(operating_system)!"),
        )
        assertNull(UrlValidator.extractFirstHttpsUrl("Hanya http://insecure.example.com saja"))
        assertNull(UrlValidator.extractFirstHttpsUrl("Tidak ada tautan di sini"))
    }

    @Test
    fun stripQueryAndFragment_removesSensitiveParamsAndHash() {
        assertEquals(
            "https://muse.ai/chat/123",
            UrlValidator.stripQueryAndFragment("https://muse.ai/chat/123?token=secret&utm=1#section"),
        )
        assertEquals(
            "https://example.com:8443/app",
            UrlValidator.stripQueryAndFragment("https://example.com:8443/app?a=b"),
        )
        assertNull(UrlValidator.stripQueryAndFragment("http://example.com/page"))
        assertNull(UrlValidator.stripQueryAndFragment(null))
    }

    @Test
    fun isLikelyLoginUrl_detectsAuthPathsAndSensitiveQueryKeys() {
        assertTrue(UrlValidator.isLikelyLoginUrl("https://muse.ai/login"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://accounts.example.com/oauth/callback"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://claude.ai/magic-link"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://example.com/home?access_token=xyz"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://example.com/app?code=12345&state=abc"))
        assertTrue(UrlValidator.isLikelyLoginUrl(""))
        assertTrue(UrlValidator.isLikelyLoginUrl(null))

        assertFalse(UrlValidator.isLikelyLoginUrl("https://muse.ai/settings/general"))
        assertFalse(UrlValidator.isLikelyLoginUrl("https://claude.ai/chats?filter=recent"))
    }

    @Test
    fun isConfirmableExternalScheme_matchesOnlyAllowedSchemes() {
        assertTrue(UrlValidator.isConfirmableExternalScheme("mailto"))
        assertTrue(UrlValidator.isConfirmableExternalScheme("TEL"))
        assertTrue(UrlValidator.isConfirmableExternalScheme("sms"))
        assertTrue(UrlValidator.isConfirmableExternalScheme("http"))

        assertFalse(UrlValidator.isConfirmableExternalScheme("https"))
        assertFalse(UrlValidator.isConfirmableExternalScheme("javascript"))
        assertFalse(UrlValidator.isConfirmableExternalScheme("intent"))
        assertFalse(UrlValidator.isConfirmableExternalScheme(null))
    }

    @Test
    fun isLikelyLoginUrl_detectsSensitiveFragmentTokens() {
        assertTrue(UrlValidator.isLikelyLoginUrl("https://example.com/callback#access_token=secret"))
        assertTrue(UrlValidator.isLikelyLoginUrl("https://example.com/app#id_token=abc&state=1"))
    }

    @Test
    fun sanitizeLastUrlForPersistence_stripsQueryFragmentAndRejectsLoginUrls() {
        assertEquals(
            "https://muse.ai/chats/42",
            UrlValidator.sanitizeLastUrlForPersistence("https://muse.ai/chats/42?utm=1#top"),
        )
        assertNull(UrlValidator.sanitizeLastUrlForPersistence("https://muse.ai/login?next=/home"))
        assertNull(UrlValidator.sanitizeLastUrlForPersistence("https://example.com/app#access_token=xyz"))
        assertNull(UrlValidator.sanitizeLastUrlForPersistence("https://example.com/app?code=abc"))
        assertNull(UrlValidator.sanitizeLastUrlForPersistence("http://example.com/home"))
        assertNull(UrlValidator.sanitizeLastUrlForPersistence(null))
    }

    @Test
    fun isClearlyLoginPageUrl_isConservativeAndAvoidsFalsePositives() {
        assertTrue(UrlValidator.isClearlyLoginPageUrl("https://muse.ai/login"))
        assertTrue(UrlValidator.isClearlyLoginPageUrl("https://claude.ai/signin"))
        assertTrue(UrlValidator.isClearlyLoginPageUrl("https://accounts.google.com/v3/signin/identifier"))
        assertTrue(UrlValidator.isClearlyLoginPageUrl("https://login.microsoftonline.com/common/oauth2/authorize"))

        assertFalse(UrlValidator.isClearlyLoginPageUrl("https://muse.ai/chat/123"))
        assertFalse(UrlValidator.isClearlyLoginPageUrl("https://claude.ai/chats"))
        assertFalse(UrlValidator.isClearlyLoginPageUrl("https://muse.ai/auth-help"))
        assertFalse(UrlValidator.isClearlyLoginPageUrl("https://example.com/dashboard"))
        assertFalse(UrlValidator.isClearlyLoginPageUrl(""))
        assertFalse(UrlValidator.isClearlyLoginPageUrl(null))
    }
}
