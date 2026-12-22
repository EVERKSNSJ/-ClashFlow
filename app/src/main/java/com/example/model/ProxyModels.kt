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

enum class ConfigTarget(
    val titleRu: String,
    val shortTitleRu: String,
    val subtitleRu: String,
    val isRecommended: Boolean = false
) {
    ROUTER_MIHOMO_MAGITRICKLE(
        titleRu = "Роутер (Mihomo + MagiTrickle)",
        shortTitleRu = "Роутер + MT",
        subtitleRu = "Локальная подписка 127.0.0.1, redir-port и правила MagiTrickle",
        isRecommended = true
    ),
    ROUTER_MIHOMO(
        titleRu = "Роутер (Mihomo)",
        shortTitleRu = "Роутер",
        subtitleRu = "Чистый Mihomo с TUN, FakeDNS и локальной подпиской"
    ),
    PC_MIHOMO(
        titleRu = "ПК (Mihomo)",
        shortTitleRu = "ПК",
        subtitleRu = "Clash Verge / FlClash: TUN, FakeDNS, mixed-port и API"
    ),
    PHONE_MIHOMO(
        titleRu = "Телефон (Mihomo)",
        shortTitleRu = "Телефон",
        subtitleRu = "Обход БС (BS-Monitor) и новые функции против ТСПУ"
    )
}

enum class ExportFormat(val label: String, val ext: String, val mimeType: String) {
    YAML("YAML", "yaml", "application/x-yaml"),
    JSON("JSON", "json", "application/json"),
    TXT("TXT", "txt", "text/plain")
}

enum class RouterBundlePart(val labelRu: String) {
    MIHOMO("Mihomo"),
    MAGITRICKLE("MagiTrickle"),
    BOTH("Оба файла")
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
    val secret: String,
    val sni: String = "",
    val network: String = "tcp",
    val tls: Boolean = true,
    val realityPublicKey: String = "",
    val realityShortId: String = "",
    val realitySpiderX: String = "",
    val flow: String = "",
    val fingerprint: String = "chrome",
    val alpn: String = "",
    val wsPath: String = "",
    val wsHost: String = "",
    val grpcServiceName: String = "",
    val obfs: String = "",
    val obfsPassword: String = "",
    val upMbps: Int? = null,
    val downMbps: Int? = null,
    val hy2Ports: String = "",
    val pinSha256: String = "",
    val skipCertVerify: Boolean = false,
    val ssCipher: String = "",
    val sourceFormat: String = "URI",
    val rawInput: String = "",
    val isSelected: Boolean = true,
    val isBsBypass: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class SelectorGroup(
    val id: Long = 0L,
    val groupKey: String,
    val name: String,
    val iconKey: String = "route",
    val type: SelectorType = SelectorType.SELECT,
    val scope: SelectorScope = SelectorScope.BOTH,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val isDirectGroup: Boolean = false,
    val includeAllNodes: Boolean = true,
    val onlyBsNodes: Boolean = false,
    val includeDirect: Boolean = false,
    val includeReject: Boolean = false,
    val includedGroupKeys: List<String> = emptyList(),
    val selectedNodeIds: List<Long> = emptyList(),
    val rules: List<String> = emptyList(),
    val testUrl: String = "http://www.gstatic.com/generate_204",
    val testInterval: Int = 300,
    val tolerance: Int = 50,
    val sortOrder: Int = 0
)

data class TotpProfile(
    val id: Long = 0L,
    val label: String,
    val issuer: String = "ClashFlow",
    val base32Secret: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ProfileSettings(
    val id: Int = 1,
    val target: ConfigTarget = ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE,
    val exportFormat: ExportFormat = ExportFormat.YAML,
    val routerBundlePart: RouterBundlePart = RouterBundlePart.BOTH,
    val mixedPort: Int = 7890,
    val routerRedirPort: Int = 5001,
    val routerInterfaceName: String = "mihomo",
    val useLocalSubscriptionProvider: Boolean = true,
    val localSubscriptionUrl: String = "http://127.0.0.1:8080/sub.yaml",
    val magiTrickleDnsPort: Int = 53,
    val magiTrickleUpstreamDns: String = "1.1.1.1",
    val magiTrickleFakeIp: Boolean = false,
    val hideRouterLocalHint: Boolean = false,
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
    // Mobile BS-Monitor options
    val bsTestUrl: String = "http://www.gstatic.com/generate_204",
    val bsAutoInterval: Int = 120,
    val bsFallbackInterval: Int = 60,
    val bsKeepAliveInterval: Int = 15,
    val bsIncludeRuWhitelistDirect: Boolean = true,
    val bsRouteSubSelectorsViaBs: Boolean = true,
    val bsUseGeoData: Boolean = true,
    // Modern Anti-TSPU / DPI bypass options (Phone)
    val globalClientFingerprint: String = "chrome",
    val enableEch: Boolean = true,
    val echCustomConfig: String = "",
    val enablePacketEncodingXudp: Boolean = true,
    val enableTlsFragment: Boolean = true,
    val enableSmux: Boolean = false,
    val smuxProtocol: String = "yamux",
    val smuxMaxConnections: Int = 4,
    val preferHysteriaObfs: Boolean = true,
    val enableGeoAutoUpdate: Boolean = true,
    val darkThemeOverride: Boolean? = null
)

data class ParseImportResult(
    val nodes: List<ProxyNode>,
    val skippedCount: Int,
    val errors: List<String>
)

data class YamlValidationReport(
    val content: String,
    val mihomoYaml: String,
    val magiTrickleYaml: String,
    val activeNodeCount: Int,
    val bsNodeCount: Int,
    val activeSelectorCount: Int,
    val ruleCount: Int,
    val lineCount: Int,
    val warnings: List<String>
)

enum class AppTab(val route: String) {
    PROFILE("profile"),
    NODES("nodes"),
    SELECTORS("selectors"),
    EXPORT("export")
}
