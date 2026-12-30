package dev.mimictap.app.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.mimictap.app.BuildConfig
import dev.mimictap.app.R
import dev.mimictap.app.data.CardBackupCodec
import dev.mimictap.app.data.CardRepository
import dev.mimictap.app.data.RestoreMode
import dev.mimictap.app.model.CardFacePreset
import dev.mimictap.app.model.CardFaceStyle
import dev.mimictap.app.model.NfcCard
import dev.mimictap.app.nci.DiagnosticProbeReport
import dev.mimictap.app.nci.LiveHardwareUidState
import dev.mimictap.app.nci.NciConstants
import dev.mimictap.app.nci.NciEngine
import dev.mimictap.app.nci.NciOperationResult
import dev.mimictap.app.nci.NfcReflector
import dev.mimictap.app.nci.RfFieldZone
import dev.mimictap.app.nci.RfPulseOutcome
import dev.mimictap.app.nci.ShizukuHelper
import dev.mimictap.app.nci.ShizukuStatus
import dev.mimictap.app.nci.StRfPulseEvent
import dev.mimictap.app.nci.StRfTraceParser
import dev.mimictap.app.nci.UidValidationResult
import dev.mimictap.app.nci.UidValidator
import dev.mimictap.app.quick.CardTileService
import dev.mimictap.app.quick.ShortcutHelper
import dev.mimictap.app.ui.components.CardFaceView
import dev.mimictap.app.ui.components.ExpressiveFloatingBar
import dev.mimictap.app.ui.components.ExpressiveSectionGroup
import dev.mimictap.app.ui.components.ExpressiveSnackbarHost
import dev.mimictap.app.ui.components.FloatingNavItem
import dev.mimictap.app.ui.components.SegmentPosition
import dev.mimictap.app.ui.components.SegmentedActionRow
import dev.mimictap.app.ui.components.SegmentedBlurSliderRow
import dev.mimictap.app.ui.components.SegmentedGlassStyleRow
import dev.mimictap.app.ui.components.SegmentedSwitchRow
import dev.mimictap.app.ui.dialogs.BackupRestoreDialog
import dev.mimictap.app.ui.dialogs.ReorderCardsDialog
import dev.mimictap.app.ui.dialogs.SettingsDialog
import dev.mimictap.app.ui.editor.CardEditorDialog
import dev.mimictap.app.ui.theme.GlassDensity
import dev.mimictap.app.ui.theme.GlassStyle
import dev.mimictap.app.ui.theme.GlassTokens
import dev.mimictap.app.ui.theme.LocalGlassBackdrop
import dev.mimictap.app.ui.theme.ScreenEdge
import dev.mimictap.app.ui.theme.backdropSource
import dev.mimictap.app.ui.theme.glassFill
import dev.mimictap.app.ui.theme.isGlassEnabled
import dev.mimictap.app.ui.theme.rememberGlassBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MimicTab {
    CARDS,
    DIAGNOSTICS,
    SETTINGS,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MimicTapApp(
    darkModePref: Int,
    onDarkModeChange: (Int) -> Unit,
    glassStyle: GlassStyle,
    onGlassStyleChange: (GlassStyle) -> Unit,
    glassBlur: Int,
    onGlassBlurChange: (Int) -> Unit,
    incomingBackupUri: Uri? = null,
    onIncomingBackupHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val engine = remember(context) { NciEngine.getInstance(context.applicationContext) }
    val repository = remember(context) { CardRepository(context.applicationContext) }

    var selectedTab by remember { mutableStateOf(MimicTab.CARDS) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var cards by remember { mutableStateOf(repository.loadCards()) }
    var activeCardId by remember { mutableStateOf(engine.snapshotStore.getActiveCardId()) }
    var liveHardwareState by remember { mutableStateOf<LiveHardwareUidState?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    var compactMode by remember { mutableStateOf(engine.snapshotStore.isCompactMode()) }
    var autoRestoreSec by remember { mutableIntStateOf(engine.snapshotStore.getAutoRestoreSeconds()) }
    var backendMode by remember { mutableIntStateOf(engine.snapshotStore.getBackendMode()) }
    var lastActiveBackend by remember { mutableIntStateOf(engine.snapshotStore.getLastActiveBackend()) }
    var reapplyOnBoot by remember { mutableStateOf(engine.snapshotStore.isReapplyOnBootEnabled()) }
    var foregroundPassiveOnly by remember {
        mutableStateOf(engine.snapshotStore.isForegroundPassiveOnlyEnabled())
    }
    var appLockEnabled by remember { mutableStateOf(engine.snapshotStore.isAppLockEnabled()) }
    var isUnlocked by remember { mutableStateOf(!engine.snapshotStore.isAppLockEnabled()) }
    var countdownRemaining by remember { mutableIntStateOf(0) }

    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var editorVisible by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<NfcCard?>(null) }
    var deletingCard by remember { mutableStateOf<NfcCard?>(null) }
    var showReorder by remember { mutableStateOf(false) }
    var showBackupRestore by remember { mutableStateOf(false) }
    var showSettingsModal by remember { mutableStateOf(false) }
    var pendingRestoreMode by remember { mutableStateOf(RestoreMode.MERGE) }

    // Diagnostics tab state
    var isProbing by remember { mutableStateOf(false) }
    var probeReport by remember { mutableStateOf<DiagnosticProbeReport?>(null) }
    var radarRunning by remember { mutableStateOf(false) }
    var lastRadarEvent by remember { mutableStateOf<StRfPulseEvent?>(null) }
    var radarSuccessCount by remember { mutableIntStateOf(0) }
    var radarAbortCount by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current

    // Feature #2: Foreground Passive-Only Mode (Android 15+ setDiscoveryTechnology)
    // Silences the phone's active polling loop while MimicTap is in the foreground (unless the
    // Card Editor is open and actively scanning a physical card via enableReaderMode).
    DisposableEffect(foregroundPassiveOnly, editorVisible, lifecycleOwner) {
        val activity = context.findActivity()
        val adapter = engine.transport.getAdapter()
        val shouldApply = foregroundPassiveOnly && !editorVisible && activity != null && adapter != null

        fun applyPassiveOnly() {
            if (activity != null && adapter != null && adapter.isEnabled) {
                runCatching {
                    adapter.setDiscoveryTechnology(
                        activity,
                        NfcAdapter.FLAG_READER_DISABLE,
                        NfcAdapter.FLAG_LISTEN_NFC_PASSIVE_A,
                    )
                }
            }
        }

        fun resetDiscovery() {
            if (activity != null && adapter != null) {
                runCatching { adapter.resetDiscoveryTechnology(activity) }
            }
        }

        if (shouldApply && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            applyPassiveOnly()
        } else {
            resetDiscovery()
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (shouldApply) applyPassiveOnly()
                Lifecycle.Event.ON_PAUSE -> resetDiscovery()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            resetDiscovery()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
                cards = repository.loadCards()
                activeCardId = engine.snapshotStore.getActiveCardId()
                lastActiveBackend = engine.snapshotStore.getLastActiveBackend()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refreshTick, cards) {
        ShortcutHelper.syncDynamicShortcuts(context, cards)
        val state = engine.readLiveHardwareState(cards)
        liveHardwareState = state
        activeCardId = engine.snapshotStore.getActiveCardId()
        lastActiveBackend = engine.snapshotStore.getLastActiveBackend()
        val recovered = engine.recoverPendingRestoreIfNeeded()
        if (recovered != null) {
            liveHardwareState = engine.readLiveHardwareState(cards)
            activeCardId = engine.snapshotStore.getActiveCardId()
            if (recovered is NciOperationResult.Success) {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.startup_recovered, recovered.message)
                )
            }
        }
        CardTileService.requestRefresh(context)
    }

    LaunchedEffect(activeCardId, autoRestoreSec) {
        if (activeCardId != null && autoRestoreSec > 0) {
            countdownRemaining = autoRestoreSec
            while (countdownRemaining > 0) {
                delay(1_000L)
                countdownRemaining--
            }
            if (activeCardId != null) {
                isBusy = true
                val res = engine.restoreOriginalConfig()
                activeCardId = engine.snapshotStore.getActiveCardId()
                lastActiveBackend = engine.snapshotStore.getLastActiveBackend()
                liveHardwareState = engine.readLiveHardwareState(cards)
                isBusy = false
                snackbarHostState.showSnackbar(
                    when (res) {
                        is NciOperationResult.Success -> context.getString(R.string.auto_restored, res.message)
                        is NciOperationResult.Failure -> res.reason
                    }
                )
            }
        } else {
            countdownRemaining = 0
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(CardBackupCodec.encodeCsv(cards).toByteArray())
                }
            }.onSuccess {
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.backup_exported_csv, cards.size))
                }
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.backup_export_failed, err.message ?: ""))
                }
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use {
                    it.write(CardBackupCodec.encodeJson(cards).toByteArray())
                }
            }.onSuccess {
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.backup_exported_json, cards.size))
                }
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.backup_export_failed, err.message ?: ""))
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read file")
                repository.restoreFromText(text, pendingRestoreMode).getOrThrow()
            }.onSuccess { updated ->
                cards = updated
                showBackupRestore = false
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.backup_restored, updated.size))
                }
            }.onFailure { err ->
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.backup_restore_failed, err.message ?: ""))
                }
            }
        }
    }

    val hasSecurePerm = remember(refreshTick) { engine.transport.hasWriteSecureSettings() }
    val adapter = remember(refreshTick) { engine.transport.getAdapter() }
    val caps = remember(refreshTick) { NfcReflector.inspectCapabilities(adapter) }
    val adbGrantCommand = "adb shell pm grant ${BuildConfig.APPLICATION_ID} android.permission.WRITE_SECURE_SETTINGS"

    val filteredCards = remember(cards, searchQuery) {
        if (searchQuery.isBlank()) {
            cards
        } else {
            val q = searchQuery.trim().lowercase()
            cards.filter {
                it.name.lowercase().contains(q) ||
                    it.uidHex.lowercase().contains(q) ||
                    it.face.badgeLabel.lowercase().contains(q)
            }
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        scope.launch {
            snackbarHostState.showSnackbar(context.getString(R.string.copied_to_clipboard, label))
        }
    }

    fun shareBackup(fileName: String, mimeType: String, content: String) {
        runCatching {
            val dir = File(context.cacheDir, "backups").apply { mkdirs() }
            val file = File(dir, fileName)
            file.writeText(content)
            val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.backup", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, context.getString(R.string.backup_share_chooser))
            )
        }.onFailure { err ->
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.backup_export_failed, err.message ?: ""))
            }
        }
    }

    if (appLockEnabled && !isUnlocked) {
        LaunchedEffect(Unit) {
            AppLockHelper.authenticate(
                context = context,
                title = context.getString(R.string.app_lock_title),
                subtitle = context.getString(R.string.app_lock_subtitle),
                onSuccess = { isUnlocked = true },
                onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
            )
        }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp),
                )
                Spacer(Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.app_lock_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = stringResource(R.string.app_lock_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.size(24.dp))
                Button(
                    onClick = {
                        AppLockHelper.authenticate(
                            context = context,
                            title = context.getString(R.string.app_lock_title),
                            subtitle = context.getString(R.string.app_lock_subtitle),
                            onSuccess = { isUnlocked = true },
                            onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        )
                    },
                ) {
                    Text(stringResource(R.string.app_lock_unlock))
                }
            }
        }
        return
    }

    fun grantViaShizuku() {
        scope.launch {
            when (ShizukuHelper.getStatus()) {
                ShizukuStatus.READY -> {
                    ShizukuHelper.grantWriteSecureSettings()
                        .onSuccess { msg ->
                            refreshTick++
                            snackbarHostState.showSnackbar(msg)
                        }
                        .onFailure { err ->
                            snackbarHostState.showSnackbar(err.message ?: "Shizuku grant failed")
                        }
                }
                ShizukuStatus.NEEDS_PERMISSION -> {
                    ShizukuHelper.requestPermission()
                    snackbarHostState.showSnackbar(context.getString(R.string.perm_shizuku_approve))
                }
                ShizukuStatus.NOT_RUNNING -> {
                    if (!ShizukuHelper.openShizukuApp(context)) {
                        snackbarHostState.showSnackbar(context.getString(R.string.perm_shizuku_missing))
                    }
                }
            }
        }
    }

    fun activateCard(card: NfcCard) {
        if (isBusy || activeCardId == card.id) return
        scope.launch {
            isBusy = true
            val parsed = UidValidator.parse(card.uidHex)
            val res = if (parsed is UidValidationResult.Valid) {
                engine.applyUid(parsed.bytes, card.muteTypeF, card.id)
            } else {
                NciOperationResult.Failure(context.getString(R.string.shortcut_invalid_uid))
            }
            activeCardId = engine.snapshotStore.getActiveCardId()
            lastActiveBackend = engine.snapshotStore.getLastActiveBackend()
            liveHardwareState = engine.readLiveHardwareState(cards)
            isBusy = false
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                when (res) {
                    is NciOperationResult.Success -> res.message
                    is NciOperationResult.Failure -> res.reason
                }
            )
        }
    }

    fun restoreDefault() {
        if (isBusy) return
        scope.launch {
            isBusy = true
            val res = engine.restoreOriginalConfig()
            activeCardId = engine.snapshotStore.getActiveCardId()
            lastActiveBackend = engine.snapshotStore.getLastActiveBackend()
            liveHardwareState = engine.readLiveHardwareState(cards)
            isBusy = false
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                when (res) {
                    is NciOperationResult.Success -> res.message
                    is NciOperationResult.Failure -> res.reason
                }
            )
        }
    }

    val navItems = listOf(
        FloatingNavItem(
            id = MimicTab.CARDS,
            label = stringResource(R.string.nav_cards),
            selectedIcon = Icons.Filled.CreditCard,
            unselectedIcon = Icons.Outlined.CreditCard,
        ),
        FloatingNavItem(
            id = MimicTab.DIAGNOSTICS,
            label = stringResource(R.string.nav_diagnostics),
            selectedIcon = Icons.Filled.Memory,
            unselectedIcon = Icons.Outlined.Memory,
        ),
        FloatingNavItem(
            id = MimicTab.SETTINGS,
            label = stringResource(R.string.nav_settings),
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
        ),
    )

    val isGlass = isGlassEnabled()
    val glassBackdrop = rememberGlassBackdrop()
    val cardsListState = rememberLazyListState()
    val diagListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    val activeListState = when (selectedTab) {
        MimicTab.CARDS -> cardsListState
        MimicTab.DIAGNOSTICS -> diagListState
        MimicTab.SETTINGS -> settingsListState
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            CompositionLocalProvider(LocalGlassBackdrop provides glassBackdrop) {
                val headerTint = GlassTokens.headerBandTint()
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (isGlass) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    val scrolled = if (activeListState.firstVisibleItemIndex > 0) {
                                        1f
                                    } else {
                                        (activeListState.firstVisibleItemScrollOffset / 24.dp.toPx()).coerceIn(0f, 1f)
                                    }
                                    alpha = scrolled
                                }
                                .glassFill(
                                    glass = headerTint,
                                    shape = RectangleShape,
                                    backdrop = glassBackdrop,
                                    density = GlassDensity.PANEL,
                                    docked = ScreenEdge.TOP,
                                ),
                        )
                    }
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
                        ),
                        title = {
                            Text(
                                text = when (selectedTab) {
                                    MimicTab.CARDS -> stringResource(R.string.app_name)
                                    MimicTab.DIAGNOSTICS -> stringResource(R.string.nav_diagnostics)
                                    MimicTab.SETTINGS -> stringResource(R.string.nav_settings)
                                },
                                fontWeight = FontWeight.Bold,
                            )
                        },
                        actions = {
                            if (selectedTab == MimicTab.CARDS) {
                                IconButton(onClick = {
                                    editingCard = null
                                    editorVisible = true
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.add_card),
                                    )
                                }
                                IconButton(onClick = {
                                    compactMode = !compactMode
                                    engine.snapshotStore.setCompactMode(compactMode)
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar(
                                            context.getString(
                                                if (compactMode) R.string.view_compact else R.string.view_expanded
                                            )
                                        )
                                    }
                                }) {
                                    Icon(
                                        imageVector = if (compactMode) Icons.Default.ViewAgenda else Icons.Default.ViewStream,
                                        contentDescription = stringResource(R.string.toggle_view),
                                    )
                                }
                                if (cards.size > 1) {
                                    IconButton(onClick = { showReorder = true }) {
                                        Icon(
                                            imageVector = Icons.Default.SwapVert,
                                            contentDescription = stringResource(R.string.menu_reorder),
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
            }
        },
        bottomBar = {
            CompositionLocalProvider(LocalGlassBackdrop provides glassBackdrop) {
                ExpressiveFloatingBar(
                    items = navItems,
                    selectedItem = selectedTab,
                    onItemSelected = { tab ->
                        selectedTab = tab
                        if (tab != MimicTab.CARDS) {
                            searchVisible = false
                            searchQuery = ""
                        }
                    },
                    searchActive = searchVisible,
                    searchQuery = searchQuery,
                    searchPlaceholder = stringResource(R.string.search_hint),
                    searchContentDescription = stringResource(R.string.search),
                    closeContentDescription = stringResource(R.string.action_close),
                    onSearchToggle = {
                        if (!searchVisible) {
                            selectedTab = MimicTab.CARDS
                            searchVisible = true
                        } else {
                            searchVisible = false
                            searchQuery = ""
                        }
                    },
                    onSearchQueryChange = { searchQuery = it },
                )
            }
        },
        snackbarHost = {
            CompositionLocalProvider(LocalGlassBackdrop provides glassBackdrop) {
                ExpressiveSnackbarHost(hostState = snackbarHostState)
            }
        },
    ) { innerPadding ->
        val topContentPad = innerPadding.calculateTopPadding() + 8.dp
        val bottomContentPad = innerPadding.calculateBottomPadding() + 24.dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .backdropSource(glassBackdrop),
        ) {
        when (selectedTab) {
            MimicTab.CARDS -> {
                LazyColumn(
                    state = cardsListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topContentPad, bottom = bottomContentPad),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!hasSecurePerm) {
                        item(key = "perm_banner") {
                            Card(
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Security,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.perm_required_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                                    ) {
                                        Text(
                                            text = adbGrantCommand,
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            modifier = Modifier.padding(10.dp),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { grantViaShizuku() }) {
                                            Text(stringResource(R.string.perm_grant_shizuku))
                                        }
                                        OutlinedButton(onClick = { copyToClipboard("ADB", adbGrantCommand) }) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(stringResource(R.string.perm_copy_adb))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val hwState = liveHardwareState
                    val externalUid = (hwState as? LiveHardwareUidState.ExternalStaticUid)?.liveUidHex
                    val liveDefaultUid = (hwState as? LiveHardwareUidState.SystemDefault)?.liveUidHex

                    if (externalUid != null) {
                        item(key = "external_uid_banner") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.external_uid_title, externalUid),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = stringResource(R.string.external_uid_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            enabled = !isBusy,
                                            onClick = {
                                                editingCard = NfcCard(
                                                    name = context.getString(R.string.imported_card_name),
                                                    uidHex = externalUid,
                                                )
                                                editorVisible = true
                                            },
                                        ) {
                                            Text(stringResource(R.string.save_as_card))
                                        }
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = { restoreDefault() },
                                        ) {
                                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.reset_default))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "system_default") {
                        val isDefaultActive = activeCardId == null && externalUid == null
                        val defaultSubtitle = when {
                            isDefaultActive && liveDefaultUid != null && !liveDefaultUid.equals("08:00:00:00", ignoreCase = true) -> liveDefaultUid
                            countdownRemaining > 0 -> stringResource(R.string.auto_restore_in, countdownRemaining)
                            else -> "08:**:**:**"
                        }
                        CardFaceView(
                            name = stringResource(R.string.system_default_name),
                            uidHex = defaultSubtitle,
                            face = CardFaceStyle(
                                preset = CardFacePreset.MIDNIGHT_CARBON,
                                badgeLabel = stringResource(
                                    if (isDefaultActive) R.string.badge_active else R.string.badge_tap_restore
                                ),
                            ),
                            muteTypeF = false,
                            isActive = isDefaultActive,
                            compact = compactMode,
                            onClick = {
                                if (!isDefaultActive) {
                                    restoreDefault()
                                }
                            },
                        )
                    }

                    if (filteredCards.isEmpty()) {
                        item(key = "empty_state") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (cards.isEmpty()) R.string.empty_cards_title else R.string.empty_search_title
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = stringResource(
                                            if (cards.isEmpty()) R.string.empty_cards_desc else R.string.empty_search_desc
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredCards, key = { it.id }) { card ->
                            CardFaceView(
                                name = card.name,
                                uidHex = card.uidHex,
                                face = card.face,
                                muteTypeF = card.muteTypeF,
                                isActive = card.id == activeCardId,
                                compact = compactMode,
                                onClick = { activateCard(card) },
                                onEdit = {
                                    editingCard = card
                                    editorVisible = true
                                },
                                onPinShortcut = {
                                    val ok = ShortcutHelper.pinCardShortcut(context, card)
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (ok) context.getString(R.string.shortcut_requested, card.name)
                                            else context.getString(R.string.shortcut_unavailable)
                                        )
                                    }
                                },
                                onDelete = { deletingCard = card },
                            )
                        }
                    }
                }
            }

            MimicTab.DIAGNOSTICS -> {
                val diagBorder = if (isGlass) BorderStroke(1.dp, GlassTokens.listRowBorderColor()) else null
                val radarCanRun = hasSecurePerm && caps.hasVendorNciCallback && engine.transport.getAdapter()?.isEnabled == true
                DisposableEffect(radarRunning, radarCanRun) {
                    val adapter = engine.transport.getAdapter()
                    val handle = if (radarRunning && radarCanRun && adapter != null) {
                        runCatching {
                            NfcReflector.registerVendorNciCallback(
                                adapter = adapter,
                                executor = ContextCompat.getMainExecutor(context),
                                onResponse = { _, _, _ -> },
                                onNotification = { gid, oid, payload ->
                                    val evt = StRfTraceParser.parseNotification(gid, oid, payload)
                                        ?: return@registerVendorNciCallback
                                    lastRadarEvent = evt
                                    when (evt.outcome) {
                                        RfPulseOutcome.SUCCESS_SELECTED -> {
                                            radarSuccessCount++
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        }
                                        RfPulseOutcome.ABORTED_AFTER_SDD,
                                        RfPulseOutcome.ABORTED_EARLY -> {
                                            radarAbortCount++
                                        }
                                        RfPulseOutcome.FIELD_ONLY -> Unit
                                    }
                                },
                            )
                        }.getOrNull()
                    } else {
                        null
                    }
                    onDispose {
                        runCatching { handle?.close() }
                    }
                }

                LazyColumn(
                    state = diagListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topContentPad, bottom = bottomContentPad),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item {
                        ExpressiveSectionGroup(title = stringResource(R.string.section_device)) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = diagBorder,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        StatusChip("WRITE_SECURE_SETTINGS", hasSecurePerm)
                                        StatusChip("OemExtension", caps.hasNfcOemExtension)
                                        StatusChip("pause/resume", caps.hasPauseResumePolling)
                                        StatusChip("sendVendorNci", caps.hasSendVendorNciMessage)
                                        StatusChip("NciCallback", caps.hasVendorNciCallback)
                                        StatusChip("OEM emulateA", caps.hasOemEmulateTypeATag)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        ExpressiveSectionGroup(title = stringResource(R.string.section_rf_radar)) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = diagBorder,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.rf_radar_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (!radarCanRun) {
                                        Text(
                                            text = stringResource(R.string.rf_radar_unavailable),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            enabled = radarCanRun,
                                            onClick = { radarRunning = !radarRunning },
                                        ) {
                                            Text(
                                                stringResource(
                                                    if (radarRunning) R.string.rf_radar_stop else R.string.rf_radar_start
                                                )
                                            )
                                        }
                                        if (radarSuccessCount > 0 || radarAbortCount > 0 || lastRadarEvent != null) {
                                            OutlinedButton(
                                                onClick = {
                                                    lastRadarEvent = null
                                                    radarSuccessCount = 0
                                                    radarAbortCount = 0
                                                },
                                            ) {
                                                Text(stringResource(R.string.rf_radar_reset))
                                            }
                                        }
                                    }

                                    if (radarRunning || lastRadarEvent != null) {
                                        HorizontalDivider()
                                        val evt = lastRadarEvent
                                        val lvl = (evt?.fieldLevel ?: 0).coerceIn(0, 7)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            for (bar in 1..7) {
                                                val active = bar <= lvl
                                                val barColor = when {
                                                    !active -> MaterialTheme.colorScheme.surfaceVariant
                                                    bar == 1 -> Color(0xFFF59E0B)
                                                    bar in 2..3 -> Color(0xFF22C55E)
                                                    else -> MaterialTheme.colorScheme.error
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(14.dp)
                                                        .background(barColor, RoundedCornerShape(6.dp)),
                                                )
                                            }
                                        }

                                        if (evt == null) {
                                            Text(
                                                text = stringResource(R.string.rf_radar_waiting),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        } else {
                                            val zoneText = when (evt.zone) {
                                                RfFieldZone.TOO_WEAK -> stringResource(R.string.rf_radar_zone_weak, lvl)
                                                RfFieldZone.SWEET_SPOT -> stringResource(R.string.rf_radar_zone_sweet, lvl)
                                                RfFieldZone.OVER_SATURATED -> stringResource(R.string.rf_radar_zone_saturated, lvl)
                                                null -> ""
                                            }
                                            val zoneColor = when (evt.zone) {
                                                RfFieldZone.SWEET_SPOT -> Color(0xFF16A34A)
                                                RfFieldZone.OVER_SATURATED -> MaterialTheme.colorScheme.error
                                                RfFieldZone.TOO_WEAK -> Color(0xFFD97706)
                                                null -> MaterialTheme.colorScheme.onSurface
                                            }
                                            if (zoneText.isNotEmpty()) {
                                                Text(
                                                    text = zoneText,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = zoneColor,
                                                )
                                            }
                                            val outcomeText = when (evt.outcome) {
                                                RfPulseOutcome.SUCCESS_SELECTED -> stringResource(R.string.rf_radar_outcome_ok)
                                                RfPulseOutcome.ABORTED_AFTER_SDD -> stringResource(R.string.rf_radar_outcome_abort_sdd)
                                                RfPulseOutcome.ABORTED_EARLY -> stringResource(R.string.rf_radar_outcome_abort_early)
                                                RfPulseOutcome.FIELD_ONLY -> stringResource(R.string.rf_radar_outcome_field)
                                            }
                                            Text(
                                                text = buildString {
                                                    append(outcomeText)
                                                    evt.agcRawHex?.let { append(" (AGC 0x$it)") }
                                                },
                                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                                color = if (evt.outcome == RfPulseOutcome.SUCCESS_SELECTED) {
                                                    Color(0xFF16A34A)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                            val total = radarSuccessCount + radarAbortCount
                                            val rate = if (total > 0) (radarSuccessCount * 100) / total else 0
                                            Text(
                                                text = stringResource(
                                                    R.string.rf_radar_stats,
                                                    radarSuccessCount,
                                                    radarAbortCount,
                                                    rate,
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        ExpressiveSectionGroup(title = stringResource(R.string.section_probe)) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = diagBorder,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            enabled = !isProbing,
                                            onClick = {
                                                scope.launch {
                                                    isProbing = true
                                                    probeReport = engine.transport.runReadOnlyDiagnosticProbe()
                                                    isProbing = false
                                                }
                                            },
                                        ) {
                                            if (isProbing) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(stringResource(R.string.diag_probing))
                                            } else {
                                                Text(stringResource(R.string.diag_run_probe))
                                            }
                                        }
                                        if (probeReport != null) {
                                            OutlinedButton(onClick = { copyToClipboard("NCI", probeReport!!.toPlainText()) }) {
                                                Text(stringResource(R.string.action_copy))
                                            }
                                        }
                                    }

                                    probeReport?.let { r ->
                                        HorizontalDivider()
                                        if (r.error != null) {
                                            Text(
                                                text = r.error,
                                                color = MaterialTheme.colorScheme.error,
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                        r.response?.let { rsp ->
                                            Text(
                                                text = "${NciConstants.statusName(rsp.status)} • ${r.latencyMs ?: 0} ms",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                rsp.params.forEach { p ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                    ) {
                                                        Text(
                                                            "${p.idHex} ${NciConstants.paramName(p.id)}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                        )
                                                        Text(
                                                            p.valueHex,
                                                            style = MaterialTheme.typography.bodySmall.copy(
                                                                fontFamily = FontFamily.Monospace,
                                                            ),
                                                            fontWeight = FontWeight.Medium,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            MimicTab.SETTINGS -> {
                val darkModeLabel = when (darkModePref) {
                    1 -> stringResource(R.string.settings_dark_on)
                    2 -> stringResource(R.string.settings_dark_off)
                    else -> stringResource(R.string.settings_dark_system)
                }
                val autoRestoreLabel = if (autoRestoreSec == 0) {
                    stringResource(R.string.settings_off)
                } else {
                    "${autoRestoreSec}s"
                }
                val backendLabel = when (backendMode) {
                    1 -> stringResource(R.string.settings_backend_raw)
                    2 -> stringResource(R.string.settings_backend_oem)
                    else -> stringResource(R.string.settings_backend_auto)
                }

                LazyColumn(
                    state = settingsListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topContentPad, bottom = bottomContentPad),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item {
                        ExpressiveSectionGroup(title = stringResource(R.string.section_appearance)) {
                            SegmentedActionRow(
                                title = stringResource(R.string.settings_dark_mode),
                                trailingText = darkModeLabel,
                                position = SegmentPosition.First,
                                onClick = { showSettingsModal = true },
                            )
                            val glassStyles = remember { GlassStyle.availableOn() }
                            val effectiveGlassStyle = glassStyle.supportedOn()
                            SegmentedGlassStyleRow(
                                styles = glassStyles,
                                selected = effectiveGlassStyle,
                                position = SegmentPosition.Middle,
                                onSelected = onGlassStyleChange,
                            )
                            AnimatedVisibility(visible = effectiveGlassStyle == GlassStyle.LIQUID) {
                                SegmentedBlurSliderRow(
                                    blur = glassBlur,
                                    position = SegmentPosition.Middle,
                                    onBlurPicked = onGlassBlurChange,
                                )
                            }
                            SegmentedActionRow(
                                title = stringResource(R.string.settings_auto_restore),
                                subtitle = stringResource(R.string.settings_auto_restore_desc),
                                trailingText = autoRestoreLabel,
                                position = SegmentPosition.Middle,
                                onClick = { showSettingsModal = true },
                            )
                            SegmentedSwitchRow(
                                title = stringResource(R.string.app_lock),
                                subtitle = stringResource(R.string.app_lock_desc),
                                checked = appLockEnabled,
                                position = SegmentPosition.Last,
                                onCheckedChange = { target ->
                                    AppLockHelper.authenticate(
                                        context = context,
                                        title = context.getString(R.string.app_lock),
                                        subtitle = context.getString(R.string.app_lock_confirm),
                                        onSuccess = {
                                            appLockEnabled = target
                                            engine.snapshotStore.setAppLockEnabled(target)
                                        },
                                        onError = { msg ->
                                            scope.launch { snackbarHostState.showSnackbar(msg) }
                                        },
                                    )
                                },
                            )
                        }
                    }

                    item {
                        val activeProtocolLabel = when (lastActiveBackend) {
                            2 -> stringResource(R.string.settings_backend_oem)
                            1 -> stringResource(R.string.settings_backend_raw)
                            else -> stringResource(R.string.settings_protocol_idle)
                        }
                        val activeProtocolSubtitle = when {
                            lastActiveBackend == 2 -> stringResource(R.string.settings_protocol_oem_desc)
                            lastActiveBackend == 1 && backendMode == 0 && caps.hasOemEmulateTypeATag ->
                                stringResource(R.string.settings_protocol_raw_fallback_desc)
                            lastActiveBackend == 1 -> stringResource(R.string.settings_protocol_raw_desc)
                            else -> stringResource(R.string.settings_protocol_idle_desc)
                        }
                        ExpressiveSectionGroup(title = stringResource(R.string.section_nfc_engine)) {
                            SegmentedActionRow(
                                title = stringResource(R.string.settings_backend),
                                subtitle = stringResource(R.string.settings_backend_desc),
                                trailingText = backendLabel,
                                position = SegmentPosition.First,
                                onClick = { showSettingsModal = true },
                            )
                            SegmentedActionRow(
                                title = stringResource(R.string.settings_active_protocol),
                                subtitle = activeProtocolSubtitle,
                                trailingText = activeProtocolLabel,
                                showArrow = false,
                                position = SegmentPosition.Middle,
                                onClick = { selectedTab = MimicTab.DIAGNOSTICS },
                            )
                            SegmentedSwitchRow(
                                title = stringResource(R.string.settings_fg_passive_only),
                                subtitle = stringResource(R.string.settings_fg_passive_only_desc),
                                checked = foregroundPassiveOnly,
                                position = SegmentPosition.Middle,
                                onCheckedChange = { enabled ->
                                    foregroundPassiveOnly = enabled
                                    engine.snapshotStore.setForegroundPassiveOnlyEnabled(enabled)
                                },
                            )
                            SegmentedSwitchRow(
                                title = stringResource(R.string.settings_reapply_on_boot),
                                subtitle = stringResource(R.string.settings_reapply_on_boot_desc),
                                checked = reapplyOnBoot,
                                position = SegmentPosition.Last,
                                onCheckedChange = { enabled ->
                                    reapplyOnBoot = enabled
                                    engine.snapshotStore.setReapplyOnBootEnabled(enabled)
                                    if (enabled && activeCardId != null) {
                                        engine.snapshotStore.setResumeCardId(activeCardId)
                                    }
                                },
                            )
                        }
                    }

                    item {
                        ExpressiveSectionGroup(title = stringResource(R.string.section_data)) {
                            SegmentedActionRow(
                                title = stringResource(R.string.menu_reorder),
                                position = SegmentPosition.First,
                                onClick = { showReorder = true },
                            )
                            SegmentedActionRow(
                                title = stringResource(R.string.menu_backup_restore),
                                position = SegmentPosition.Last,
                                onClick = { showBackupRestore = true },
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (editorVisible) {
        CardEditorDialog(
            initialCard = editingCard,
            repository = repository,
            onDismiss = { editorVisible = false },
            onSave = { saved ->
                val previous = editingCard
                cards = repository.upsertCard(saved)
                editorVisible = false
                val nfcParamsChanged = previous != null &&
                    (!previous.uidHex.equals(saved.uidHex, ignoreCase = true) ||
                        previous.muteTypeF != saved.muteTypeF)
                if (saved.id == activeCardId && nfcParamsChanged && !isBusy) {
                    scope.launch {
                        isBusy = true
                        val parsed = UidValidator.parse(saved.uidHex)
                        val res = if (parsed is UidValidationResult.Valid) {
                            engine.applyUid(parsed.bytes, saved.muteTypeF, saved.id)
                        } else {
                            NciOperationResult.Failure(context.getString(R.string.shortcut_invalid_uid))
                        }
                        activeCardId = engine.snapshotStore.getActiveCardId()
                        lastActiveBackend = engine.snapshotStore.getLastActiveBackend()
                        liveHardwareState = engine.readLiveHardwareState(cards)
                        isBusy = false
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            when (res) {
                                is NciOperationResult.Success -> res.message
                                is NciOperationResult.Failure -> res.reason
                            }
                        )
                    }
                }
            },
        )
    }

    deletingCard?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingCard = null },
            title = { Text(stringResource(R.string.delete_card_title)) },
            text = { Text(stringResource(R.string.delete_card_message, target.name, target.uidHex)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (activeCardId == target.id) {
                            restoreDefault()
                        }
                        cards = repository.deleteCard(target.id)
                        deletingCard = null
                    },
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCard = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showReorder) {
        ReorderCardsDialog(
            cards = cards,
            onMove = { from, to -> cards = repository.moveCard(from, to) },
            onDismiss = { showReorder = false },
        )
    }

    if (showBackupRestore) {
        BackupRestoreDialog(
            onExportCsv = { exportCsvLauncher.launch("mimictap_cards.csv") },
            onExportJson = { exportJsonLauncher.launch("mimictap_cards.json") },
            onShareCsv = {
                showBackupRestore = false
                shareBackup("mimictap_cards.csv", "text/csv", CardBackupCodec.encodeCsv(cards))
            },
            onShareJson = {
                showBackupRestore = false
                shareBackup("mimictap_cards.json", "application/json", CardBackupCodec.encodeJson(cards))
            },
            onImportFile = { mode ->
                pendingRestoreMode = mode
                importLauncher.launch(arrayOf("text/*", "application/json", "application/csv", "*/*"))
            },
            onDismiss = { showBackupRestore = false },
        )
    }

    if (showSettingsModal) {
        SettingsDialog(
            darkMode = darkModePref,
            autoRestoreSec = autoRestoreSec,
            backendMode = backendMode,
            onDarkModeChange = {
                engine.snapshotStore.setDarkModePreference(it)
                onDarkModeChange(it)
            },
            onAutoRestoreChange = {
                autoRestoreSec = it
                engine.snapshotStore.setAutoRestoreSeconds(it)
            },
            onBackendModeChange = { newMode ->
                if (backendMode != newMode) {
                    backendMode = newMode
                    engine.snapshotStore.setBackendMode(newMode)
                    val currentCard = activeCardId?.let { id -> cards.firstOrNull { it.id == id } }
                    if (currentCard != null && !isBusy) {
                        scope.launch {
                            isBusy = true
                            engine.restoreOriginalConfig()
                            val parsed = UidValidator.parse(currentCard.uidHex)
                            val res = if (parsed is UidValidationResult.Valid) {
                                engine.applyUid(parsed.bytes, currentCard.muteTypeF, currentCard.id)
                            } else {
                                NciOperationResult.Failure(context.getString(R.string.shortcut_invalid_uid))
                            }
                            activeCardId = engine.snapshotStore.getActiveCardId()
                            lastActiveBackend = engine.snapshotStore.getLastActiveBackend()
                            liveHardwareState = engine.readLiveHardwareState(cards)
                            isBusy = false
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                when (res) {
                                    is NciOperationResult.Success -> res.message
                                    is NciOperationResult.Failure -> res.reason
                                }
                            )
                        }
                    }
                }
            },
            onDismiss = { showSettingsModal = false },
        )
    }

    if (incomingBackupUri != null) {
        AlertDialog(
            onDismissRequest = onIncomingBackupHandled,
            title = { Text(stringResource(R.string.import_shared_title)) },
            text = { Text(stringResource(R.string.import_shared_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        runCatching {
                            val text = context.contentResolver.openInputStream(incomingBackupUri)
                                ?.bufferedReader()?.use { it.readText() }
                                ?: error("Unable to read shared file")
                            repository.restoreFromText(text, RestoreMode.MERGE).getOrThrow()
                        }.onSuccess { updated ->
                            cards = updated
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.import_merged, updated.size)
                                )
                            }
                        }.onFailure { err ->
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.import_failed, err.message ?: "")
                                )
                            }
                        }
                        onIncomingBackupHandled()
                    },
                ) {
                    Text(stringResource(R.string.backup_merge))
                }
            },
            dismissButton = {
                TextButton(onClick = onIncomingBackupHandled) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun StatusChip(label: String, ok: Boolean) {
    AssistChip(
        onClick = {},
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        leadingIcon = {
            Icon(
                imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(14.dp),
            )
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
