package com.example.catatan.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.catatan.data.NoticeCategory
import com.example.catatan.data.NoticeDraft
import com.example.catatan.data.NoticeItem
import com.example.catatan.data.NoticeLimits
import com.example.catatan.data.NoticePriority
import com.example.catatan.data.NoticeStatus
import com.example.catatan.ui.components.categoryIcon
import com.example.catatan.ui.components.priorityAccentColor
import com.example.catatan.ui.util.formatEpochDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoticeEditorSheet(
    editingNotice: NoticeItem?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (editingId: String?, draft: NoticeDraft) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var title by remember(editingNotice?.id) { mutableStateOf(editingNotice?.title ?: "") }
    var description by remember(editingNotice?.id) {
        mutableStateOf(editingNotice?.description ?: "")
    }
    var source by remember(editingNotice?.id) { mutableStateOf(editingNotice?.source ?: "") }
    var followUpNote by remember(editingNotice?.id) {
        mutableStateOf(editingNotice?.followUpNote ?: "")
    }
    var category by remember(editingNotice?.id) {
        mutableStateOf(editingNotice?.categoryEnum ?: NoticeCategory.OPERASIONAL)
    }
    var priority by remember(editingNotice?.id) {
        mutableStateOf(editingNotice?.priorityEnum ?: NoticePriority.SEDANG)
    }
    var status by remember(editingNotice?.id) {
        mutableStateOf(editingNotice?.statusEnum ?: NoticeStatus.BARU)
    }
    var dueDateMillis by remember(editingNotice?.id) {
        mutableStateOf(editingNotice?.dueDateMillis)
    }

    var titleError by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (editingNotice == null) {
                        stringResource(R.string.editor_title_new)
                    } else {
                        stringResource(R.string.editor_title_edit)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("editor_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                    )
                }
            }

            // Title input
            OutlinedTextField(
                value = title,
                onValueChange = {
                    if (it.length <= NoticeLimits.MAX_TITLE) {
                        title = it
                        titleError = false
                    }
                },
                label = { Text(stringResource(R.string.field_title_label)) },
                placeholder = { Text(stringResource(R.string.field_title_placeholder)) },
                isError = titleError,
                supportingText = {
                    if (titleError) {
                        Text(stringResource(R.string.field_title_error))
                    } else {
                        Text("${title.length}/${NoticeLimits.MAX_TITLE}")
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notice_title_input"),
            )

            // Description input
            OutlinedTextField(
                value = description,
                onValueChange = {
                    if (it.length <= NoticeLimits.MAX_DESCRIPTION) {
                        description = it
                    }
                },
                label = { Text(stringResource(R.string.field_desc_label)) },
                placeholder = { Text(stringResource(R.string.field_desc_placeholder)) },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notice_desc_input"),
            )

            // Category chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.field_category_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NoticeCategory.entries.forEach { option ->
                        FilterChip(
                            selected = category == option,
                            onClick = { category = option },
                            leadingIcon = {
                                Icon(
                                    imageVector = categoryIcon(option),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(stringResource(option.labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                                selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("editor_cat_${option.name.lowercase()}"),
                        )
                    }
                }
            }

            // Priority chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.field_priority_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoticePriority.entries.forEach { option ->
                        val accent = priorityAccentColor(option)
                        FilterChip(
                            selected = priority == option,
                            onClick = { priority = option },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accent),
                                )
                            },
                            label = { Text(stringResource(option.labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.16f),
                                selectedLabelColor = accent,
                            ),
                            modifier = Modifier.testTag("editor_prio_${option.name.lowercase()}"),
                        )
                    }
                }
            }

            // Status chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.field_status_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoticeStatus.entries.forEach { option ->
                        FilterChip(
                            selected = status == option,
                            onClick = { status = option },
                            label = { Text(stringResource(option.labelRes)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("editor_status_${option.name.lowercase()}"),
                        )
                    }
                }
            }

            // Source / location
            OutlinedTextField(
                value = source,
                onValueChange = {
                    if (it.length <= NoticeLimits.MAX_SOURCE) {
                        source = it
                    }
                },
                label = { Text(stringResource(R.string.field_source_label)) },
                placeholder = { Text(stringResource(R.string.field_source_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notice_source_input"),
            )

            // Follow-up note
            OutlinedTextField(
                value = followUpNote,
                onValueChange = {
                    if (it.length <= NoticeLimits.MAX_FOLLOW_UP) {
                        followUpNote = it
                    }
                },
                label = { Text(stringResource(R.string.field_followup_label)) },
                placeholder = { Text(stringResource(R.string.field_followup_placeholder)) },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notice_followup_input"),
            )

            // Optional due date
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.field_due_date_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = dueDateMillis?.let { formatEpochDate(it) }
                            ?: stringResource(R.string.field_due_date_none),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (dueDateMillis != null) {
                        IconButton(
                            onClick = { dueDateMillis = null },
                            modifier = Modifier.testTag("clear_due_date_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.field_due_date_clear),
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("pick_due_date_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.field_due_date_pick))
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Save button
            Button(
                onClick = {
                    val trimmedTitle = title.trim()
                    if (trimmedTitle.isEmpty()) {
                        titleError = true
                        return@Button
                    }
                    onSave(
                        editingNotice?.id,
                        NoticeDraft(
                            title = trimmedTitle,
                            description = description,
                            category = category,
                            priority = priority,
                            status = status,
                            source = source,
                            followUpNote = followUpNote,
                            dueDateMillis = dueDateMillis,
                        ),
                    )
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_notice_button"),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        text = if (editingNotice == null) {
                            stringResource(R.string.action_save)
                        } else {
                            stringResource(R.string.action_update)
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = dueDateMillis ?: System.currentTimeMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dueDateMillis = datePickerState.selectedDateMillis
                        showDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.field_due_date_pick))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
