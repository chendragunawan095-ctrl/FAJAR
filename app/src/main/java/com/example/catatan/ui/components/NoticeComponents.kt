package com.example.catatan.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.catatan.data.NoticeCategory
import com.example.catatan.data.NoticeItem
import com.example.catatan.data.NoticePriority
import com.example.catatan.data.NoticeStatus
import com.example.catatan.data.NoticeSyncStatus
import com.example.catatan.ui.theme.DarkPriorityHigh
import com.example.catatan.ui.theme.DarkPriorityHighContainer
import com.example.catatan.ui.theme.DarkPriorityLow
import com.example.catatan.ui.theme.DarkPriorityLowContainer
import com.example.catatan.ui.theme.DarkPriorityMedium
import com.example.catatan.ui.theme.DarkPriorityMediumContainer
import com.example.catatan.ui.theme.PriorityHigh
import com.example.catatan.ui.theme.PriorityHighContainer
import com.example.catatan.ui.theme.PriorityLow
import com.example.catatan.ui.theme.PriorityLowContainer
import com.example.catatan.ui.theme.PriorityMedium
import com.example.catatan.ui.theme.PriorityMediumContainer
import com.example.catatan.ui.state.NoticeThread
import com.example.catatan.ui.util.formatEpochDate
import com.example.catatan.ui.util.formatTimestampShort
import com.example.catatan.ui.util.isOverdue

@Composable
fun priorityAccentColor(priority: NoticePriority): Color {
    val dark = isSystemInDarkTheme()
    return when (priority) {
        NoticePriority.TINGGI -> if (dark) DarkPriorityHigh else PriorityHigh
        NoticePriority.SEDANG -> if (dark) DarkPriorityMedium else PriorityMedium
        NoticePriority.RENDAH -> if (dark) DarkPriorityLow else PriorityLow
    }
}

@Composable
fun priorityContainerColor(priority: NoticePriority): Color {
    val dark = isSystemInDarkTheme()
    return when (priority) {
        NoticePriority.TINGGI -> if (dark) DarkPriorityHighContainer else PriorityHighContainer
        NoticePriority.SEDANG -> if (dark) DarkPriorityMediumContainer else PriorityMediumContainer
        NoticePriority.RENDAH -> if (dark) DarkPriorityLowContainer else PriorityLowContainer
    }
}

fun categoryIcon(category: NoticeCategory): ImageVector = when (category) {
    NoticeCategory.OPERASIONAL -> Icons.Outlined.Build
    NoticeCategory.KEAMANAN -> Icons.Outlined.Shield
    NoticeCategory.KUALITAS -> Icons.Outlined.Verified
    NoticeCategory.KOORDINASI -> Icons.Outlined.Groups
    NoticeCategory.UMUM -> Icons.Outlined.Info
}

@Composable
fun statusColor(status: NoticeStatus): Color = when (status) {
    NoticeStatus.BARU -> MaterialTheme.colorScheme.secondary
    NoticeStatus.DIPROSES -> MaterialTheme.colorScheme.primary
    NoticeStatus.SELESAI -> MaterialTheme.colorScheme.tertiary
}

@Composable
fun statusContainerColor(status: NoticeStatus): Color = when (status) {
    NoticeStatus.BARU -> MaterialTheme.colorScheme.secondaryContainer
    NoticeStatus.DIPROSES -> MaterialTheme.colorScheme.primaryContainer
    NoticeStatus.SELESAI -> MaterialTheme.colorScheme.tertiaryContainer
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoticeCard(
    notice: NoticeItem,
    onClick: () -> Unit,
    onQuickToggleDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val priority = notice.priorityEnum
    val status = notice.statusEnum
    val category = notice.categoryEnum
    val syncStatus = notice.syncStatusEnum
    val isDone = status == NoticeStatus.SELESAI
    val isPossiblyDeleted = notice.possiblyDeleted
    val accent = when {
        isPossiblyDeleted && !isDone -> MaterialTheme.colorScheme.error
        isDone -> MaterialTheme.colorScheme.tertiary
        else -> priorityAccentColor(priority)
    }
    val animatedContainer by animateColorAsState(
        targetValue = when {
            isPossiblyDeleted && !isDone -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
            isDone -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> MaterialTheme.colorScheme.surface
        },
        animationSpec = spring(),
        label = "notice_card_bg",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("notice_card_${notice.id}"),
        shape = RoundedCornerShape(18.dp),
        color = animatedContainer,
        border = BorderStroke(
            1.dp,
            when {
                isPossiblyDeleted && !isDone -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                isDone -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                else -> MaterialTheme.colorScheme.outlineVariant
            },
        ),
        tonalElevation = if (isDone) 0.dp else 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
        ) {
            // Left vertical accent stripe
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(accent),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
            ) {
                // Top metadata row: wraps cleanly so deleted badge never overflows
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    CategoryPill(category = category)
                    StatusPill(status = status)
                    if (isPossiblyDeleted) {
                        DeletedMessageBadge(label = stringResource(R.string.badge_possibly_deleted))
                    }
                    if (syncStatus != NoticeSyncStatus.LOCAL) {
                        SyncStatusPill(syncStatus = syncStatus)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = notice.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isDone) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                if (notice.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = notice.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Bottom row: priority, source, time
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    PriorityDot(priority = priority)

                    if (notice.source.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = notice.source,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    val dueMillis = notice.dueDateMillis
                    if (dueMillis != null && dueMillis > 0L && !isDone) {
                        val overdue = isOverdue(dueMillis)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = if (overdue) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = formatEpochDate(dueMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (overdue) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Text(
                        text = formatTimestampShort(notice.updatedAtMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Quick toggle done button with strict 48.dp touch target
            Box(
                modifier = Modifier.padding(top = 6.dp, end = 4.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                IconButton(
                    onClick = onQuickToggleDone,
                    modifier = Modifier.testTag("toggle_done_${notice.id}"),
                ) {
                    Icon(
                        imageVector = if (isDone) Icons.Rounded.CheckCircle
                        else Icons.Outlined.CheckCircle,
                        contentDescription = if (isDone) {
                            stringResource(R.string.action_reopen)
                        } else {
                            stringResource(R.string.action_mark_done)
                        },
                        tint = if (isDone) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SyncStatusPill(
    syncStatus: NoticeSyncStatus,
    modifier: Modifier = Modifier,
) {
    val (bg, fg, icon, label) = when (syncStatus) {
        NoticeSyncStatus.SENT -> SyncPillVisual(
            bg = MaterialTheme.colorScheme.tertiaryContainer,
            fg = MaterialTheme.colorScheme.tertiary,
            icon = Icons.Rounded.CloudDone,
            label = "Terkirim",
        )
        NoticeSyncStatus.PENDING -> SyncPillVisual(
            bg = MaterialTheme.colorScheme.primaryContainer,
            fg = MaterialTheme.colorScheme.primary,
            icon = Icons.Rounded.CloudUpload,
            label = "Mengirim",
        )
        NoticeSyncStatus.FAILED -> SyncPillVisual(
            bg = MaterialTheme.colorScheme.errorContainer,
            fg = MaterialTheme.colorScheme.error,
            icon = Icons.Rounded.CloudOff,
            label = "Antre",
        )
        NoticeSyncStatus.LOCAL -> SyncPillVisual(
            bg = MaterialTheme.colorScheme.surfaceContainer,
            fg = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = Icons.Rounded.CloudOff,
            label = "Lokal",
        )
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = syncStatus.labelId,
                tint = fg,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
            )
        }
    }
}

private data class SyncPillVisual(
    val bg: Color,
    val fg: Color,
    val icon: ImageVector,
    val label: String,
)

@Composable
fun CategoryPill(
    category: NoticeCategory,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = stringResource(category.labelRes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun StatusPill(
    status: NoticeStatus,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = statusContainerColor(status),
        modifier = modifier,
    ) {
        Text(
            text = stringResource(status.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = statusColor(status),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun PriorityDot(
    priority: NoticePriority,
    modifier: Modifier = Modifier,
) {
    val color = priorityAccentColor(priority)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = stringResource(priority.labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = color,
        )
    }
}

@Composable
fun KpiMiniCard(
    label: String,
    count: Int,
    accentColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "",
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.14f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineMedium,
                color = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun EmptyNoticeState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_empty_notices)
    } else {
        null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            model = R.drawable.img_empty_notices,
            contentDescription = stringResource(R.string.empty_illustration_desc),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .widthIn(max = 220.dp)
                .fillMaxWidth(0.75f)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(20.dp)),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.testTag("empty_state_action_button"),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
fun ErrorNoticeState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(44.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.error_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        TextButton(
            onClick = onRetry,
            modifier = Modifier.testTag("retry_load_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_retry))
        }
    }
}

@Composable
fun DeletedMessageBadge(
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoticeThreadCard(
    thread: NoticeThread,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasDeleted = thread.deletedCount > 0
    val latest = thread.latestNotice
    val initials = senderInitials(thread.senderName)
    val previewText = latest.originalDescription
        .ifBlank { latest.description }
        .ifBlank { latest.title }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("thread_card_${thread.threadKey}"),
        shape = RoundedCornerShape(18.dp),
        color = if (hasDeleted) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (hasDeleted) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Avatar circle
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (hasDeleted) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (thread.isCallThread) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneInTalk,
                        contentDescription = null,
                        tint = if (hasDeleted) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (hasDeleted) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = thread.senderName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatTimestampShort(maxOf(latest.updatedAtMillis, latest.createdAtMillis)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Text(
                            text = thread.appLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = stringResource(R.string.thread_message_count, thread.messages.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    if (hasDeleted) {
                        DeletedMessageBadge(
                            label = stringResource(R.string.thread_deleted_count, thread.deletedCount),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (latest.possiblyDeleted) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

fun senderInitials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words.first().take(2).uppercase()
        else -> "${words[0].first()}${words[1].first()}".uppercase()
    }
}
