package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.VerifiedEmerald
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateInfo
import com.example.update.UpdateCheckState

@Composable
fun AppUpdateCard(
    updateState: UpdateCheckState,
    onCheckUpdates: () -> Unit,
    onDownloadApk: (String) -> Unit,
    onOpenReleases: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentLabel = AppUpdateChecker.currentVersionLabel()
    val accent = when (updateState) {
        is UpdateCheckState.UpdateAvailable -> if (updateState.isLocalBuildInfo) SignalCyan else Color(0xFFFBBF24)
        is UpdateCheckState.UpToDate -> VerifiedEmerald
        is UpdateCheckState.Error -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("app_update_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (updateState is UpdateCheckState.UpdateAvailable && !updateState.isLocalBuildInfo) 1.5.dp else 1.dp,
            color = if (updateState is UpdateCheckState.UpdateAvailable) accent.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = when (updateState) {
                        is UpdateCheckState.UpToDate -> Icons.Rounded.CheckCircle
                        is UpdateCheckState.Error -> Icons.Rounded.ErrorOutline
                        else -> Icons.Rounded.SystemUpdate
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.update_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Текущая: $currentLabel",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (updateState is UpdateCheckState.Checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp
                    )
                } else {
                    OutlinedButton(
                        onClick = onCheckUpdates,
                        modifier = Modifier.testTag("check_updates_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.update_check_action), maxLines = 1)
                    }
                }
            }

            when (updateState) {
                UpdateCheckState.Idle -> {
                    Text(
                        text = "Проверка новых сборок APK в репозитории GitHub Releases.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                UpdateCheckState.Checking -> {
                    Text(
                        text = stringResource(R.string.update_checking),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is UpdateCheckState.UpToDate -> {
                    val timeSuffix = if (updateState.checkedAtLabel.isNotBlank()) " • проверено в ${updateState.checkedAtLabel}" else ""
                    Text(
                        text = "${stringResource(R.string.update_up_to_date)}$timeSuffix",
                        style = MaterialTheme.typography.bodySmall,
                        color = VerifiedEmerald
                    )
                    if (updateState.info.publishedAt.isNotBlank()) {
                        Text(
                            text = "Релиз ${updateState.info.tagName} от ${updateState.info.publishedAt}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                is UpdateCheckState.UpdateAvailable -> {
                    UpdateReleaseDetails(
                        info = updateState.info,
                        reasonRu = updateState.reasonRu,
                        accent = accent,
                        onDownloadApk = onDownloadApk,
                        onOpenReleases = onOpenReleases
                    )
                }
                is UpdateCheckState.Error -> {
                    Text(
                        text = updateState.messageRu,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateReleaseDetails(
    info: AppUpdateInfo,
    reasonRu: String,
    accent: Color,
    onDownloadApk: (String) -> Unit,
    onOpenReleases: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = reasonRu,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = accent
        )
        val metaParts = buildList {
            if (info.publishedAt.isNotBlank()) add(info.publishedAt)
            val size = AppUpdateChecker.formatSizeMb(info.apkSizeBytes)
            if (size.isNotBlank()) add(size)
            if (!info.apkName.isNullOrBlank()) add(info.apkName)
        }
        if (metaParts.isNotEmpty()) {
            Text(
                text = metaParts.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (info.notes.isNotBlank()) {
            Text(
                text = info.notes.take(220),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!info.apkDownloadUrl.isNullOrBlank()) {
                Button(
                    onClick = { onDownloadApk(info.apkDownloadUrl) },
                    modifier = Modifier.weight(1f).testTag("download_update_apk_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.update_download_apk), maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = { onOpenReleases(info.releaseUrl) },
                modifier = Modifier.weight(1f).testTag("open_releases_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Releases", maxLines = 1)
            }
        }
    }
}

@Composable
fun UpdateAvailableDialog(
    state: UpdateCheckState.UpdateAvailable,
    onDismiss: () -> Unit,
    onDownloadApk: (String) -> Unit,
    onOpenReleases: (String) -> Unit
) {
    val info = state.info
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(text = if (state.isLocalBuildInfo) "Сборка на GitHub" else "Доступно обновление")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = state.reasonRu,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                val sizeLabel = AppUpdateChecker.formatSizeMb(info.apkSizeBytes)
                val meta = listOfNotNull(
                    info.publishedAt.takeIf { it.isNotBlank() },
                    sizeLabel.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (info.notes.isNotBlank()) {
                    Text(
                        text = info.notes.take(400),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            val targetUrl = info.apkDownloadUrl ?: info.releaseUrl
            Button(
                onClick = {
                    if (info.apkDownloadUrl != null) onDownloadApk(targetUrl) else onOpenReleases(targetUrl)
                    onDismiss()
                },
                modifier = Modifier.testTag("dialog_download_update_button")
            ) {
                Text(
                    if (info.apkDownloadUrl != null) stringResource(R.string.update_download_apk)
                    else stringResource(R.string.update_open_releases)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dialog_dismiss_update_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
