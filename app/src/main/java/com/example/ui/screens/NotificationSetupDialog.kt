package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.ui.theme.CalmSage
import com.example.ui.theme.DawnAmber
import com.example.ui.theme.ElevatedDusk
import com.example.ui.theme.HairlineDusk
import com.example.ui.theme.InkMidnight
import com.example.ui.theme.SerenityBlue

object NotificationOnboardingPrefs {
    private const val PREFS_NAME = "fajar_onboarding"
    private const val KEY_PROMPT_SHOWN = "notification_prompt_shown"

    fun hasShownPrompt(context: Context): Boolean =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PROMPT_SHOWN, false)

    fun markPromptShown(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PROMPT_SHOWN, true)
            .apply()
    }

    fun hasPostNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openNotificationListenerSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Tidak dapat membuka pengaturan Akses Notifikasi.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}

@Composable
fun NotificationSetupDialog(
    postNotificationsGranted: Boolean,
    notificationListenerGranted: Boolean,
    onActivateAll: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ElevatedDusk,
            border = BorderStroke(1.dp, HairlineDusk),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("notification_onboarding_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = DawnAmber,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Izin Notifikasi",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = "Aktifkan izin notifikasi sekali di awal agar alarm ALARM-IN dan fitur Membaca Notice langsung berfungsi penuh.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                PermissionStatusRow(
                    icon = Icons.Rounded.Alarm,
                    iconTint = DawnAmber,
                    title = "Notifikasi ALARM-IN",
                    subtitle = "Menampilkan pengingat & peringatan alarm",
                    granted = postNotificationsGranted
                )

                PermissionStatusRow(
                    icon = Icons.Outlined.StickyNote2,
                    iconTint = SerenityBlue,
                    title = "Membaca Notice",
                    subtitle = "Membaca notifikasi dari aplikasi lain & mencadangkan otomatis ke Google Drive",
                    granted = notificationListenerGranted
                )

                Text(
                    text = "Android meminta izin notifikasi dan akses baca notifikasi dalam 2 langkah berurutan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(2.dp))

                val allGranted = postNotificationsGranted && notificationListenerGranted
                Button(
                    onClick = {
                        if (allGranted) onDismiss() else onActivateAll()
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DawnAmber,
                        contentColor = InkMidnight
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("activate_all_notifications_button")
                ) {
                    Text(
                        text = when {
                            allGranted -> "Selesai"
                            !postNotificationsGranted -> "Aktifkan Izin Notifikasi"
                            else -> "Buka Akses Notifikasi"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("skip_notifications_button")
                ) {
                    Text(
                        text = if (allGranted) "Tutup" else "Nanti Saja",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    title: String,
    subtitle: String,
    granted: Boolean
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
        border = BorderStroke(
            1.dp,
            if (granted) CalmSage.copy(alpha = 0.5f) else HairlineDusk
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = if (granted) "$title aktif" else title,
                tint = if (granted) CalmSage else iconTint,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (granted) "Sudah aktif" else subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (granted) CalmSage else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
        }
    }
}
