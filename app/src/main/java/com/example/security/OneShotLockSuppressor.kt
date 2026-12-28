package com.example.security

/**
 * Single-use, time-bounded suppressor preventing App Lock from triggering when launching
 * expected system pickers (file chooser, SAF backup, share sheet, permission prompt).
 *
 * Uses monotonic elapsed milliseconds so wall-clock changes cannot extend the TTL.
 */
class OneShotLockSuppressor(
    private val defaultTtlMs: Long = DEFAULT_TTL_MS,
) {
    @Volatile
    private var expiresAtElapsedMs: Long = NONE

    fun suppress(nowElapsedMs: Long, ttlMs: Long = defaultTtlMs) {
        val safeTtl = ttlMs.coerceIn(1L, MAX_TTL_MS)
        expiresAtElapsedMs = nowElapsedMs + safeTtl
    }

    /**
     * Always clears the pending suppression (one-shot). Returns true only if it had not expired.
     */
    fun consume(nowElapsedMs: Long): Boolean {
        val deadline = expiresAtElapsedMs
        expiresAtElapsedMs = NONE
        return deadline != NONE && nowElapsedMs <= deadline
    }

    fun clear() {
        expiresAtElapsedMs = NONE
    }

    companion object {
        private const val NONE = -1L
        const val DEFAULT_TTL_MS = 30_000L
        const val MAX_TTL_MS = 120_000L
    }
}
