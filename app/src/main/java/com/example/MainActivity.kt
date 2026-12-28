package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.lifecycle.lifecycleScope
import com.example.data.AccountSessionItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.core.content.ContextCompat
import android.content.ClipData
import android.content.ClipboardManager
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.security.AppLockHelper
import com.example.security.DeviceAuthStatus
import com.example.security.OneShotLockSuppressor
import com.example.shortcut.AccountShortcutManager
import com.example.ui.AppDialogState
import com.example.ui.DockTab
import com.example.ui.PendingSharePayload
import com.example.ui.SessionViewModel
import com.example.ui.components.AccountEditDialog
import com.example.ui.components.AppEditDialog
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.EncryptedBackupPassphraseDialog
import com.example.ui.components.FloatingDockBar
import com.example.ui.components.PromptTemplateEditDialog
import com.example.ui.components.PromptTemplatesDialog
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
import java.util.Arrays

class MainActivity : FragmentActivity() {
    private val viewModel: SessionViewModel by viewModels()

    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingStorageDownloadAction: (() -> Unit)? = null
    private var pendingEncryptedPassphrase: CharArray? = null
    private val lockSuppressor = OneShotLockSuppressor()
    private var promptActive = false

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        lockSuppressor.clear()
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback == null) return@registerForActivityResult

        val uris = extractSelectedUris(result.resultCode, result.data)
        callback.onReceiveValue(uris)
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        lockSuppressor.clear()
        if (uri == null) return@registerForActivityResult
        val (json, appCount, accountCount) = viewModel.buildBackupExportJson()
        lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                        stream.flush()
                    } ?: error("Output stream null")
                    true
                }.getOrDefault(false)
            }
            if (saved) {
                viewModel.notifyMessage(getString(R.string.msg_backup_exported, appCount, accountCount))
            } else {
                viewModel.notifyMessage(getString(R.string.msg_backup_export_failed))
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        lockSuppressor.clear()
        if (uri == null) return@registerForActivityResult
        viewModel.importBackupFromUri(uri)
    }

    private val exportEncryptedBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        lockSuppressor.clear()
        val pass = takePendingEncryptedPassphrase()
        if (viewModel.rejectIfLockedForEncryptedBackup(pass)) {
            return@registerForActivityResult
        }
        if (uri == null || pass == null) {
            if (pass != null) Arrays.fill(pass, '\u0000')
            viewModel.dismissDialog()
            return@registerForActivityResult
        }
        viewModel.exportEncryptedSessionBackup(uri, pass)
    }

    private val importEncryptedBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        lockSuppressor.clear()
        val pass = takePendingEncryptedPassphrase()
        if (viewModel.rejectIfLockedForEncryptedBackup(pass)) {
            return@registerForActivityResult
        }
        if (uri == null || pass == null) {
            if (pass != null) Arrays.fill(pass, '\u0000')
            viewModel.dismissDialog()
            return@registerForActivityResult
        }
        viewModel.importEncryptedSessionBackup(uri, pass)
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        lockSuppressor.clear()
        if (!granted) {
            viewModel.setKeepAliveEnabled(false, silent = true)
            viewModel.notifyMessage(getString(R.string.msg_notif_permission_denied))
        } else {
            viewModel.setKeepAliveEnabled(true)
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        lockSuppressor.clear()
        val action = pendingStorageDownloadAction
        pendingStorageDownloadAction = null
        if (granted) {
            action?.invoke()
        } else {
            viewModel.notifyMessage(getString(R.string.msg_storage_permission_denied))
        }
    }

    private val testNotifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        lockSuppressor.clear()
        if (granted) {
            viewModel.triggerTestResetNotification()
        } else {
            viewModel.notifyMessage(getString(R.string.muse_test_notif_denied))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#262A33")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#262A33")),
        )
        handleShortcutIntent(intent)
        handleIncomingShareIntent(intent)

        setContent {
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(this) {
                viewModel.webViewManager.attachActivity(this@MainActivity)
                viewModel.webViewManager.onFileChooserRequested = { accountId, callback, params ->
                    launchSystemFileChooser(accountId, callback, params)
                }
                viewModel.webViewManager.onStoragePermissionNeeded = { onGranted ->
                    pendingStorageDownloadAction = onGranted
                    lockSuppressor.suppress(SystemClock.elapsedRealtime())
                    storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
                onDispose {
                    viewModel.webViewManager.onFileChooserRequested = null
                    viewModel.webViewManager.onStoragePermissionNeeded = null
                    pendingStorageDownloadAction = null
                    pendingFileCallback?.onReceiveValue(null)
                    pendingFileCallback = null
                    viewModel.webViewManager.detachActivity()
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            lockSuppressor.clear()
                            viewModel.refreshAuthStatus()
                        }
                        Lifecycle.Event.ON_STOP -> {
                            viewModel.flushCookies()
                            if (!isChangingConfigurations && !promptActive) {
                                val suppressed = lockSuppressor.consume(SystemClock.elapsedRealtime())
                                if (!suppressed) {
                                    viewModel.exitFullscreen()
                                    viewModel.onAppBackgrounded()
                                }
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
                    onOpenSecuritySettings = { openSecuritySettings() },
                    onToggleKeepAlive = { enabled -> handleKeepAliveToggle(enabled) },
                    onTestResetNotification = { handleTestResetNotification() },
                    onExportBackup = {
                        lockSuppressor.suppress(SystemClock.elapsedRealtime())
                        exportBackupLauncher.launch("session_switcher_backup.json")
                    },
                    onImportBackup = {
                        lockSuppressor.suppress(SystemClock.elapsedRealtime())
                        importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onExportEncryptedBackup = { triggerEncryptedBackupFlow(isExport = true) },
                    onImportEncryptedBackup = { triggerEncryptedBackupFlow(isExport = false) },
                    onLaunchEncryptedBackupPicker = { isExport, passphrase ->
                        clearPendingEncryptedPassphrase()
                        pendingEncryptedPassphrase = passphrase
                        lockSuppressor.suppress(SystemClock.elapsedRealtime())
                        if (isExport) {
                            exportEncryptedBackupLauncher.launch("jull_session_backup.jenc")
                        } else {
                            importEncryptedBackupLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                        }
                    },
                    onCopyCleanUrl = { cleanUrl -> copyCleanUrl(cleanUrl) },
                    onCopyTemplate = { content -> copyTemplateContent(content) },
                    onShareCleanUrl = { cleanUrl -> shareCleanUrl(cleanUrl) },
                    onOpenExternalLink = { url -> launchExternalLinkSafely(url) },
                    onApplyFlagSecure = { enabled -> applyFlagSecure(enabled) },
                )
            }
        }
    }

    private fun applyFlagSecure(enabled: Boolean) {
        if (enabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE,
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun openSecuritySettings() {
        lockSuppressor.suppress(SystemClock.elapsedRealtime())
        val launched = runCatching {
            startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            true
        }.getOrElse {
            runCatching {
                startActivity(Intent(Settings.ACTION_SETTINGS))
                true
            }.getOrDefault(false)
        }
        if (!launched) {
            lockSuppressor.clear()
            viewModel.notifyMessage(getString(R.string.msg_external_link_failed))
        }
    }

    private fun handleTestResetNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                lockSuppressor.suppress(SystemClock.elapsedRealtime())
                testNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        viewModel.triggerTestResetNotification()
    }

    private fun copyCleanUrl(cleanUrl: String) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("url", cleanUrl))
        viewModel.notifyMessage(getString(R.string.msg_url_copied))
    }

    private fun copyTemplateContent(content: String) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("prompt_template", content))
        viewModel.notifyMessage(getString(R.string.msg_template_copied))
    }

    private fun clearPendingEncryptedPassphrase() {
        val existing = pendingEncryptedPassphrase ?: return
        Arrays.fill(existing, '\u0000')
        pendingEncryptedPassphrase = null
    }

    private fun takePendingEncryptedPassphrase(): CharArray? {
        val existing = pendingEncryptedPassphrase
        pendingEncryptedPassphrase = null
        return existing
    }

    private fun triggerEncryptedBackupFlow(isExport: Boolean) {
        if (AppLockHelper.checkStatus(this) != DeviceAuthStatus.AVAILABLE) {
            viewModel.notifyMessage(getString(R.string.encrypted_backup_auth_required))
            return
        }
        if (promptActive) return
        promptActive = true
        AppLockHelper.authenticate(
            activity = this,
            title = getString(
                if (isExport) {
                    R.string.encrypted_backup_auth_title_export
                } else {
                    R.string.encrypted_backup_auth_title_import
                },
            ),
            subtitle = getString(R.string.encrypted_backup_auth_subtitle),
            onSuccess = {
                promptActive = false
                viewModel.openEncryptedBackupPassphraseDialog(isExport)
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

    private fun shareCleanUrl(cleanUrl: String) {
        lockSuppressor.suppress(SystemClock.elapsedRealtime())
        runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, cleanUrl)
            }
            startActivity(Intent.createChooser(sendIntent, getString(R.string.menu_share_url)))
        }.onFailure {
            lockSuppressor.clear()
            viewModel.notifyMessage(getString(R.string.msg_external_link_failed))
        }
    }

    private fun launchExternalLinkSafely(url: String) {
        lockSuppressor.suppress(SystemClock.elapsedRealtime())
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }.onFailure {
            lockSuppressor.clear()
            viewModel.notifyMessage(getString(R.string.msg_external_link_failed))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
        handleIncomingShareIntent(intent)
    }

    override fun onDestroy() {
        clearPendingEncryptedPassphrase()
        super.onDestroy()
    }

    private fun handleShortcutIntent(intent: Intent?) {
        val accountId = AccountShortcutManager.extractAccountId(intent) ?: return
        viewModel.onAccountShortcutRequested(accountId)
        intent?.action = Intent.ACTION_MAIN
        intent?.removeExtra(AccountShortcutManager.EXTRA_SHORTCUT_ACCOUNT_ID)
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
                lockSuppressor.suppress(SystemClock.elapsedRealtime())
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
            lockSuppressor.suppress(SystemClock.elapsedRealtime())
            fileChooserLauncher.launch(chooserIntent)
            true
        }.getOrElse {
            lockSuppressor.clear()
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
    onOpenSecuritySettings: () -> Unit,
    onToggleKeepAlive: (Boolean) -> Unit,
    onTestResetNotification: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportEncryptedBackup: () -> Unit,
    onImportEncryptedBackup: () -> Unit,
    onLaunchEncryptedBackupPicker: (isExport: Boolean, passphrase: CharArray) -> Unit,
    onCopyCleanUrl: (String) -> Unit,
    onCopyTemplate: (String) -> Unit,
    onShareCleanUrl: (String) -> Unit,
    onOpenExternalLink: (String) -> Unit,
    onApplyFlagSecure: (Boolean) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val fullscreenView by viewModel.customFullscreenView.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val localView = LocalView.current
    val density = LocalDensity.current
    var isSessionFullscreen by remember { mutableStateOf(false) }
    var batchMuseQueue by remember { mutableStateOf<List<AccountSessionItem>>(emptyList()) }
    var batchMuseIndex by remember { mutableIntStateOf(0) }
    val latestGuideState by rememberUpdatedState(uiState.runtimeState.museGuideState)

    val isCheckingAllMuse = batchMuseQueue.isNotEmpty()
    LaunchedEffect(batchMuseQueue, batchMuseIndex) {
        val current = batchMuseQueue.getOrNull(batchMuseIndex) ?: return@LaunchedEffect
        viewModel.startCheckMuseUsage(current)
        // Wait for the ViewModel's async navigation to settle (either read completed or manual prompt).
        delay(650L)
        val settled = withTimeoutOrNull(8_000L) {
            snapshotFlow { latestGuideState }
                .first { guide ->
                    guide == null || guide.accountId != current.account.id || guide.needsManualOpen
                }
        }
        if (settled?.needsManualOpen == true) {
            // Pause batch on this account so the user can follow the manual guide.
            batchMuseQueue = emptyList()
            batchMuseIndex = 0
            return@LaunchedEffect
        }
        if (batchMuseIndex + 1 < batchMuseQueue.size) {
            delay(350L)
            batchMuseIndex += 1
        } else {
            batchMuseQueue = emptyList()
            batchMuseIndex = 0
            viewModel.selectDockTab(DockTab.MUSE_USAGE)
        }
    }

    val activeSessionFullscreen = isSessionFullscreen &&
        uiState.selectedTab == DockTab.SESSIONS &&
        uiState.activeSession != null &&
        !uiState.securityState.isLocked
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    LaunchedEffect(uiState.selectedTab, uiState.activeSession?.account?.id, uiState.securityState.isLocked) {
        if (uiState.selectedTab != DockTab.SESSIONS || uiState.activeSession == null || uiState.securityState.isLocked) {
            isSessionFullscreen = false
        }
    }

    LaunchedEffect(uiState.securityState.flagSecureEnabled) {
        onApplyFlagSecure(uiState.securityState.flagSecureEnabled)
    }

    val shouldHideSystemBars = fullscreenView != null || activeSessionFullscreen
    LaunchedEffect(shouldHideSystemBars) {
        val window = (localView.context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, localView)
        if (shouldHideSystemBars) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(uiState.securityState.isLocked, uiState.securityState.isAuthLoaded, uiState.securityState.authStatus) {
        if (uiState.securityState.isAuthLoaded &&
            uiState.securityState.isLocked &&
            uiState.securityState.authStatus == DeviceAuthStatus.AVAILABLE
        ) {
            onRequestUnlock()
        }
    }

    BackHandler(enabled = fullscreenView != null) {
        viewModel.exitFullscreen()
    }

    BackHandler(enabled = fullscreenView == null && !uiState.securityState.isLocked && uiState.selectedTab != DockTab.SESSIONS) {
        viewModel.selectDockTab(DockTab.SESSIONS)
    }

    val dockClearance = 0.dp

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(NeuBase),
        containerColor = NeuBase,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .then(if (activeSessionFullscreen) Modifier else Modifier.statusBarsPadding()),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    !uiState.securityState.isAuthLoaded -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(NeuBase),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(
                                color = NeuAccent,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(36.dp),
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.loading_sessions),
                                style = MaterialTheme.typography.bodyMedium,
                                color = NeuTextPrimary,
                            )
                        }
                    }

                    uiState.securityState.isLocked -> {
                        LockScreenOverlay(
                            authStatus = uiState.securityState.authStatus,
                            onUnlockClick = onRequestUnlock,
                            onOpenSecuritySettings = onOpenSecuritySettings,
                        )
                    }

                    else -> {
                        when (uiState.selectedTab) {
                            DockTab.SESSIONS -> SessionsScreen(
                                uiState = uiState,
                                bottomDockPadding = dockClearance,
                                isSessionFullscreen = activeSessionFullscreen,
                                onSetSessionFullscreen = { isSessionFullscreen = it },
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
                                onReloadPopup = viewModel::reloadPopup,
                                onClosePopup = viewModel::closePopup,
                                onToggleDesktopMode = viewModel::toggleDesktopMode,
                                onCopyCleanUrl = onCopyCleanUrl,
                                onShareCleanUrl = onShareCleanUrl,
                                onFindInPage = viewModel::findInPage,
                                onFindNext = viewModel::findNext,
                                onClearFind = { viewModel.clearFind() },
                                onRetryProfileCleanup = viewModel::retryProfileCleanup,
                                onDismissProfileCleanup = viewModel::dismissProfileCleanup,
                                onOpenPromptTemplates = viewModel::openPromptTemplatesDialog,
                                onNotify = viewModel::notifyMessage,
                            )

                            DockTab.MUSE_USAGE -> MuseUsageScreen(
                                uiState = uiState,
                                bottomDockPadding = dockClearance,
                                onCheckUsage = viewModel::startCheckMuseUsage,
                                onCheckAllUsage = { accounts ->
                                    if (accounts.isNotEmpty() && batchMuseQueue.isEmpty()) {
                                        batchMuseIndex = 0
                                        batchMuseQueue = accounts
                                    }
                                },
                                isCheckingAll = isCheckingAllMuse,
                                checkingAllCurrent = (batchMuseIndex + 1).coerceAtMost(batchMuseQueue.size),
                                checkingAllTotal = batchMuseQueue.size,
                                onOpenAccount = viewModel::selectAccountTab,
                                onAddMuseAccount = viewModel::openAddMuseAccount,
                            )

                            DockTab.ACCOUNTS -> ManageAccountsScreen(
                                uiState = uiState,
                                bottomDockPadding = dockClearance,
                                onAddApp = viewModel::openAddAppDialog,
                                onEditApp = viewModel::openEditAppDialog,
                                onDeleteApp = viewModel::requestDeleteAppConfirmation,
                                onHibernateAllApp = viewModel::requestHibernateAppConfirmation,
                                onAddAccount = { appId -> viewModel.openAddAccountDialog(appId) },
                                onOpenAccount = viewModel::selectAccountTab,
                                onEditAccount = viewModel::openEditAccountDialog,
                                onHibernateAccount = viewModel::hibernateAccount,
                                onWakeAccount = viewModel::wakeAccount,
                                onCreateShortcut = viewModel::requestCreateShortcut,
                                onReorderAccounts = viewModel::reorderAccountsForApp,
                                onLogoutAccount = viewModel::requestLogoutConfirmation,
                                onDeleteAccount = viewModel::requestDeleteAccountConfirmation,
                                onRetryProfileCleanup = viewModel::retryProfileCleanup,
                                onDismissProfileCleanup = viewModel::dismissProfileCleanup,
                                onExportBackup = onExportBackup,
                                onImportBackup = onImportBackup,
                                onExportEncryptedBackup = onExportEncryptedBackup,
                                onImportEncryptedBackup = onImportEncryptedBackup,
                            )

                            DockTab.STATUS -> StatusInfoScreen(
                                uiState = uiState,
                                bottomDockPadding = dockClearance,
                                onToggleAppLock = viewModel::setAppLockEnabled,
                                onLockNow = viewModel::lockNowIfEnabled,
                                onToggleKeepAlive = onToggleKeepAlive,
                                onSetMaxActiveSessions = viewModel::setMaxActiveSessions,
                                onToggleFlagSecure = viewModel::setFlagSecureEnabled,
                                onToggleWebDarkMode = viewModel::setWebDarkModeEnabled,
                                onToggleThirdPartyCookies = viewModel::setThirdPartyCookiesEnabled,
                                onTestResetNotification = onTestResetNotification,
                                onOpenPromptTemplates = viewModel::openPromptTemplatesDialog,
                            )
                        }
                    }
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = NeuSurfaceElevated,
                        contentColor = NeuTextPrimary,
                        actionColor = NeuAccent,
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            }

            val showDock = uiState.securityState.isAuthLoaded &&
                !uiState.securityState.isLocked &&
                !isImeVisible &&
                !activeSessionFullscreen
            if (showDock) {
                FloatingDockBar(
                    selectedTab = uiState.selectedTab,
                    onTabSelected = viewModel::selectDockTab,
                )
            }
        }
    }

    val activeFullscreenView = fullscreenView
    if (activeFullscreenView != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(androidx.compose.ui.graphics.Color.Black),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    FrameLayout(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        (activeFullscreenView.parent as? ViewGroup)?.removeView(activeFullscreenView)
                        addView(
                            activeFullscreenView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                },
                update = { container ->
                    if (activeFullscreenView.parent !== container) {
                        (activeFullscreenView.parent as? ViewGroup)?.removeView(activeFullscreenView)
                        container.removeAllViews()
                        container.addView(
                            activeFullscreenView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                },
            )
            IconButton(
                onClick = { viewModel.exitFullscreen() },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .background(NeuBase.copy(alpha = 0.72f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.fullscreen_exit_desc),
                    tint = NeuTextPrimary,
                )
            }
        }
    }

    if (!uiState.securityState.isLocked) {
        when (val dialog = uiState.dialogState) {
            AppDialogState.None -> Unit

            is AppDialogState.EditApp -> AppEditDialog(
                existing = dialog.existing,
                isSubmitting = uiState.runtimeState.isSavingDialog,
                onDismiss = viewModel::dismissDialog,
                onSave = { name, normalizedUrl, loginDomains ->
                    viewModel.saveApp(dialog.existing, name, normalizedUrl, loginDomains)
                },
            )

            is AppDialogState.EditAccount -> AccountEditDialog(
                apps = uiState.apps,
                preselectedAppId = dialog.preselectedAppId,
                existing = dialog.existing,
                defaultColorHex = viewModel.defaultColorHexForNewAccount(),
                isSubmitting = uiState.runtimeState.isSavingDialog,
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

            is AppDialogState.ConfirmHibernateApp -> ConfirmDestructiveDialog(
                title = stringResource(R.string.confirm_hibernate_app_title, dialog.group.app.name),
                body = stringResource(
                    R.string.confirm_hibernate_app_body,
                    dialog.group.app.name,
                    dialog.group.accounts.size,
                ),
                confirmLabel = stringResource(R.string.confirm_hibernate_app_action),
                onDismiss = viewModel::dismissDialog,
                onConfirm = { viewModel.confirmHibernateApp(dialog.group) },
            )

            is AppDialogState.ConfirmExternalLink -> ConfirmDestructiveDialog(
                title = stringResource(R.string.confirm_external_link_title),
                body = stringResource(R.string.confirm_external_link_body, dialog.scheme, dialog.url),
                confirmLabel = stringResource(R.string.confirm_external_link_action),
                onDismiss = viewModel::dismissDialog,
                onConfirm = {
                    viewModel.dismissDialog()
                    onOpenExternalLink(dialog.url)
                },
            )

            is AppDialogState.EncryptedBackupPassphrase -> EncryptedBackupPassphraseDialog(
                isExport = dialog.isExport,
                isProcessing = uiState.runtimeState.isProcessingEncryptedBackup,
                onDismiss = viewModel::dismissDialog,
                onConfirm = { passphrase ->
                    onLaunchEncryptedBackupPicker(dialog.isExport, passphrase)
                },
            )

            AppDialogState.PromptTemplatesList -> PromptTemplatesDialog(
                templates = uiState.promptTemplates,
                onCopyTemplate = { tpl -> onCopyTemplate(tpl.content) },
                onAddTemplate = viewModel::openAddPromptTemplateDialog,
                onEditTemplate = viewModel::openEditPromptTemplateDialog,
                onDeleteTemplate = viewModel::requestDeletePromptTemplateConfirmation,
                onDismiss = viewModel::dismissDialog,
            )

            is AppDialogState.EditPromptTemplate -> PromptTemplateEditDialog(
                existing = dialog.existing,
                isSubmitting = uiState.runtimeState.isSavingDialog,
                onDismiss = viewModel::openPromptTemplatesDialog,
                onSave = { title, content ->
                    viewModel.savePromptTemplate(dialog.existing, title, content)
                },
            )

            is AppDialogState.ConfirmDeleteTemplate -> ConfirmDestructiveDialog(
                title = stringResource(R.string.templates_delete_confirm_title),
                body = stringResource(R.string.templates_delete_confirm_body, dialog.template.title),
                confirmLabel = stringResource(R.string.action_delete),
                onDismiss = viewModel::openPromptTemplatesDialog,
                onConfirm = { viewModel.confirmDeletePromptTemplate(dialog.template) },
            )
        }
    }
}
