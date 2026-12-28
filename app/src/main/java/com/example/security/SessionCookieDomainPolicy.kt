package com.example.security

import com.example.data.UrlValidator
import java.net.URI
import java.util.Locale

/**
 * Restricts encrypted session cookie export and import strictly to HTTPS origins belonging to
 * the account's configured web app domain and recognized SSO/OAuth login domains.
 */
object SessionCookieDomainPolicy {

    private val LOGIN_BASE_DOMAINS = setOf(
        "accounts.google.com",
        "google.com",
        "appleid.apple.com",
        "login.microsoftonline.com",
        "login.live.com",
        "github.com",
        "auth0.com",
        "clerk.com",
        "clerk.dev",
        "workos.com",
        "okta.com",
        "supabase.co",
        "firebaseapp.com",
        "anthropic.com",
        "claude.ai",
        "muse.ai",
    )

    private val MULTI_PART_PUBLIC_SUFFIXES = setOf(
        "co.id",
        "ac.id",
        "or.id",
        "go.id",
        "co.uk",
        "org.uk",
        "com.au",
        "co.jp",
    )

    /**
     * Returns the HTTPS origins to inspect when exporting cookies for a specific app profile.
     */
    fun candidateOriginsForApp(appUrl: String, lastUrl: String? = null): List<String> {
        val origins = LinkedHashSet<String>()
        toHttpsOrigin(appUrl)?.let { origins.add(it) }
        val appHost = extractNormalizedHost(appUrl)
        if (appHost != null) {
            val base = registrableDomain(appHost)
            if (base != appHost) {
                origins.add("https://$base")
            }
        }
        toHttpsOrigin(lastUrl)?.let { lastOrigin ->
            if (isAllowedCookieUrl(lastOrigin, appUrl)) {
                origins.add(lastOrigin)
            }
        }
        LOGIN_BASE_DOMAINS.forEach { domain ->
            origins.add("https://$domain")
        }
        return origins.toList()
    }

    /**
     * Returns true iff [cookieUrl] is a valid HTTPS URL whose host matches the app domain
     * (exact or subdomain) or a recognized login/SSO domain.
     */
    fun isAllowedCookieUrl(cookieUrl: String?, appUrl: String?): Boolean {
        if (cookieUrl.isNullOrBlank() || appUrl.isNullOrBlank()) return false
        val cookieUri = runCatching { URI(cookieUrl.trim()) }.getOrNull() ?: return false
        if (!cookieUri.scheme.equals("https", ignoreCase = true)) return false
        val cookieHost = cookieUri.host?.trim()?.lowercase(Locale.ROOT)?.removePrefix("www.")
            ?.takeIf { it.isNotEmpty() && !it.contains(' ') && it.contains('.') } ?: return false

        val appHost = extractNormalizedHost(appUrl) ?: return false
        val appBase = registrableDomain(appHost)

        if (isSameOrSubdomain(cookieHost, appBase)) return true
        return LOGIN_BASE_DOMAINS.any { allowed -> isSameOrSubdomain(cookieHost, allowed) }
    }

    /**
     * Filters a raw CookieManager header string ("k1=v1; k2=v2") into safe individual cookie
     * strings, rejecting control characters and oversized entries.
     */
    fun sanitizeCookieHeaderToEntries(rawHeader: String?): List<String> {
        if (rawHeader.isNullOrBlank()) return emptyList()
        return rawHeader.split(';')
            .map { it.trim() }
            .filter { entry ->
                entry.isNotEmpty() &&
                    entry.length <= MAX_SINGLE_COOKIE_LENGTH &&
                    entry.contains('=') &&
                    entry.substringBefore('=').isNotBlank() &&
                    entry.none { ch -> ch == '\r' || ch == '\n' || ch == '\u0000' }
            }
    }

    fun toHttpsOrigin(rawUrl: String?): String? {
        if (!UrlValidator.isSafeWebUrl(rawUrl)) return null
        val uri = runCatching { URI(rawUrl!!.trim()) }.getOrNull() ?: return null
        val host = uri.host?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
        val portPart = if (uri.port != -1 && uri.port != 443) ":${uri.port}" else ""
        return "https://$host$portPart"
    }

    private fun extractNormalizedHost(rawUrl: String): String? {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        return uri.host?.trim()?.lowercase(Locale.ROOT)?.removePrefix("www.")
            ?.takeIf { it.isNotEmpty() && it.contains('.') }
    }

    private fun isSameOrSubdomain(host: String, domain: String): Boolean {
        val h = host.lowercase(Locale.ROOT)
        val d = domain.lowercase(Locale.ROOT)
        return h == d || h.endsWith(".$d")
    }

    private fun registrableDomain(host: String): String {
        val labels = host.split('.').filter { it.isNotEmpty() }
        if (labels.size <= 2) return host
        val lastTwo = "${labels[labels.size - 2]}.${labels[labels.size - 1]}"
        return if (MULTI_PART_PUBLIC_SUFFIXES.contains(lastTwo) && labels.size >= 3) {
            "${labels[labels.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    private const val MAX_SINGLE_COOKIE_LENGTH = 8 * 1024
}
