package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.DuskGlassCard
import com.example.ui.theme.CalmSage
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.InkMidnight
import com.example.ui.theme.SerenityBlue

@Composable
fun SettingsBackupCard(
    webhookUrl: String,
    isBusy: Boolean,
    statusMessage: String?,
    onWebhookUrlChange: (String) -> Unit,
    onExportToFileOrDrive: () -> Unit,
    onRestoreFromFileOrDrive: () -> Unit,
    onUploadManualWebhook: () -> Unit
) {
    DuskGlassCard(borderColor = SerenityBlue.copy(alpha = 0.35f)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudUpload,
                    contentDescription = null,
                    tint = SerenityBlue,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Backup & Pulihkan (Google Drive)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = "Simpan seluruh alarm, riwayat tidur, musik favorit, dan pengaturan ke file JSON. Pilih Google Drive saat pemilih file Android terbuka.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onExportToFileOrDrive,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DawnAmber,
                        contentColor = InkMidnight
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("backup_export_drive_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Backup", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onRestoreFromFileOrDrive,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("backup_restore_drive_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pulihkan")
                }
            }

            OutlinedTextField(
                value = webhookUrl,
                onValueChange = { if (it.length <= 400) onWebhookUrlChange(it) },
                label = { Text("URL Webhook Drive Backup (Opsional)") },
                placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("backup_webhook_input")
            )

            OutlinedButton(
                onClick = onUploadManualWebhook,
                enabled = !isBusy && webhookUrl.trim().startsWith("https://"),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("backup_upload_webhook_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = SerenityBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Memproses backup...")
                } else {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kirim Backup ke Webhook Sekarang")
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = CalmSage
                )
            }
        }
    }
}
