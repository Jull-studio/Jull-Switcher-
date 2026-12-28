package com.example.webview

import java.util.concurrent.ConcurrentHashMap

/**
 * Gates sensitive WebView side-effects (external link prompts, file choosers, popups, downloads)
 * so they only proceed when triggered by the currently displayed account, while unlocked, and
 * following a user tap/gesture.
 */
class UserActionGate(
    private val downloadGestureWindowMs: Long = DEFAULT_DOWNLOAD_GESTURE_WINDOW_MS,
) {
    private val lastTouchElapsedMs = ConcurrentHashMap<Long, Long>()

    fun recordUserTouch(accountId: Long, nowElapsedMs: Long) {
        lastTouchElapsedMs[accountId] = nowElapsedMs
    }

    fun clearAccount(accountId: Long) {
        lastTouchElapsedMs.remove(accountId)
    }

    fun clearAll() {
        lastTouchElapsedMs.clear()
    }

    fun canHandleUserGesture(
        isAccountActive: Boolean,
        isLocked: Boolean,
        hasGesture: Boolean,
    ): Boolean = !isLocked && isAccountActive && hasGesture

    fun canHandleFileChooser(
        isAccountActive: Boolean,
        isLocked: Boolean,
        nowElapsedMs: Long,
        accountId: Long,
    ): Boolean {
        if (isLocked || !isAccountActive) return false
        return hasRecentTouch(accountId, nowElapsedMs)
    }

    fun canTriggerDownload(
        accountId: Long,
        isAccountActive: Boolean,
        isLocked: Boolean,
        nowElapsedMs: Long,
    ): Boolean {
        if (isLocked || !isAccountActive) return false
        return hasRecentTouch(accountId, nowElapsedMs)
    }

    private fun hasRecentTouch(accountId: Long, nowElapsedMs: Long): Boolean {
        val lastTouch = lastTouchElapsedMs[accountId] ?: return false
        val delta = nowElapsedMs - lastTouch
        return delta in 0L..downloadGestureWindowMs
    }

    companion object {
        const val DEFAULT_DOWNLOAD_GESTURE_WINDOW_MS = 30_000L
    }
}
