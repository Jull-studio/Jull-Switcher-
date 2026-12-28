package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.webkit.WebView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.SessionSwitcherApp
import com.example.data.AccountBackupManager
import com.example.data.AccountEntity
import com.example.data.AccountLoginStatus
import com.example.data.AccountSessionItem
import com.example.data.AppPreferences
import com.example.data.AppWithAccounts
import com.example.data.PromptTemplateEntity
import com.example.data.SharedFileCache
import com.example.data.UrlValidator
import com.example.data.WebAppEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.muse.MuseResetReminderWorker
import com.example.muse.MuseUsageParser
import com.example.security.AppLockHelper
import com.example.security.CreatedImportAccount
import com.example.security.DeviceAuthStatus
import com.example.security.EncryptedAccountSession
import com.example.security.EncryptedAppSessionGroup
import com.example.security.EncryptedBackupDecryptResult
import com.example.security.EncryptedSessionBackupManager
import com.example.security.EncryptedSessionImporter
import com.example.security.EncryptedSessionPayload
import com.example.security.SessionCookieDomainPolicy
import com.example.service.SessionKeepAliveService
import com.example.shortcut.AccountShortcutManager
import com.example.ui.theme.AccountColorPalette
import com.example.webview.DownloadEvent
import com.example.webview.ProfileCleanupResult
import com.example.webview.SessionPoolSnapshot
import com.example.webview.WebViewErrorKind
import java.util.Arrays
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

enum class DockTab {
    SESSIONS,
    MUSE_USAGE,
    ACCOUNTS,
    STATUS,
}

data class MuseGuideState(
    val accountId: Long,
    val isChecking: Boolean = false,
    val needsManualOpen: Boolean = false,
)

data class PendingSharePayload(
    val text: String? = null,
    val fileUris: List<Uri> = emptyList(),
)

data class ActiveShareBanner(
    val accountId: Long,
    val text: String? = null,
    val fileUris: List<Uri> = emptyList(),
)

sealed interface AppDialogState {
    data object None : AppDialogState
    data class EditApp(val existing: WebAppEntity? = null) : AppDialogState
    data class EditAccount(val preselectedAppId: Long? = null, val existing: AccountEntity? = null) : AppDialogState
    data class ConfirmLogout(val item: AccountSessionItem) : AppDialogState
    data class ConfirmDeleteAccount(val item: AccountSessionItem) : AppDialogState
    data class ConfirmDeleteApp(val group: AppWithAccounts) : AppDialogState
    data class ConfirmHibernateApp(val group: AppWithAccounts) : AppDialogState
    data class SharePicker(val payload: PendingSharePayload) : AppDialogState
    data class ConfirmExternalLink(val url: String, val scheme: String) : AppDialogState
    data class EncryptedBackupPassphrase(val isExport: Boolean) : AppDialogState
    data object PromptTemplatesList : AppDialogState
    data class EditPromptTemplate(val existing: PromptTemplateEntity? = null) : AppDialogState
    data class ConfirmDeleteTemplate(val template: PromptTemplateEntity) : AppDialogState
}

data class SecurityUiState(
    val appLockEnabled: Boolean = false,
    val isLocked: Boolean = false,
    val isAuthLoaded: Boolean = false,
    val authStatus: DeviceAuthStatus = DeviceAuthStatus.AVAILABLE,
    val flagSecureEnabled: Boolean = false,
    val webDarkModeEnabled: Boolean = true,
    val thirdPartyCookiesEnabled: Boolean = true,
)

data class PendingProfileCleanup(
    val accountId: Long,
    val displayName: String,
    val profileName: String,
    val deleteAccountAfter: Boolean,
    val result: ProfileCleanupResult,
)

data class SessionRuntimeState(
    val isDualMode: Boolean = false,
    val secondaryAccountId: Long? = null,
    val dualSplitRatio: Float = 0.5f,
    val hibernatedAccountIds: Set<Long> = emptySet(),
    val keepAliveEnabled: Boolean = false,
    val isServiceRunning: Boolean = false,
    val activeShareBanner: ActiveShareBanner? = null,
    val museGuideState: MuseGuideState? = null,
    val pendingCleanups: Map<Long, PendingProfileCleanup> = emptyMap(),
    val isSavingDialog: Boolean = false,
    val isProcessingEncryptedBackup: Boolean = false,
    val maxActiveSessions: Int = AppPreferences.DEFAULT_MAX_ACTIVE_SESSIONS,
)

data class MainUiState(
    val selectedTab: DockTab = DockTab.SESSIONS,
    val appsWithAccounts: List<AppWithAccounts> = emptyList(),
    val apps: List<WebAppEntity> = emptyList(),
    val sessionItems: List<AccountSessionItem> = emptyList(),
    val promptTemplates: List<PromptTemplateEntity> = emptyList(),
    val activeAccountId: Long? = null,
    val dialogState: AppDialogState = AppDialogState.None,
    val poolSnapshot: SessionPoolSnapshot = SessionPoolSnapshot(),
    val securityState: SecurityUiState = SecurityUiState(),
    val runtimeState: SessionRuntimeState = SessionRuntimeState(),
    val isReady: Boolean = false,
) {
    val activeSession: AccountSessionItem?
        get() = sessionItems.firstOrNull { it.account.id == activeAccountId }
            ?: sessionItems.firstOrNull()

    val secondarySession: AccountSessionItem?
        get() {
            if (!runtimeState.isDualMode) return null
            val primaryId = activeSession?.account?.id ?: return null
            val candidate = sessionItems.firstOrNull {
                it.account.id == runtimeState.secondaryAccountId && it.account.id != primaryId
            }
            return candidate ?: sessionItems.firstOrNull { it.account.id != primaryId }
        }

    val museSessionsSortedByReset: List<AccountSessionItem>
        get() = sessionItems
            .filter { MuseUsageParser.isMuseApp(it.app) }
            .sortedWith(
                compareBy<AccountSessionItem>(
                    { it.account.usageResetEpochMs == null },
                    { it.account.usageResetEpochMs ?: Long.MAX_VALUE },
                    { it.account.displayName.lowercase() },
                ),
            )
}

class SessionViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SessionSwitcherApp
    private val repository = app.repository
    private val templateRepository = app.promptTemplateRepository
    private val preferences = app.preferences
    val webViewManager = app.webViewSessionManager
    val customFullscreenView = webViewManager.customFullscreenView

    private val _selectedTab = MutableStateFlow(DockTab.SESSIONS)
    private val _activeAccountId = MutableStateFlow<Long?>(null)
    private val _dialogState = MutableStateFlow<AppDialogState>(AppDialogState.None)
    private val _isReady = MutableStateFlow(false)

    private val _isDualMode = MutableStateFlow(false)
    private val _secondaryAccountId = MutableStateFlow<Long?>(null)
    private val _dualSplitRatio = MutableStateFlow(0.5f)
    private val _hibernatedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _keepAliveEnabled = MutableStateFlow(false)
    private val _activeShareBanner = MutableStateFlow<ActiveShareBanner?>(null)
    private val _museGuideState = MutableStateFlow<MuseGuideState?>(null)
    private val _pendingCleanups = MutableStateFlow<Map<Long, PendingProfileCleanup>>(emptyMap())
    private val _isSavingDialog = MutableStateFlow(false)
    private val _isProcessingEncryptedBackup = MutableStateFlow(false)
    private val _maxActiveSessions = MutableStateFlow(AppPreferences.DEFAULT_MAX_ACTIVE_SESSIONS)
    private var pendingShortcutAccountId: Long? = null

    private val pendingUrlWriteJobs = ConcurrentHashMap<Long, Job>()
    private val urlWriteGeneration = ConcurrentHashMap<Long, Long>()
    private val isSavingApp = AtomicBoolean(false)
    private val isSavingAccount = AtomicBoolean(false)
    private val isSavingTemplate = AtomicBoolean(false)

    private data class StagedUpload(
        val accountId: Long,
        val uris: List<Uri>,
    )

    private var stagedUpload: StagedUpload? = null

    private val _securityState = MutableStateFlow(
        SecurityUiState(authStatus = AppLockHelper.checkStatus(application)),
    )

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val extraRuntimeFlow = combine(
        combine(_activeShareBanner, _museGuideState, _pendingCleanups) { banner, guide, cleanups ->
            Triple(banner, guide, cleanups)
        },
        combine(_isSavingDialog, _isProcessingEncryptedBackup, _maxActiveSessions) { saving, encBusy, maxSessions ->
            Triple(saving, encBusy, maxSessions)
        },
    ) { first, second ->
        ExtraRuntime(
            banner = first.first,
            guide = first.second,
            cleanups = first.third,
            isSavingDialog = second.first,
            isProcessingEncryptedBackup = second.second,
            maxActiveSessions = second.third,
        )
    }

    private data class ExtraRuntime(
        val banner: ActiveShareBanner?,
        val guide: MuseGuideState?,
        val cleanups: Map<Long, PendingProfileCleanup>,
        val isSavingDialog: Boolean,
        val isProcessingEncryptedBackup: Boolean,
        val maxActiveSessions: Int,
    )

    private val runtimeFlow = combine(
        combine(_isDualMode, _secondaryAccountId, _dualSplitRatio) { dual, secId, ratio ->
            Triple(dual, secId, ratio)
        },
        combine(_hibernatedIds, _keepAliveEnabled, SessionKeepAliveService.isRunning) { hib, keep, running ->
            Triple(hib, keep, running)
        },
        extraRuntimeFlow,
    ) { dualState, svcState, extra ->
        SessionRuntimeState(
            isDualMode = dualState.first,
            secondaryAccountId = dualState.second,
            dualSplitRatio = dualState.third,
            hibernatedAccountIds = svcState.first,
            keepAliveEnabled = svcState.second,
            isServiceRunning = svcState.third,
            activeShareBanner = extra.banner,
            museGuideState = extra.guide,
            pendingCleanups = extra.cleanups,
            isSavingDialog = extra.isSavingDialog,
            isProcessingEncryptedBackup = extra.isProcessingEncryptedBackup,
            maxActiveSessions = extra.maxActiveSessions,
        )
    }

    private val dataFlow = combine(
        repository.appsWithAccounts,
        repository.apps,
        repository.sessionItems,
        templateRepository.templates,
    ) { groups, apps, sessions, templates ->
        DataBundle(groups, apps, sessions, templates)
    }

    private data class DataBundle(
        val groups: List<AppWithAccounts>,
        val apps: List<WebAppEntity>,
        val sessions: List<AccountSessionItem>,
        val templates: List<PromptTemplateEntity>,
    )

    val uiState: StateFlow<MainUiState> = combine(
        combine(_selectedTab, _activeAccountId, _dialogState) { tab, activeId, dialog ->
            Triple(tab, activeId, dialog)
        },
        dataFlow,
        combine(webViewManager.snapshot, _isReady, _securityState) { snapshot, ready, security ->
            Triple(snapshot, ready, security)
        },
        runtimeFlow,
    ) { navState, dataState, webState, runtime ->
        val (tab, activeId, dialog) = navState
        val (snapshot, ready, security) = webState

        val resolvedActiveId = when {
            activeId != null && dataState.sessions.any { it.account.id == activeId } -> activeId
            dataState.sessions.isNotEmpty() -> dataState.sessions.first().account.id
            else -> null
        }

        MainUiState(
            selectedTab = tab,
            appsWithAccounts = dataState.groups,
            apps = dataState.apps,
            sessionItems = dataState.sessions,
            promptTemplates = dataState.templates,
            activeAccountId = resolvedActiveId,
            dialogState = dialog,
            poolSnapshot = snapshot,
            securityState = security,
            runtimeState = runtime,
            isReady = ready,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState(
            poolSnapshot = webViewManager.snapshot.value,
            securityState = _securityState.value,
        ),
    )

    init {
        app.onTrimMemoryRequested = { level -> onTrimMemory(level) }
        webViewManager.onUrlChanged = { accountId, url ->
            val sanitized = UrlValidator.sanitizeLastUrlForPersistence(url)
            val loginStatus = if (UrlValidator.isClearlyLoginPageUrl(url)) {
                AccountLoginStatus.NEEDS_LOGIN
            } else {
                AccountLoginStatus.UNKNOWN
            }
            val expectedGen = urlWriteGeneration[accountId] ?: 0L
            pendingUrlWriteJobs[accountId]?.cancel()
            val job = viewModelScope.launch {
                if ((urlWriteGeneration[accountId] ?: 0L) != expectedGen) return@launch
                repository.updateAccountLoginStatus(accountId, loginStatus)
                if (sanitized != null) {
                    repository.updateAccountLastUrl(accountId, sanitized)
                }
            }
            pendingUrlWriteJobs[accountId] = job
        }

        webViewManager.isAccountActive = { accountId ->
            _selectedTab.value == DockTab.SESSIONS &&
                !_securityState.value.isLocked &&
                (
                    uiState.value.activeSession?.account?.id == accountId ||
                        uiState.value.secondarySession?.account?.id == accountId
                    )
        }

        webViewManager.onExternalLinkRequested = { url, scheme ->
            if (!_securityState.value.isLocked && _selectedTab.value == DockTab.SESSIONS) {
                _dialogState.value = AppDialogState.ConfirmExternalLink(url = url, scheme = scheme)
            }
        }

        webViewManager.onDownloadEvent = { event ->
            val msg = when (event) {
                is DownloadEvent.Started -> app.getString(R.string.msg_download_started, event.fileName)
                is DownloadEvent.Saved -> app.getString(R.string.msg_download_saved, event.fileName)
                DownloadEvent.BlobTooLarge -> app.getString(R.string.msg_download_blob_too_large)
                DownloadEvent.Unsupported -> app.getString(R.string.msg_download_unsupported)
                is DownloadEvent.Failed -> app.getString(R.string.msg_download_failed, event.fileName)
            }
            emitMessage(msg)
        }

        // Keep toggle synced with DataStore so pressing "Hentikan" in the notification turns it OFF.
        viewModelScope.launch {
            preferences.keepAliveEnabled.collect { enabled ->
                _keepAliveEnabled.value = enabled
            }
        }

        // Keep ongoing foreground notification updated whenever active WebView count changes.
        viewModelScope.launch {
            webViewManager.snapshot.collect { snapshot ->
                if (_keepAliveEnabled.value && SessionKeepAliveService.isRunning.value) {
                    SessionKeepAliveService.startOrUpdate(
                        app,
                        snapshot.activeAccountIds.size,
                        _maxActiveSessions.value,
                    )
                }
            }
        }

        // Keep privacy toggles synced with DataStore and live WebViews.
        viewModelScope.launch {
            combine(
                preferences.flagSecureEnabled,
                preferences.webDarkModeEnabled,
                preferences.thirdPartyCookiesEnabled,
            ) { flagSecure, darkMode, thirdPartyCookies ->
                Triple(flagSecure, darkMode, thirdPartyCookies)
            }.collect { (flagSecure, darkMode, thirdPartyCookies) ->
                _securityState.value = _securityState.value.copy(
                    flagSecureEnabled = flagSecure,
                    webDarkModeEnabled = darkMode,
                    thirdPartyCookiesEnabled = thirdPartyCookies,
                )
                webViewManager.updatePrivacySettings(darkMode, thirdPartyCookies)
            }
        }

        viewModelScope.launch {
            val alreadySeeded = preferences.starterAppsSeeded.first()
            repository.ensureStarterApps(alreadySeeded = alreadySeeded)
            if (!alreadySeeded) {
                preferences.setStarterAppsSeeded(true)
            }
            val lockEnabled = preferences.appLockEnabled.first()
            val keepAlive = preferences.keepAliveEnabled.first()
            val flagSecure = preferences.flagSecureEnabled.first()
            val darkMode = preferences.webDarkModeEnabled.first()
            val thirdPartyCookies = preferences.thirdPartyCookiesEnabled.first()
            val savedMaxSessions = preferences.maxActiveSessions.first()
            _maxActiveSessions.value = savedMaxSessions
            webViewManager.setMaxActiveWebViews(savedMaxSessions, emptySet())
            if (savedMaxSessions <= 1) {
                _isDualMode.value = false
                _secondaryAccountId.value = null
            }
            val status = AppLockHelper.checkStatus(app)
            // Fail-closed: keep locked whenever app lock is enabled, even if auth is unavailable.
            val shouldLockInitially = lockEnabled
            val hasNotificationPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    app,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            val effectiveKeepAlive = keepAlive && hasNotificationPermission
            if (keepAlive && !hasNotificationPermission) {
                preferences.setKeepAliveEnabled(false)
            }
            _keepAliveEnabled.value = effectiveKeepAlive
            webViewManager.updatePrivacySettings(darkMode, thirdPartyCookies)
            webViewManager.setLockedPaused(shouldLockInitially)
            _securityState.value = SecurityUiState(
                appLockEnabled = lockEnabled,
                isLocked = shouldLockInitially,
                isAuthLoaded = true,
                authStatus = status,
                flagSecureEnabled = flagSecure,
                webDarkModeEnabled = darkMode,
                thirdPartyCookiesEnabled = thirdPartyCookies,
            )
            webViewManager.refreshCapabilityStatus()
            _isReady.value = true
            if (!shouldLockInitially) {
                consumePendingShortcutIfUnlocked()
            }
            if (effectiveKeepAlive) {
                val dispatched = SessionKeepAliveService.startOrUpdate(
                    app,
                    webViewManager.snapshot.value.activeAccountIds.size,
                    savedMaxSessions,
                )
                if (!dispatched) {
                    preferences.setKeepAliveEnabled(false)
                    _keepAliveEnabled.value = false
                }
            }
        }
    }

    fun selectDockTab(tab: DockTab) {
        _selectedTab.value = tab
    }

    fun selectAccountTab(accountId: Long) {
        _activeAccountId.value = accountId
        _selectedTab.value = DockTab.SESSIONS
        viewModelScope.launch {
            repository.touchAccountOpened(accountId)
        }
    }

    fun toggleDualMode() {
        val next = !_isDualMode.value
        if (next && _maxActiveSessions.value <= 1) {
            emitMessage(app.getString(R.string.msg_dual_mode_disabled_by_limit))
            return
        }
        _isDualMode.value = next
        if (next) {
            val primaryId = uiState.value.activeSession?.account?.id
            val currentSec = _secondaryAccountId.value
            if (currentSec == null || currentSec == primaryId) {
                _secondaryAccountId.value = uiState.value.sessionItems
                    .firstOrNull { it.account.id != primaryId }
                    ?.account?.id
            }
        }
    }

    fun selectSecondaryAccount(accountId: Long) {
        _secondaryAccountId.value = accountId
    }

    fun updateDualSplitRatio(ratio: Float) {
        _dualSplitRatio.value = ratio.coerceIn(0.25f, 0.75f)
    }

    fun setMaxActiveSessions(limit: Int) {
        val clamped = limit.coerceIn(
            AppPreferences.MIN_ACTIVE_SESSIONS,
            AppPreferences.MAX_ACTIVE_SESSIONS_LIMIT,
        )
        val previous = _maxActiveSessions.value
        _maxActiveSessions.value = clamped

        var dualWasDisabled = false
        if (clamped <= 1 && _isDualMode.value) {
            _isDualMode.value = false
            _secondaryAccountId.value = null
            dualWasDisabled = true
        }

        val protectedIds = buildSet {
            uiState.value.activeSession?.account?.id?.let(::add)
            if (clamped >= 2 && _isDualMode.value) {
                uiState.value.secondarySession?.account?.id?.let(::add)
            }
        }
        val evictedIds = webViewManager.setMaxActiveWebViews(clamped, protectedIds)
        if (evictedIds.isNotEmpty()) {
            _hibernatedIds.value = _hibernatedIds.value + evictedIds
        }

        viewModelScope.launch {
            preferences.setMaxActiveSessions(clamped)
            if (_keepAliveEnabled.value && SessionKeepAliveService.isRunning.value) {
                SessionKeepAliveService.startOrUpdate(
                    app,
                    webViewManager.snapshot.value.activeAccountIds.size,
                    clamped,
                )
            }
        }

        when {
            clamped < previous && evictedIds.isNotEmpty() -> emitMessage(
                app.getString(R.string.msg_session_limit_lowered, clamped, evictedIds.size),
            )
            dualWasDisabled -> emitMessage(app.getString(R.string.msg_dual_mode_disabled_by_limit))
        }
    }

    fun hibernateAccount(item: AccountSessionItem) {
        webViewManager.hibernateAccount(item.account.id)
        _hibernatedIds.value = _hibernatedIds.value + item.account.id
        emitMessage(app.getString(R.string.msg_account_hibernated, item.account.displayName))
    }

    fun requestHibernateAppConfirmation(group: AppWithAccounts) {
        if (group.accounts.isEmpty()) return
        _dialogState.value = AppDialogState.ConfirmHibernateApp(group)
    }

    fun confirmHibernateApp(group: AppWithAccounts) {
        _dialogState.value = AppDialogState.None
        val ids = group.accounts.map { it.id }
        if (ids.isEmpty()) return
        ids.forEach { webViewManager.hibernateAccount(it) }
        _hibernatedIds.value = _hibernatedIds.value + ids
        emitMessage(app.getString(R.string.msg_app_hibernated_all, ids.size, group.app.name))
    }

    fun wakeAccount(item: AccountSessionItem) {
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        emitMessage(app.getString(R.string.msg_account_woken, item.account.displayName))
    }

    fun setKeepAliveEnabled(enabled: Boolean, silent: Boolean = false) {
        viewModelScope.launch {
            if (!enabled) {
                preferences.setKeepAliveEnabled(false)
                _keepAliveEnabled.value = false
                SessionKeepAliveService.stop(app)
                if (!silent) {
                    emitMessage(app.getString(R.string.msg_fgs_stopped))
                }
                return@launch
            }

            val dispatched = SessionKeepAliveService.startOrUpdate(
                app,
                webViewManager.snapshot.value.activeAccountIds.size,
                _maxActiveSessions.value,
            )
            if (!dispatched) {
                preferences.setKeepAliveEnabled(false)
                _keepAliveEnabled.value = false
                emitMessage(app.getString(R.string.msg_fgs_start_failed))
                return@launch
            }

            val actuallyRunning = withTimeoutOrNull(1_500L) {
                SessionKeepAliveService.isRunning.first { it }
            } == true

            if (actuallyRunning) {
                preferences.setKeepAliveEnabled(true)
                _keepAliveEnabled.value = true
                if (!silent) {
                    emitMessage(app.getString(R.string.msg_fgs_started))
                }
            } else {
                preferences.setKeepAliveEnabled(false)
                _keepAliveEnabled.value = false
                emitMessage(app.getString(R.string.msg_fgs_start_failed))
            }
        }
    }

    fun onIncomingShare(payload: PendingSharePayload) {
        if (payload.text.isNullOrBlank() && payload.fileUris.isEmpty()) return
        if (payload.fileUris.isEmpty()) {
            _dialogState.value = AppDialogState.SharePicker(payload)
            return
        }
        viewModelScope.launch {
            val copyResult = withContext(Dispatchers.IO) {
                SharedFileCache.copyIncomingUris(app, payload.fileUris)
            }
            if (copyResult.tooLargeCount > 0) {
                emitMessage(app.getString(R.string.msg_share_file_too_large, copyResult.tooLargeCount))
            }
            if (copyResult.skippedCount > 0) {
                emitMessage(app.getString(R.string.msg_share_file_copy_failed, copyResult.skippedCount))
            }
            if (!payload.text.isNullOrBlank() || copyResult.uris.isNotEmpty()) {
                _dialogState.value = AppDialogState.SharePicker(
                    payload.copy(fileUris = copyResult.uris),
                )
            }
        }
    }

    fun selectShareTarget(payload: PendingSharePayload, target: AccountSessionItem) {
        _dialogState.value = AppDialogState.None
        _hibernatedIds.value = _hibernatedIds.value - target.account.id
        _activeAccountId.value = target.account.id
        _selectedTab.value = DockTab.SESSIONS
        _activeShareBanner.value = ActiveShareBanner(
            accountId = target.account.id,
            text = payload.text,
            fileUris = payload.fileUris,
        )
        stagedUpload = if (payload.fileUris.isNotEmpty()) {
            emitMessage(app.getString(R.string.msg_share_files_attached))
            StagedUpload(accountId = target.account.id, uris = payload.fileUris)
        } else {
            null
        }
    }

    fun dismissShareBanner() {
        _activeShareBanner.value = null
        stagedUpload = null
    }

    /**
     * Returns staged share-intent files ONLY if the calling WebView belongs to the exact
     * target account chosen by the user. Leaves staged files intact for the target account
     * if another account's WebView triggers onShowFileChooser.
     */
    fun consumeStagedUploadUris(callerAccountId: Long): Array<Uri>? {
        val current = stagedUpload ?: return null
        if (current.accountId != callerAccountId) return null
        stagedUpload = null
        if (current.uris.isEmpty()) return null
        // Never delete files once handed off to a WebView in this session.
        SharedFileCache.markHandedToWebView(current.uris)
        return current.uris.toTypedArray()
    }

    fun buildBackupExportJson(): Triple<String, Int, Int> {
        val groups = uiState.value.appsWithAccounts
        val totalAccounts = groups.sumOf { it.accounts.size }
        return Triple(AccountBackupManager.exportToJson(groups), groups.size, totalAccounts)
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val readOutcome = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = app.contentResolver.openInputStream(uri)
                        ?: return@runCatching BackupReadOutcome.Error
                    val content = AccountBackupManager.readStreamWithLimit(stream)
                        ?: return@runCatching BackupReadOutcome.TooLarge
                    BackupReadOutcome.Content(content)
                }.getOrDefault(BackupReadOutcome.Error)
            }
            when (readOutcome) {
                BackupReadOutcome.TooLarge -> emitMessage(app.getString(R.string.msg_backup_too_large))
                BackupReadOutcome.Error -> emitMessage(app.getString(R.string.msg_backup_import_failed))
                is BackupReadOutcome.Content -> importBackupJson(readOutcome.json)
            }
        }
    }

    private sealed interface BackupReadOutcome {
        data object TooLarge : BackupReadOutcome
        data object Error : BackupReadOutcome
        data class Content(val json: String) : BackupReadOutcome
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            if (rawJson.toByteArray(Charsets.UTF_8).size > AccountBackupManager.MAX_BACKUP_BYTES) {
                emitMessage(app.getString(R.string.msg_backup_too_large))
                return@launch
            }
            val doc = withContext(Dispatchers.IO) {
                AccountBackupManager.parseFromJson(rawJson)
            }
            if (doc == null) {
                emitMessage(app.getString(R.string.msg_backup_import_invalid))
                return@launch
            }
            val summary = withContext(Dispatchers.IO) {
                repository.importBackup(doc)
            }
            val msg = if (summary.skippedCount > 0) {
                app.getString(
                    R.string.msg_backup_imported_skipped,
                    summary.addedApps,
                    summary.addedAccounts,
                    summary.skippedCount,
                )
            } else {
                app.getString(
                    R.string.msg_backup_imported,
                    summary.addedApps,
                    summary.addedAccounts,
                )
            }
            emitMessage(msg)
        }
    }

    fun openAddAppDialog() {
        _dialogState.value = AppDialogState.EditApp(existing = null)
    }

    fun openEditAppDialog(appEntity: WebAppEntity) {
        _dialogState.value = AppDialogState.EditApp(existing = appEntity)
    }

    fun openAddAccountDialog(preselectedAppId: Long? = null) {
        val defaultAppId = preselectedAppId ?: uiState.value.apps.firstOrNull()?.id
        _dialogState.value = AppDialogState.EditAccount(
            preselectedAppId = defaultAppId,
            existing = null,
        )
    }

    fun openEditAccountDialog(account: AccountEntity) {
        _dialogState.value = AppDialogState.EditAccount(
            preselectedAppId = account.appId,
            existing = account,
        )
    }

    fun requestLogoutConfirmation(item: AccountSessionItem) {
        _dialogState.value = AppDialogState.ConfirmLogout(item)
    }

    fun requestDeleteAccountConfirmation(item: AccountSessionItem) {
        _dialogState.value = AppDialogState.ConfirmDeleteAccount(item)
    }

    fun requestDeleteAppConfirmation(group: AppWithAccounts) {
        _dialogState.value = AppDialogState.ConfirmDeleteApp(group)
    }

    fun dismissDialog() {
        _dialogState.value = AppDialogState.None
    }

    fun saveApp(
        existing: WebAppEntity?,
        name: String,
        normalizedUrl: String,
        loginDomainsRaw: String = existing?.loginDomains.orEmpty(),
    ) {
        if (!isSavingApp.compareAndSet(false, true)) return
        _isSavingDialog.value = true
        val cleanedLoginDomains = SessionCookieDomainPolicy.formatRegisteredLoginDomains(
            SessionCookieDomainPolicy.parseRegisteredLoginDomains(loginDomainsRaw),
        )
        viewModelScope.launch {
            try {
                if (existing == null) {
                    repository.addApp(name, normalizedUrl, cleanedLoginDomains)
                    emitMessage(app.getString(R.string.msg_app_added, name.trim()))
                } else {
                    repository.updateApp(existing, name, normalizedUrl, cleanedLoginDomains)
                    emitMessage(app.getString(R.string.msg_app_updated, name.trim()))
                }
                _dialogState.value = AppDialogState.None
            } catch (_: Exception) {
                emitMessage(app.getString(R.string.msg_save_failed))
            } finally {
                _isSavingDialog.value = false
                isSavingApp.set(false)
            }
        }
    }

    fun saveAccount(
        existing: AccountEntity?,
        appId: Long,
        displayName: String,
        label: String,
        colorHex: String,
    ) {
        if (!isSavingAccount.compareAndSet(false, true)) return
        _isSavingDialog.value = true
        viewModelScope.launch {
            try {
                if (existing == null) {
                    val created = repository.addAccount(
                        appId = appId,
                        displayName = displayName,
                        label = label,
                        colorHex = colorHex,
                    )
                    _hibernatedIds.value = _hibernatedIds.value - created.id
                    _activeAccountId.value = created.id
                    _selectedTab.value = DockTab.SESSIONS
                    repository.touchAccountOpened(created.id)
                    emitMessage(app.getString(R.string.msg_account_added, created.displayName))
                } else {
                    repository.updateAccountDetails(
                        account = existing,
                        newName = displayName,
                        newLabel = label,
                        newColorHex = colorHex,
                    )
                    emitMessage(app.getString(R.string.msg_account_updated, displayName.trim()))
                }
                _dialogState.value = AppDialogState.None
            } catch (_: Exception) {
                emitMessage(app.getString(R.string.msg_save_failed))
            } finally {
                _isSavingDialog.value = false
                isSavingAccount.set(false)
            }
        }
    }

    fun defaultColorHexForNewAccount(): String {
        val colorIndex = uiState.value.sessionItems.size % AccountColorPalette.size
        return colorToHex(AccountColorPalette[colorIndex])
    }

    private fun cancelPendingUrlWrites(accountId: Long) {
        urlWriteGeneration[accountId] = (urlWriteGeneration[accountId] ?: 0L) + 1L
        pendingUrlWriteJobs.remove(accountId)?.cancel()
    }

    fun confirmLogout(item: AccountSessionItem) {
        _dialogState.value = AppDialogState.None
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        cancelPendingUrlWrites(item.account.id)
        clearStagedShareIfMatches(item.account.id)
        MuseResetReminderWorker.cancel(app, item.account.id)
        viewModelScope.launch {
            repository.updateAccountLastUrl(item.account.id, null)
            repository.updateAccountLoginStatus(item.account.id, AccountLoginStatus.NEEDS_LOGIN)
            repository.updateAccountUsage(
                accountId = item.account.id,
                usedPercent = null,
                resetText = null,
                resetEpochMs = null,
                remainingTokens = null,
                checkedAtMs = 0L,
                reminderScheduled = false,
                checkFailed = false,
            )
            val isDisplayed = _selectedTab.value == DockTab.SESSIONS && (
                uiState.value.activeSession?.account?.id == item.account.id ||
                    uiState.value.secondarySession?.account?.id == item.account.id
                )
            val protected = buildSet {
                uiState.value.activeSession?.account?.id?.let(::add)
                uiState.value.secondarySession?.account?.id?.let(::add)
            }
            val result = webViewManager.clearAndDeleteProfile(
                accountId = item.account.id,
                profileName = item.account.profileName,
                reloadAfterUrl = if (isDisplayed) item.app.url else null,
                protectedAccountIds = protected,
                desktopMode = item.account.desktopMode,
            )
            if (result == ProfileCleanupResult.FAILED || result == ProfileCleanupResult.DATA_CLEARED_ONLY) {
                _pendingCleanups.value = _pendingCleanups.value + (
                    item.account.id to PendingProfileCleanup(
                        accountId = item.account.id,
                        displayName = item.account.displayName,
                        profileName = item.account.profileName,
                        deleteAccountAfter = false,
                        result = result,
                    )
                    )
                emitMessage(app.getString(R.string.msg_profile_cleanup_partial))
            } else {
                _pendingCleanups.value = _pendingCleanups.value - item.account.id
                emitMessage(app.getString(R.string.msg_account_logged_out, item.account.displayName))
            }
        }
    }

    fun confirmDeleteAccount(item: AccountSessionItem) {
        _dialogState.value = AppDialogState.None
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        cancelPendingUrlWrites(item.account.id)
        clearStagedShareIfMatches(item.account.id)
        MuseResetReminderWorker.cancel(app, item.account.id)
        viewModelScope.launch {
            val result = webViewManager.clearAndDeleteProfile(
                accountId = item.account.id,
                profileName = item.account.profileName,
                reloadAfterUrl = null,
            )
            if (result == ProfileCleanupResult.FAILED || result == ProfileCleanupResult.DATA_CLEARED_ONLY) {
                _pendingCleanups.value = _pendingCleanups.value + (
                    item.account.id to PendingProfileCleanup(
                        accountId = item.account.id,
                        displayName = item.account.displayName,
                        profileName = item.account.profileName,
                        deleteAccountAfter = true,
                        result = result,
                    )
                    )
                emitMessage(app.getString(R.string.msg_profile_cleanup_partial))
                return@launch
            }
            _pendingCleanups.value = _pendingCleanups.value - item.account.id
            repository.deleteAccount(item.account.id)
            AccountShortcutManager.disableAccountShortcut(
                app,
                item.account.id,
                app.getString(R.string.shortcut_disabled_deleted),
            )
            if (_activeAccountId.value == item.account.id) {
                _activeAccountId.value = null
            }
            if (_secondaryAccountId.value == item.account.id) {
                _secondaryAccountId.value = null
            }
            emitMessage(app.getString(R.string.msg_account_deleted, item.account.displayName))
        }
    }

    fun confirmDeleteApp(group: AppWithAccounts) {
        _dialogState.value = AppDialogState.None
        viewModelScope.launch {
            val accounts = repository.getAccountsForApp(group.app.id)
            var anyFailed = false
            for (account in accounts) {
                _hibernatedIds.value = _hibernatedIds.value - account.id
                cancelPendingUrlWrites(account.id)
                clearStagedShareIfMatches(account.id)
                MuseResetReminderWorker.cancel(app, account.id)
                val result = webViewManager.clearAndDeleteProfile(
                    accountId = account.id,
                    profileName = account.profileName,
                    reloadAfterUrl = null,
                )
                if (result == ProfileCleanupResult.FAILED || result == ProfileCleanupResult.DATA_CLEARED_ONLY) {
                    anyFailed = true
                    _pendingCleanups.value = _pendingCleanups.value + (
                        account.id to PendingProfileCleanup(
                            accountId = account.id,
                            displayName = account.displayName,
                            profileName = account.profileName,
                            deleteAccountAfter = true,
                            result = result,
                        )
                        )
                } else {
                    _pendingCleanups.value = _pendingCleanups.value - account.id
                    repository.deleteAccount(account.id)
                    AccountShortcutManager.disableAccountShortcut(
                        app,
                        account.id,
                        app.getString(R.string.shortcut_disabled_deleted),
                    )
                    if (_activeAccountId.value == account.id) _activeAccountId.value = null
                    if (_secondaryAccountId.value == account.id) _secondaryAccountId.value = null
                }
            }
            if (anyFailed) {
                emitMessage(app.getString(R.string.msg_profile_cleanup_partial))
            } else {
                repository.deleteApp(group.app.id)
                emitMessage(app.getString(R.string.msg_app_deleted, group.app.name))
            }
        }
    }

    fun retryProfileCleanup(accountId: Long) {
        val pending = _pendingCleanups.value[accountId] ?: return
        cancelPendingUrlWrites(accountId)
        viewModelScope.launch {
            val result = webViewManager.clearAndDeleteProfile(
                accountId = pending.accountId,
                profileName = pending.profileName,
                reloadAfterUrl = null,
            )
            if (result == ProfileCleanupResult.FAILED || result == ProfileCleanupResult.DATA_CLEARED_ONLY) {
                _pendingCleanups.value = _pendingCleanups.value + (
                    accountId to pending.copy(result = result)
                    )
                emitMessage(app.getString(R.string.msg_profile_cleanup_partial))
            } else {
                _pendingCleanups.value = _pendingCleanups.value - accountId
                if (pending.deleteAccountAfter) {
                    repository.deleteAccount(pending.accountId)
                    AccountShortcutManager.disableAccountShortcut(
                        app,
                        pending.accountId,
                        app.getString(R.string.shortcut_disabled_deleted),
                    )
                    if (_activeAccountId.value == pending.accountId) _activeAccountId.value = null
                    if (_secondaryAccountId.value == pending.accountId) _secondaryAccountId.value = null
                    emitMessage(app.getString(R.string.msg_account_deleted, pending.displayName))
                } else {
                    emitMessage(app.getString(R.string.msg_account_logged_out, pending.displayName))
                }
            }
        }
    }

    fun dismissProfileCleanup(accountId: Long) {
        _pendingCleanups.value = _pendingCleanups.value - accountId
    }

    fun startCheckMuseUsage(item: AccountSessionItem) {
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        _activeAccountId.value = item.account.id
        _selectedTab.value = DockTab.SESSIONS
        _museGuideState.value = MuseGuideState(accountId = item.account.id, isChecking = true, needsManualOpen = false)

        viewModelScope.launch {
            // Give the WebView a moment to attach if we just switched from the Muse summary tab.
            delay(500L)
            attemptMuseUsageStep(item, remainingSteps = 3)
        }
    }

    private fun attemptMuseUsageStep(item: AccountSessionItem, remainingSteps: Int) {
        webViewManager.tryNavigateMuseUsage(item.account.id) { isMuseDomain, foundUsageView ->
            if (!isMuseDomain) {
                _museGuideState.value = MuseGuideState(
                    accountId = item.account.id,
                    isChecking = false,
                    needsManualOpen = true,
                )
                return@tryNavigateMuseUsage
            }
            if (foundUsageView) {
                viewModelScope.launch {
                    delay(900L)
                    readMuseUsageNow(item)
                }
            } else if (remainingSteps > 1) {
                viewModelScope.launch {
                    delay(850L)
                    attemptMuseUsageStep(item, remainingSteps - 1)
                }
            } else {
                _museGuideState.value = MuseGuideState(
                    accountId = item.account.id,
                    isChecking = false,
                    needsManualOpen = true,
                )
            }
        }
    }

    fun readMuseUsageNow(item: AccountSessionItem) {
        webViewManager.readMusePageText(item.account.id) { isMuseDomain, rawText ->
            if (!isMuseDomain) {
                viewModelScope.launch {
                    repository.markUsageCheckFailed(item.account.id, true)
                }
                emitMessage(app.getString(R.string.muse_msg_wrong_domain))
                return@readMusePageText
            }
            val parsed = MuseUsageParser.parsePanelText(rawText)
            val nothingRead = parsed.usedPercent == null &&
                parsed.resetText == null &&
                parsed.remainingTokens == null

            _museGuideState.value = null
            viewModelScope.launch {
                if (nothingRead) {
                    // Preserve previous usage data and reminder schedule when the check fails.
                    repository.markUsageCheckFailed(item.account.id, true)
                    val msg = if (item.account.usageLastCheckedAt > 0L) {
                        app.getString(R.string.muse_msg_check_failed_kept)
                    } else {
                        app.getString(R.string.muse_msg_read_empty)
                    }
                    emitMessage(msg)
                    return@launch
                }

                val effectiveResetText = parsed.resetText ?: item.account.usageResetText
                val effectiveResetEpochMs = parsed.resetEpochMs ?: item.account.usageResetEpochMs
                val reminderScheduled = if (parsed.resetEpochMs != null) {
                    MuseResetReminderWorker.schedule(
                        context = app,
                        accountId = item.account.id,
                        accountName = item.account.displayName,
                        resetEpochMs = parsed.resetEpochMs,
                    )
                } else {
                    item.account.usageReminderScheduled
                }
                repository.updateAccountUsage(
                    accountId = item.account.id,
                    usedPercent = parsed.usedPercent ?: item.account.usagePercent,
                    resetText = effectiveResetText,
                    resetEpochMs = effectiveResetEpochMs,
                    remainingTokens = parsed.remainingTokens ?: item.account.usageRemainingTokens,
                    checkedAtMs = parsed.checkedAtMs,
                    reminderScheduled = reminderScheduled,
                    checkFailed = false,
                )
                val summary = parsed.usedPercent?.let {
                    app.getString(R.string.muse_used_format, it)
                } ?: app.getString(R.string.muse_unreadable)
                emitMessage(app.getString(R.string.muse_msg_read_ok, item.account.displayName, summary))
                if (parsed.resetEpochMs != null && reminderScheduled) {
                    emitMessage(app.getString(R.string.muse_msg_reminder_set, item.account.displayName))
                }
            }
        }
    }

    fun dismissMuseGuide() {
        _museGuideState.value = null
    }

    fun openAddMuseAccount() {
        val museAppId = uiState.value.apps.firstOrNull { MuseUsageParser.isMuseApp(it) }?.id
        if (museAppId != null) {
            openAddAccountDialog(museAppId)
        } else {
            openAddAppDialog()
        }
    }

    fun acquireWebViewForSession(item: AccountSessionItem): WebView? {
        if (_hibernatedIds.value.contains(item.account.id)) return null
        val targetUrl = item.account.lastUrl?.takeIf { UrlValidator.isSafeWebUrl(it) } ?: item.app.url
        val protected = buildSet {
            uiState.value.activeSession?.account?.id?.let(::add)
            uiState.value.secondarySession?.account?.id?.let(::add)
        }
        val pageState = webViewManager.snapshot.value.pageStates[item.account.id]
        val result = if (pageState?.errorKind == WebViewErrorKind.RENDERER_GONE) {
            webViewManager.recreateAfterRendererCrash(
                accountId = item.account.id,
                profileName = item.account.profileName,
                targetUrl = targetUrl,
                protectedAccountIds = protected,
                desktopMode = item.account.desktopMode,
            )
        } else {
            webViewManager.getOrCreateWebView(
                accountId = item.account.id,
                profileName = item.account.profileName,
                initialUrl = targetUrl,
                protectedAccountIds = protected,
                desktopMode = item.account.desktopMode,
            )
        }
        if (result.evictedAccountId != null) {
            emitMessage(app.getString(R.string.msg_account_evicted, _maxActiveSessions.value))
        }
        return result.webView
    }

    fun openLoginLink(item: AccountSessionItem, rawLink: String): Int? {
        val normalized = UrlValidator.extractFirstHttpsUrl(rawLink)
            ?: UrlValidator.normalizeAndValidate(rawLink)
            ?: return R.string.login_link_error_invalid
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        val protected = buildSet {
            uiState.value.activeSession?.account?.id?.let(::add)
            uiState.value.secondarySession?.account?.id?.let(::add)
        }
        webViewManager.loadUrlInAccount(
            accountId = item.account.id,
            profileName = item.account.profileName,
            url = normalized,
            protectedAccountIds = protected,
            desktopMode = item.account.desktopMode,
        )
        emitMessage(app.getString(R.string.msg_login_link_opened, item.account.displayName))
        return null
    }

    fun reloadSession(item: AccountSessionItem) {
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        val pageState = webViewManager.snapshot.value.pageStates[item.account.id]
        if (pageState?.errorKind == WebViewErrorKind.RENDERER_GONE) {
            val targetUrl = item.account.lastUrl?.takeIf { UrlValidator.isSafeWebUrl(it) } ?: item.app.url
            val protected = buildSet {
                uiState.value.activeSession?.account?.id?.let(::add)
                uiState.value.secondarySession?.account?.id?.let(::add)
            }
            webViewManager.recreateAfterRendererCrash(
                accountId = item.account.id,
                profileName = item.account.profileName,
                targetUrl = targetUrl,
                protectedAccountIds = protected,
                desktopMode = item.account.desktopMode,
            )
        } else {
            webViewManager.reload(item.account.id, item.app.url)
        }
    }

    fun goBack(item: AccountSessionItem): Boolean = webViewManager.goBack(item.account.id)

    fun goForward(item: AccountSessionItem) = webViewManager.goForward(item.account.id)

    fun goHome(item: AccountSessionItem) {
        _hibernatedIds.value = _hibernatedIds.value - item.account.id
        webViewManager.goHome(item.account.id, item.app.url)
    }

    fun refreshAuthStatus() {
        val status = AppLockHelper.checkStatus(app)
        _securityState.value = _securityState.value.copy(authStatus = status)
    }

    fun setAppLockEnabled(enabled: Boolean) {
        val status = AppLockHelper.checkStatus(app)
        if (enabled && status != DeviceAuthStatus.AVAILABLE) {
            _securityState.value = _securityState.value.copy(authStatus = status)
            emitMessage(app.getString(R.string.msg_lock_cannot_enable))
            return
        }
        viewModelScope.launch {
            preferences.setAppLockEnabled(enabled)
            _securityState.value = _securityState.value.copy(
                appLockEnabled = enabled,
                isLocked = false,
                authStatus = status,
            )
            emitMessage(
                app.getString(if (enabled) R.string.msg_lock_enabled else R.string.msg_lock_disabled),
            )
        }
    }

    fun lockNowIfEnabled() {
        val current = _securityState.value
        val status = AppLockHelper.checkStatus(app)
        if (current.appLockEnabled) {
            webViewManager.exitFullscreen()
            webViewManager.setLockedPaused(true)
            _securityState.value = current.copy(isLocked = true, authStatus = status)
        }
    }

    fun setFlagSecureEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setFlagSecureEnabled(enabled)
        }
    }

    fun setWebDarkModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setWebDarkModeEnabled(enabled)
        }
    }

    fun setThirdPartyCookiesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setThirdPartyCookiesEnabled(enabled)
        }
    }

    fun toggleDesktopMode(item: AccountSessionItem) {
        val next = !item.account.desktopMode
        viewModelScope.launch {
            repository.updateAccountDesktopMode(item.account.id, next)
            webViewManager.setDesktopMode(item.account.id, next)
            emitMessage(
                app.getString(
                    if (next) R.string.msg_desktop_mode_on else R.string.msg_desktop_mode_off,
                    item.account.displayName,
                ),
            )
        }
    }

    fun findInPage(accountId: Long, query: String) = webViewManager.findInPage(accountId, query)

    fun findNext(accountId: Long, forward: Boolean) = webViewManager.findNext(accountId, forward)

    fun clearFind(accountId: Long? = null) = webViewManager.clearFind(accountId)

    fun exitFullscreen() = webViewManager.exitFullscreen()

    fun triggerTestResetNotification() {
        val targetName = uiState.value.museSessionsSortedByReset.firstOrNull()?.account?.displayName
            ?: "Muse"
        val sent = MuseResetReminderWorker.showTestNotification(app, targetName)
        emitMessage(
            app.getString(if (sent) R.string.muse_test_notif_sent else R.string.muse_test_notif_denied),
        )
    }

    fun getPopupWebView(accountId: Long): WebView? = webViewManager.getPopupWebView(accountId)

    fun goBackInPopup(): Boolean = webViewManager.goBackInPopup()

    fun reloadPopup() = webViewManager.reloadPopup()

    fun closePopup() = webViewManager.closePopup()

    fun flushCookies() = webViewManager.flushAllProfileCookies()

    private fun clearStagedShareIfMatches(accountId: Long) {
        if (stagedUpload?.accountId == accountId) {
            stagedUpload = null
        }
        if (_activeShareBanner.value?.accountId == accountId) {
            _activeShareBanner.value = null
        }
    }

    fun onAppBackgrounded() {
        val current = _securityState.value
        if (current.appLockEnabled) {
            val status = AppLockHelper.checkStatus(app)
            webViewManager.exitFullscreen()
            webViewManager.setLockedPaused(true)
            _securityState.value = current.copy(isLocked = true, authStatus = status)
        }
    }

    fun onUnlocked() {
        _securityState.value = _securityState.value.copy(isLocked = false)
        webViewManager.setLockedPaused(false)
        consumePendingShortcutIfUnlocked()
    }

    fun isCurrentlyLocked(): Boolean = _securityState.value.isLocked

    /**
     * Re-checks lock state after returning from a system file picker. If locked, wipes the
     * passphrase from memory, closes any backup dialog, and asks the user to retry after unlock.
     */
    fun rejectIfLockedForEncryptedBackup(passphrase: CharArray?): Boolean {
        if (_securityState.value.isLocked) {
            if (passphrase != null) Arrays.fill(passphrase, '\u0000')
            _dialogState.value = AppDialogState.None
            emitMessage(app.getString(R.string.msg_encrypted_backup_cancelled_locked))
            return true
        }
        return false
    }

    fun onTrimMemory(level: Int) {
        val protectedIds = buildSet {
            uiState.value.activeSession?.account?.id?.let(::add)
            if (_isDualMode.value) {
                uiState.value.secondarySession?.account?.id?.let(::add)
            }
        }
        val evictedIds = webViewManager.handleTrimMemory(level, protectedIds)
        if (evictedIds.isNotEmpty()) {
            _hibernatedIds.value = _hibernatedIds.value + evictedIds
            if (_keepAliveEnabled.value && SessionKeepAliveService.isRunning.value) {
                SessionKeepAliveService.startOrUpdate(
                    app,
                    webViewManager.snapshot.value.activeAccountIds.size,
                    _maxActiveSessions.value,
                )
            }
            if (!_securityState.value.isLocked) {
                emitMessage(app.getString(R.string.msg_trim_memory_hibernated, evictedIds.size))
            }
        }
    }

    // --- Tahap 1: Backup Sesi Terenkripsi ---
    fun openEncryptedBackupPassphraseDialog(isExport: Boolean) {
        if (rejectIfLockedForEncryptedBackup(null)) return
        if (!webViewManager.snapshot.value.isMultiProfileSupported) {
            emitMessage(app.getString(R.string.msg_encrypted_backup_unsupported))
            return
        }
        _dialogState.value = AppDialogState.EncryptedBackupPassphrase(isExport = isExport)
    }

    fun exportEncryptedSessionBackup(uri: Uri, passphrase: CharArray) {
        if (rejectIfLockedForEncryptedBackup(passphrase)) return
        if (_isProcessingEncryptedBackup.value) {
            Arrays.fill(passphrase, '\u0000')
            return
        }
        _isProcessingEncryptedBackup.value = true
        val groupsSnapshot = uiState.value.appsWithAccounts
        viewModelScope.launch {
            try {
                if (rejectIfLockedForEncryptedBackup(passphrase)) return@launch
                if (!webViewManager.snapshot.value.isMultiProfileSupported) {
                    emitMessage(app.getString(R.string.msg_encrypted_backup_unsupported))
                    return@launch
                }
                // CookieManager must be read on the main thread on Android.
                var totalBuckets = 0
                var allUsedCookieInfo = true
                val encryptedApps = groupsSnapshot.map { group ->
                    val registeredDomains = SessionCookieDomainPolicy
                        .parseRegisteredLoginDomains(group.app.loginDomains)
                    val acctSessions = group.accounts.map { acct ->
                        val exportResult = webViewManager.exportProfileCookieBuckets(
                            profileName = acct.profileName,
                            appUrl = group.app.url,
                            lastUrl = acct.lastUrl,
                            registeredLoginDomains = registeredDomains,
                        )
                        if (!exportResult.usedCookieInfo) {
                            allUsedCookieInfo = false
                        }
                        totalBuckets += exportResult.buckets.size
                        EncryptedAccountSession(
                            displayName = acct.displayName,
                            label = acct.label,
                            colorHex = acct.colorHex,
                            desktopMode = acct.desktopMode,
                            cookieBuckets = exportResult.buckets,
                        )
                    }
                    EncryptedAppSessionGroup(
                        name = group.app.name,
                        url = group.app.url,
                        loginDomains = registeredDomains,
                        accounts = acctSessions,
                    )
                }
                if (rejectIfLockedForEncryptedBackup(passphrase)) return@launch
                val payload = EncryptedSessionPayload(
                    exportedAtMs = System.currentTimeMillis(),
                    apps = encryptedApps,
                    cookieInfoSupported = allUsedCookieInfo,
                )
                val encryptedEnvelope = withContext(Dispatchers.IO) {
                    EncryptedSessionBackupManager.encrypt(payload, passphrase)
                }
                if (rejectIfLockedForEncryptedBackup(passphrase)) return@launch
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        app.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(encryptedEnvelope.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        } ?: error("Output stream null")
                        true
                    }.getOrDefault(false)
                }
                if (saved) {
                    val msgRes = if (allUsedCookieInfo) {
                        R.string.msg_encrypted_backup_exported
                    } else {
                        R.string.msg_encrypted_backup_exported_no_attrs
                    }
                    emitMessage(app.getString(msgRes, payload.totalAccounts, totalBuckets))
                } else {
                    emitMessage(app.getString(R.string.msg_encrypted_backup_export_failed))
                }
            } catch (_: Exception) {
                emitMessage(app.getString(R.string.msg_encrypted_backup_export_failed))
            } finally {
                Arrays.fill(passphrase, '\u0000')
                _isProcessingEncryptedBackup.value = false
                _dialogState.value = AppDialogState.None
            }
        }
    }

    fun importEncryptedSessionBackup(uri: Uri, passphrase: CharArray) {
        if (rejectIfLockedForEncryptedBackup(passphrase)) return
        if (_isProcessingEncryptedBackup.value) {
            Arrays.fill(passphrase, '\u0000')
            return
        }
        _isProcessingEncryptedBackup.value = true
        viewModelScope.launch {
            try {
                if (rejectIfLockedForEncryptedBackup(passphrase)) return@launch
                if (!webViewManager.snapshot.value.isMultiProfileSupported) {
                    emitMessage(app.getString(R.string.msg_encrypted_backup_unsupported))
                    return@launch
                }
                val readOutcome = withContext(Dispatchers.IO) {
                    runCatching {
                        val stream = app.contentResolver.openInputStream(uri)
                            ?: return@runCatching BackupReadOutcome.Error
                        val raw = EncryptedSessionBackupManager.readStreamWithLimit(stream)
                            ?: return@runCatching BackupReadOutcome.TooLarge
                        BackupReadOutcome.Content(raw)
                    }.getOrDefault(BackupReadOutcome.Error)
                }
                if (rejectIfLockedForEncryptedBackup(passphrase)) return@launch
                val rawEnvelope = when (readOutcome) {
                    BackupReadOutcome.TooLarge -> {
                        emitMessage(app.getString(R.string.msg_encrypted_backup_too_large))
                        return@launch
                    }
                    BackupReadOutcome.Error -> {
                        emitMessage(app.getString(R.string.msg_encrypted_backup_invalid))
                        return@launch
                    }
                    is BackupReadOutcome.Content -> readOutcome.json
                }

                val decryptResult = withContext(Dispatchers.IO) {
                    EncryptedSessionBackupManager.decrypt(rawEnvelope, passphrase)
                }
                if (rejectIfLockedForEncryptedBackup(passphrase)) return@launch
                val payload = when (decryptResult) {
                    EncryptedBackupDecryptResult.InvalidPassphraseLength -> {
                        emitMessage(app.getString(R.string.encrypted_backup_error_short))
                        return@launch
                    }
                    EncryptedBackupDecryptResult.InvalidFormat -> {
                        emitMessage(app.getString(R.string.msg_encrypted_backup_invalid))
                        return@launch
                    }
                    EncryptedBackupDecryptResult.WrongPassphraseOrCorrupted -> {
                        emitMessage(app.getString(R.string.msg_encrypted_backup_wrong_pass))
                        return@launch
                    }
                    is EncryptedBackupDecryptResult.Success -> decryptResult.payload
                }

                val report = try {
                    EncryptedSessionImporter.importPayload(
                        payload = payload,
                        isLocked = { _securityState.value.isLocked },
                        ensureApp = { name, normalizedUrl, loginDomains ->
                            repository.ensureAppForImportWithFlag(
                                name = name,
                                normalizedUrl = normalizedUrl,
                                loginDomains = SessionCookieDomainPolicy.formatRegisteredLoginDomains(loginDomains),
                            )
                        },
                        createAccount = { appId, acct ->
                            val created = repository.addAccount(
                                appId = appId,
                                displayName = acct.displayName,
                                label = acct.label,
                                colorHex = acct.colorHex,
                                desktopMode = acct.desktopMode,
                                loginStatus = AccountLoginStatus.UNKNOWN,
                            )
                            CreatedImportAccount(id = created.id, profileName = created.profileName)
                        },
                        importCookiesToProfile = { profileName, appUrl, loginDomains, buckets ->
                            webViewManager.importProfileCookieBuckets(
                                profileName = profileName,
                                appUrl = appUrl,
                                buckets = buckets,
                                registeredLoginDomains = loginDomains,
                            )
                        },
                        deleteProfile = { accountId, profileName ->
                            webViewManager.clearAndDeleteProfile(accountId, profileName)
                        },
                        deleteAccount = { accountId ->
                            repository.deleteAccount(accountId)
                        },
                        deleteApp = { appId ->
                            repository.deleteApp(appId)
                        },
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    emitMessage(app.getString(R.string.msg_encrypted_backup_import_rolled_back))
                    return@launch
                }

                if (report.cancelledByLock) {
                    emitMessage(app.getString(R.string.msg_encrypted_backup_cancelled_locked))
                    return@launch
                }

                val skippedSummary = formatSkippedAccountNames(report.skippedAccountNames)
                val baseMsg = when {
                    report.importedAccounts == 0 && report.skippedAccountNames.isNotEmpty() -> {
                        app.getString(R.string.msg_encrypted_backup_import_all_skipped, skippedSummary)
                    }
                    report.importedAccounts == 0 -> {
                        app.getString(R.string.msg_encrypted_backup_import_empty)
                    }
                    report.skippedAccountNames.isNotEmpty() -> {
                        app.getString(
                            R.string.msg_encrypted_backup_imported_skipped,
                            report.importedAccounts,
                            report.importedCookies,
                            skippedSummary,
                        )
                    }
                    else -> {
                        app.getString(
                            R.string.msg_encrypted_backup_imported,
                            report.importedAccounts,
                            report.importedCookies,
                        )
                    }
                }
                val finalMsg = if (report.importedAccounts > 0 && !report.usedFullCookieAttributes) {
                    "$baseMsg ${app.getString(R.string.msg_encrypted_backup_imported_no_attrs_note)}"
                } else {
                    baseMsg
                }
                emitMessage(finalMsg)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                emitMessage(app.getString(R.string.msg_encrypted_backup_invalid))
            } finally {
                Arrays.fill(passphrase, '\u0000')
                _isProcessingEncryptedBackup.value = false
                _dialogState.value = AppDialogState.None
            }
        }
    }

    private fun formatSkippedAccountNames(names: List<String>): String {
        if (names.isEmpty()) return ""
        val shown = names.take(5).joinToString(", ")
        return if (names.size > 5) "$shown (+${names.size - 5})" else shown
    }

    // --- Tahap 2: Urutan Akun ---
    fun reorderAccountsForApp(orderedAccountIds: List<Long>) {
        viewModelScope.launch {
            repository.reorderAccounts(orderedAccountIds)
            emitMessage(app.getString(R.string.msg_accounts_reordered))
        }
    }

    // --- Tahap 3: Pintasan Layar Utama & Template Pertanyaan ---
    fun onAccountShortcutRequested(accountId: Long) {
        pendingShortcutAccountId = accountId
        if (_securityState.value.isAuthLoaded && !_securityState.value.isLocked) {
            consumePendingShortcutIfUnlocked()
        }
    }

    private fun consumePendingShortcutIfUnlocked() {
        val targetId = pendingShortcutAccountId ?: return
        pendingShortcutAccountId = null
        viewModelScope.launch {
            val sessions = repository.sessionItems.first()
            val match = sessions.firstOrNull { it.account.id == targetId }
            if (match == null) {
                emitMessage(app.getString(R.string.msg_shortcut_account_missing))
                return@launch
            }
            _hibernatedIds.value = _hibernatedIds.value - targetId
            _activeAccountId.value = targetId
            _selectedTab.value = DockTab.SESSIONS
            repository.touchAccountOpened(targetId)
        }
    }

    fun requestCreateShortcut(item: AccountSessionItem) {
        if (!AccountShortcutManager.canRequestPinShortcut(app)) {
            emitMessage(app.getString(R.string.msg_shortcut_unsupported))
            return
        }
        val ok = AccountShortcutManager.requestPinAccountShortcut(app, item.account, item.app)
        if (ok) {
            emitMessage(app.getString(R.string.msg_shortcut_requested, item.account.displayName))
        } else {
            emitMessage(app.getString(R.string.msg_shortcut_unsupported))
        }
    }

    fun openPromptTemplatesDialog() {
        _dialogState.value = AppDialogState.PromptTemplatesList
    }

    fun openAddPromptTemplateDialog() {
        _dialogState.value = AppDialogState.EditPromptTemplate(existing = null)
    }

    fun openEditPromptTemplateDialog(template: PromptTemplateEntity) {
        _dialogState.value = AppDialogState.EditPromptTemplate(existing = template)
    }

    fun requestDeletePromptTemplateConfirmation(template: PromptTemplateEntity) {
        _dialogState.value = AppDialogState.ConfirmDeleteTemplate(template)
    }

    fun savePromptTemplate(existing: PromptTemplateEntity?, title: String, content: String) {
        if (!isSavingTemplate.compareAndSet(false, true)) return
        _isSavingDialog.value = true
        viewModelScope.launch {
            try {
                if (existing == null) {
                    templateRepository.addTemplate(title, content)
                    emitMessage(app.getString(R.string.msg_template_added, title.trim()))
                } else {
                    templateRepository.updateTemplate(existing, title, content)
                    emitMessage(app.getString(R.string.msg_template_updated, title.trim()))
                }
                _dialogState.value = AppDialogState.PromptTemplatesList
            } catch (_: Exception) {
                emitMessage(app.getString(R.string.msg_save_failed))
            } finally {
                _isSavingDialog.value = false
                isSavingTemplate.set(false)
            }
        }
    }

    fun confirmDeletePromptTemplate(template: PromptTemplateEntity) {
        viewModelScope.launch {
            templateRepository.deleteTemplate(template.id)
            emitMessage(app.getString(R.string.msg_template_deleted, template.title))
            _dialogState.value = AppDialogState.PromptTemplatesList
        }
    }

    fun notifyMessage(message: String) {
        emitMessage(message)
    }

    private fun emitMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    private fun colorToHex(color: Color): String {
        val rgb = color.toArgb() and 0xFFFFFF
        return String.format("#%06X", rgb)
    }

    override fun onCleared() {
        app.onTrimMemoryRequested = null
        webViewManager.onUrlChanged = null
        webViewManager.onDownloadEvent = null
        webViewManager.isAccountActive = null
        webViewManager.onExternalLinkRequested = null
        webViewManager.onStoragePermissionNeeded = null
        super.onCleared()
    }
}
