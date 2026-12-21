package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ProfileSettings
import com.example.model.ProxyNode
import com.example.model.SelectorGroup
import com.example.model.SelectorScope
import com.example.model.YamlOutputMode
import com.example.ui.ClashUiState
import com.example.ui.components.ProtocolBadge
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.VerifiedEmerald

@Composable
fun MobileBsScreen(
    uiState: ClashUiState,
    onToggleBsNode: (ProxyNode) -> Unit,
    onEditSelector: (SelectorGroup) -> Unit,
    onToggleSelector: (SelectorGroup) -> Unit,
    onUpdateSettings: ((ProfileSettings) -> ProfileSettings) -> Unit,
    onBuildMobileYaml: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bsSelectors = uiState.selectors.filter { it.scope == SelectorScope.MOBILE_BS }
    val activeNodes = uiState.nodes.filter { it.isSelected }
    val bsCount = activeNodes.count { it.isBsBypass }
    val settings = uiState.settings

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Mobile BS-Monitor Hero Banner
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.45f))
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_mobile_bs_banner),
                        contentDescription = stringResource(R.string.cd_mobile_banner),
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
                                        Color(0xC00B0F17),
                                        Color(0x300B0F17)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                tint = VerifiedEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "BS-MONITOR ПРОФИЛЬ",
                                style = MaterialTheme.typography.labelMedium,
                                color = VerifiedEmerald
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Обход белых списков (БС)",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                            Text(
                                text = "Приоритетные БС-селекторы, быстрый health-check, TUN, Fake-IP и API мониторинга.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1),
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }

        // Visual Selector Topology Summary
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BsTopologyCard(
                    title = "БС-Обход",
                    subtitle = "select",
                    icon = Icons.Rounded.Shield,
                    accent = VerifiedEmerald,
                    modifier = Modifier.weight(1f)
                )
                BsTopologyCard(
                    title = "БС-Авто",
                    subtitle = "${settings.bsAutoInterval}с",
                    icon = Icons.Rounded.Speed,
                    accent = SignalCyan,
                    modifier = Modifier.weight(1f)
                )
                BsTopologyCard(
                    title = "БС-Резерв",
                    subtitle = "${settings.bsFallbackInterval}с",
                    icon = Icons.Rounded.SwapHoriz,
                    accent = AlertAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Core BS Selectors
        item {
            Text(
                text = "Селекторы BS-Monitor",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        items(bsSelectors, key = { it.id }) { group ->
            SelectorCard(
                group = group,
                onToggle = { onToggleSelector(group) },
                onClick = { onEditSelector(group) }
            )
        }

        // Assign nodes for BS bypass
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Узлы для обхода БС",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$bsCount из ${activeNodes.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Text(
                        text = "Отмеченные узлы попадут первыми в «БС-Обход» и «БС-Авто» (например, CDN/Relay или Reality с белым SNI).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (activeNodes.isEmpty()) {
                        Text(
                            text = "Добавьте узлы на вкладке «Узлы», чтобы выбрать рабочие для мобильной сети.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        activeNodes.forEach { node ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onToggleBsNode(node) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = node.isBsBypass,
                                    onCheckedChange = { onToggleBsNode(node) },
                                    modifier = Modifier.testTag("bs_node_check_${node.id}")
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = node.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = node.sni.ifBlank { node.server },
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                ProtocolBadge(node.protocol)
                            }
                        }
                    }
                }
            }
        }

        // Mobile tuning options
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Параметры мобильной сети",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    MobileSwitchRow(
                        title = "Вести ИИ, YouTube и др. через БС-Обход",
                        subtitle = "Ставит БС-селекторы первыми внутри тематических групп",
                        checked = settings.bsRouteSubSelectorsViaBs,
                        tag = "switch_route_via_bs"
                    ) { checked -> onUpdateSettings { it.copy(bsRouteSubSelectorsViaBs = checked) } }

                    MobileSwitchRow(
                        title = "Прямой доступ к белым спискам РФ",
                        subtitle = "GEOSITE category-gov-ru и GEOIP RU → DIRECT",
                        checked = settings.bsIncludeRuWhitelistDirect,
                        tag = "switch_ru_whitelist"
                    ) { checked -> onUpdateSettings { it.copy(bsIncludeRuWhitelistDirect = checked) } }

                    MobileSwitchRow(
                        title = "Включить TUN (stack: ${settings.tunStack})",
                        subtitle = "Системный захват трафика для Mihomo / FlClash / Karing",
                        checked = settings.enableTun,
                        tag = "switch_tun"
                    ) { checked -> onUpdateSettings { it.copy(enableTun = checked) } }

                    MobileSwitchRow(
                        title = "DNS Fake-IP + DoH",
                        subtitle = "Защита от подмены DNS на мобильных операторах",
                        checked = settings.enableDns,
                        tag = "switch_dns"
                    ) { checked -> onUpdateSettings { it.copy(enableDns = checked) } }

                    MobileSwitchRow(
                        title = "Sniffer (HTTP / TLS / QUIC)",
                        subtitle = "Точное определение доменов для селекторов",
                        checked = settings.enableSniffer,
                        tag = "switch_sniffer"
                    ) { checked -> onUpdateSettings { it.copy(enableSniffer = checked) } }

                    MobileSwitchRow(
                        title = "External Controller API",
                        subtitle = "127.0.0.1:9090 для MetaCubeXD / Yacd / Zashboard",
                        checked = settings.enableController,
                        tag = "switch_controller"
                    ) { checked -> onUpdateSettings { it.copy(enableController = checked) } }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Интервал проверки «БС-Авто»",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(60, 120, 180, 300).forEach { sec ->
                            FilterChip(
                                selected = settings.bsAutoInterval == sec,
                                onClick = { onUpdateSettings { it.copy(bsAutoInterval = sec) } },
                                label = { Text("${sec}с") }
                            )
                        }
                    }

                    Text(
                        text = "Стек TUN",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("mixed", "system", "gvisor").forEach { stack ->
                            FilterChip(
                                selected = settings.tunStack == stack,
                                onClick = { onUpdateSettings { it.copy(tunStack = stack) } },
                                label = { Text(stack) }
                            )
                        }
                    }
                }
            }
        }

        // Big Build CTA
        item {
            Button(
                onClick = {
                    onUpdateSettings { it.copy(outputMode = YamlOutputMode.MOBILE_BS) }
                    onBuildMobileYaml()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("build_mobile_yaml_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Собрать мобильный YAML (БС)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun BsTopologyCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = accent
            )
        }
    }
}

@Composable
private fun MobileSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}
