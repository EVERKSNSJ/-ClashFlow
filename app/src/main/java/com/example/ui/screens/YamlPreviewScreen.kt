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
import com.example.model.YamlOutputMode
import com.example.ui.ClashUiState
import com.example.ui.components.InfoPill
import com.example.ui.components.YamlSyntaxHighlighter
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.ClashThemeTokens
import com.example.ui.theme.JetBrainsMonoFamily

@Composable
fun YamlPreviewScreen(
    uiState: ClashUiState,
    onModeChange: (YamlOutputMode) -> Unit,
    onCopyYaml: (String) -> Unit,
    onSaveYaml: (String, String) -> Unit,
    onShareYaml: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val report = uiState.yamlReport
    val yamlColors = ClashThemeTokens.yamlColors
    val yamlLines = remember(report.yaml) { report.yaml.lines() }
    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val horizontalScroll = rememberScrollState()

    val fileName = if (uiState.settings.outputMode == YamlOutputMode.MOBILE_BS) {
        "clashflow_mobile_bs.yaml"
    } else {
        "clashflow_config.yaml"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Mode switcher
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("yaml_mode_segmented")
        ) {
            YamlOutputMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = uiState.settings.outputMode == mode,
                    onClick = { onModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = YamlOutputMode.entries.size
                    ),
                    modifier = Modifier.testTag("yaml_mode_${mode.name.lowercase()}")
                ) {
                    Text(mode.titleRu, maxLines = 1)
                }
            }
        }

        // Stats strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InfoPill("Узлы", report.activeNodeCount.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            InfoPill("БС", report.bsNodeCount.toString(), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
            InfoPill("Группы", report.activeSelectorCount.toString(), MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
            InfoPill("Правила", report.ruleCount.toString(), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
        }

        // Validation warnings if any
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
                            Text(
                                text = warning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Export action row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onCopyYaml(report.yaml) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("copy_yaml_button"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Копировать", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
                onClick = { onSaveYaml(report.yaml, fileName) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("save_yaml_button"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Файл .yaml", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
                onClick = { onShareYaml(report.yaml, fileName) },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier.testTag("share_yaml_button"),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.secondary
                )
            ) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.cd_share_yaml),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Optional search bar
        if (searchExpanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Поиск по YAML (например, YouTube, БС, reality)") },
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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("yaml_search_input")
            )
        }

        // Code Preview Container
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Mini editor header bar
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
                        Text(
                            text = "${report.lineCount} строк",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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

                // Highlighted scrollable lines
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(horizontalScroll)
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 10.dp, horizontal = 8.dp)
                    ) {
                        val visibleLines = if (searchQuery.isNotBlank()) {
                            yamlLines.mapIndexedNotNull { idx, line ->
                                if (line.contains(searchQuery, ignoreCase = true)) idx to line else null
                            }
                        } else {
                            yamlLines.mapIndexed { idx, line -> idx to line }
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
                                        text = YamlSyntaxHighlighter.highlightLine(
                                            line = text,
                                            colors = yamlColors,
                                            searchQuery = searchQuery
                                        ),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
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
