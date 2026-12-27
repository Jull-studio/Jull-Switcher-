package com.example.muse

import android.net.Uri
import com.example.data.WebAppEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class MuseUsageResult(
    val usedPercent: Int?,
    val resetText: String?,
    val resetEpochMs: Long?,
    val remainingTokens: String?,
    val checkedAtMs: Long,
)

/**
 * Strictly local parser for muse.ai page text (from WebView evaluateJavascript).
 * Never guesses: any metric not explicitly present in the text returns null so the UI
 * displays "Tidak terbaca". No data ever leaves the device.
 */
object MuseUsageParser {

    fun isMuseApp(app: WebAppEntity): Boolean {
        val host = runCatching { Uri.parse(app.url).host.orEmpty().lowercase(Locale.ROOT) }
            .getOrDefault("")
            .removePrefix("www.")
        return host == "muse.ai" || host.endsWith(".muse.ai")
    }

    fun isMusePageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { Uri.parse(url).host.orEmpty().lowercase(Locale.ROOT) }
            .getOrDefault("")
            .removePrefix("www.")
        return host == "muse.ai" || host.endsWith(".muse.ai")
    }

    fun parse(rawText: String, nowMs: Long = System.currentTimeMillis()): MuseUsageResult {
        val text = rawText.replace("\r\n", "\n").trim()
        if (text.isEmpty()) {
            return MuseUsageResult(
                usedPercent = null,
                resetText = null,
                resetEpochMs = null,
                remainingTokens = null,
                checkedAtMs = nowMs,
            )
        }

        val usedPercent = parseUsedPercent(text)
        val remainingTokens = parseRemainingTokens(text)
        val (resetText, resetEpochMs) = parseResetInfo(text, nowMs)

        return MuseUsageResult(
            usedPercent = usedPercent,
            resetText = resetText,
            resetEpochMs = resetEpochMs,
            remainingTokens = remainingTokens,
            checkedAtMs = nowMs,
        )
    }

    private fun parseUsedPercent(text: String): Int? {
        // Explicit patterns like "42% used", "42% terpakai", "75% of limit"
        val p1 = Regex("""\b(\d{1,3})\s*%\s*(?:used|terpakai|of\s+(?:your\s+)?(?:limit|quota)|kuota|usage)\b""", RegexOption.IGNORE_CASE)
        p1.find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 0..100 }?.let { return it }

        // Explicit patterns like "Usage: 42%", "Used 65%", "Terpakai: 80%"
        val p2 = Regex("""\b(?:usage|used|terpakai|pemakaian)\b[^%\n]{0,24}?(\d{1,3})\s*%""", RegexOption.IGNORE_CASE)
        p2.find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 0..100 }?.let { return it }

        return null
    }

    private fun parseRemainingTokens(text: String): String? {
        // e.g. "Remaining tokens: 12,500", "Sisa token: 50K", "Tokens left: 8.4K"
        val p1 = Regex(
            """\b(?:remaining\s+tokens?|tokens?\s+remaining|tokens?\s+left|sisa\s+token|token\s+tersisa)\b\s*[:\-]?\s*([0-9][0-9.,]*\s*[kKmMbB]?)""",
            RegexOption.IGNORE_CASE,
        )
        p1.find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        // e.g. "12,500 tokens remaining", "50K tokens left", "10.000 token tersisa"
        val p2 = Regex(
            """\b([0-9][0-9.,]*\s*[kKmMbB]?)\s*(?:tokens?|token)\s*(?:remaining|left|tersisa)\b""",
            RegexOption.IGNORE_CASE,
        )
        p2.find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        return null
    }

    private fun parseResetInfo(text: String, nowMs: Long): Pair<String?, Long?> {
        // Grab explicit line/segment containing reset keywords.
        val lineRegex = Regex(
            """\b(?:resets?\s+(?:on|at|in)|reset(?:s|ting)?|tanggal\s+reset|di-?reset)\b[^\n]{0,56}""",
            RegexOption.IGNORE_CASE,
        )
        val match = lineRegex.find(text)?.value?.trim() ?: return null to null

        // 1) Relative explicit phrase: "resets in 3 days" / "reset in 5 hours"
        val relativeRegex = Regex(
            """\b(?:in|dalam)\s+(\d{1,3})\s*(day|days|hari|hour|hours|jam|minute|minutes|menit)\b""",
            RegexOption.IGNORE_CASE,
        )
        relativeRegex.find(match)?.let { rel ->
            val amount = rel.groupValues[1].toLongOrNull() ?: 0L
            val unit = rel.groupValues[2].lowercase(Locale.ROOT)
            val deltaMs = when {
                unit.startsWith("day") || unit == "hari" -> amount * 86_400_000L
                unit.startsWith("hour") || unit == "jam" -> amount * 3_600_000L
                unit.startsWith("min") || unit == "menit" -> amount * 60_000L
                else -> 0L
            }
            if (deltaMs > 0L) {
                return match to (nowMs + deltaMs)
            }
        }

        // 2) ISO date: yyyy-MM-dd
        val isoRegex = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
        isoRegex.find(match)?.let { m ->
            val parsed = parseDateWithFormats(m.value, listOf("yyyy-MM-dd"), nowMs)
            if (parsed != null) return m.value to parsed
        }

        // 3) English/Indonesian named month formats: "Jan 15, 2027", "15 Jan 2027", "15 Januari"
        val namedDateFormats = listOf(
            "MMM d, yyyy",
            "MMMM d, yyyy",
            "d MMM yyyy",
            "d MMMM yyyy",
            "MMM d",
            "MMMM d",
            "d MMM",
            "d MMMM",
        )
        val dateSubstringRegex = Regex(
            """\b(?:[A-Za-z]{3,12}\s+\d{1,2}(?:,\s*\d{4})?|\d{1,2}\s+[A-Za-z]{3,12}(?:\s+\d{4})?)\b""",
        )
        for (candidate in dateSubstringRegex.findAll(match)) {
            val epoch = parseDateWithFormats(candidate.value, namedDateFormats, nowMs)
            if (epoch != null) return candidate.value to epoch
        }

        // 4) Numeric slash date: dd/MM/yyyy or MM/dd/yyyy (prefer only 4-digit year to avoid ambiguity)
        val slashRegex = Regex("""\b(\d{1,2}/\d{1,2}/\d{4})\b""")
        slashRegex.find(match)?.let { m ->
            val parsed = parseDateWithFormats(m.value, listOf("dd/MM/yyyy"), nowMs)
            if (parsed != null) return m.value to parsed
        }

        // Keep exact literal reset text if found, with null epoch (never invent a timestamp!).
        return match to null
    }

    private fun parseDateWithFormats(value: String, patterns: List<String>, nowMs: Long): Long? {
        val locales = listOf(Locale.US, Locale.forLanguageTag("id-ID"))
        for (pattern in patterns) {
            for (locale in locales) {
                val parsed = runCatching {
                    val sdf = SimpleDateFormat(pattern, locale).apply { isLenient = false }
                    sdf.parse(value)
                }.getOrNull() ?: continue

                val cal = Calendar.getInstance().apply { time = parsed }
                if (!pattern.contains("yyyy")) {
                    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
                    cal.set(Calendar.YEAR, nowCal.get(Calendar.YEAR))
                    // If month/day already passed this year, it refers to next year's reset.
                    if (cal.timeInMillis < nowMs - 86_400_000L) {
                        cal.add(Calendar.YEAR, 1)
                    }
                }
                return cal.timeInMillis
            }
        }
        return null
    }

    fun formatCheckedTime(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("id-ID")).format(Date(epochMs))
    }

    fun formatShortTime(epochMs: Long): String {
        if (epochMs <= 0L) return ""
        return SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")).format(Date(epochMs))
    }
}
