package com.example

import com.example.data.AccountEntity
import com.example.data.AccountSessionItem
import com.example.data.WebAppEntity
import com.example.security.OneShotLockSuppressor
import com.example.ui.screens.formatSessionTabLabel
import com.example.webview.UserActionGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditSecurityAndUiTest {

    @Test
    fun oneShotLockSuppressor_consumesOnceAndRespectsExpiry() {
        val suppressor = OneShotLockSuppressor(defaultTtlMs = 5_000L)
        assertFalse(suppressor.consume(1_000L))

        suppressor.suppress(nowElapsedMs = 1_000L)
        assertTrue(suppressor.consume(4_000L))
        // Second consume must be false (one-shot)
        assertFalse(suppressor.consume(4_500L))

        suppressor.suppress(nowElapsedMs = 10_000L, ttlMs = 1_000L)
        // Expired
        assertFalse(suppressor.consume(11_500L))

        suppressor.suppress(nowElapsedMs = 20_000L, ttlMs = 5_000L)
        suppressor.clear()
        assertFalse(suppressor.consume(20_500L))
    }

    @Test
    fun userActionGate_blocksBackgroundLockedAndStaleActions() {
        val gate = UserActionGate(downloadGestureWindowMs = 2_000L)

        // External link / popup require unlocked + active + gesture
        assertTrue(gate.canHandleUserGesture(isAccountActive = true, isLocked = false, hasGesture = true))
        assertFalse(gate.canHandleUserGesture(isAccountActive = false, isLocked = false, hasGesture = true))
        assertFalse(gate.canHandleUserGesture(isAccountActive = true, isLocked = true, hasGesture = true))
        assertFalse(gate.canHandleUserGesture(isAccountActive = true, isLocked = false, hasGesture = false))

        // File chooser & download require recent touch on the exact account
        assertFalse(gate.canHandleFileChooser(isAccountActive = true, isLocked = false, nowElapsedMs = 1_000L, accountId = 7L))
        assertFalse(gate.canTriggerDownload(accountId = 7L, isAccountActive = true, isLocked = false, nowElapsedMs = 1_000L))

        gate.recordUserTouch(accountId = 7L, nowElapsedMs = 1_000L)
        assertTrue(gate.canHandleFileChooser(isAccountActive = true, isLocked = false, nowElapsedMs = 2_500L, accountId = 7L))
        assertTrue(gate.canTriggerDownload(accountId = 7L, isAccountActive = true, isLocked = false, nowElapsedMs = 2_500L))
        // Different account blocked
        assertFalse(gate.canTriggerDownload(accountId = 8L, isAccountActive = true, isLocked = false, nowElapsedMs = 2_500L))
        // Expired window blocked
        assertFalse(gate.canTriggerDownload(accountId = 7L, isAccountActive = true, isLocked = false, nowElapsedMs = 5_000L))
        // Locked blocked
        assertFalse(gate.canHandleFileChooser(isAccountActive = true, isLocked = true, nowElapsedMs = 2_000L, accountId = 7L))

        gate.clearAccount(7L)
        assertFalse(gate.canTriggerDownload(accountId = 7L, isAccountActive = true, isLocked = false, nowElapsedMs = 2_000L))
    }

    @Test
    fun formatSessionTabLabel_disambiguatesDuplicateNamesWithLabelOrAppName() {
        val muse = WebAppEntity(id = 1L, name = "Muse", url = "https://muse.ai")
        val claude = WebAppEntity(id = 2L, name = "Claude", url = "https://claude.ai")

        val item1 = AccountSessionItem(
            AccountEntity(id = 1L, appId = 1L, displayName = "Utama", profileName = "p1", label = "Kerja"),
            muse,
        )
        val item2 = AccountSessionItem(
            AccountEntity(id = 2L, appId = 2L, displayName = "Utama", profileName = "p2", label = ""),
            claude,
        )
        val item3 = AccountSessionItem(
            AccountEntity(id = 3L, appId = 1L, displayName = "Cadangan", profileName = "p3", label = ""),
            muse,
        )
        val all = listOf(item1, item2, item3)

        assertEquals("Utama (Kerja)", formatSessionTabLabel(item1, all))
        assertEquals("Utama (Claude)", formatSessionTabLabel(item2, all))
        assertEquals("Cadangan", formatSessionTabLabel(item3, all))
    }
}
