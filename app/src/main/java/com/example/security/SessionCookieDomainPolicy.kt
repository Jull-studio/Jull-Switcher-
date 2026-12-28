package com.example.security

import com.example.data.UrlValidator
import java.net.URI
import java.util.Locale

/**
 * Restricts encrypted session cookie export and import strictly to HTTPS origins belonging to
 * the account's configured web app domain, its explicit first-party auth domain (if any), and
 * login domains explicitly registered by the user for that specific app.
 *
 * General SSO domains (such as Google, Apple, Microsoft, or GitHub) and other apps' domains
 * are NOT included unless explicitly registered for that app.
 */
object SessionCookieDomainPolicy {

    /**
     * Strictly first-party auth domains owned by the same service vendor.
     * Unrelated SSO providers and other apps' domains must NEVER be listed here.
     */
    private val FIRST_PARTY_LOGIN_DOMAINS_BY_APP = mapOf(
        "claude.ai" to setOf("anthropic.com"),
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

    private val IPV4_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
    private val HOST_LABEL_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")
    private const val MAX_SINGLE_COOKIE_LENGTH = 8 * 1024
    private const val MAX_REGISTERED_DOMAINS = 20

    /**
     * Parses a user-supplied comma/whitespace/newline-separated list of login domains or HTTPS URLs.
     * Returns deduplicated, normalized lowercase hostnames (without leading "www." or ".").
     * Rejects wildcards, non-HTTPS schemes, IP literals, localhost, and malformed hosts.
     */
    fun parseRegisteredLoginDomains(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = LinkedHashSet<String>()
        raw.split(',', ';', '\n', '\r', ' ', '\t')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { token ->
                val normalized = normalizeSingleLoginDomain(token)
                if (normalized != null) {
                    result.add(normalized)
                }
                if (result.size >= MAX_REGISTERED_DOMAINS) return@forEach
            }
        return result.toList()
    }

    /**
     * Normalizes a single login domain or HTTPS URL token. Returns null if invalid.
     */
    fun normalizeSingleLoginDomain(rawToken: String?): String? {
        val trimmed = rawToken?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.contains('*') || trimmed.contains(' ')) return null
        val hostCandidate = if (trimmed.contains("://")) {
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            uri.host?.trim()
        } else {
            // Reject tokens with non-HTTPS scheme prefixes like "http:" or "javascript:"
            if (trimmed.contains(':')) return null
            trimmed.substringBefore('/').substringBefore('?').substringBefore('#')
        } ?: return null

        val cleaned = hostCandidate.lowercase(Locale.ROOT).removePrefix(".").removePrefix("www.")
        if (cleaned.isEmpty() || !cleaned.contains('.') || cleaned.endsWith('.')) return null
        if (cleaned == "localhost" || IPV4_REGEX.matches(cleaned) || cleaned.contains(':')) return null
        val labels = cleaned.split('.')
        if (labels.size < 2 || labels.any { !HOST_LABEL_REGEX.matches(it) }) return null
        return cleaned
    }

    fun formatRegisteredLoginDomains(domains: Collection<String>): String {
        return domains.mapNotNull { normalizeSingleLoginDomain(it) }
            .distinct()
            .take(MAX_REGISTERED_DOMAINS)
            .joinToString(", ")
    }

    /**
     * Returns the HTTPS origins to inspect when exporting cookies for a specific app profile.
     */
    fun candidateOriginsForApp(
        appUrl: String,
        lastUrl: String? = null,
        registeredLoginDomains: Collection<String> = emptyList(),
    ): List<String> {
        val normalizedRegistered = registeredLoginDomains
            .mapNotNull { normalizeSingleLoginDomain(it) }
            .toSet()
        val origins = LinkedHashSet<String>()
        toHttpsOrigin(appUrl)?.let { origins.add(it) }
        val appHost = extractNormalizedHost(appUrl)
        if (appHost != null) {
            val base = registrableDomain(appHost)
            if (base != appHost) {
                origins.add("https://$base")
            }
            FIRST_PARTY_LOGIN_DOMAINS_BY_APP[base]?.forEach { domain ->
                origins.add("https://$domain")
            }
        }
        toHttpsOrigin(lastUrl)?.let { lastOrigin ->
            if (isAllowedCookieUrl(lastOrigin, appUrl, normalizedRegistered)) {
                origins.add(lastOrigin)
            }
        }
        normalizedRegistered.forEach { domain ->
            origins.add("https://$domain")
        }
        return origins.toList()
    }

    /**
     * Returns true iff [cookieUrl] is a valid HTTPS URL whose host matches the app domain
     * (exact or subdomain), that app's explicit first-party login domain (if any), or a
     * login domain explicitly registered for this app.
     */
    fun isAllowedCookieUrl(
        cookieUrl: String?,
        appUrl: String?,
        registeredLoginDomains: Collection<String> = emptyList(),
    ): Boolean {
        if (cookieUrl.isNullOrBlank() || appUrl.isNullOrBlank()) return false
        val cookieUri = runCatching { URI(cookieUrl.trim()) }.getOrNull() ?: return false
        if (!cookieUri.scheme.equals("https", ignoreCase = true)) return false
        val cookieHost = cookieUri.host?.trim()?.lowercase(Locale.ROOT)?.removePrefix("www.")
            ?.takeIf { it.isNotEmpty() && !it.contains(' ') && it.contains('.') } ?: return false

        val appHost = extractNormalizedHost(appUrl) ?: return false
        val appBase = registrableDomain(appHost)

        if (isSameOrSubdomain(cookieHost, appBase)) return true

        val firstPartyDomains = FIRST_PARTY_LOGIN_DOMAINS_BY_APP[appBase].orEmpty()
        if (firstPartyDomains.any { allowed -> isSameOrSubdomain(cookieHost, allowed) }) return true

        return registeredLoginDomains.any { raw ->
            val allowed = normalizeSingleLoginDomain(raw) ?: return@any false
            isSameOrSubdomain(cookieHost, allowed)
        }
    }

    /**
     * Filters a raw CookieManager.getCookie() header string ("k1=v1; k2=v2") into safe individual
     * cookie strings without fabricating any attributes.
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

    /**
     * Validates a single full Set-Cookie string returned by CookieManagerCompat.getCookieInfo(),
     * preserving all real attributes (Secure, HttpOnly, SameSite, Domain, Path, Expires) verbatim
     * and rejecting control characters, malformed headers, or disallowed Domain attributes.
     */
    fun sanitizeSetCookieEntry(
        rawSetCookie: String?,
        appUrl: String? = null,
        registeredLoginDomains: Collection<String> = emptyList(),
    ): String? {
        val entry = rawSetCookie?.trim().orEmpty()
        if (entry.isEmpty() || entry.length > MAX_SINGLE_COOKIE_LENGTH) return null
        if (entry.any { ch -> ch == '\r' || ch == '\n' || ch == '\u0000' }) return null

        val nameValuePart = entry.substringBefore(';').trim()
        val eqIdx = nameValuePart.indexOf('=')
        if (eqIdx <= 0) return null
        val cookieName = nameValuePart.substring(0, eqIdx).trim()
        if (cookieName.isEmpty()) return null

        if (appUrl != null && !isSetCookieDomainAllowed(entry, appUrl, registeredLoginDomains)) {
            return null
        }
        return entry
    }

    /**
     * Verifies that if a Set-Cookie string contains a Domain attribute, that domain belongs to
     * the allowed domains for [appUrl] + [registeredLoginDomains]. Host-only cookies (no Domain
     * attribute) return true because the bucket origin itself is already validated.
     */
    fun isSetCookieDomainAllowed(
        rawSetCookie: String,
        appUrl: String,
        registeredLoginDomains: Collection<String> = emptyList(),
    ): Boolean {
        val parts = rawSetCookie.split(';')
        for (i in 1 until parts.size) {
            val attr = parts[i].trim()
            val eqIdx = attr.indexOf('=')
            if (eqIdx <= 0) continue
            val key = attr.substring(0, eqIdx).trim()
            if (!key.equals("domain", ignoreCase = true)) continue
            val rawDomain = attr.substring(eqIdx + 1).trim().removePrefix(".")
            if (rawDomain.isEmpty()) return false
            val normalizedDomain = normalizeSingleLoginDomain(rawDomain) ?: return false
            if (!isAllowedCookieUrl("https://$normalizedDomain", appUrl, registeredLoginDomains)) {
                return false
            }
        }
        return true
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
}
