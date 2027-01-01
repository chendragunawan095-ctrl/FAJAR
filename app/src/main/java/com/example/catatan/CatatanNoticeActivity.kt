package com.example.catatan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.catatan.backup.DriveWebhookPreferences
import com.example.catatan.backup.PdfReportGenerator
import com.example.catatan.capture.AutoCapturePreferences
import com.example.catatan.data.NoticeItem
import com.example.catatan.data.NoticeRepository
import com.example.catatan.data.NoticeStatus
import com.example.catatan.ui.screens.ArchiveScreen
import com.example.catatan.ui.screens.AutoCaptureSheet
import com.example.catatan.ui.screens.DriveWebhookSheet
import com.example.catatan.ui.screens.HomeScreen
import com.example.catatan.ui.screens.NoticeDetailSheet
import com.example.catatan.ui.screens.NoticeEditorSheet
import com.example.catatan.ui.screens.NoticeThreadSheet
import com.example.catatan.ui.screens.SummaryScreen
import com.example.catatan.ui.state.NoticeEvent
import com.example.catatan.ui.state.NoticeViewModel
import com.example.catatan.ui.state.UiState
import com.example.catatan.ui.theme.CatatNoticeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AppTab(
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    AKTIVITAS(
        labelRes = R.string.nav_aktivitas,
        selectedIcon = Icons.Rounded.NotificationsActive,
        unselectedIcon = Icons.Outlined.NotificationsNone,
        testTag = "nav_tab_aktivitas",
    ),
    RINGKASAN(
        labelRes = R.string.nav_ringkasan,
        selectedIcon = Icons.Rounded.BarChart,
        unselectedIcon = Icons.Outlined.BarChart,
        testTag = "nav_tab_ringkasan",
    ),
    ARSIP(
        labelRes = R.string.nav_arsip,
        selectedIcon = Icons.Rounded.Inventory2,
        unselectedIcon = Icons.Outlined.Inventory2,
        testTag = "nav_tab_arsip",
    ),
}

class CatatanNoticeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CatatNoticeTheme {
                CatatNoticeShell()
            }
        }
    }
}

@Composable
private fun CatatNoticeShell() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val viewModel: NoticeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                NoticeViewModel(NoticeRepository(app.applicationContext))
            }
        },
    )

    val noticesState by viewModel.noticesState.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val selectedThreadKey by viewModel.selectedThreadKey.collectAsStateWithLifecycle()
    val selectedNoticeId by viewModel.selectedNoticeId.collectAsStateWithLifecycle()
    val activitiesState by viewModel.selectedNoticeActivities.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val isTestingWebhook by viewModel.isTestingWebhook.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(AppTab.AKTIVITAS) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var showAutoCaptureSheet by remember { mutableStateOf(false) }
    var showWebhookSheet by remember { mutableStateOf(false) }
    var editingNotice by remember { mutableStateOf<NoticeItem?>(null) }

    var captureConfig by remember { mutableStateOf(AutoCapturePreferences.load(context)) }
    var webhookConfig by remember { mutableStateOf(DriveWebhookPreferences.load(context)) }
    var isAccessGranted by remember {
        mutableStateOf(AutoCapturePreferences.isNotificationAccessGranted(context))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                captureConfig = AutoCapturePreferences.load(context)
                webhookConfig = DriveWebhookPreferences.load(context)
                isAccessGranted = AutoCapturePreferences.isNotificationAccessGranted(context)
                if (webhookConfig.isReady) {
                    viewModel.drainPendingUploadsSilently()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isAutoCaptureActive = captureConfig.enabled && isAccessGranted
    val isWebhookLocked = remember { DriveWebhookPreferences.isLockedByDefault() }
    val isWebhookActive = webhookConfig.isReady

    val snackbarHostState = remember { SnackbarHostState() }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val bytes = viewModel.buildSummaryPdfBytes()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(bytes)
                        }
                    }
                    val kb = String.format(java.util.Locale.US, "%.1f", bytes.size / 1024.0)
                    snackbarHostState.showSnackbar("Laporan PDF tersimpan ($kb KB)")
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar(
                        "Gagal menyimpan PDF: ${e.localizedMessage ?: "Coba lagi"}",
                    )
                }
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is NoticeEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    BackHandler(
        enabled = selectedTab != AppTab.AKTIVITAS &&
            !showEditorSheet &&
            !showAutoCaptureSheet &&
            !showWebhookSheet &&
            selectedNoticeId == null &&
            selectedThreadKey == null,
    ) {
        selectedTab = AppTab.AKTIVITAS
    }

    val selectedNotice = remember(noticesState, selectedNoticeId) {
        val list = (noticesState as? UiState.Success)?.data ?: emptyList()
        selectedNoticeId?.let { id -> list.firstOrNull { it.id == id } }
    }

    val selectedThread = remember(noticesState, selectedThreadKey) {
        val key = selectedThreadKey ?: return@remember null
        val list = (noticesState as? UiState.Success)?.data ?: emptyList()
        NoticeViewModel.groupIntoThreads(list).firstOrNull { it.threadKey == key }
    }

    val pendingCount = remember(noticesState) {
        val list = (noticesState as? UiState.Success)?.data ?: emptyList()
        NoticeViewModel.computeSummary(list).pendingOrFailedCount
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            floatingActionButton = {
                if (selectedTab == AppTab.AKTIVITAS) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            editingNotice = null
                            showEditorSheet = true
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.fab_add_notice_desc),
                            )
                        },
                        text = { Text(stringResource(R.string.fab_add_notice)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("fab_add_notice"),
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon
                                        else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            FloatingActionButton(
                                onClick = {
                                    editingNotice = null
                                    showEditorSheet = true
                                },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.padding(top = 8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = stringResource(R.string.fab_add_notice_desc),
                                )
                            }
                        },
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon
                                        else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (selectedTab) {
                        AppTab.AKTIVITAS -> HomeScreen(
                            noticesState = noticesState,
                            filters = filters,
                            viewMode = viewMode,
                            isAutoCaptureActive = isAutoCaptureActive,
                            isWebhookActive = isWebhookActive,
                            isWebhookLocked = isWebhookLocked,
                            onSearchChange = viewModel::updateSearchQuery,
                            onToggleStatusFilter = viewModel::toggleStatusFilter,
                            onTogglePriorityFilter = viewModel::togglePriorityFilter,
                            onToggleDeletedFilter = viewModel::toggleDeletedFilter,
                            onViewModeChange = viewModel::setViewMode,
                            onResetFilters = viewModel::resetFilters,
                            onNoticeClick = { viewModel.selectNotice(it.id) },
                            onThreadClick = { thread -> viewModel.selectThread(thread.threadKey) },
                            onQuickToggleDone = { notice ->
                                val next = if (notice.statusEnum == NoticeStatus.SELESAI) {
                                    NoticeStatus.DIPROSES
                                } else {
                                    NoticeStatus.SELESAI
                                }
                                viewModel.changeStatus(notice.id, next)
                            },
                            onAddClick = {
                                editingNotice = null
                                showEditorSheet = true
                            },
                            onAutoCaptureClick = { showAutoCaptureSheet = true },
                            onWebhookClick = {
                                if (!isWebhookLocked) showWebhookSheet = true
                            },
                        )

                        AppTab.RINGKASAN -> SummaryScreen(
                            noticesState = noticesState,
                            onNoticeClick = { viewModel.selectNotice(it.id) },
                            onAddClick = {
                                editingNotice = null
                                showEditorSheet = true
                            },
                            onSharePdfClick = { viewModel.shareSummaryPdf(context) },
                            onSavePdfClick = {
                                savePdfLauncher.launch(PdfReportGenerator.buildSummaryFileName())
                            },
                        )

                        AppTab.ARSIP -> ArchiveScreen(
                            noticesState = noticesState,
                            webhookConfig = webhookConfig,
                            isWebhookLocked = isWebhookLocked,
                            isAutoCaptureActive = isAutoCaptureActive,
                            isNotificationAccessGranted = isAccessGranted,
                            onNoticeClick = { viewModel.selectNotice(it.id) },
                            onReopenNotice = { notice ->
                                viewModel.changeStatus(notice.id, NoticeStatus.DIPROSES)
                            },
                            onOpenAutoCapture = { showAutoCaptureSheet = true },
                            onOpenWebhook = {
                                if (!isWebhookLocked) showWebhookSheet = true
                            },
                            onSavePdfClick = {
                                savePdfLauncher.launch(PdfReportGenerator.buildSummaryFileName())
                            },
                            onSharePdfClick = { viewModel.shareSummaryPdf(context) },
                        )
                    }
                }
            }
        }

        if (selectedThread != null && selectedNotice == null) {
            NoticeThreadSheet(
                thread = selectedThread,
                onDismiss = { viewModel.selectThread(null) },
                onMessageClick = { msg -> viewModel.selectNotice(msg.id) },
            )
        }

        if (selectedNotice != null) {
            NoticeDetailSheet(
                notice = selectedNotice,
                activitiesState = activitiesState,
                isSubmitting = isSubmitting,
                onDismiss = { viewModel.selectNotice(null) },
                onEditClick = {
                    editingNotice = selectedNotice
                    viewModel.selectNotice(null)
                    showEditorSheet = true
                },
                onDeleteConfirm = {
                    viewModel.deleteNotice(selectedNotice.id) {}
                },
                onStatusChange = { newStatus ->
                    viewModel.changeStatus(selectedNotice.id, newStatus)
                },
                onSubmitNote = { note, onCleared ->
                    viewModel.submitFollowUpNote(
                        noticeId = selectedNotice.id,
                        note = note,
                        onSuccess = onCleared,
                    )
                },
                onSharePdf = {
                    viewModel.shareSingleNoticePdf(context, selectedNotice)
                },
                onOpenThread = {
                    val key = NoticeViewModel.threadKeyFor(selectedNotice)
                    viewModel.selectNotice(null)
                    viewModel.selectThread(key)
                },
            )
        }

        if (showEditorSheet) {
            NoticeEditorSheet(
                editingNotice = editingNotice,
                isSubmitting = isSubmitting,
                onDismiss = {
                    showEditorSheet = false
                    editingNotice = null
                },
                onSave = { id, draft ->
                    viewModel.saveNotice(
                        editingId = id,
                        draft = draft,
                        onSuccess = {
                            showEditorSheet = false
                            editingNotice = null
                        },
                    )
                },
            )
        }

        if (showAutoCaptureSheet) {
            AutoCaptureSheet(
                config = captureConfig,
                isAccessGranted = isAccessGranted,
                onAccessRefresh = {
                    isAccessGranted = AutoCapturePreferences.isNotificationAccessGranted(context)
                },
                onConfigChange = { updated ->
                    captureConfig = updated
                    AutoCapturePreferences.save(context, updated)
                },
                onDismiss = { showAutoCaptureSheet = false },
            )
        }

        if (showWebhookSheet && !isWebhookLocked) {
            DriveWebhookSheet(
                config = webhookConfig,
                isTesting = isTestingWebhook,
                pendingCount = pendingCount,
                onSaveConfig = { updated ->
                    webhookConfig = updated
                    DriveWebhookPreferences.save(context, updated)
                    if (updated.isReady) {
                        viewModel.drainPendingUploadsSilently()
                    }
                },
                onTestWebhook = { draft, onResult ->
                    viewModel.testWebhookConnection(draft, onResult)
                },
                onDismiss = { showWebhookSheet = false },
            )
        }
    }
}
