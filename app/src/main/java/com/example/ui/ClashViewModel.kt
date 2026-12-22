package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.ClashRepository
import com.example.model.AppTab
import com.example.model.ConfigTarget
import com.example.model.ExportFormat
import com.example.model.ProfileSettings
import com.example.model.ProxyNode
import com.example.model.ProxyProtocol
import com.example.model.RouterBundlePart
import com.example.model.SelectorGroup
import com.example.model.SelectorScope
import com.example.model.TotpProfile
import com.example.model.YamlValidationReport
import com.example.parser.DeepLinkParseOutcome
import com.example.parser.HappIncyParser
import com.example.parser.SubscriptionUserAgent
import com.example.parser.YamlGenerator
import com.example.security.SecretVaultManager
import com.example.security.TotpGenerator
import com.example.security.UnlockResult
import com.example.security.VaultState
import com.example.update.AppUpdateChecker
import com.example.update.UpdateCheckState
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext

enum class NodeFilter(val labelRu: String) {
    ALL("Все"),
    VLESS("VLESS"),
    HY2("HY2"),
    TROJAN("Trojan"),
    BS("БС")
}

data class ClashUiState(
    val currentTab: AppTab = AppTab.PROFILE,
    val nodes: List<ProxyNode> = emptyList(),
    val filteredNodes: List<ProxyNode> = emptyList(),
    val selectors: List<SelectorGroup> = emptyList(),
    val totpProfiles: List<TotpProfile> = emptyList(),
    val settings: ProfileSettings = ProfileSettings(),
    val nodeFilter: NodeFilter = NodeFilter.ALL,
    val yamlReport: YamlValidationReport = YamlGenerator.generate(emptyList(), emptyList(), ProfileSettings()),
    val vaultState: VaultState = VaultState(),
    val vaultFeedback: String? = null,
    val lastHappEncryptedHint: DeepLinkParseOutcome.EncryptedHapp? = null,
    val lastFetchStatus: String? = null,
    val savedCryptKeyCount: Int = 0,
    val isFetchingLink: Boolean = false,
    val showImportSheet: Boolean = false,
    val editingNode: ProxyNode? = null,
    val editingSelector: SelectorGroup? = null,
    val isCreatingSelector: Boolean = false,
    val updateState: UpdateCheckState = UpdateCheckState.Idle
)

class ClashViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ClashRepository
    private val vaultManager = SecretVaultManager(application)

    private val _currentTab = MutableStateFlow(AppTab.PROFILE)
    private val _nodeFilter = MutableStateFlow(NodeFilter.ALL)
    private val _showImportSheet = MutableStateFlow(false)
    private val _editingNode = MutableStateFlow<ProxyNode?>(null)
    private val _editingSelector = MutableStateFlow<SelectorGroup?>(null)
    private val _isCreatingSelector = MutableStateFlow(false)

    private val _vaultUnlocked = MutableStateFlow(false)
    private val _vaultState = MutableStateFlow(vaultManager.readState(false))
    private val _vaultFeedback = MutableStateFlow<String?>(null)
    private val netPrefs by lazy {
        application.getSharedPreferences("clashflow_net_prefs", android.content.Context.MODE_PRIVATE)
    }
    private val _lastHappHint = MutableStateFlow<DeepLinkParseOutcome.EncryptedHapp?>(null)
    private val _lastFetchStatus = MutableStateFlow<String?>(null)
    private val _savedCryptKeyCount = MutableStateFlow(0)
    private val _isFetchingLink = MutableStateFlow(false)
    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        val db = AppDatabase.getInstance(application)
        repository = ClashRepository(
            nodeDao = db.proxyNodeDao(),
            selectorDao = db.selectorGroupDao(),
            totpDao = db.totpProfileDao(),
            settingsDao = db.profileSettingsDao()
        )
    }

    val uiState: StateFlow<ClashUiState> = combine(
        combine(repository.nodes, repository.selectors, repository.totpProfiles, repository.settings) { n, s, t, st ->
            DataBundle(n, s, t, st)
        },
        combine(_currentTab, _nodeFilter, _showImportSheet, _editingNode, _editingSelector) { tab, filter, importOpen, editNode, editSel ->
            LocalUiFlags(tab, filter, importOpen, editNode, editSel)
        },
        combine(_vaultState, _vaultFeedback, _lastHappHint, _isFetchingLink, _isCreatingSelector) { vs, vf, hint, fetching, creatingSel ->
            VaultUiFlags(vs, vf, hint, fetching, creatingSel)
        },
        combine(_updateState, _lastFetchStatus, _savedCryptKeyCount) { us, status, keyCount ->
            Triple(us, status, keyCount)
        }
    ) { data, flags, vaultFlags, extra ->
        val (updateState, fetchStatus, savedKeyCount) = extra
        val filtered = when (flags.filter) {
            NodeFilter.ALL -> data.nodes
            NodeFilter.VLESS -> data.nodes.filter { it.protocol == ProxyProtocol.VLESS }
            NodeFilter.HY2 -> data.nodes.filter { it.protocol == ProxyProtocol.HY2 }
            NodeFilter.TROJAN -> data.nodes.filter { it.protocol == ProxyProtocol.TROJAN }
            NodeFilter.BS -> data.nodes.filter { it.isBsBypass }
        }
        val report = YamlGenerator.generate(data.nodes, data.selectors, data.settings)
        ClashUiState(
            currentTab = flags.tab,
            nodes = data.nodes,
            filteredNodes = filtered,
            selectors = data.selectors,
            totpProfiles = data.totpProfiles,
            settings = data.settings,
            nodeFilter = flags.filter,
            yamlReport = report,
            vaultState = vaultFlags.vaultState,
            vaultFeedback = vaultFlags.feedback,
            lastHappEncryptedHint = vaultFlags.happHint,
            lastFetchStatus = fetchStatus,
            savedCryptKeyCount = savedKeyCount,
            isFetchingLink = vaultFlags.isFetching,
            showImportSheet = flags.showImportSheet,
            editingNode = flags.editingNode,
            editingSelector = flags.editingSelector,
            isCreatingSelector = vaultFlags.creatingSelector,
            updateState = updateState
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ClashUiState(vaultState = vaultManager.readState(false))
    )

    init {
        viewModelScope.launch {
            repository.ensureDefaultsSeeded()
        }
        viewModelScope.launch {
            val saved = loadSavedCryptKeysRaw()
            if (saved.isNotBlank()) {
                val count = withContext(Dispatchers.Default) {
                    HappIncyParser.countPrivateKeys(saved)
                }
                _savedCryptKeyCount.value = count
            }
        }
        checkForUpdates(silent = true)
    }

    private data class DataBundle(
        val nodes: List<ProxyNode>,
        val selectors: List<SelectorGroup>,
        val totpProfiles: List<TotpProfile>,
        val settings: ProfileSettings
    )

    private data class LocalUiFlags(
        val tab: AppTab,
        val filter: NodeFilter,
        val showImportSheet: Boolean,
        val editingNode: ProxyNode?,
        val editingSelector: SelectorGroup?
    )

    private data class VaultUiFlags(
        val vaultState: VaultState,
        val feedback: String?,
        val happHint: DeepLinkParseOutcome.EncryptedHapp?,
        val isFetching: Boolean,
        val creatingSelector: Boolean
    )

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun selectTarget(target: ConfigTarget) {
        viewModelScope.launch {
            val current = uiState.value.settings
            val updated = when (target) {
                ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE -> current.copy(
                    target = target,
                    useLocalSubscriptionProvider = true,
                    enableTun = false
                )
                ConfigTarget.ROUTER_MIHOMO -> current.copy(
                    target = target,
                    enableTun = true
                )
                ConfigTarget.PC_MIHOMO -> current.copy(
                    target = target,
                    allowLan = false,
                    enableTun = true
                )
                ConfigTarget.PHONE_MIHOMO -> current.copy(
                    target = target,
                    enableTun = true,
                    enableDns = true,
                    enableSniffer = true
                )
            }
            repository.saveSettings(updated)
            _messages.emit("Выбран профиль: ${target.shortTitleRu}")
        }
    }

    fun setExportFormat(format: ExportFormat) {
        viewModelScope.launch {
            repository.saveSettings(uiState.value.settings.copy(exportFormat = format))
        }
    }

    fun setRouterBundlePart(part: RouterBundlePart) {
        viewModelScope.launch {
            repository.saveSettings(uiState.value.settings.copy(routerBundlePart = part))
        }
    }

    fun dismissRouterLocalHint() {
        viewModelScope.launch {
            repository.saveSettings(uiState.value.settings.copy(hideRouterLocalHint = true))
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
        viewModelScope.launch { repository.updateNode(node.copy(isSelected = !node.isSelected)) }
    }

    fun toggleNodeBsBypass(node: ProxyNode) {
        viewModelScope.launch { repository.updateNode(node.copy(isBsBypass = !node.isBsBypass)) }
    }

    fun setAllNodesSelected(selected: Boolean) {
        viewModelScope.launch { repository.setAllNodesSelected(selected) }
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
        viewModelScope.launch { repository.saveSelector(group.copy(isEnabled = !group.isEnabled)) }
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

    // === Owner-Only Secret Vault (Google Authenticator TOTP &/or 64-char code) ===
    fun unlockVault(inputCode: String) {
        when (val res = vaultManager.verifyAndUnlock(inputCode)) {
            UnlockResult.Success -> {
                _vaultUnlocked.value = true
                _vaultState.value = vaultManager.readState(true)
                _vaultFeedback.value = null
                viewModelScope.launch { _messages.emit("Скрытый раздел разблокирован") }
            }
            is UnlockResult.WrongLength -> {
                _vaultFeedback.value = "Введено ${res.actual}. Нужно: ${res.expectedHint} (попытка не списана)"
            }
            is UnlockResult.WrongCode -> {
                _vaultState.value = vaultManager.readState(false)
                _vaultFeedback.value = "Неверный код! Осталось попыток: ${res.remainingAttempts} до блокировки навсегда"
            }
            UnlockResult.PermanentlyLocked -> {
                _vaultUnlocked.value = false
                _vaultState.value = vaultManager.readState(false)
                _vaultFeedback.value = "Доступ заблокирован навсегда после 2 неверных попыток"
            }
            UnlockResult.NotConfigured -> {
                _vaultState.value = vaultManager.readState(false)
                _vaultFeedback.value = "Добавь VAULT_TOTP_SECRET в Secrets и пересобери APK"
            }
        }
    }

    fun lockVault() {
        _vaultUnlocked.value = false
        _vaultState.value = vaultManager.readState(false)
        _lastHappHint.value = null
    }

    // === Happ crypt1-5 & INCY Link Processor ===
    private val anonHwid: String by lazy {
        netPrefs.getString("anon_hwid", null)?.takeIf { it.isNotBlank() } ?: run {
            val bytes = ByteArray(8)
            java.security.SecureRandom().nextBytes(bytes)
            val generated = bytes.joinToString("") { "%02x".format(it) }
            netPrefs.edit().putString("anon_hwid", generated).apply()
            generated
        }
    }

    private fun loadSavedCryptKeysRaw(): String = netPrefs.getString("crypt_keys_raw", "").orEmpty()

    fun saveCryptKeysRaw(raw: String) {
        viewModelScope.launch {
            val count = withContext(Dispatchers.Default) {
                HappIncyParser.countPrivateKeys(raw)
            }
            if (count > 0) {
                netPrefs.edit().putString("crypt_keys_raw", raw).apply()
                _savedCryptKeyCount.value = count
                _lastFetchStatus.value = "Сохранено ключей для Happ: $count"
                _messages.emit("Загружено ключей: $count")
            } else {
                _lastFetchStatus.value = "В файле не найдены PKCS#8 PRIVATE KEY (нужен crypt5-keys.json или PEM)"
                _messages.emit("Ключи не найдены в файле")
            }
        }
    }

    fun clearSavedCryptKeys() {
        netPrefs.edit().remove("crypt_keys_raw").apply()
        _savedCryptKeyCount.value = 0
        _lastFetchStatus.value = "Сохранённые ключи очищены"
    }

    fun processHappOrIncyLink(
        rawInput: String,
        rsaPrivateKeyPem: String = "",
        userAgent: SubscriptionUserAgent = SubscriptionUserAgent.AUTO,
        allowRedirect: Boolean = true
    ) {
        _lastHappHint.value = null
        _lastFetchStatus.value = null
        viewModelScope.launch {
            val effectiveKeys = rsaPrivateKeyPem.trim().ifBlank { loadSavedCryptKeysRaw() }
            _isFetchingLink.value = true
            val outcome = withContext(Dispatchers.Default) {
                HappIncyParser.parseLink(rawInput, effectiveKeys, userAgent)
            }
            _isFetchingLink.value = false
            when (outcome) {
                is DeepLinkParseOutcome.DirectContent -> {
                    importRawText(outcome.payload, closeSheet = false)
                    _lastFetchStatus.value = "Импортировано из: ${outcome.label}"
                }
                is DeepLinkParseOutcome.SubscriptionUrl -> {
                    val effectiveUa = if (userAgent == SubscriptionUserAgent.AUTO) outcome.suggestedUserAgent else userAgent
                    fetchAndImportSubscription(outcome.label, outcome.url, effectiveUa, effectiveKeys, allowRedirect)
                }
                is DeepLinkParseOutcome.EncryptedHapp -> {
                    _lastHappHint.value = outcome
                    val msg = if (outcome.rsaBytes > 0) {
                        "Обнаружен ${outcome.source} ${outcome.version} (AEAD ${outcome.payloadBytes} Б + RSA ${outcome.rsaBytes} Б)"
                    } else {
                        "Обнаружен ${outcome.source} ${outcome.version} (${outcome.payloadBytes} Б)"
                    }
                    _lastFetchStatus.value = msg
                    _messages.emit(msg)
                }
                is DeepLinkParseOutcome.Error -> {
                    _lastFetchStatus.value = outcome.message
                    _messages.emit(outcome.message)
                }
            }
        }
    }

    private fun fetchAndImportSubscription(
        label: String,
        url: String,
        userAgent: SubscriptionUserAgent,
        rsaPrivateKeyPem: String,
        allowRedirect: Boolean
    ) {
        viewModelScope.launch {
            _isFetchingLink.value = true
            val res = HappIncyParser.fetchSubscription(
                urlString = url,
                preferredUserAgent = userAgent,
                deviceHwid = anonHwid
            )
            _isFetchingLink.value = false
            res.onSuccess { fetch ->
                val body = fetch.body
                if (allowRedirect && (body.startsWith("happ://", ignoreCase = true) || body.startsWith("incy://", ignoreCase = true))) {
                    processHappOrIncyLink(body, rsaPrivateKeyPem, userAgent, allowRedirect = false)
                    return@onSuccess
                }
                val parsed = repository.importRawText(body)
                val statusMsg = if (parsed.nodes.isNotEmpty()) {
                    "$label: узлов ${parsed.nodes.size} (UA: ${fetch.usedUserAgent})"
                } else {
                    "$label загружена (UA: ${fetch.usedUserAgent}), но совместимые узлы не найдены"
                }
                _lastFetchStatus.value = statusMsg
                _messages.emit(statusMsg)
            }.onFailure { err ->
                val errMsg = "Ошибка $label: ${err.message ?: "нет связи"}"
                _lastFetchStatus.value = errMsg
                _messages.emit(errMsg)
            }
        }
    }

    // === Internal TOTP Generator (Google Authenticator compatible) ===
    fun createTotpProfile(label: String) {
        viewModelScope.launch {
            val cleanLabel = label.trim().ifBlank { "Пользователь ${uiState.value.totpProfiles.size + 1}" }
            val secret = TotpGenerator.generateBase32Secret(20)
            repository.addTotpProfile(TotpProfile(label = cleanLabel, base32Secret = secret))
            _messages.emit("Создан TOTP-ключ «$cleanLabel»")
        }
    }

    fun deleteTotpProfile(profile: TotpProfile) {
        viewModelScope.launch {
            repository.deleteTotpProfile(profile.id)
            _messages.emit("TOTP-ключ удалён")
        }
    }

    fun checkForUpdates(silent: Boolean = false) {
        if (_updateState.value is UpdateCheckState.Checking) return
        viewModelScope.launch {
            if (!silent) {
                _updateState.value = UpdateCheckState.Checking
            }
            val result = AppUpdateChecker.checkForUpdates()
            if (silent && result is UpdateCheckState.Error) {
                // Keep UI quiet on background launch failure (e.g. offline)
                return@launch
            }
            _updateState.value = result
            if (!silent) {
                when (result) {
                    is UpdateCheckState.UpToDate -> _messages.emit("Установлена актуальная версия")
                    is UpdateCheckState.UpdateAvailable -> _messages.emit(result.reasonRu)
                    is UpdateCheckState.Error -> _messages.emit(result.messageRu)
                    else -> Unit
                }
            }
        }
    }

    fun emitMessage(text: String) {
        viewModelScope.launch { _messages.emit(text) }
    }
}
