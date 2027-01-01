package com.example.catatan.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.NotificationsPaused
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.catatan.data.NoticeItem
import com.example.catatan.data.NoticePriority
import com.example.catatan.data.NoticeStatus
import com.example.catatan.ui.components.EmptyNoticeState
import com.example.catatan.ui.components.ErrorNoticeState
import com.example.catatan.ui.components.KpiMiniCard
import com.example.catatan.ui.components.NoticeCard
import com.example.catatan.ui.components.NoticeThreadCard
import com.example.catatan.ui.components.priorityAccentColor
import com.example.catatan.ui.state.NoticeFilterState
import com.example.catatan.ui.state.NoticeThread
import com.example.catatan.ui.state.NoticeViewMode
import com.example.catatan.ui.state.NoticeViewModel
import com.example.catatan.ui.state.UiState

@Composable
fun HomeScreen(
    noticesState: UiState<List<NoticeItem>>,
    filters: NoticeFilterState,
    viewMode: NoticeViewMode,
    isAutoCaptureActive: Boolean,
    isWebhookActive: Boolean,
    isWebhookLocked: Boolean,
    onSearchChange: (String) -> Unit,
    onToggleStatusFilter: (NoticeStatus?) -> Unit,
    onTogglePriorityFilter: (NoticePriority?) -> Unit,
    onToggleDeletedFilter: () -> Unit,
    onViewModeChange: (NoticeViewMode) -> Unit,
    onResetFilters: () -> Unit,
    onNoticeClick: (NoticeItem) -> Unit,
    onThreadClick: (NoticeThread) -> Unit,
    onQuickToggleDone: (NoticeItem) -> Unit,
    onAddClick: () -> Unit,
    onAutoCaptureClick: () -> Unit,
    onWebhookClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_greeting),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.home_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Auto-capture toggle button
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onAutoCaptureClick)
                            .testTag("header_auto_capture_button"),
                        shape = CircleShape,
                        color = if (isAutoCaptureActive) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isAutoCaptureActive) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isAutoCaptureActive) {
                                    Icons.Rounded.NotificationsActive
                                } else {
                                    Icons.Outlined.NotificationsPaused
                                },
                                contentDescription = stringResource(R.string.capture_button_desc),
                                tint = if (isAutoCaptureActive) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }

            // Full-automation live status banner
            item(key = "full_auto_banner") {
                val allReady = isAutoCaptureActive && isWebhookActive
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (allReady) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (allReady) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("full_auto_banner"),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (allReady) Icons.Rounded.AutoMode
                                else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (allReady) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(
                                    if (allReady) R.string.auto_banner_ready_title
                                    else R.string.auto_banner_setup_title,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = stringResource(
                                if (allReady) R.string.auto_banner_ready_desc
                                else R.string.auto_banner_setup_desc,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = isAutoCaptureActive,
                                onClick = onAutoCaptureClick,
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isAutoCaptureActive) {
                                            Icons.Rounded.CheckCircle
                                        } else {
                                            Icons.Outlined.NotificationsPaused
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        stringResource(
                                            if (isAutoCaptureActive) R.string.auto_chip_capture_on
                                            else R.string.auto_chip_capture_off,
                                        ),
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.tertiary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.tertiary,
                                ),
                                modifier = Modifier.testTag("auto_banner_capture_chip"),
                            )
                            FilterChip(
                                selected = isWebhookActive,
                                onClick = {
                                    if (!isWebhookLocked) onWebhookClick()
                                },
                                enabled = !isWebhookLocked || isWebhookActive,
                                leadingIcon = {
                                    Icon(
                                        imageVector = when {
                                            isWebhookLocked -> Icons.Rounded.Lock
                                            isWebhookActive -> Icons.Rounded.CheckCircle
                                            else -> Icons.Outlined.CloudOff
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        stringResource(
                                            if (isWebhookActive) R.string.auto_chip_drive_on
                                            else R.string.auto_chip_drive_off,
                                        ),
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("auto_banner_drive_chip"),
                            )
                        }
                    }
                }
            }

            // KPI strip
            if (noticesState is UiState.Success) {
                val summary = NoticeViewModel.computeSummary(noticesState.data)
                item(key = "kpi") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KpiMiniCard(
                            label = stringResource(R.string.kpi_total),
                            count = summary.total,
                            accentColor = MaterialTheme.colorScheme.primary,
                            isSelected = filters.status == null && filters.priority == null && !filters.onlyDeleted,
                            onClick = onResetFilters,
                            modifier = Modifier.weight(1f),
                            testTag = "kpi_total_card",
                        )
                        KpiMiniCard(
                            label = stringResource(R.string.kpi_active),
                            count = summary.activeCount,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            isSelected = filters.status == NoticeStatus.DIPROSES ||
                                filters.status == NoticeStatus.BARU,
                            onClick = { onToggleStatusFilter(NoticeStatus.BARU) },
                            modifier = Modifier.weight(1f),
                            testTag = "kpi_active_card",
                        )
                        KpiMiniCard(
                            label = stringResource(R.string.kpi_done),
                            count = summary.doneCount,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                            isSelected = filters.status == NoticeStatus.SELESAI,
                            onClick = { onToggleStatusFilter(NoticeStatus.SELESAI) },
                            modifier = Modifier.weight(1f),
                            testTag = "kpi_done_card",
                        )
                    }
                }
            }

            // Search bar
            item(key = "search") {
                OutlinedTextField(
                    value = filters.query,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.search_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.search_icon_desc),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingIcon = {
                        if (filters.query.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.testTag("search_clear_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.search_clear_desc),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_notices_input"),
                )
            }

            // View mode switcher: Daftar vs Percakapan (Thread View)
            item(key = "view_mode") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = viewMode == NoticeViewMode.TIMELINE,
                        onClick = { onViewModeChange(NoticeViewMode.TIMELINE) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ViewAgenda,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(stringResource(R.string.view_mode_timeline)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("view_mode_timeline"),
                    )
                    FilterChip(
                        selected = viewMode == NoticeViewMode.THREAD,
                        onClick = { onViewModeChange(NoticeViewMode.THREAD) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Forum,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(stringResource(R.string.view_mode_threads)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("view_mode_threads"),
                    )
                }
            }

            // Filters
            item(key = "filters") {
                val deletedTotal = (noticesState as? UiState.Success)?.data?.count { it.possiblyDeleted } ?: 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = filters.onlyDeleted,
                        onClick = onToggleDeletedFilter,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = if (filters.onlyDeleted || deletedTotal > 0) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text(
                                if (deletedTotal > 0) {
                                    stringResource(R.string.filter_possibly_deleted_count, deletedTotal)
                                } else {
                                    stringResource(R.string.filter_possibly_deleted)
                                },
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.error,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier.testTag("filter_possibly_deleted"),
                    )

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp, vertical = 12.dp)
                            .size(width = 1.dp, height = 24.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )

                    FilterChip(
                        selected = filters.status == null && !filters.onlyDeleted,
                        onClick = { onToggleStatusFilter(null) },
                        label = { Text(stringResource(R.string.filter_all)) },
                        modifier = Modifier.testTag("filter_status_all"),
                    )
                    NoticeStatus.entries.forEach { status ->
                        FilterChip(
                            selected = filters.status == status,
                            onClick = { onToggleStatusFilter(status) },
                            label = { Text(stringResource(status.labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("filter_status_${status.name.lowercase()}"),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp, vertical = 12.dp)
                            .size(width = 1.dp, height = 24.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )

                    NoticePriority.entries.forEach { prio ->
                        val accent = priorityAccentColor(prio)
                        FilterChip(
                            selected = filters.priority == prio,
                            onClick = { onTogglePriorityFilter(prio) },
                            label = { Text(stringResource(prio.labelRes)) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.14f),
                                selectedLabelColor = accent,
                            ),
                            modifier = Modifier.testTag("filter_priority_${prio.name.lowercase()}"),
                        )
                    }
                }
            }

            // Body
            when (noticesState) {
                is UiState.Loading -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                is UiState.Error -> {
                    item(key = "error") {
                        ErrorNoticeState(message = noticesState.message, onRetry = {})
                    }
                }

                is UiState.Success -> {
                    val allNotices = noticesState.data
                    val filtered = NoticeViewModel.filterNotices(allNotices, filters)

                    if (allNotices.isEmpty()) {
                        item(key = "empty_all") {
                            EmptyNoticeState(
                                title = stringResource(R.string.empty_title),
                                subtitle = stringResource(R.string.empty_subtitle),
                                actionLabel = stringResource(R.string.fab_add_notice),
                                onAction = onAddClick,
                            )
                        }
                    } else if (filtered.isEmpty()) {
                        item(key = "empty_filtered") {
                            EmptyNoticeState(
                                title = stringResource(R.string.empty_filtered_title),
                                subtitle = stringResource(R.string.empty_filtered_subtitle),
                                actionLabel = stringResource(R.string.action_reset_filter),
                                onAction = onResetFilters,
                            )
                        }
                    } else if (viewMode == NoticeViewMode.THREAD) {
                        val threads = NoticeViewModel.groupIntoThreads(filtered)
                        items(
                            items = threads,
                            key = { "thread_${it.threadKey}" },
                        ) { thread ->
                            NoticeThreadCard(
                                thread = thread,
                                onClick = { onThreadClick(thread) },
                            )
                        }
                    } else {
                        items(
                            items = filtered,
                            key = { it.id },
                        ) { notice ->
                            NoticeCard(
                                notice = notice,
                                onClick = { onNoticeClick(notice) },
                                onQuickToggleDone = { onQuickToggleDone(notice) },
                            )
                        }
                    }
                }
            }
        }
    }
}
