package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ConfigTarget
import com.example.model.TotpProfile
import com.example.parser.SubscriptionUserAgent
import com.example.ui.ClashUiState
import com.example.ui.components.AppUpdateCard
import com.example.ui.components.SecretToolsSection
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.VerifiedEmerald

@Composable
fun ProfileHomeScreen(
    uiState: ClashUiState,
    onSelectTarget: (ConfigTarget) -> Unit,
    onDismissRouterHint: () -> Unit,
    onOpenNodes: () -> Unit,
    onOpenSelectors: () -> Unit,
    onOpenExport: () -> Unit,
    onUnlockVault: (String) -> Unit,
    onLockVault: () -> Unit,
    onProcessHappIncy: (String, String, SubscriptionUserAgent) -> Unit,
    onSaveCryptKeys: (String) -> Unit,
    onClearCryptKeys: () -> Unit,
    onCreateTotp: (String) -> Unit,
    onDeleteTotp: (TotpProfile) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadApk: (String) -> Unit,
    onOpenReleases: (String) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedTarget = uiState.settings.target
    val isRouterSelected = selectedTarget == ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE ||
        selectedTarget == ConfigTarget.ROUTER_MIHOMO

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Header
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_network_hero),
                        contentDescription = stringResource(R.string.cd_hero_banner),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xF20B0F17),
                                        Color(0xBE0B0F17),
                                        Color(0x360B0F17)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "MIHOMO • MAGITRICKLE • YAML / JSON / TXT",
                            style = MaterialTheme.typography.labelSmall,
                            color = SignalCyan
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Для чего собираем конфиг?",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Узлов в сборке: ${uiState.yamlReport.activeNodeCount} • Формат: ${uiState.settings.exportFormat.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }
                }
            }
        }

        // 4 Target Profile Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TargetProfileCard(
                    target = ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE,
                    icon = Icons.Rounded.Router,
                    accent = VerifiedEmerald,
                    selected = selectedTarget == ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE,
                    onClick = { onSelectTarget(ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE) }
                )
                TargetProfileCard(
                    target = ConfigTarget.ROUTER_MIHOMO,
                    icon = Icons.Rounded.SettingsEthernet,
                    accent = SignalCyan,
                    selected = selectedTarget == ConfigTarget.ROUTER_MIHOMO,
                    onClick = { onSelectTarget(ConfigTarget.ROUTER_MIHOMO) }
                )
                TargetProfileCard(
                    target = ConfigTarget.PC_MIHOMO,
                    icon = Icons.Rounded.Computer,
                    accent = MaterialTheme.colorScheme.tertiary,
                    selected = selectedTarget == ConfigTarget.PC_MIHOMO,
                    onClick = { onSelectTarget(ConfigTarget.PC_MIHOMO) }
                )
                TargetProfileCard(
                    target = ConfigTarget.PHONE_MIHOMO,
                    icon = Icons.Rounded.PhoneAndroid,
                    accent = Color(0xFFFBBF24),
                    selected = selectedTarget == ConfigTarget.PHONE_MIHOMO,
                    onClick = { onSelectTarget(ConfigTarget.PHONE_MIHOMO) }
                )
            }
        }

        // Dismissible local 127.0.0.1 router subscription reminder
        item {
            AnimatedVisibility(visible = isRouterSelected && !uiState.settings.hideRouterLocalHint) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("router_local_hint_card"),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Как кинуть подписку локально (127.0.0.1)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "1. Сохраните файл подписки на роутере (например, OpenWrt: /www/sub.yaml или Entware: /opt/var/www/sub.yaml).\n" +
                                "2. Убедитесь, что локальный веб-сервер отдаёт его на ${uiState.settings.localSubscriptionUrl}.\n" +
                                "3. В конфиге Mihomo уже прописан proxy-providers с этим адресом — данные не выходят наружу.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = onDismissRouterHint,
                                modifier = Modifier.testTag("dismiss_router_hint_button")
                            ) {
                                Text("Больше не показывать")
                            }
                        }
                    }
                }
            }
        }

        // Quick action row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenNodes,
                    modifier = Modifier.weight(1f).testTag("home_goto_nodes"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Узлы (${uiState.nodes.size})", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenSelectors,
                    modifier = Modifier.weight(1f).testTag("home_goto_selectors"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Настроить", maxLines = 1)
                }
                Button(
                    onClick = onOpenExport,
                    modifier = Modifier.weight(1f).testTag("home_goto_export"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Экспорт", maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }

        // In-app update check (GitHub Releases)
        item {
            AppUpdateCard(
                updateState = uiState.updateState,
                onCheckUpdates = onCheckUpdates,
                onDownloadApk = onDownloadApk,
                onOpenReleases = onOpenReleases
            )
        }

        // Secret 64-char code & unlocked Happ / INCY / TOTP tools
        item {
            SecretToolsSection(
                vaultState = uiState.vaultState,
                feedback = uiState.vaultFeedback,
                lastHappHint = uiState.lastHappEncryptedHint,
                lastFetchStatus = uiState.lastFetchStatus,
                savedCryptKeyCount = uiState.savedCryptKeyCount,
                isFetching = uiState.isFetchingLink,
                totpProfiles = uiState.totpProfiles,
                onUnlockVault = onUnlockVault,
                onLockVault = onLockVault,
                onProcessLink = onProcessHappIncy,
                onSaveCryptKeys = onSaveCryptKeys,
                onClearCryptKeys = onClearCryptKeys,
                onCreateTotp = onCreateTotp,
                onDeleteTotp = onDeleteTotp,
                onMessage = onMessage
            )
        }
    }
}

@Composable
private fun TargetProfileCard(
    target: ConfigTarget,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("target_card_${target.name.lowercase()}"),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accent.copy(alpha = if (selected) 0.24f else 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = target.titleRu,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (target.isRecommended) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(VerifiedEmerald.copy(alpha = 0.18f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = VerifiedEmerald,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "РЕКОМЕНДУЕТСЯ",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                            fontWeight = FontWeight.Bold,
                            color = VerifiedEmerald
                        )
                    }
                }
                Text(
                    text = target.subtitleRu,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Выбрано",
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
