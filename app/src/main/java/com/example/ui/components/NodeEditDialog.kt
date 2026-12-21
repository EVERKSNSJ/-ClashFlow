package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun NodeEditDialog(
    node: ProxyNode,
    onDismiss: () -> Unit,
    onSave: (ProxyNode) -> Unit,
    onDelete: (ProxyNode) -> Unit
) {
    var name by remember(node.id) { mutableStateOf(node.name) }
    var sni by remember(node.id) { mutableStateOf(node.sni) }
    var isSelected by remember(node.id) { mutableStateOf(node.isSelected) }
    var isBsBypass by remember(node.id) { mutableStateOf(node.isBsBypass) }
    var skipCert by remember(node.id) { mutableStateOf(node.skipCertVerify) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProtocolBadge(node.protocol)
                Text(
                    text = "Параметры узла",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название в YAML") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_node_name_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = sni,
                    onValueChange = { sni = it },
                    label = { Text("SNI / servername") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DetailRow("Адрес", "${node.server}:${node.port}")
                        DetailRow("Транспорт", node.network.uppercase())
                        DetailRow("Источник", node.sourceFormat)
                        if (node.realityPublicKey.isNotBlank()) {
                            DetailRow("Reality PBK", "${node.realityPublicKey.take(18)}…")
                        }
                        if (node.flow.isNotBlank()) {
                            DetailRow("Flow", node.flow)
                        }
                        if (node.obfs.isNotBlank()) {
                            DetailRow("Obfs", node.obfs)
                        }
                        if (node.hy2Ports.isNotBlank()) {
                            DetailRow("Порт-хоппинг", node.hy2Ports)
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                ToggleRow("Включить в итоговый YAML", isSelected) { isSelected = it }
                ToggleRow("Узел для обхода БС (белых списков)", isBsBypass) { isBsBypass = it }
                ToggleRow("Пропуск проверки TLS (insecure)", skipCert) { skipCert = it }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { onDelete(node) },
                    modifier = Modifier.testTag("delete_node_confirm_button")
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) {
                    Text("Отмена")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        node.copy(
                            name = name.trim().ifBlank { node.name },
                            sni = sni.trim(),
                            isSelected = isSelected,
                            isBsBypass = isBsBypass,
                            skipCertVerify = skipCert
                        )
                    )
                },
                modifier = Modifier.testTag("save_node_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Сохранить")
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
