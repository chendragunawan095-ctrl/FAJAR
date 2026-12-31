package com.example.catatan.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.catatan.backup.DriveWebhookConfig
import com.example.catatan.backup.DriveWebhookPreferences

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriveWebhookSheet(
    config: DriveWebhookConfig,
    isTesting: Boolean,
    pendingCount: Int,
    onSaveConfig: (DriveWebhookConfig) -> Unit,
    onTestWebhook: (DriveWebhookConfig, (ok: Boolean, message: String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var enabled by remember(config) { mutableStateOf(config.enabled) }
    var webhookUrl by remember(config) { mutableStateOf(config.webhookUrl) }
    var folderName by remember(config) { mutableStateOf(config.folderName) }
    var sendOnStatusChange by remember(config) { mutableStateOf(config.sendOnStatusChange) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var copiedNotice by remember { mutableStateOf(false) }

    var isUrlLocked by remember {
        mutableStateOf(DriveWebhookConfig.isValidWebhookUrl(config.webhookUrl))
    }
    val urlValid = webhookUrl.isBlank() || DriveWebhookConfig.isValidWebhookUrl(webhookUrl)

    fun currentDraft(forceEnableIfValid: Boolean = false): DriveWebhookConfig {
        val trimmedUrl = webhookUrl.trim()
        val finalEnabled = if (forceEnableIfValid && DriveWebhookConfig.isValidWebhookUrl(trimmedUrl)) {
            true
        } else {
            enabled
        }
        return DriveWebhookConfig(
            enabled = finalEnabled,
            webhookUrl = trimmedUrl,
            folderName = folderName.trim().ifBlank { "CatatNotice_Laporan" },
            sendOnStatusChange = sendOnStatusChange,
            autoMarkDoneOnSend = true,
        )
    }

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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.webhook_sheet_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.webhook_sheet_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("webhook_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                    )
                }
            }

            // Enable switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        enabled = !enabled
                        onSaveConfig(currentDraft())
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.webhook_enable_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.webhook_enable_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        onSaveConfig(currentDraft())
                    },
                    modifier = Modifier.testTag("switch_webhook_enabled"),
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = webhookUrl,
                    onValueChange = {
                        if (!isUrlLocked) {
                            webhookUrl = it
                            testResult = null
                        }
                    },
                    readOnly = isUrlLocked,
                    enabled = true,
                    label = { Text(stringResource(R.string.webhook_url_label)) },
                    placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                    isError = !isUrlLocked && !urlValid,
                    trailingIcon = if (isUrlLocked) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "URL terkunci",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        null
                    },
                    supportingText = {
                        if (isUrlLocked) {
                            Text("URL tersimpan otomatis & terkunci. Klik Edit URL untuk mengubah.")
                        } else if (!urlValid) {
                            Text(stringResource(R.string.webhook_url_error))
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("webhook_url_input"),
                )

                if (isUrlLocked) {
                    OutlinedButton(
                        onClick = {
                            isUrlLocked = false
                            testResult = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.End)
                            .heightIn(min = 48.dp)
                            .testTag("edit_webhook_url_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Edit URL")
                    }
                }
            }

            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text(stringResource(R.string.webhook_folder_label)) },
                placeholder = { Text("CatatNotice_Laporan") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("webhook_folder_input"),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { sendOnStatusChange = !sendOnStatusChange }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.webhook_status_update_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.webhook_status_update_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = sendOnStatusChange,
                    onCheckedChange = { sendOnStatusChange = it },
                    modifier = Modifier.testTag("switch_webhook_on_status"),
                )
            }

            // Action buttons: Save + Test Send
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        val draft = currentDraft(forceEnableIfValid = true)
                        enabled = draft.enabled
                        onSaveConfig(draft)
                        isUrlLocked = DriveWebhookConfig.isValidWebhookUrl(draft.webhookUrl)
                        testResult = true to if (draft.isReady) {
                            "Aktif! URL tersimpan & terkunci. Setiap notice baru langsung dicatat, diproses & dikirim otomatis."
                        } else {
                            "Pengaturan webhook disimpan."
                        }
                    },
                    enabled = urlValid,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("save_webhook_button"),
                ) {
                    Text(
                        text = stringResource(R.string.webhook_save_activate_button),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }

                OutlinedButton(
                    onClick = {
                        val draft = currentDraft(forceEnableIfValid = true)
                        enabled = draft.enabled
                        onSaveConfig(draft)
                        isUrlLocked = DriveWebhookConfig.isValidWebhookUrl(draft.webhookUrl)
                        testResult = null
                        onTestWebhook(draft) { ok, message ->
                            testResult = ok to message
                        }
                    },
                    enabled = !isTesting && DriveWebhookConfig.isValidWebhookUrl(webhookUrl),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("test_webhook_button"),
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.webhook_test_button),
                            maxLines = 1,
                        )
                    }
                }
            }

            if (testResult != null) {
                val (ok, message) = testResult!!
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (ok) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (ok) Icons.Rounded.CheckCircle
                            else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (ok) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            if (pendingCount > 0 && DriveWebhookConfig.isValidWebhookUrl(webhookUrl)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "$pendingCount PDF antre — dikirim otomatis saat koneksi aktif.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Step-by-step Apps Script setup guide
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.webhook_guide_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.webhook_guide_steps),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(
                                ClipData.newPlainText(
                                    "CatatNotice Apps Script",
                                    DriveWebhookPreferences.APPS_SCRIPT_TEMPLATE,
                                ),
                            )
                            copiedNotice = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("copy_apps_script_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (copiedNotice) {
                                stringResource(R.string.webhook_script_copied)
                            } else {
                                stringResource(R.string.webhook_copy_script)
                            },
                        )
                    }
                }
            }
        }
    }
}
