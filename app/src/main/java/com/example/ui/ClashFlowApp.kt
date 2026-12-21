package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AppTab
import com.example.model.SelectorScope
import com.example.model.YamlOutputMode
import com.example.ui.components.ImportNodesSheet
import com.example.ui.components.NodeEditDialog
import com.example.ui.components.SelectorEditSheet
import com.example.ui.screens.MobileBsScreen
import com.example.ui.screens.NodesScreen
import com.example.ui.screens.SelectorsScreen
import com.example.ui.screens.YamlPreviewScreen
import com.example.ui.theme.ClashThemeTokens
import java.io.File

private data class NavItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val navItems = listOf(
    NavItem(AppTab.NODES, R.string.nav_nodes, Icons.Rounded.Dns, Icons.Outlined.Dns),
    NavItem(AppTab.SELECTORS, R.string.nav_selectors, Icons.Rounded.Hub, Icons.Outlined.Hub),
    NavItem(AppTab.MOBILE_BS, R.string.nav_mobile_bs, Icons.Rounded.Shield, Icons.Outlined.Shield),
    NavItem(AppTab.YAML, R.string.nav_yaml, Icons.Rounded.Code, Icons.Outlined.Code)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClashFlowApp(
    viewModel: ClashViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(enabled = uiState.currentTab != AppTab.NODES) {
        viewModel.selectTab(AppTab.NODES)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var pendingSaveYaml by remember { mutableStateOf("") }

    // SAF zero-permission OpenDocument launcher for JSON/TXT/SUB imports
    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) {
                    viewModel.importRawText(text, closeSheet = true)
                } else {
                    viewModel.emitMessage("Файл пустой")
                }
            }.onFailure {
                viewModel.emitMessage("Не удалось прочитать файл")
            }
        }
    }

    // SAF zero-permission CreateDocument launcher for exporting .yaml
    val saveYamlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-yaml")
    ) { uri ->
        if (uri != null && pendingSaveYaml.isNotBlank()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(pendingSaveYaml.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                viewModel.emitMessage("YAML сохранён на устройство")
            }.onFailure {
                viewModel.emitMessage("Ошибка сохранения файла")
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val isDark = ClashThemeTokens.isDark

    val onCopyYaml: (String) -> Unit = { yaml ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("ClashFlow YAML", yaml))
        viewModel.emitMessage("YAML скопирован в буфер обмена")
    }

    val onSaveYaml: (String, String) -> Unit = { yaml, name ->
        pendingSaveYaml = yaml
        saveYamlLauncher.launch(name)
    }

    val onShareYaml: (String, String) -> Unit = { yaml, name ->
        runCatching {
            val exportDir = File(context.cacheDir, "yaml_exports").apply { mkdirs() }
            val file = File(exportDir, name)
            file.writeText(yaml, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/x-yaml"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Поделиться YAML"))
        }.onFailure {
            viewModel.emitMessage("Не удалось открыть меню отправки")
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                CenterAlignedTopAppBar(
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        Row(
                            modifier = Modifier.padding(start = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_clashflow_fg),
                                contentDescription = stringResource(R.string.cd_app_logo),
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    title = {
                        if (uiState.settings.outputMode == YamlOutputMode.MOBILE_BS && uiState.currentTab != AppTab.NODES) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "БС-режим",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.toggleTheme() },
                            modifier = Modifier.testTag("toggle_theme_button")
                        ) {
                            Icon(
                                imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = stringResource(R.string.cd_toggle_theme),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = uiState.currentTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag("nav_${item.tab.route}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                when (uiState.currentTab) {
                    AppTab.NODES -> {
                        ExtendedFloatingActionButton(
                            onClick = { viewModel.setImportSheetVisible(true) },
                            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            text = { Text("Добавить") },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_nodes")
                        )
                    }
                    AppTab.SELECTORS -> {
                        ExtendedFloatingActionButton(
                            onClick = { viewModel.openNewSelectorCreator(SelectorScope.BOTH) },
                            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            text = { Text("Селектор") },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_selector")
                        )
                    }
                    else -> Unit
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { item ->
                            val selected = uiState.currentTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag("rail_${item.tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = if (uiState.currentTab == AppTab.YAML) 920.dp else 720.dp)
                    ) {
                        Crossfade(targetState = uiState.currentTab, label = "tab_crossfade") { tab ->
                            when (tab) {
                                AppTab.NODES -> NodesScreen(
                                    uiState = uiState,
                                    onFilterChange = viewModel::setNodeFilter,
                                    onOpenImport = { viewModel.setImportSheetVisible(true) },
                                    onPickFile = {
                                        openFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                    },
                                    onLoadDemo = viewModel::loadDemoNodes,
                                    onToggleSelected = viewModel::toggleNodeSelected,
                                    onToggleBsBypass = viewModel::toggleNodeBsBypass,
                                    onEditNode = viewModel::openNodeEditor,
                                    onSelectAll = viewModel::setAllNodesSelected,
                                    onClearAll = viewModel::clearAllNodes
                                )
                                AppTab.SELECTORS -> SelectorsScreen(
                                    uiState = uiState,
                                    onToggleSelector = viewModel::toggleSelectorEnabled,
                                    onEditSelector = viewModel::openSelectorEditor,
                                    onOpenMobileBs = viewModel::openMobileBsMode,
                                    onResetSelectors = viewModel::resetSelectors
                                )
                                AppTab.MOBILE_BS -> MobileBsScreen(
                                    uiState = uiState,
                                    onToggleBsNode = viewModel::toggleNodeBsBypass,
                                    onEditSelector = viewModel::openSelectorEditor,
                                    onToggleSelector = viewModel::toggleSelectorEnabled,
                                    onUpdateSettings = viewModel::updateSettings,
                                    onBuildMobileYaml = { viewModel.selectTab(AppTab.YAML) }
                                )
                                AppTab.YAML -> YamlPreviewScreen(
                                    uiState = uiState,
                                    onModeChange = viewModel::setOutputMode,
                                    onCopyYaml = onCopyYaml,
                                    onSaveYaml = onSaveYaml,
                                    onShareYaml = onShareYaml
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal Sheets & Dialogs
    if (uiState.showImportSheet) {
        ImportNodesSheet(
            onDismiss = { viewModel.setImportSheetVisible(false) },
            onImportText = { viewModel.importRawText(it) },
            onPickFile = {
                openFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onLoadDemo = viewModel::loadDemoNodes
        )
    }

    uiState.editingNode?.let { node ->
        NodeEditDialog(
            node = node,
            onDismiss = { viewModel.openNodeEditor(null) },
            onSave = viewModel::saveEditedNode,
            onDelete = viewModel::deleteNode
        )
    }

    uiState.editingSelector?.let { group ->
        SelectorEditSheet(
            selector = group,
            isNew = uiState.isCreatingSelector,
            allNodes = uiState.nodes,
            allSelectors = uiState.selectors,
            onDismiss = { viewModel.openSelectorEditor(null) },
            onSave = viewModel::saveSelector,
            onDelete = viewModel::deleteCustomSelector
        )
    }
}
