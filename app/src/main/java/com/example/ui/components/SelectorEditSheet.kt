package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ProxyNode
import com.example.model.SelectorGroup
import com.example.model.SelectorScope
import com.example.model.SelectorType
import com.example.ui.theme.JetBrainsMonoFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SelectorEditSheet(
    selector: SelectorGroup,
    isNew: Boolean,
    allNodes: List<ProxyNode>,
    allSelectors: List<SelectorGroup>,
    onDismiss: () -> Unit,
    onSave: (SelectorGroup) -> Unit,
    onDelete: (SelectorGroup) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(selector.id, selector.groupKey) { mutableStateOf(selector.name) }
    var type by remember(selector.id, selector.groupKey) { mutableStateOf(selector.type) }
    var scope by remember(selector.id, selector.groupKey) { mutableStateOf(selector.scope) }
    var includeAllNodes by remember(selector.id, selector.groupKey) { mutableStateOf(selector.includeAllNodes) }
    var onlyBsNodes by remember(selector.id, selector.groupKey) { mutableStateOf(selector.onlyBsNodes) }
    var includeDirect by remember(selector.id, selector.groupKey) { mutableStateOf(selector.includeDirect) }
    var includeReject by remember(selector.id, selector.groupKey) { mutableStateOf(selector.includeReject) }
    var selectedNodeIds by remember(selector.id, selector.groupKey) { mutableStateOf(selector.selectedNodeIds.toSet()) }
    var includedGroupKeys by remember(selector.id, selector.groupKey) { mutableStateOf(selector.includedGroupKeys.toSet()) }
    var rulesText by remember(selector.id, selector.groupKey) { mutableStateOf(selector.rules.joinToString("\n")) }

    val availableNodes = remember(allNodes) { allNodes.filter { it.isSelected } }
    val otherGroups = remember(allSelectors, selector.groupKey) {
        allSelectors.filter { it.groupKey != selector.groupKey }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isNew) "Новый селектор" else "Настройка «${selector.name}»",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Название группы в YAML") },
                placeholder = { Text("Например: Работа, Кино, ИИ") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("selector_name_input"),
                shape = RoundedCornerShape(12.dp)
            )

            Text(
                text = "Тип селектора",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SelectorType.entries.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { type = t },
                        label = { Text(t.titleRu) }
                    )
                }
            }

            Text(
                text = "Режим сборки",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = scope == SelectorScope.BOTH,
                    onClick = { scope = SelectorScope.BOTH },
                    label = { Text("Оба режима") }
                )
                FilterChip(
                    selected = scope == SelectorScope.STANDARD,
                    onClick = { scope = SelectorScope.STANDARD },
                    label = { Text("Стандартный") }
                )
                FilterChip(
                    selected = scope == SelectorScope.MOBILE_BS,
                    onClick = { scope = SelectorScope.MOBILE_BS },
                    label = { Text("Только БС") }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Узлы внутри селектора",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SelectorSwitchRow("Все активные узлы", includeAllNodes && selectedNodeIds.isEmpty()) {
                includeAllNodes = it
                if (it) selectedNodeIds = emptySet()
            }
            SelectorSwitchRow("Только узлы с меткой «БС»", onlyBsNodes) { onlyBsNodes = it }
            SelectorSwitchRow("Добавить DIRECT", includeDirect) { includeDirect = it }
            SelectorSwitchRow("Добавить REJECT", includeReject) { includeReject = it }

            if (otherGroups.isNotEmpty()) {
                Text(
                    text = "Вложенные селекторы",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    otherGroups.forEach { other ->
                        val active = other.groupKey in includedGroupKeys
                        FilterChip(
                            selected = active,
                            onClick = {
                                includedGroupKeys = if (active) {
                                    includedGroupKeys - other.groupKey
                                } else {
                                    includedGroupKeys + other.groupKey
                                }
                            },
                            label = { Text(other.name) }
                        )
                    }
                }
            }

            if (availableNodes.isNotEmpty()) {
                Text(
                    text = "Или выберите конкретные узлы (приоритет):",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    availableNodes.forEach { node ->
                        val checked = node.id in selectedNodeIds
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedNodeIds = if (it) {
                                        selectedNodeIds + node.id
                                    } else {
                                        selectedNodeIds - node.id
                                    }
                                }
                            )
                            Text(
                                text = node.name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            if (node.isBsBypass) {
                                BsBadge()
                                Spacer(Modifier.padding(start = 6.dp))
                            }
                            ProtocolBadge(node.protocol)
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Сайты и правила маршрутизации",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "По одной строке: домен (openai.com) или правило Clash (DOMAIN-SUFFIX,youtube.com, IP-CIDR,1.1.1.1/32,no-resolve).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = rulesText,
                onValueChange = { rulesText = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .testTag("selector_rules_input"),
                placeholder = {
                    Text(
                        "DOMAIN-SUFFIX,openai.com\nDOMAIN-SUFFIX,claude.ai",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                shape = RoundedCornerShape(12.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!selector.isBuiltIn && !isNew) {
                    TextButton(
                        onClick = { onDelete(selector) },
                        modifier = Modifier.testTag("delete_selector_button")
                    ) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Spacer(Modifier.padding(1.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onDismiss) { Text("Отмена") }
                    Button(
                        onClick = {
                            onSave(
                                selector.copy(
                                    name = name.trim().ifBlank { if (isNew) "Свой селектор" else selector.name },
                                    type = type,
                                    scope = scope,
                                    includeAllNodes = includeAllNodes,
                                    onlyBsNodes = onlyBsNodes,
                                    includeDirect = includeDirect,
                                    includeReject = includeReject,
                                    includedGroupKeys = includedGroupKeys.toList(),
                                    selectedNodeIds = selectedNodeIds.toList(),
                                    rules = rulesText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                )
                            )
                        },
                        modifier = Modifier.testTag("save_selector_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Сохранить")
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectorSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
