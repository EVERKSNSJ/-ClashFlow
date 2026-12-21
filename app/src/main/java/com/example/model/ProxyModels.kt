package com.example.model

enum class ProxyProtocol(val label: String, val yamlType: String) {
    VLESS("VLESS", "vless"),
    HY2("HY2", "hysteria2"),
    TROJAN("Trojan", "trojan"),
    JSON_SS("SS", "ss")
}

enum class SelectorType(val yamlValue: String, val titleRu: String, val descriptionRu: String) {
    SELECT("select", "Выбор", "Ручное переключение узла"),
    URL_TEST("url-test", "Авто (пинг)", "Самый быстрый по задержке"),
    FALLBACK("fallback", "Резерв", "Автопереход при отказе узла"),
    LOAD_BALANCE("load-balance", "Балансир", "Распределение нагрузки")
}

enum class YamlOutputMode(val titleRu: String) {
    STANDARD("Стандартный"),
    MOBILE_BS("Мобильный / БС")
}

enum class SelectorScope {
    STANDARD,
    MOBILE_BS,
    BOTH
}

data class ProxyNode(
    val id: Long = 0L,
    val name: String,
    val protocol: ProxyProtocol,
    val server: String,
    val port: Int,
    val secret: String, // uuid for vless, password for hy2/trojan/ss
    val sni: String = "",
    val network: String = "tcp", // tcp, ws, grpc, h2, httpupgrade, xhttp
    val tls: Boolean = true,
    val realityPublicKey: String = "",
    val realityShortId: String = "",
    val realitySpiderX: String = "",
    val flow: String = "",
    val fingerprint: String = "chrome",
    val alpn: String = "", // comma separated
    val wsPath: String = "",
    val wsHost: String = "",
    val grpcServiceName: String = "",
    val obfs: String = "", // for hy2 (e.g. salamander)
    val obfsPassword: String = "",
    val upMbps: Int? = null,
    val downMbps: Int? = null,
    val hy2Ports: String = "", // port hopping range e.g. 20000-40000
    val pinSha256: String = "",
    val skipCertVerify: Boolean = false,
    val ssCipher: String = "",
    val sourceFormat: String = "URI", // URI, Xray JSON, sing-box JSON
    val rawInput: String = "",
    val isSelected: Boolean = true,
    val isBsBypass: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class SelectorGroup(
    val id: Long = 0L,
    val groupKey: String, // stable key e.g. "main", "ai", "youtube", "bs_bypass"
    val name: String, // YAML display name e.g. "ИИ", "YouTube", "БС-Обход"
    val iconKey: String = "route", // main, ai, youtube, messenger, social, games, ru, shield, auto, fallback, custom
    val type: SelectorType = SelectorType.SELECT,
    val scope: SelectorScope = SelectorScope.BOTH,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val isDirectGroup: Boolean = false, // routes traffic DIRECT by default
    val includeAllNodes: Boolean = true,
    val onlyBsNodes: Boolean = false,
    val includeDirect: Boolean = false,
    val includeReject: Boolean = false,
    val includedGroupKeys: List<String> = emptyList(), // nested selectors like ["bs_auto", "bs_fallback"]
    val selectedNodeIds: List<Long> = emptyList(),
    val rules: List<String> = emptyList(), // e.g. "DOMAIN-SUFFIX,openai.com"
    val testUrl: String = "http://www.gstatic.com/generate_204",
    val testInterval: Int = 300,
    val tolerance: Int = 50,
    val sortOrder: Int = 0
)

data class ProfileSettings(
    val id: Int = 1,
    val outputMode: YamlOutputMode = YamlOutputMode.STANDARD,
    val mixedPort: Int = 7890,
    val allowLan: Boolean = false,
    val logLevel: String = "warning",
    val ipv6: Boolean = false,
    val unifiedDelay: Boolean = true,
    val tcpConcurrent: Boolean = true,
    val enableTun: Boolean = true,
    val tunStack: String = "mixed",
    val enableDns: Boolean = true,
    val dnsEnhancedMode: String = "fake-ip",
    val enableSniffer: Boolean = true,
    val enableController: Boolean = true,
    val controllerAddress: String = "127.0.0.1:9090",
    val controllerSecret: String = "",
    val bsTestUrl: String = "http://www.gstatic.com/generate_204",
    val bsAutoInterval: Int = 120,
    val bsFallbackInterval: Int = 60,
    val bsKeepAliveInterval: Int = 15,
    val bsIncludeRuWhitelistDirect: Boolean = true,
    val bsRouteSubSelectorsViaBs: Boolean = true,
    val bsUseGeoData: Boolean = true,
    val globalClientFingerprint: String = "chrome",
    val darkThemeOverride: Boolean? = null // null = follow system (default dark)
)

data class ParseImportResult(
    val nodes: List<ProxyNode>,
    val skippedCount: Int,
    val errors: List<String>
)

data class YamlValidationReport(
    val yaml: String,
    val activeNodeCount: Int,
    val bsNodeCount: Int,
    val activeSelectorCount: Int,
    val ruleCount: Int,
    val lineCount: Int,
    val warnings: List<String>
)

enum class AppTab(val route: String) {
    NODES("nodes"),
    SELECTORS("selectors"),
    MOBILE_BS("mobile_bs"),
    YAML("yaml")
}
