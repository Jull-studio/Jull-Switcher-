package com.example.data

import android.net.Uri

/**
 * Validates and normalizes web app URLs. Only HTTPS URLs are permitted so login
 * sessions never travel over cleartext HTTP.
 */
object UrlValidator {
    fun normalizeAndValidate(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val candidate = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> return null
            trimmed.contains("://") -> return null
            else -> "https://$trimmed"
        }

        val uri = runCatching { Uri.parse(candidate) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https") return null

        val host = uri.host?.trim().orEmpty()
        if (host.isEmpty() || !host.contains('.') || host.contains(' ')) return null

        return uri.toString()
    }

    fun extractHost(url: String): String {
        return runCatching { Uri.parse(url).host.orEmpty() }
            .getOrDefault("")
            .removePrefix("www.")
    }

    fun isSafeWebUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
    }
}
