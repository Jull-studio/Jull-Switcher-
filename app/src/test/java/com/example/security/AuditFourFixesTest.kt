package com.example.security

import android.content.ComponentCallbacks2
import androidx.test.core.app.ApplicationProvider
import com.example.SessionSwitcherApp
import com.example.ui.SessionViewModel
import com.example.webview.WebViewSessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditFourFixesTest {

    @Test
    fun importer_skipsAccountsWithoutValidCookiesAndNeverCreatesEmptyApp() = runTest {
        val createdApps = mutableListOf<Long>()
        val createdAccounts = mutableListOf<Long>()
        val deletedProfiles = mutableListOf<Pair<Long, String>>()
        val deletedAccounts = mutableListOf<Long>()
        val deletedApps = mutableListOf<Long>()

        val payload = EncryptedSessionPayload(
            exportedAtMs = 1L,
            cookieInfoSupported = true,
            apps = listOf(
                // App whose ONLY account has no valid cookies -> app must NOT be created.
                EncryptedAppSessionGroup(
                    name = "EmptyApp",
                    url = "https://empty.example.com",
                    accounts = listOf(
                        EncryptedAccountSession(
                            displayName = "Kosong1",
                            label = "",
                            colorHex = "#7DA2FF",
                            cookieBuckets = emptyList(),
                        ),
                    ),
                ),
                // App with 1 valid account and 1 cookie-less account.
                EncryptedAppSessionGroup(
                    name = "Claude",
                    url = "https://claude.ai",
                    accounts = listOf(
                        EncryptedAccountSession(
                            displayName = "TanpaCookie",
                            label = "",
                            colorHex = "#7DA2FF",
                            cookieBuckets = listOf(
                                EncryptedCookieBucket(
                                    originUrl = "https://evil.example.com",
                                    cookies = listOf("x=1"),
                                    preserveAttributes = true,
                                ),
                            ),
                        ),
                        EncryptedAccountSession(
                            displayName = "ValidAkun",
                            label = "Kerja",
                            colorHex = "#5CD6A9",
                            cookieBuckets = listOf(
                                EncryptedCookieBucket(
                                    originUrl = "https://claude.ai",
                                    cookies = listOf("sid=ok; Domain=.claude.ai; Path=/; Secure; HttpOnly"),
                                    preserveAttributes = true,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val report = EncryptedSessionImporter.importPayload(
            payload = payload,
            isLocked = { false },
            ensureApp = { _, _, _ ->
                val id = 100L + createdApps.size
                createdApps.add(id)
                id to true
            },
            createAccount = { _, _ ->
                val id = 200L + createdAccounts.size
                createdAccounts.add(id)
                CreatedImportAccount(id = id, profileName = "acct_new_$id")
            },
            importCookiesToProfile = { _, _, _, buckets -> buckets.sumOf { it.cookies.size } },
            deleteProfile = { id, profile -> deletedProfiles.add(id to profile) },
            deleteAccount = { id -> deletedAccounts.add(id) },
            deleteApp = { id -> deletedApps.add(id) },
        )

        assertFalse(report.cancelledByLock)
        assertEquals(1, report.importedAccounts)
        assertEquals(1, report.importedCookies)
        assertEquals(listOf("Kosong1", "TanpaCookie"), report.skippedAccountNames)
        assertTrue(report.usedFullCookieAttributes)
        assertEquals(listOf(100L), createdApps)
        assertEquals(listOf(200L), createdAccounts)
        assertTrue(deletedApps.isEmpty())
        assertTrue(deletedAccounts.isEmpty())
        assertTrue(deletedProfiles.isEmpty())
    }

    @Test
    fun importer_rollsBackOnlyNewlyCreatedRecordsOnFailureAndPreservesExistingData() = runTest {
        val existingAppId = 1L
        val existingAccountId = 10L
        val liveApps = mutableSetOf(existingAppId)
        val liveAccounts = mutableSetOf(existingAccountId)
        val deletedProfiles = mutableListOf<String>()

        var nextAppId = 20L
        var nextAccountId = 200L
        var importCalls = 0

        val payload = EncryptedSessionPayload(
            exportedAtMs = 1L,
            cookieInfoSupported = true,
            apps = listOf(
                EncryptedAppSessionGroup(
                    name = "ExistingApp",
                    url = "https://claude.ai",
                    accounts = listOf(
                        EncryptedAccountSession(
                            displayName = "BaruDiAppLama",
                            label = "",
                            colorHex = "#7DA2FF",
                            cookieBuckets = listOf(
                                EncryptedCookieBucket("https://claude.ai", listOf("a=1"), preserveAttributes = true),
                            ),
                        ),
                    ),
                ),
                EncryptedAppSessionGroup(
                    name = "BrandNewApp",
                    url = "https://newapp.example.com",
                    accounts = listOf(
                        EncryptedAccountSession(
                            displayName = "BaruDiAppBaru",
                            label = "",
                            colorHex = "#5CD6A9",
                            cookieBuckets = listOf(
                                EncryptedCookieBucket("https://newapp.example.com", listOf("b=2"), preserveAttributes = true),
                            ),
                        ),
                    ),
                ),
            ),
        )

        var threw = false
        try {
            EncryptedSessionImporter.importPayload(
                payload = payload,
                isLocked = { false },
                ensureApp = { _, url, _ ->
                    if (url == "https://claude.ai") {
                        existingAppId to false
                    } else {
                        val id = nextAppId++
                        liveApps.add(id)
                        id to true
                    }
                },
                createAccount = { _, _ ->
                    val id = nextAccountId++
                    liveAccounts.add(id)
                    CreatedImportAccount(id = id, profileName = "acct_import_$id")
                },
                importCookiesToProfile = { _, _, _, _ ->
                    importCalls++
                    if (importCalls == 2) throw IllegalStateException("Simulated failure")
                    1
                },
                deleteProfile = { _, profile -> deletedProfiles.add(profile) },
                deleteAccount = { id -> liveAccounts.remove(id) },
                deleteApp = { id -> liveApps.remove(id) },
            )
        } catch (_: IllegalStateException) {
            threw = true
        }

        assertTrue(threw)
        // Old app and old account MUST remain untouched; all new records MUST be gone.
        assertEquals(setOf(existingAppId), liveApps)
        assertEquals(setOf(existingAccountId), liveAccounts)
        assertEquals(listOf("acct_import_201", "acct_import_200"), deletedProfiles)
    }

    @Test
    fun importer_rollsBackOnLockOrCancellationMidImport() = runTest {
        val liveApps = mutableSetOf(1L)
        val liveAccounts = mutableSetOf(10L)
        val deletedProfiles = mutableListOf<String>()
        var locked = false
        var calls = 0

        val payload = EncryptedSessionPayload(
            exportedAtMs = 1L,
            cookieInfoSupported = true,
            apps = listOf(
                EncryptedAppSessionGroup(
                    name = "NewApp",
                    url = "https://one.example.com",
                    accounts = listOf(
                        EncryptedAccountSession(
                            displayName = "A1",
                            label = "",
                            colorHex = "#7DA2FF",
                            cookieBuckets = listOf(EncryptedCookieBucket("https://one.example.com", listOf("k=1"), true)),
                        ),
                        EncryptedAccountSession(
                            displayName = "A2",
                            label = "",
                            colorHex = "#7DA2FF",
                            cookieBuckets = listOf(EncryptedCookieBucket("https://one.example.com", listOf("k=2"), true)),
                        ),
                    ),
                ),
            ),
        )

        val report = EncryptedSessionImporter.importPayload(
            payload = payload,
            isLocked = { locked },
            ensureApp = { _, _, _ ->
                liveApps.add(50L)
                50L to true
            },
            createAccount = { _, acct ->
                val id = if (acct.displayName == "A1") 500L else 501L
                liveAccounts.add(id)
                CreatedImportAccount(id, "acct_${acct.displayName}")
            },
            importCookiesToProfile = { _, _, _, _ ->
                calls++
                locked = true // Simulate app lock engaging mid-import!
                1
            },
            deleteProfile = { _, profile -> deletedProfiles.add(profile) },
            deleteAccount = { id -> liveAccounts.remove(id) },
            deleteApp = { id -> liveApps.remove(id) },
        )

        assertTrue(report.cancelledByLock)
        assertEquals(0, report.importedAccounts)
        assertEquals(setOf(1L), liveApps)
        assertEquals(setOf(10L), liveAccounts)
        assertEquals(listOf("acct_A1"), deletedProfiles)

        // Also confirm CancellationException rolls back cleanly.
        var cancelled = false
        try {
            EncryptedSessionImporter.importPayload(
                payload = payload,
                isLocked = { false },
                ensureApp = { _, _, _ ->
                    liveApps.add(60L)
                    60L to true
                },
                createAccount = { _, _ ->
                    liveAccounts.add(600L)
                    CreatedImportAccount(600L, "acct_cancel")
                },
                importCookiesToProfile = { _, _, _, _ -> throw CancellationException("user cancelled") },
                deleteProfile = { _, profile -> deletedProfiles.add(profile) },
                deleteAccount = { id -> liveAccounts.remove(id) },
                deleteApp = { id -> liveApps.remove(id) },
            )
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertEquals(setOf(1L), liveApps)
        assertEquals(setOf(10L), liveAccounts)
        assertTrue(deletedProfiles.contains("acct_cancel"))
    }

    @Test
    fun importer_deletesNewAppIfAllAccountsFailToWriteCookies() = runTest {
        val liveApps = mutableSetOf<Long>()
        val liveAccounts = mutableSetOf<Long>()
        val deletedProfiles = mutableListOf<String>()

        val payload = EncryptedSessionPayload(
            exportedAtMs = 1L,
            cookieInfoSupported = true,
            apps = listOf(
                EncryptedAppSessionGroup(
                    name = "ZeroWriteApp",
                    url = "https://zero.example.com",
                    accounts = listOf(
                        EncryptedAccountSession(
                            displayName = "NoWrite",
                            label = "",
                            colorHex = "#7DA2FF",
                            cookieBuckets = listOf(EncryptedCookieBucket("https://zero.example.com", listOf("k=1"), true)),
                        ),
                    ),
                ),
            ),
        )

        val report = EncryptedSessionImporter.importPayload(
            payload = payload,
            isLocked = { false },
            ensureApp = { _, _, _ ->
                liveApps.add(99L)
                99L to true
            },
            createAccount = { _, _ ->
                liveAccounts.add(999L)
                CreatedImportAccount(999L, "acct_zero")
            },
            importCookiesToProfile = { _, _, _, _ -> 0 },
            deleteProfile = { _, profile -> deletedProfiles.add(profile) },
            deleteAccount = { id -> liveAccounts.remove(id) },
            deleteApp = { id -> liveApps.remove(id) },
        )

        assertEquals(0, report.importedAccounts)
        assertEquals(listOf("NoWrite"), report.skippedAccountNames)
        assertTrue(liveApps.isEmpty())
        assertTrue(liveAccounts.isEmpty())
        assertEquals(listOf("acct_zero"), deletedProfiles)
    }

    @Test
    @Suppress("DEPRECATION")
    fun trimMemoryTargetPoolSize_protectsDisplayedSessionsAndScalesBySeverity() {
        // Critical / moderate / complete -> keep ONLY displayed accounts
        assertEquals(
            1,
            WebViewSessionManager.trimMemoryTargetPoolSize(
                ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
                currentPoolSize = 6,
                protectedCount = 1,
            ),
        )
        assertEquals(
            2,
            WebViewSessionManager.trimMemoryTargetPoolSize(
                ComponentCallbacks2.TRIM_MEMORY_COMPLETE,
                currentPoolSize = 8,
                protectedCount = 2,
            ),
        )

        // Running low / background -> halve pool, never below protectedCount
        assertEquals(
            3,
            WebViewSessionManager.trimMemoryTargetPoolSize(
                ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
                currentPoolSize = 6,
                protectedCount = 1,
            ),
        )
        assertEquals(
            2,
            WebViewSessionManager.trimMemoryTargetPoolSize(
                ComponentCallbacks2.TRIM_MEMORY_BACKGROUND,
                currentPoolSize = 3,
                protectedCount = 2,
            ),
        )

        // Running moderate -> drop 1 LRU session
        assertEquals(
            5,
            WebViewSessionManager.trimMemoryTargetPoolSize(
                ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE,
                currentPoolSize = 6,
                protectedCount = 1,
            ),
        )

        // UI_HIDDEN should not aggressively evict
        assertNull(
            WebViewSessionManager.trimMemoryTargetPoolSize(
                ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN,
                currentPoolSize = 6,
                protectedCount = 1,
            ),
        )

        // Already at or below protectedCount -> never evict displayed sessions
        assertNull(
            WebViewSessionManager.trimMemoryTargetPoolSize(
                ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
                currentPoolSize = 2,
                protectedCount = 2,
            ),
        )
    }

    @Test
    fun rejectIfLockedForEncryptedBackup_wipesPassphraseWhenLocked() {
        val app = ApplicationProvider.getApplicationContext<SessionSwitcherApp>()
        val vm = SessionViewModel(app)
        val pass = "SecretPassphrase123!".toCharArray()

        // When unlocked, returns false and keeps passphrase intact.
        assertFalse(vm.rejectIfLockedForEncryptedBackup(pass))
        assertEquals("SecretPassphrase123!", String(pass))

        // Force locked state and verify passphrase is wiped to all null chars.
        val stateField = SessionViewModel::class.java.getDeclaredField("_securityState")
        stateField.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val flow = stateField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<com.example.ui.SecurityUiState>
        flow.value = flow.value.copy(appLockEnabled = true, isLocked = true)

        assertTrue(vm.rejectIfLockedForEncryptedBackup(pass))
        assertTrue(pass.all { it == '\u0000' })
    }
}
