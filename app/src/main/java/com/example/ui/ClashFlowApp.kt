package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.SystemUpdate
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
import com.example.model.ConfigTarget
import com.example.model.SelectorScope
import com.example.ui.components.ImportNodesSheet
import com.example.ui.components.NodeEditDialog
import com.example.ui.components.SelectorEditSheet
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.screens.NodesScreen
import com.example.ui.screens.ProfileHomeScreen
import com.example.ui.screens.SelectorsScreen
import com.example.ui.screens.YamlPreviewScreen
import com.example.ui.theme.ClashThemeTokens
import com.example.update.AppUpdateChecker
import com.example.update.UpdateCheckState
import java.io.File

private data class NavItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val navItems = listOf(
    NavItem(AppTab.PROFILE, R.string.nav_profile, Icons.Rounded.Home, Icons.Outlined.Home),
    NavItem(AppTab.NODES, R.string.nav_nodes, Icons.Rounded.Dns, Icons.Outlined.Dns),
    NavItem(AppTab.SELECTORS, R.string.nav_selectors, Icons.Rounded.Hub, Icons.Outlined.Hub),
    NavItem(AppTab.EXPORT, R.string.nav_export, Icons.Rounded.Code, Icons.Outlined.Code)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClashFlowApp(
    viewModel: ClashViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(enabled = uiState.currentTab != AppTab.PROFILE) {
        viewModel.selectTab(AppTab.PROFILE)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var pendingSaveContent by remember { mutableStateOf("") }
    var showUpdateDialog by remember { mutableStateOf(false) }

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

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null && pendingSaveContent.isNotBlank()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(pendingSaveContent.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                viewModel.emitMessage("Файл сохранён на устройство")
            }.onFailure {
                viewModel.emitMessage("Ошибка сохранения файла")
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    val isDark = ClashThemeTokens.isDark

    val onCopyContent: (String) -> Unit = { text ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("ClashFlow Config", text))
        viewModel.emitMessage("Конфиг скопирован в буфер обмена")
    }

    val onSaveContent: (String, String, String) -> Unit = { text, name, _ ->
        pendingSaveContent = text
        saveFileLauncher.launch(name)
    }

    val onShareContent: (String, String, String) -> Unit = { text, name, mime ->
        runCatching {
            val exportDir = File(context.cacheDir, "yaml_exports").apply { mkdirs() }
            val file = File(exportDir, name)
            file.writeText(text, Charsets.UTF_8)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Поделиться $name"))
        }.onFailure {
            viewModel.emitMessage("Не удалось открыть меню отправки")
        }
    }

    val openGitHubUrl: (String) -> Unit = { url ->
        if (!AppUpdateChecker.isSafeGitHubHttpsUrl(url)) {
            viewModel.emitMessage("Небезопасная ссылка отклонена")
        } else {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(intent)
            }.onFailure {
                viewModel.emitMessage("Не удалось открыть браузер")
            }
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
                                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    },
                    title = {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = uiState.settings.target.shortTitleRu,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    },
                    actions = {
                        val availableUpdate = uiState.updateState as? UpdateCheckState.UpdateAvailable
                        if (availableUpdate != null && !availableUpdate.isLocalBuildInfo) {
                            IconButton(
                                onClick = { showUpdateDialog = true },
                                modifier = Modifier.testTag("topbar_update_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = stringResource(R.string.cd_update_available),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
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
                        val scope = if (uiState.settings.target == ConfigTarget.PHONE_MIHOMO) SelectorScope.MOBILE_BS else SelectorScope.BOTH
                        ExtendedFloatingActionButton(
                            onClick = { viewModel.openNewSelectorCreator(scope) },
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
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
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

                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = if (uiState.currentTab == AppTab.EXPORT) 940.dp else 720.dp)
                    ) {
                        Crossfade(targetState = uiState.currentTab, label = "tab_crossfade") { tab ->
                            when (tab) {
                                AppTab.PROFILE -> ProfileHomeScreen(
                                    uiState = uiState,
                                    onSelectTarget = viewModel::selectTarget,
                                    onDismissRouterHint = viewModel::dismissRouterLocalHint,
                                    onOpenNodes = { viewModel.selectTab(AppTab.NODES) },
                                    onOpenSelectors = { viewModel.selectTab(AppTab.SELECTORS) },
                                    onOpenExport = { viewModel.selectTab(AppTab.EXPORT) },
                                    onUnlockVault = viewModel::unlockVault,
                                    onLockVault = viewModel::lockVault,
                                    onProcessHappIncy = viewModel::processHappOrIncyLink,
                                    onSaveCryptKeys = viewModel::saveCryptKeysRaw,
                                    onClearCryptKeys = viewModel::clearSavedCryptKeys,
                                    onCreateTotp = viewModel::createTotpProfile,
                                    onDeleteTotp = viewModel::deleteTotpProfile,
                                    onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                                    onDownloadApk = openGitHubUrl,
                                    onOpenReleases = openGitHubUrl,
                                    onMessage = viewModel::emitMessage
                                )
                                AppTab.NODES -> NodesScreen(
                                    uiState = uiState,
                                    onFilterChange = viewModel::setNodeFilter,
                                    onOpenImport = { viewModel.setImportSheetVisible(true) },
                                    onPickFile = { openFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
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
                                    onToggleBsNode = viewModel::toggleNodeBsBypass,
                                    onUpdateSettings = viewModel::updateSettings,
                                    onResetSelectors = viewModel::resetSelectors,
                                    onGoExport = { viewModel.selectTab(AppTab.EXPORT) }
                                )
                                AppTab.EXPORT -> YamlPreviewScreen(
                                    uiState = uiState,
                                    onFormatChange = viewModel::setExportFormat,
                                    onRouterPartChange = viewModel::setRouterBundlePart,
                                    onCopyContent = onCopyContent,
                                    onSaveContent = onSaveContent,
                                    onShareContent = onShareContent
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showImportSheet) {
        ImportNodesSheet(
            onDismiss = { viewModel.setImportSheetVisible(false) },
            onImportText = { viewModel.importRawText(it) },
            onPickFile = { openFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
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

    val availableDialogState = uiState.updateState as? UpdateCheckState.UpdateAvailable
    if (showUpdateDialog && availableDialogState != null) {
        UpdateAvailableDialog(
            state = availableDialogState,
            onDismiss = { showUpdateDialog = false },
            onDownloadApk = openGitHubUrl,
            onOpenReleases = openGitHubUrl
        )
    }
}
