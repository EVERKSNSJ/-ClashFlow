package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ConfigTarget
import com.example.model.ExportFormat
import com.example.model.RouterBundlePart
import com.example.ui.ClashUiState
import com.example.ui.components.InfoPill
import com.example.ui.components.YamlSyntaxHighlighter
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.ClashThemeTokens
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun YamlPreviewScreen(
    uiState: ClashUiState,
    onFormatChange: (ExportFormat) -> Unit,
    onRouterPartChange: (RouterBundlePart) -> Unit,
    onCopyContent: (String) -> Unit,
    onSaveContent: (String, String, String) -> Unit,
    onShareContent: (String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val report = uiState.yamlReport
    val settings = uiState.settings
    val format = settings.exportFormat
    val isRouterCombo = settings.target == ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE
    val yamlColors = ClashThemeTokens.yamlColors
    val lines = remember(report.content) { report.content.lines() }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val horizontalScroll = rememberScrollState()

    val baseName = when {
        isRouterCombo && settings.routerBundlePart == RouterBundlePart.MAGITRICKLE -> "magitrickle_config"
        isRouterCombo && settings.routerBundlePart == RouterBundlePart.MIHOMO -> "mihomo_router"
        isRouterCombo -> "clashflow_router_bundle"
        settings.target == ConfigTarget.ROUTER_MIHOMO -> "clashflow_router_mihomo"
        settings.target == ConfigTarget.PC_MIHOMO -> "clashflow_pc_mihomo"
        else -> "clashflow_phone_bs_tspu"
    }
    val fileName = "$baseName.${format.ext}"

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Export format toggle: YAML | JSON | TXT
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("export_format_segmented")
        ) {
            ExportFormat.entries.forEachIndexed { index, f ->
                SegmentedButton(
                    selected = format == f,
                    onClick = { onFormatChange(f) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = ExportFormat.entries.size),
                    modifier = Modifier.testTag("export_format_${f.name.lowercase()}")
                ) {
                    Text(f.label, maxLines = 1)
                }
            }
        }

        // Router Combo part picker: Mihomo | MagiTrickle | Оба файла
        if (isRouterCombo) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RouterBundlePart.entries.forEach { part ->
                    FilterChip(
                        selected = settings.routerBundlePart == part,
                        onClick = { onRouterPartChange(part) },
                        label = { Text(part.labelRu, maxLines = 1) },
                        modifier = Modifier.testTag("router_part_${part.name.lowercase()}")
                    )
                }
            }
        }

        // Stats strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InfoPill("Цель", settings.target.shortTitleRu, MaterialTheme.colorScheme.secondary, Modifier.weight(1.3f))
            InfoPill("Узлы", report.activeNodeCount.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(0.8f))
            InfoPill("Группы", report.activeSelectorCount.toString(), MaterialTheme.colorScheme.tertiary, Modifier.weight(0.8f))
            InfoPill("Строки", report.lineCount.toString(), MaterialTheme.colorScheme.onSurface, Modifier.weight(0.85f))
        }

        // Warnings
        if (report.warnings.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = AlertAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, AlertAmber.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    report.warnings.forEach { warning ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = AlertAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(text = warning, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // Export buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onCopyContent(report.content) },
                modifier = Modifier.weight(1f).testTag("copy_yaml_button"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Копировать", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
                onClick = { onSaveContent(report.content, fileName, format.mimeType) },
                modifier = Modifier.weight(1f).testTag("save_yaml_button"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Файл .${format.ext}", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
                onClick = { onShareContent(report.content, fileName, format.mimeType) },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("share_yaml_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.secondary)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.cd_share_yaml), modifier = Modifier.size(18.dp))
            }
        }

        if (searchExpanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Поиск по файлу (YouTube, magitrickle, 127.0.0.1...)") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = {
                        searchQuery = ""
                        searchExpanded = false
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Закрыть поиск")
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("yaml_search_input")
            )
        }

        // Code Preview Container
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = format.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { searchExpanded = !searchExpanded },
                        modifier = Modifier.testTag("yaml_search_toggle")
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search_yaml),
                            tint = if (searchExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Box(modifier = Modifier.fillMaxSize().horizontalScroll(horizontalScroll)) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 10.dp, horizontal = 8.dp)
                    ) {
                        val visibleLines = if (searchQuery.isNotBlank()) {
                            lines.mapIndexedNotNull { idx, line ->
                                if (line.contains(searchQuery, ignoreCase = true)) idx to line else null
                            }
                        } else {
                            lines.mapIndexed { idx, line -> idx to line }
                        }

                        if (visibleLines.isEmpty()) {
                            item {
                                Text(
                                    text = "Совпадений не найдено",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        } else {
                            itemsIndexed(visibleLines) { _, (lineIdx, text) ->
                                Row(
                                    modifier = Modifier.padding(vertical = 1.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = (lineIdx + 1).toString().padStart(3, ' '),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        color = yamlColors.lineNumber,
                                        modifier = Modifier.width(34.dp)
                                    )
                                    Text(
                                        text = if (format == ExportFormat.TXT) {
                                            androidx.compose.ui.text.AnnotatedString(text)
                                        } else {
                                            YamlSyntaxHighlighter.highlightLine(text, yamlColors, searchQuery)
                                        },
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        color = yamlColors.plain,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
