package com.example.security

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

data class CreatedImportAccount(
    val id: Long,
    val profileName: String,
)

data class EncryptedImportReport(
    val importedAccounts: Int,
    val importedCookies: Int,
    val skippedAccountNames: List<String>,
    val usedFullCookieAttributes: Boolean,
    val cancelledByLock: Boolean = false,
)

/**
 * Coordinates safe encrypted session import:
 * - Skips accounts without valid cookies (without creating empty apps/accounts/profiles) and
 *   reports them by name.
 * - Tracks ONLY apps, accounts, and profiles newly created by this import run.
 * - On failure, cancellation, or app lock mid-import, rolls back ONLY those newly created
 *   records inside [NonCancellable], leaving all pre-existing data completely untouched.
 */
object EncryptedSessionImporter {

    suspend fun importPayload(
        payload: EncryptedSessionPayload,
        isLocked: () -> Boolean,
        ensureApp: suspend (name: String, normalizedUrl: String, loginDomains: List<String>) -> Pair<Long, Boolean>,
        createAccount: suspend (appId: Long, account: EncryptedAccountSession) -> CreatedImportAccount,
        importCookiesToProfile: suspend (
            profileName: String,
            appUrl: String,
            loginDomains: List<String>,
            buckets: List<EncryptedCookieBucket>,
        ) -> Int,
        deleteProfile: suspend (accountId: Long, profileName: String) -> Unit,
        deleteAccount: suspend (accountId: Long) -> Unit,
        deleteApp: suspend (appId: Long) -> Unit,
    ): EncryptedImportReport {
        val createdAppIds = mutableListOf<Long>()
        val createdAccounts = mutableListOf<CreatedImportAccount>()
        val skippedAccountNames = mutableListOf<String>()
        var importedAccounts = 0
        var importedCookies = 0
        var allImportedHadFullAttrs = payload.cookieInfoSupported

        suspend fun rollbackNewlyCreated() {
            withContext(NonCancellable) {
                for (acct in createdAccounts.asReversed()) {
                    runCatching { deleteProfile(acct.id, acct.profileName) }
                    runCatching { deleteAccount(acct.id) }
                }
                for (appId in createdAppIds.asReversed()) {
                    runCatching { deleteApp(appId) }
                }
            }
        }

        try {
            if (isLocked()) {
                return EncryptedImportReport(
                    importedAccounts = 0,
                    importedCookies = 0,
                    skippedAccountNames = emptyList(),
                    usedFullCookieAttributes = payload.cookieInfoSupported,
                    cancelledByLock = true,
                )
            }

            for (appGroup in payload.apps) {
                if (isLocked()) {
                    rollbackNewlyCreated()
                    return EncryptedImportReport(
                        importedAccounts = 0,
                        importedCookies = 0,
                        skippedAccountNames = emptyList(),
                        usedFullCookieAttributes = payload.cookieInfoSupported,
                        cancelledByLock = true,
                    )
                }

                // Pre-filter accounts with at least one valid cookie bucket for this app's domain scope.
                val validAccountsWithBuckets = mutableListOf<Pair<EncryptedAccountSession, List<EncryptedCookieBucket>>>()
                for (acct in appGroup.accounts) {
                    val sanitizedBuckets = acct.cookieBuckets.mapNotNull { bucket ->
                        if (!SessionCookieDomainPolicy.isAllowedCookieUrl(bucket.originUrl, appGroup.url, appGroup.loginDomains)) {
                            return@mapNotNull null
                        }
                        val validCookies = EncryptedSessionBackupManager.validateBucketCookies(
                            cookies = bucket.cookies,
                            preserveAttributes = bucket.preserveAttributes,
                            appUrl = appGroup.url,
                            loginDomains = appGroup.loginDomains,
                        )
                        if (validCookies.isEmpty()) null else bucket.copy(cookies = validCookies)
                    }
                    if (sanitizedBuckets.isEmpty()) {
                        skippedAccountNames.add(acct.displayName)
                    } else {
                        validAccountsWithBuckets.add(acct to sanitizedBuckets)
                    }
                }

                // Never create an empty app if none of its accounts have valid cookies.
                if (validAccountsWithBuckets.isEmpty()) continue

                val (appId, wasAppCreated) = ensureApp(appGroup.name, appGroup.url, appGroup.loginDomains)
                if (wasAppCreated) {
                    createdAppIds.add(appId)
                }

                var importedForThisApp = 0
                for ((acct, sanitizedBuckets) in validAccountsWithBuckets) {
                    if (isLocked()) {
                        rollbackNewlyCreated()
                        return EncryptedImportReport(
                            importedAccounts = 0,
                            importedCookies = 0,
                            skippedAccountNames = emptyList(),
                            usedFullCookieAttributes = payload.cookieInfoSupported,
                            cancelledByLock = true,
                        )
                    }

                    val created = createAccount(appId, acct)
                    createdAccounts.add(created)

                    val cookieCount = importCookiesToProfile(
                        created.profileName,
                        appGroup.url,
                        appGroup.loginDomains,
                        sanitizedBuckets,
                    )

                    if (cookieCount <= 0) {
                        // Roll back this single empty account immediately and record as skipped.
                        withContext(NonCancellable) {
                            runCatching { deleteProfile(created.id, created.profileName) }
                            runCatching { deleteAccount(created.id) }
                        }
                        createdAccounts.remove(created)
                        skippedAccountNames.add(acct.displayName)
                        continue
                    }

                    if (sanitizedBuckets.any { !it.preserveAttributes }) {
                        allImportedHadFullAttrs = false
                    }
                    importedCookies += cookieCount
                    importedAccounts++
                    importedForThisApp++
                }

                // If we created a brand-new app for this import but zero accounts succeeded for it, remove the empty app.
                if (wasAppCreated && importedForThisApp == 0) {
                    withContext(NonCancellable) {
                        runCatching { deleteApp(appId) }
                    }
                    createdAppIds.remove(appId)
                }
            }

            return EncryptedImportReport(
                importedAccounts = importedAccounts,
                importedCookies = importedCookies,
                skippedAccountNames = skippedAccountNames,
                usedFullCookieAttributes = allImportedHadFullAttrs,
            )
        } catch (ce: CancellationException) {
            rollbackNewlyCreated()
            throw ce
        } catch (e: Exception) {
            rollbackNewlyCreated()
            throw e
        }
    }
}
