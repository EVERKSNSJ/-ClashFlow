package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ConfigTarget
import com.example.model.ProfileSettings
import com.example.model.ProxyNode
import com.example.model.SelectorGroup
import com.example.model.SelectorScope
import com.example.ui.ClashUiState
import com.example.ui.components.ProtocolBadge
import com.example.ui.components.selectorAccentColor
import com.example.ui.components.selectorIcon
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.VerifiedEmerald

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectorsScreen(
    uiState: ClashUiState,
    onToggleSelector: (SelectorGroup) -> Unit,
    onEditSelector: (SelectorGroup) -> Unit,
    onToggleBsNode: (ProxyNode) -> Unit,
    onUpdateSettings: ((ProfileSettings) -> ProfileSettings) -> Unit,
    onResetSelectors: () -> Unit,
    onGoExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = uiState.settings
    val target = settings.target
    val isPhone = target == ConfigTarget.PHONE_MIHOMO
    val isRouterCombo = target == ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE
    val isRouter = isRouterCombo || target == ConfigTarget.ROUTER_MIHOMO

    val visibleSelectors = uiState.selectors.filter {
        if (isPhone) {
            it.scope == SelectorScope.MOBILE_BS || it.scope == SelectorScope.BOTH
        } else {
            it.scope == SelectorScope.STANDARD || it.scope == SelectorScope.BOTH
        }
    }
    val activeNodes = uiState.nodes.filter { it.isSelected }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Active Target Header & Context Settings
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val icon = when (target) {
                            ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE, ConfigTarget.ROUTER_MIHOMO -> Icons.Rounded.Router
                            ConfigTarget.PC_MIHOMO -> Icons.Rounded.Computer
                            ConfigTarget.PHONE_MIHOMO -> Icons.Rounded.PhoneAndroid
                        }
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = target.titleRu,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Router settings (local 127.0.0.1 subscription + redir-port + MagiTrickle)
                    if (isRouter) {
                        SettingSwitchRow(
                            title = "Локальная подписка (proxy-providers)",
                            subtitle = "Подтягивать серверы локально с 127.0.0.1",
                            checked = settings.useLocalSubscriptionProvider
                        ) { checked -> onUpdateSettings { it.copy(useLocalSubscriptionProvider = checked) } }

                        if (settings.useLocalSubscriptionProvider) {
                            OutlinedTextField(
                                value = settings.localSubscriptionUrl,
                                onValueChange = { url -> onUpdateSettings { it.copy(localSubscriptionUrl = url) } },
                                label = { Text("URL локальной подписки") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                modifier = Modifier.fillMaxWidth().testTag("router_local_sub_input"),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }

                        if (isRouterCombo) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = settings.routerInterfaceName,
                                    onValueChange = { name -> onUpdateSettings { it.copy(routerInterfaceName = name) } },
                                    label = { Text("Интерфейс MT") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = settings.routerRedirPort.toString(),
                                    onValueChange = { raw ->
                                        raw.toIntOrNull()?.let { p -> onUpdateSettings { it.copy(routerRedirPort = p) } }
                                    },
                                    label = { Text("redir-port") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                            SettingSwitchRow(
                                title = "FakeIP внутри MagiTrickle",
                                subtitle = "Экспериментально для CDN с общими IP",
                                checked = settings.magiTrickleFakeIp
                            ) { checked -> onUpdateSettings { it.copy(magiTrickleFakeIp = checked) } }
                        }
                    }

                    // Common TUN / FakeDNS / Sniffer / Controller settings (Router pure, PC, Phone)
                    if (!isRouterCombo) {
                        SettingSwitchRow(
                            title = "TUN режим (stack: ${settings.tunStack})",
                            subtitle = "Системный перехват всего трафика",
                            checked = settings.enableTun
                        ) { checked -> onUpdateSettings { it.copy(enableTun = checked) } }

                        if (settings.enableTun) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

                    SettingSwitchRow(
                        title = "DNS Fake-IP + DoH",
                        subtitle = "Защита от подмены DNS провайдером",
                        checked = settings.enableDns
                    ) { checked -> onUpdateSettings { it.copy(enableDns = checked) } }

                    SettingSwitchRow(
                        title = "Sniffer (HTTP / TLS / QUIC)",
                        subtitle = "Точное определение доменов",
                        checked = settings.enableSniffer
                    ) { checked -> onUpdateSettings { it.copy(enableSniffer = checked) } }

                    SettingSwitchRow(
                        title = "External Controller API",
                        subtitle = "Панели MetaCubeXD / Yacd / Zashboard",
                        checked = settings.enableController
                    ) { checked -> onUpdateSettings { it.copy(enableController = checked) } }
                }
            }
        }

        // Phone-only: Anti-TSPU & BS-Monitor tuning
        if (isPhone) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = VerifiedEmerald)
                            Text(
                                text = "Обход БС и Анти-ТСПУ",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        SettingSwitchRow(
                            title = "Вести ИИ, YouTube и др. через БС-Обход",
                            subtitle = "БС-селекторы ставятся первыми в тематических группах",
                            checked = settings.bsRouteSubSelectorsViaBs
                        ) { checked -> onUpdateSettings { it.copy(bsRouteSubSelectorsViaBs = checked) } }

                        SettingSwitchRow(
                            title = "Прямой доступ к белым спискам РФ",
                            subtitle = "GEOSITE category-gov-ru и GEOIP RU → DIRECT",
                            checked = settings.bsIncludeRuWhitelistDirect
                        ) { checked -> onUpdateSettings { it.copy(bsIncludeRuWhitelistDirect = checked) } }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        SettingSwitchRow(
                            title = "TLS ClientHello Fragment",
                            subtitle = "Фрагментация рукопожатия против ТСПУ (Mihomo)",
                            checked = settings.enableTlsFragment
                        ) { checked -> onUpdateSettings { it.copy(enableTlsFragment = checked) } }

                        SettingSwitchRow(
                            title = "ECH (Encrypted Client Hello)",
                            subtitle = "Шифрование SNI для TLS-прокси",
                            checked = settings.enableEch
                        ) { checked -> onUpdateSettings { it.copy(enableEch = checked) } }

                        SettingSwitchRow(
                            title = "XUDP packet-encoding",
                            subtitle = "Стабильный UDP/QUIC внутри VLESS под ТСПУ",
                            checked = settings.enablePacketEncodingXudp
                        ) { checked -> onUpdateSettings { it.copy(enablePacketEncodingXudp = checked) } }

                        SettingSwitchRow(
                            title = "SMUX мультиплексирование",
                            subtitle = "Осторожно: при жёстком ТСПУ лучше отключать",
                            checked = settings.enableSmux
                        ) { checked -> onUpdateSettings { it.copy(enableSmux = checked) } }

                        SettingSwitchRow(
                            title = "Автообновление GeoData",
                            subtitle = "geo-auto-update: true (раз в 24 часа)",
                            checked = settings.enableGeoAutoUpdate
                        ) { checked -> onUpdateSettings { it.copy(enableGeoAutoUpdate = checked) } }

                        Text(
                            text = "uTLS Fingerprint",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("chrome", "firefox", "safari", "ios", "random").forEach { fp ->
                                FilterChip(
                                    selected = settings.globalClientFingerprint == fp,
                                    onClick = { onUpdateSettings { it.copy(globalClientFingerprint = fp) } },
                                    label = { Text(fp) }
                                )
                            }
                        }

                        if (activeNodes.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "Отметьте узлы для обхода БС:",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            activeNodes.forEach { node ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onToggleBsNode(node) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = node.isBsBypass,
                                        onCheckedChange = { onToggleBsNode(node) }
                                    )
                                    Text(
                                        text = node.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    ProtocolBadge(node.protocol)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selectors list header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isPhone) "Селекторы (BS-Monitor + сайты)" else "Селекторы и правила",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isRouterCombo) "Правила автоматически попадут в MagiTrickle"
                        else "Нажмите на группу, чтобы выбрать узлы и сайты",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onResetSelectors,
                    modifier = Modifier.testTag("reset_selectors_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Сброс")
                }
            }
        }

        items(visibleSelectors, key = { it.id }) { group ->
            SelectorCard(
                group = group,
                onToggle = { onToggleSelector(group) },
                onClick = { onEditSelector(group) }
            )
        }

        item {
            Button(
                onClick = onGoExport,
                modifier = Modifier.fillMaxWidth().testTag("selectors_go_export_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Перейти к экспорту (${settings.exportFormat.label})")
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun SelectorCard(
    group: SelectorGroup,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = selectorAccentColor(group.iconKey)
    val sampleDomains = group.rules.take(3).joinToString(" · ") { rule ->
        val parts = rule.split(",")
        if (parts.size >= 2) parts[1] else rule
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("selector_card_${group.groupKey}"),
        shape = RoundedCornerShape(18.dp),
        color = if (group.isEnabled) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (group.isEnabled) accent.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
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
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accent.copy(alpha = if (group.isEnabled) 0.16f else 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = selectorIcon(group.iconKey),
                    contentDescription = null,
                    tint = if (group.isEnabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = group.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (group.isEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Text(
                            text = group.type.yamlValue,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                val summary = buildString {
                    if (group.selectedNodeIds.isNotEmpty()) append("Узлов: ${group.selectedNodeIds.size}")
                    else if (group.onlyBsNodes) append("Только БС")
                    else if (group.includeAllNodes) append("Все узлы")
                    else if (group.isDirectGroup) append("Прямой выход")
                    if (group.rules.isNotEmpty()) append(" • Правил: ${group.rules.size}")
                }
                Text(text = summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (sampleDomains.isNotBlank()) {
                    Text(
                        text = sampleDomains,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = accent.copy(alpha = if (group.isEnabled) 0.9f else 0.5f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Switch(
                checked = group.isEnabled,
                onCheckedChange = { onToggle() },
                modifier = Modifier.testTag("selector_switch_${group.groupKey}")
            )
        }
    }
}
