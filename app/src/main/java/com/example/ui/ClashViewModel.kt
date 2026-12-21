package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.ClashRepository
import com.example.model.AppTab
import com.example.model.ProfileSettings
import com.example.model.ProxyNode
import com.example.model.ProxyProtocol
import com.example.model.SelectorGroup
import com.example.model.SelectorScope
import com.example.model.YamlOutputMode
import com.example.model.YamlValidationReport
import com.example.parser.YamlGenerator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class NodeFilter(val labelRu: String) {
    ALL("Все"),
    VLESS("VLESS"),
    HY2("HY2"),
    TROJAN("Trojan"),
    BS("БС")
}

data class ClashUiState(
    val currentTab: AppTab = AppTab.NODES,
    val nodes: List<ProxyNode> = emptyList(),
    val filteredNodes: List<ProxyNode> = emptyList(),
    val selectors: List<SelectorGroup> = emptyList(),
    val settings: ProfileSettings = ProfileSettings(),
    val nodeFilter: NodeFilter = NodeFilter.ALL,
    val yamlReport: YamlValidationReport = YamlGenerator.generate(emptyList(), emptyList(), ProfileSettings()),
    val showImportSheet: Boolean = false,
    val editingNode: ProxyNode? = null,
    val editingSelector: SelectorGroup? = null,
    val isCreatingSelector: Boolean = false
)

class ClashViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ClashRepository

    init {
        val db = AppDatabase.getInstance(application)
        repository = ClashRepository(
            nodeDao = db.proxyNodeDao(),
            selectorDao = db.selectorGroupDao(),
            settingsDao = db.profileSettingsDao()
        )
        viewModelScope.launch {
            repository.ensureDefaultsSeeded()
        }
    }

    private val _currentTab = MutableStateFlow(AppTab.NODES)
    private val _nodeFilter = MutableStateFlow(NodeFilter.ALL)
    private val _showImportSheet = MutableStateFlow(false)
    private val _editingNode = MutableStateFlow<ProxyNode?>(null)
    private val _editingSelector = MutableStateFlow<SelectorGroup?>(null)
    private val _isCreatingSelector = MutableStateFlow(false)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val uiState: StateFlow<ClashUiState> = combine(
        repository.nodes,
        repository.selectors,
        repository.settings,
        combine(_currentTab, _nodeFilter, _showImportSheet, _editingNode, _editingSelector) { tab, filter, importOpen, editNode, editSel ->
            LocalUiFlags(tab, filter, importOpen, editNode, editSel)
        },
        _isCreatingSelector.asStateFlow()
    ) { nodes, selectors, settings, flags, creatingSel ->
        val filtered = when (flags.filter) {
            NodeFilter.ALL -> nodes
            NodeFilter.VLESS -> nodes.filter { it.protocol == ProxyProtocol.VLESS }
            NodeFilter.HY2 -> nodes.filter { it.protocol == ProxyProtocol.HY2 }
            NodeFilter.TROJAN -> nodes.filter { it.protocol == ProxyProtocol.TROJAN }
            NodeFilter.BS -> nodes.filter { it.isBsBypass }
        }
        val report = YamlGenerator.generate(nodes, selectors, settings)
        ClashUiState(
            currentTab = flags.tab,
            nodes = nodes,
            filteredNodes = filtered,
            selectors = selectors,
            settings = settings,
            nodeFilter = flags.filter,
            yamlReport = report,
            showImportSheet = flags.showImportSheet,
            editingNode = flags.editingNode,
            editingSelector = flags.editingSelector,
            isCreatingSelector = creatingSel
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ClashUiState()
    )

    private data class LocalUiFlags(
        val tab: AppTab,
        val filter: NodeFilter,
        val showImportSheet: Boolean,
        val editingNode: ProxyNode?,
        val editingSelector: SelectorGroup?
    )

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun openMobileBsMode() {
        _currentTab.value = AppTab.MOBILE_BS
        viewModelScope.launch {
            val current = uiState.value.settings
            if (current.outputMode != YamlOutputMode.MOBILE_BS) {
                repository.saveSettings(current.copy(outputMode = YamlOutputMode.MOBILE_BS))
            }
        }
    }

    fun setOutputMode(mode: YamlOutputMode) {
        viewModelScope.launch {
            repository.saveSettings(uiState.value.settings.copy(outputMode = mode))
        }
    }

    fun toggleTheme() {
        viewModelScope.launch {
            val current = uiState.value.settings
            val currentlyDark = current.darkThemeOverride ?: true
            repository.saveSettings(current.copy(darkThemeOverride = !currentlyDark))
        }
    }

    fun setNodeFilter(filter: NodeFilter) {
        _nodeFilter.value = filter
    }

    fun setImportSheetVisible(visible: Boolean) {
        _showImportSheet.value = visible
    }

    fun importRawText(rawText: String, closeSheet: Boolean = true) {
        viewModelScope.launch {
            val result = repository.importRawText(rawText)
            if (result.nodes.isNotEmpty()) {
                val bsCount = result.nodes.count { it.isBsBypass }
                val suffix = if (bsCount > 0) " (с меткой БС: $bsCount)" else ""
                _messages.emit("Импортировано узлов: ${result.nodes.size}$suffix")
                if (closeSheet) _showImportSheet.value = false
            } else {
                _messages.emit(result.errors.firstOrNull() ?: "Узлы не найдены")
            }
        }
    }

    fun loadDemoNodes() {
        viewModelScope.launch {
            val result = repository.loadDemoSnippet()
            _messages.emit("Загружено ${result.nodes.size} демонстрационных узлов")
        }
    }

    fun toggleNodeSelected(node: ProxyNode) {
        viewModelScope.launch {
            repository.updateNode(node.copy(isSelected = !node.isSelected))
        }
    }

    fun toggleNodeBsBypass(node: ProxyNode) {
        viewModelScope.launch {
            repository.updateNode(node.copy(isBsBypass = !node.isBsBypass))
        }
    }

    fun setAllNodesSelected(selected: Boolean) {
        viewModelScope.launch {
            repository.setAllNodesSelected(selected)
        }
    }

    fun openNodeEditor(node: ProxyNode?) {
        _editingNode.value = node
    }

    fun saveEditedNode(node: ProxyNode) {
        viewModelScope.launch {
            repository.updateNode(node)
            _editingNode.value = null
            _messages.emit("Узел «${node.name}» обновлён")
        }
    }

    fun deleteNode(node: ProxyNode) {
        viewModelScope.launch {
            repository.deleteNode(node.id)
            _editingNode.value = null
            _messages.emit("Узел удалён")
        }
    }

    fun clearAllNodes() {
        viewModelScope.launch {
            repository.clearAllNodes()
            _messages.emit("Список узлов очищен")
        }
    }

    fun toggleSelectorEnabled(group: SelectorGroup) {
        viewModelScope.launch {
            repository.saveSelector(group.copy(isEnabled = !group.isEnabled))
        }
    }

    fun openSelectorEditor(group: SelectorGroup?) {
        _isCreatingSelector.value = false
        _editingSelector.value = group
    }

    fun openNewSelectorCreator(scope: SelectorScope = SelectorScope.BOTH) {
        val maxOrder = (uiState.value.selectors.maxOfOrNull { it.sortOrder } ?: 8) + 1
        _isCreatingSelector.value = true
        _editingSelector.value = SelectorGroup(
            id = 0L,
            groupKey = "custom_${System.currentTimeMillis()}",
            name = "",
            iconKey = "custom",
            scope = scope,
            isEnabled = true,
            isBuiltIn = false,
            includeAllNodes = true,
            includedGroupKeys = if (scope == SelectorScope.MOBILE_BS) listOf("bs_bypass", "bs_auto") else listOf("main", "auto"),
            rules = emptyList(),
            sortOrder = maxOrder
        )
    }

    fun saveSelector(group: SelectorGroup) {
        viewModelScope.launch {
            val sanitizedName = group.name.trim().ifBlank { "Мой селектор" }
            repository.saveSelector(group.copy(name = sanitizedName))
            _editingSelector.value = null
            _isCreatingSelector.value = false
            _messages.emit("Селектор «$sanitizedName» сохранён")
        }
    }

    fun deleteCustomSelector(group: SelectorGroup) {
        viewModelScope.launch {
            repository.deleteCustomSelector(group.id)
            _editingSelector.value = null
            _isCreatingSelector.value = false
            _messages.emit("Селектор «${group.name}» удалён")
        }
    }

    fun resetSelectors() {
        viewModelScope.launch {
            repository.resetSelectorsToDefault()
            _messages.emit("Селекторы сброшены к стандартному набору")
        }
    }

    fun updateSettings(transform: (ProfileSettings) -> ProfileSettings) {
        viewModelScope.launch {
            repository.saveSettings(transform(uiState.value.settings))
        }
    }

    fun emitMessage(text: String) {
        viewModelScope.launch {
            _messages.emit(text)
        }
    }
}
