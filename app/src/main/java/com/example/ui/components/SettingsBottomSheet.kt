package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.service.MediaControlUiState
import com.example.ui.theme.SmcAccentTeal
import com.example.ui.theme.SmcAccentTealContainer
import com.example.ui.theme.SmcAccentTealDark
import com.example.ui.theme.SmcBackground
import com.example.ui.theme.SmcCardBorder
import com.example.ui.theme.SmcCardSurface
import com.example.ui.theme.SmcControlSurface
import com.example.ui.theme.SmcStatusGreen
import com.example.ui.theme.SmcTextPrimary
import com.example.ui.theme.SmcTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    state: MediaControlUiState,
    onDismiss: () -> Unit,
    onAutoStartChange: (Boolean) -> Unit,
    onRequestPermissions: () -> Unit,
    onReloadPlayer: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SmcCardSurface,
        contentColor = SmcTextPrimary,
        scrimColor = SmcBackground.copy(alpha = 0.72f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = SmcTextPrimary,
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("settings_close_button"),
                ) {
                    Text(
                        text = stringResource(R.string.settings_close),
                        color = SmcAccentTeal,
                    )
                }
            }

            // Autostart on Boot card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SmcBackground.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, SmcCardBorder),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(SmcAccentTealContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RocketLaunch,
                            contentDescription = null,
                            tint = SmcAccentTeal,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_autostart_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SmcTextPrimary,
                        )
                        Text(
                            text = stringResource(R.string.settings_autostart_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = SmcTextSecondary,
                        )
                    }
                    Switch(
                        checked = state.autoStartOnBoot,
                        onCheckedChange = onAutoStartChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = SmcAccentTealDark,
                            checkedTrackColor = SmcAccentTeal,
                            uncheckedThumbColor = SmcTextSecondary,
                            uncheckedTrackColor = SmcControlSurface,
                        ),
                        modifier = Modifier.testTag("switch_autostart_boot"),
                    )
                }
            }

            Text(
                text = stringResource(R.string.settings_permissions_title),
                style = MaterialTheme.typography.titleSmall,
                color = SmcTextSecondary,
            )

            PermissionStatusRow(
                icon = Icons.Rounded.PhoneInTalk,
                title = stringResource(R.string.permission_phone_state),
                description = stringResource(R.string.permission_phone_state_desc),
                isGranted = state.hasPhoneStatePermission,
                onRequest = onRequestPermissions,
                testTag = "request_phone_permission_button",
            )

            PermissionStatusRow(
                icon = Icons.Rounded.NotificationsActive,
                title = stringResource(R.string.permission_notifications),
                description = stringResource(R.string.permission_notifications_desc),
                isGranted = state.hasNotificationPermission,
                onRequest = onRequestPermissions,
                testTag = "request_notification_permission_button",
            )

            HorizontalDivider(color = SmcCardBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        onReloadPlayer()
                        onDismiss()
                    },
                    border = BorderStroke(1.dp, SmcCardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SmcTextPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reload_youtube_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = SmcAccentTeal,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.settings_reload_youtube),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                OutlinedButton(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        context.startActivity(intent)
                    },
                    border = BorderStroke(1.dp, SmcCardBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SmcTextPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_app_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = SmcAccentTeal,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.settings_open_app_settings),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: ImageVector,
    title: String,
    description: String,
    isGranted: Boolean,
    onRequest: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SmcBackground.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, SmcCardBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isGranted) SmcStatusGreen else SmcAccentTeal,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SmcTextPrimary,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = SmcTextSecondary,
                )
            }
            if (isGranted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = SmcStatusGreen,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.permission_granted),
                        style = MaterialTheme.typography.labelSmall,
                        color = SmcStatusGreen,
                    )
                }
            } else {
                TextButton(
                    onClick = onRequest,
                    modifier = Modifier.testTag(testTag),
                ) {
                    Text(
                        text = stringResource(R.string.permission_request),
                        color = SmcAccentTeal,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
