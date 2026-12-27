package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.AppLockHelper
import com.example.ui.AppDialogState
import com.example.ui.DockTab
import com.example.ui.PendingSharePayload
import com.example.ui.SessionViewModel
import com.example.ui.components.AccountEditDialog
import com.example.ui.components.AppEditDialog
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.FloatingDockBar
import com.example.ui.components.ShareToAccountDialog
import com.example.ui.screens.LockScreenOverlay
import com.example.ui.screens.ManageAccountsScreen
import com.example.ui.screens.MuseUsageScreen
import com.example.ui.screens.SessionsScreen
import com.example.ui.screens.StatusInfoScreen
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuBase
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.SessionSwitcherTheme

class MainActivity : FragmentActivity() {
    private val viewModel: SessionViewModel by viewModels()

    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var suppressNextBackgroundLock = false
    private var promptActive = false

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        suppressNextBackgroundLock = false
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback == null) return@registerForActivityResult

        val uris = extractSelectedUris(result.resultCode, result.data)
        callback.onReceiveValue(uris)
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        suppressNextBackgroundLock = false
        if (uri == null) return@registerForActivityResult
        val (json, appCount, accountCount) = viewModel.buildBackupExportJson()
        runCatching {
            contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Output stream null")
            viewModel.notifyMessage(getString(R.string.msg_backup_exported, appCount, accountCount))
        }.onFailure {
            viewModel.notifyMessage(getString(R.string.msg_backup_export_failed))
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        suppressNextBackgroundLock = false
        if (uri == null) return@registerForActivityResult
        runCatching {
            val content = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Input stream null")
            viewModel.importBackupJson(content)
        }.onFailure {
            viewModel.notifyMessage(getString(R.string.msg_backup_import_failed))
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            viewModel.notifyMessage(getString(R.string.msg_notif_permission_denied))
        }
        viewModel.setKeepAliveEnabled(true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#262A33")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#262A33")),
        )
        handleIncomingShareIntent(intent)

        setContent {
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(this) {
                viewModel.webViewManager.attachActivity(this@MainActivity)
                viewModel.webViewManager.onFileChooserRequested = { accountId, callback, params ->
                    launchSystemFileChooser(accountId, callback, params)
                }
                onDispose {
                    viewModel.webViewManager.onFileChooserRequested = null
                    pendingFileCallback?.onReceiveValue(null)
                    pendingFileCallback = null
                    viewModel.webViewManager.detachActivity()
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> viewModel.refreshAuthStatus()
                        Lifecycle.Event.ON_STOP -> {
                            viewModel.flushCookies()
                            if (!suppressNextBackgroundLock && !isChangingConfigurations && !promptActive) {
                                viewModel.onAppBackgrounded()
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            SessionSwitcherTheme {
                SessionSwitcherRoot(
                    viewModel = viewModel,
                    onRequestUnlock = { triggerBiometricUnlock() },
                    onToggleKeepAlive = { enabled -> handleKeepAliveToggle(enabled) },
                    onExportBackup = {
                        suppressNextBackgroundLock = true
                        exportBackupLauncher.launch("session_switcher_backup.json")
                    },
                    onImportBackup = {
                        suppressNextBackgroundLock = true
                        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleKeepAliveToggle(enabled: Boolean) {
        if (!enabled) {
            viewModel.setKeepAliveEnabled(false)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        viewModel.setKeepAliveEnabled(true)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }
        val fileUris = mutableListOf<Uri>()

        if (action == Intent.ACTION_SEND) {
            extractSingleStreamUri(intent)?.let(fileUris::add)
        } else {
            extractMultipleStreamUris(intent)?.let(fileUris::addAll)
        }

        if (sharedText != null || fileUris.isNotEmpty()) {
            viewModel.onIncomingShare(PendingSharePayload(text = sharedText, fileUris = fileUris))
        }
        // Consume share extras so rotation doesn't re-open the picker dialog.
        intent.action = Intent.ACTION_MAIN
    }

    private fun extractSingleStreamUri(intent: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    private fun extractMultipleStreamUris(intent: Intent): ArrayList<Uri>? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
        }
    }

    private fun triggerBiometricUnlock() {
        if (promptActive) return
        promptActive = true
        AppLockHelper.authenticate(
            activity = this,
            onSuccess = {
                promptActive = false
                viewModel.onUnlocked()
            },
            onError = { message, isCancelled ->
                promptActive = false
                if (isCancelled) {
                    viewModel.notifyMessage(getString(R.string.msg_lock_cancelled))
                } else {
                    viewModel.notifyMessage(getString(R.string.msg_lock_error, message))
                }
            },
        )
    }

    private fun launchSystemFileChooser(
        callerAccountId: Long,
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams?,
    ): Boolean {
        // If user recently shared files to this exact account via Share Intent, hand them off
        // only when THAT account's WebView triggers upload (never across accounts or auto-sent).
        val staged = viewModel.consumeStagedUploadUris(callerAccountId)
        if (staged != null && staged.isNotEmpty()) {
            callback.onReceiveValue(staged)
            return true
        }

        pendingFileCallback?.onReceiveValue(null)
        pendingFileCallback = callback

        val chooserIntent = runCatching {
            val baseIntent = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            if (params?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                baseIntent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            Intent.createChooser(baseIntent, getString(R.string.upload_chooser_title))
        }.getOrElse {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            viewModel.notifyMessage(getString(R.string.msg_upload_failed))
            return false
        }

        return runCatching {
            suppressNextBackgroundLock = true
            fileChooserLauncher.launch(chooserIntent)
            true
        }.getOrElse {
            suppressNextBackgroundLock = false
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            viewModel.notifyMessage(getString(R.string.msg_upload_failed))
            false
        }
    }

    private fun extractSelectedUris(resultCode: Int, data: Intent?): Array<Uri>? {
        if (resultCode != Activity.RESULT_OK || data == null) return null

        val parsed = WebChromeClient.FileChooserParams.parseResult(resultCode, data)
        if (!parsed.isNullOrEmpty()) return parsed

        val clipData = data.clipData
        if (clipData != null && clipData.itemCount > 0) {
            val collected = ArrayList<Uri>(clipData.itemCount)
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i).uri?.let(collected::add)
            }
            if (collected.isNotEmpty()) return collected.toTypedArray()
        }

        return data.data?.let { arrayOf(it) }
    }
}

@Composable
private fun SessionSwitcherRoot(
    viewModel: SessionViewModel,
    onRequestUnlock: () -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(uiState.securityState.isLocked, uiState.securityState.isAuthLoaded) {
        if (uiState.securityState.isAuthLoaded && uiState.securityState.isLocked) {
            onRequestUnlock()
        }
    }

    BackHandler(enabled = !uiState.securityState.isLocked && uiState.selectedTab != DockTab.SESSIONS) {
        viewModel.selectDockTab(DockTab.SESSIONS)
    }

    val dockClearance = 92.dp

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuBase),
        containerColor = NeuBase,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = if (uiState.securityState.isLocked) 16.dp else dockClearance),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = NeuSurfaceElevated,
                    contentColor = NeuTextPrimary,
                    actionColor = NeuAccent,
                    shape = RoundedCornerShape(14.dp),
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding(),
        ) {
            when {
                !uiState.securityState.isAuthLoaded -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(NeuBase),
                    )
                }

                uiState.securityState.isLocked -> {
                    LockScreenOverlay(onUnlockClick = onRequestUnlock)
                }

                else -> {
                    when (uiState.selectedTab) {
                        DockTab.SESSIONS -> SessionsScreen(
                            uiState = uiState,
                            bottomDockPadding = dockClearance,
                            onSelectAccount = viewModel::selectAccountTab,
                            onAddAccount = { viewModel.openAddAccountDialog() },
                            onOpenManageApps = { viewModel.selectDockTab(DockTab.ACCOUNTS) },
                            onAcquireWebView = viewModel::acquireWebViewForSession,
                            onBack = viewModel::goBack,
                            onForward = viewModel::goForward,
                            onReload = viewModel::reloadSession,
                            onHome = viewModel::goHome,
                            onLogoutRequest = viewModel::requestLogoutConfirmation,
                            onOpenLoginLink = viewModel::openLoginLink,
                            onToggleDualMode = viewModel::toggleDualMode,
                            onSelectSecondaryAccount = viewModel::selectSecondaryAccount,
                            onUpdateDualSplitRatio = viewModel::updateDualSplitRatio,
                            onHibernateAccount = viewModel::hibernateAccount,
                            onWakeAccount = viewModel::wakeAccount,
                            onDismissShareBanner = viewModel::dismissShareBanner,
                            onCheckMuseUsage = viewModel::startCheckMuseUsage,
                            onReadMuseUsage = viewModel::readMuseUsageNow,
                            onDismissMuseGuide = viewModel::dismissMuseGuide,
                            onGetPopupWebView = viewModel::getPopupWebView,
                            onPopupBack = viewModel::goBackInPopup,
                            onClosePopup = viewModel::closePopup,
                            onNotify = viewModel::notifyMessage,
                        )

                        DockTab.MUSE_USAGE -> MuseUsageScreen(
                            uiState = uiState,
                            bottomDockPadding = dockClearance,
                            onCheckUsage = viewModel::startCheckMuseUsage,
                            onOpenAccount = viewModel::selectAccountTab,
                            onAddMuseAccount = viewModel::openAddMuseAccount,
                        )

                        DockTab.ACCOUNTS -> ManageAccountsScreen(
                            uiState = uiState,
                            bottomDockPadding = dockClearance,
                            onAddApp = viewModel::openAddAppDialog,
                            onEditApp = viewModel::openEditAppDialog,
                            onDeleteApp = viewModel::requestDeleteAppConfirmation,
                            onAddAccount = { appId -> viewModel.openAddAccountDialog(appId) },
                            onOpenAccount = viewModel::selectAccountTab,
                            onEditAccount = viewModel::openEditAccountDialog,
                            onHibernateAccount = viewModel::hibernateAccount,
                            onWakeAccount = viewModel::wakeAccount,
                            onLogoutAccount = viewModel::requestLogoutConfirmation,
                            onDeleteAccount = viewModel::requestDeleteAccountConfirmation,
                            onExportBackup = onExportBackup,
                            onImportBackup = onImportBackup,
                        )

                        DockTab.STATUS -> StatusInfoScreen(
                            uiState = uiState,
                            bottomDockPadding = dockClearance,
                            onToggleAppLock = viewModel::setAppLockEnabled,
                            onLockNow = viewModel::lockNowIfEnabled,
                            onToggleKeepAlive = onToggleKeepAlive,
                        )
                    }

                    FloatingDockBar(
                        selectedTab = uiState.selectedTab,
                        onTabSelected = viewModel::selectDockTab,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }

    if (!uiState.securityState.isLocked) {
        when (val dialog = uiState.dialogState) {
            AppDialogState.None -> Unit

            is AppDialogState.EditApp -> AppEditDialog(
                existing = dialog.existing,
                onDismiss = viewModel::dismissDialog,
                onSave = { name, normalizedUrl ->
                    viewModel.saveApp(dialog.existing, name, normalizedUrl)
                },
            )

            is AppDialogState.EditAccount -> AccountEditDialog(
                apps = uiState.apps,
                preselectedAppId = dialog.preselectedAppId,
                existing = dialog.existing,
                defaultColorHex = viewModel.defaultColorHexForNewAccount(),
                onDismiss = viewModel::dismissDialog,
                onSave = { appId, displayName, label, colorHex ->
                    viewModel.saveAccount(dialog.existing, appId, displayName, label, colorHex)
                },
            )

            is AppDialogState.ConfirmLogout -> ConfirmDestructiveDialog(
                title = stringResource(R.string.confirm_logout_title),
                body = stringResource(R.string.confirm_logout_body, dialog.item.account.displayName),
                confirmLabel = stringResource(R.string.confirm_logout_action),
                onDismiss = viewModel::dismissDialog,
                onConfirm = { viewModel.confirmLogout(dialog.item) },
            )

            is AppDialogState.ConfirmDeleteAccount -> ConfirmDestructiveDialog(
                title = stringResource(R.string.confirm_delete_account_title),
                body = stringResource(R.string.confirm_delete_account_body, dialog.item.account.displayName),
                confirmLabel = stringResource(R.string.confirm_delete_account_action),
                onDismiss = viewModel::dismissDialog,
                onConfirm = { viewModel.confirmDeleteAccount(dialog.item) },
            )

            is AppDialogState.ConfirmDeleteApp -> ConfirmDestructiveDialog(
                title = stringResource(R.string.confirm_delete_app_title),
                body = stringResource(
                    R.string.confirm_delete_app_body,
                    dialog.group.app.name,
                    dialog.group.accounts.size,
                ),
                confirmLabel = stringResource(R.string.confirm_delete_app_action),
                onDismiss = viewModel::dismissDialog,
                onConfirm = { viewModel.confirmDeleteApp(dialog.group) },
            )

            is AppDialogState.SharePicker -> ShareToAccountDialog(
                payload = dialog.payload,
                sessions = uiState.sessionItems,
                onSelectAccount = { target ->
                    viewModel.selectShareTarget(dialog.payload, target)
                },
                onDismiss = viewModel::dismissDialog,
            )
        }
    }
}
