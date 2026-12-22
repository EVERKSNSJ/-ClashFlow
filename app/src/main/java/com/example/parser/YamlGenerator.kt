package com.example.parser

import com.example.model.ConfigTarget
import com.example.model.ExportFormat
import com.example.model.ProfileSettings
import com.example.model.ProxyNode
import com.example.model.ProxyProtocol
import com.example.model.RouterBundlePart
import com.example.model.SelectorGroup
import com.example.model.SelectorScope
import com.example.model.SelectorType
import com.example.model.YamlValidationReport
import org.json.JSONArray
import org.json.JSONObject

object YamlGenerator {

    fun generate(
        nodes: List<ProxyNode>,
        selectors: List<SelectorGroup>,
        settings: ProfileSettings
    ): YamlValidationReport {
        val activeNodes = nodes.filter { it.isSelected }
        val bsNodes = activeNodes.filter { it.isBsBypass }
        val target = settings.target
        val isPhone = target == ConfigTarget.PHONE_MIHOMO
        val isRouterCombo = target == ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE
        val isRouterPure = target == ConfigTarget.ROUTER_MIHOMO
        val isRouter = isRouterCombo || isRouterPure
        val isPc = target == ConfigTarget.PC_MIHOMO

        val warnings = mutableListOf<String>()
        if (activeNodes.isEmpty() && !(isRouter && settings.useLocalSubscriptionProvider)) {
            warnings.add("Не выбран ни один узел. Добавьте ссылки или включите локальную подписку 127.0.0.1.")
        }
        if (isPhone && bsNodes.isEmpty() && activeNodes.isNotEmpty()) {
            warnings.add("Нет узлов с меткой «БС». В БС-селекторы добавлены все активные узлы.")
        }
        if (isPhone && settings.enableSmux) {
            warnings.add("Включён SMUX: при жёстком ТСПУ иногда стабильнее отключать мультиплексирование.")
        }
        if (isRouter && settings.useLocalSubscriptionProvider && !settings.localSubscriptionUrl.contains("127.0.0.1")) {
            warnings.add("Для чисто локальной подписки на роутере рекомендуется адрес http://127.0.0.1:...")
        }

        // Deduplicate proxy names
        val nameCounter = mutableMapOf<String, Int>()
        val uniqueNames = mutableMapOf<Long, String>()
        activeNodes.forEach { node ->
            val idx = nameCounter.getOrDefault(node.name, 0)
            nameCounter[node.name] = idx + 1
            uniqueNames[node.id] = if (idx == 0) node.name else "${node.name} #${idx + 1}"
        }

        val activeSelectors = selectors
            .filter { it.isEnabled }
            .filter {
                if (isPhone) {
                    it.scope == SelectorScope.MOBILE_BS || it.scope == SelectorScope.BOTH
                } else {
                    it.scope == SelectorScope.STANDARD || it.scope == SelectorScope.BOTH
                }
            }
            .sortedBy { it.sortOrder }

        // Build Mihomo YAML
        val mihomoResult = buildMihomoYaml(
            activeNodes = activeNodes,
            bsNodes = bsNodes,
            uniqueNames = uniqueNames,
            activeSelectors = activeSelectors,
            settings = settings,
            isPhone = isPhone,
            isRouter = isRouter,
            isRouterCombo = isRouterCombo,
            isPc = isPc
        )
        val mihomoYaml = mihomoResult.first
        val ruleCount = mihomoResult.second

        // Build MagiTrickle YAML when needed
        val magiTrickleYaml = if (isRouterCombo) {
            MagiTrickleGenerator.generateYaml(selectors, settings)
        } else {
            ""
        }

        val content = when (settings.exportFormat) {
            ExportFormat.YAML -> formatYamlOutput(mihomoYaml, magiTrickleYaml, isRouterCombo, settings.routerBundlePart)
            ExportFormat.JSON -> buildJsonOutput(
                activeNodes = activeNodes,
                bsNodes = bsNodes,
                uniqueNames = uniqueNames,
                activeSelectors = activeSelectors,
                allSelectors = selectors,
                settings = settings,
                isPhone = isPhone,
                isRouter = isRouter,
                isRouterCombo = isRouterCombo
            )
            ExportFormat.TXT -> buildTxtOutput(
                activeNodes = activeNodes,
                mihomoYaml = mihomoYaml,
                magiTrickleYaml = magiTrickleYaml,
                activeSelectors = activeSelectors,
                settings = settings,
                isRouterCombo = isRouterCombo
            )
        }

        return YamlValidationReport(
            content = content,
            mihomoYaml = mihomoYaml,
            magiTrickleYaml = magiTrickleYaml,
            activeNodeCount = activeNodes.size,
            bsNodeCount = bsNodes.size,
            activeSelectorCount = activeSelectors.size,
            ruleCount = ruleCount,
            lineCount = content.lines().size,
            warnings = warnings
        )
    }

    private fun formatYamlOutput(
        mihomoYaml: String,
        magiTrickleYaml: String,
        isRouterCombo: Boolean,
        part: RouterBundlePart
    ): String {
        if (!isRouterCombo) return mihomoYaml
        return when (part) {
            RouterBundlePart.MIHOMO -> mihomoYaml
            RouterBundlePart.MAGITRICKLE -> magiTrickleYaml
            RouterBundlePart.BOTH -> buildString {
                appendLine("# ==================== FILE 1: mihomo/config.yaml ====================")
                appendLine(mihomoYaml.trimEnd())
                appendLine()
                appendLine("# ================= FILE 2: magitrickle/config.yaml ==================")
                appendLine(magiTrickleYaml.trimEnd())
            }
        }
    }

    private fun buildMihomoYaml(
        activeNodes: List<ProxyNode>,
        bsNodes: List<ProxyNode>,
        uniqueNames: Map<Long, String>,
        activeSelectors: List<SelectorGroup>,
        settings: ProfileSettings,
        isPhone: Boolean,
        isRouter: Boolean,
        isRouterCombo: Boolean,
        isPc: Boolean
    ): Pair<String, Int> {
        val sb = StringBuilder()

        sb.appendLine("# ╔══════════════════════════════════════════════════════╗")
        when (settings.target) {
            ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE -> sb.appendLine("# ║  ClashFlow • Роутер (Mihomo + MagiTrickle)          ║")
            ConfigTarget.ROUTER_MIHOMO -> sb.appendLine("# ║  ClashFlow • Роутер (чистый Mihomo)                 ║")
            ConfigTarget.PC_MIHOMO -> sb.appendLine("# ║  ClashFlow • ПК (Mihomo / Clash Verge / FlClash)    ║")
            ConfigTarget.PHONE_MIHOMO -> sb.appendLine("# ║  ClashFlow • Телефон (БС-Monitor + Анти-ТСПУ)       ║")
        }
        sb.appendLine("# ╚══════════════════════════════════════════════════════╝")
        sb.appendLine()

        sb.appendLine("mixed-port: ${settings.mixedPort}")
        if (isRouter) {
            sb.appendLine("redir-port: ${settings.routerRedirPort}")
            sb.appendLine("allow-lan: true")
            sb.appendLine("bind-address: '0.0.0.0'")
        } else {
            sb.appendLine("allow-lan: ${settings.allowLan}")
        }
        sb.appendLine("mode: rule")
        sb.appendLine("log-level: ${settings.logLevel}")
        sb.appendLine("ipv6: ${settings.ipv6}")
        sb.appendLine("unified-delay: ${settings.unifiedDelay}")
        sb.appendLine("tcp-concurrent: ${settings.tcpConcurrent}")
        if (settings.globalClientFingerprint.isNotBlank()) {
            sb.appendLine("global-client-fingerprint: ${settings.globalClientFingerprint}")
        }
        if (isPhone) {
            sb.appendLine("keep-alive-interval: ${settings.bsKeepAliveInterval}")
            sb.appendLine("disable-keep-alive: false")
            sb.appendLine("geodata-mode: ${settings.bsUseGeoData}")
            sb.appendLine("find-process-mode: strict")
            if (settings.enableGeoAutoUpdate) {
                sb.appendLine("geo-auto-update: true")
                sb.appendLine("geo-update-interval: 24")
            }
            if (settings.enableTlsFragment) {
                sb.appendLine("# Анти-ТСПУ: фрагментация TLS ClientHello (актуальные версии Mihomo)")
                sb.appendLine("tls-hello-fragment: true")
            }
        }

        if (settings.enableController) {
            sb.appendLine()
            sb.appendLine("# API для мониторинга (MetaCubeXD / Yacd / Zashboard)")
            val ctrl = if (isRouter && settings.controllerAddress.startsWith("127.0.0.1")) {
                "0.0.0.0:9090"
            } else {
                settings.controllerAddress
            }
            sb.appendLine("external-controller: ${yamlQuote(ctrl)}")
            if (settings.controllerSecret.isNotBlank()) {
                sb.appendLine("secret: ${yamlQuote(settings.controllerSecret)}")
            }
        }

        // Sniffer
        if (settings.enableSniffer) {
            sb.appendLine()
            sb.appendLine("sniffer:")
            sb.appendLine("  enable: true")
            sb.appendLine("  parse-pure-ip: true")
            sb.appendLine("  sniff:")
            sb.appendLine("    HTTP:")
            sb.appendLine("      ports: [80, 8080-8880]")
            sb.appendLine("      override-destination: true")
            sb.appendLine("    TLS:")
            sb.appendLine("      ports: [443, 8443]")
            sb.appendLine("    QUIC:")
            sb.appendLine("      ports: [443, 8443]")
        }

        // TUN block for Router (pure Mihomo), PC, and Phone
        val shouldIncludeTun = settings.enableTun && (isPhone || isPc || settings.target == ConfigTarget.ROUTER_MIHOMO)
        if (shouldIncludeTun) {
            sb.appendLine()
            sb.appendLine("tun:")
            sb.appendLine("  enable: true")
            sb.appendLine("  stack: ${settings.tunStack}")
            sb.appendLine("  auto-route: true")
            sb.appendLine("  auto-detect-interface: true")
            sb.appendLine("  strict-route: true")
            sb.appendLine("  dns-hijack:")
            sb.appendLine("    - any:53")
            sb.appendLine("    - tcp://any:53")
        }

        // DNS block
        if (settings.enableDns) {
            sb.appendLine()
            sb.appendLine("dns:")
            sb.appendLine("  enable: true")
            if (isRouter) {
                sb.appendLine("  listen: 0.0.0.0:1053")
            }
            sb.appendLine("  ipv6: ${settings.ipv6}")
            sb.appendLine("  enhanced-mode: ${settings.dnsEnhancedMode}")
            if (settings.dnsEnhancedMode == "fake-ip") {
                sb.appendLine("  fake-ip-range: 198.18.0.1/16")
                sb.appendLine("  fake-ip-filter:")
                sb.appendLine("    - '*.lan'")
                sb.appendLine("    - '*.local'")
                if (isPhone && settings.bsIncludeRuWhitelistDirect) {
                    sb.appendLine("    - '+.ru'")
                    sb.appendLine("    - '+.gosuslugi.ru'")
                }
            }
            sb.appendLine("  default-nameserver:")
            sb.appendLine("    - 77.88.8.8")
            sb.appendLine("    - 1.1.1.1")
            sb.appendLine("  nameserver:")
            if (isPhone && settings.bsIncludeRuWhitelistDirect) {
                sb.appendLine("    - https://dns.google/dns-query")
                sb.appendLine("    - https://cloudflare-dns.com/dns-query")
                sb.appendLine("  direct-nameserver:")
                sb.appendLine("    - https://common.dot.dns.yandex.net/dns-query")
                sb.appendLine("    - 77.88.8.8")
            } else {
                sb.appendLine("    - https://cloudflare-dns.com/dns-query")
                sb.appendLine("    - https://dns.google/dns-query")
            }
        }

        // Optional local 127.0.0.1 proxy-provider for Router targets
        val useLocalProvider = isRouter && settings.useLocalSubscriptionProvider
        if (useLocalProvider) {
            sb.appendLine()
            sb.appendLine("# Локальная подписка на роутере (не уходит во внешний интернет)")
            sb.appendLine("proxy-providers:")
            sb.appendLine("  local-sub:")
            sb.appendLine("    type: http")
            sb.appendLine("    url: ${yamlQuote(settings.localSubscriptionUrl.ifBlank { "http://127.0.0.1:8080/sub.yaml" })}")
            sb.appendLine("    path: ./proxy_providers/local-sub.yaml")
            sb.appendLine("    interval: 3600")
            sb.appendLine("    health-check:")
            sb.appendLine("      enable: true")
            sb.appendLine("      url: ${yamlQuote(settings.bsTestUrl)}")
            sb.appendLine("      interval: 300")
        }

        // Inline Proxies
        sb.appendLine()
        sb.appendLine("proxies:")
        if (activeNodes.isEmpty()) {
            sb.appendLine(
                if (useLocalProvider) "  # Узлы подтянутся из proxy-providers.local-sub (127.0.0.1)"
                else "  # Добавьте узлы (VLESS / HY2 / Trojan / JSON / Happ / INCY)"
            )
        } else {
            activeNodes.forEach { node ->
                appendProxyNode(sb, node, uniqueNames[node.id] ?: node.name, settings, isPhone)
            }
        }

        // Proxy Groups
        val groupNameByKey = activeSelectors.associate { it.groupKey to it.name }
        val mainFallbackTarget = when {
            isPhone && groupNameByKey.containsKey("bs_bypass") -> groupNameByKey["bs_bypass"]!!
            groupNameByKey.containsKey("main") -> groupNameByKey["main"]!!
            activeSelectors.firstOrNull { !it.isDirectGroup } != null ->
                activeSelectors.first { !it.isDirectGroup }.name
            else -> "DIRECT"
        }

        sb.appendLine()
        sb.appendLine("proxy-groups:")
        activeSelectors.forEach { group ->
            val proxiesList = resolveGroupProxies(
                group = group,
                activeNodes = activeNodes,
                bsNodes = bsNodes,
                uniqueNames = uniqueNames,
                groupNameByKey = groupNameByKey,
                isPhone = isPhone,
                routeSubSelectorsViaBs = settings.bsRouteSubSelectorsViaBs
            )

            sb.appendLine("  - name: ${yamlQuote(group.name)}")
            sb.appendLine("    type: ${group.type.yamlValue}")

            if (useLocalProvider && !group.isDirectGroup) {
                sb.appendLine("    use:")
                sb.appendLine("      - local-sub")
            }

            if (group.type == SelectorType.URL_TEST || group.type == SelectorType.FALLBACK) {
                val url = if (isPhone) settings.bsTestUrl else group.testUrl
                val interval = when {
                    isPhone && group.groupKey == "bs_auto" -> settings.bsAutoInterval
                    isPhone && group.groupKey == "bs_fallback" -> settings.bsFallbackInterval
                    else -> group.testInterval
                }
                sb.appendLine("    url: ${yamlQuote(url)}")
                sb.appendLine("    interval: $interval")
                if (group.type == SelectorType.URL_TEST) sb.appendLine("    tolerance: ${group.tolerance}")
                if (isPhone) sb.appendLine("    lazy: false")
            } else if (group.type == SelectorType.LOAD_BALANCE) {
                sb.appendLine("    url: ${yamlQuote(if (isPhone) settings.bsTestUrl else group.testUrl)}")
                sb.appendLine("    interval: ${group.testInterval}")
                sb.appendLine("    strategy: consistent-hashing")
            }

            if (proxiesList.isNotEmpty() || !useLocalProvider || group.isDirectGroup) {
                sb.appendLine("    proxies:")
                if (proxiesList.isEmpty()) {
                    sb.appendLine("      - DIRECT")
                } else {
                    proxiesList.forEach { sb.appendLine("      - ${yamlQuote(it)}") }
                }
            }
        }

        // Rules
        var ruleCount = 0
        sb.appendLine()
        sb.appendLine("rules:")
        val localRules = listOf(
            "IP-CIDR,127.0.0.0/8,DIRECT,no-resolve",
            "IP-CIDR,10.0.0.0/8,DIRECT,no-resolve",
            "IP-CIDR,172.16.0.0/12,DIRECT,no-resolve",
            "IP-CIDR,192.168.0.0/16,DIRECT,no-resolve"
        )
        sb.appendLine("  # Локальные сети")
        localRules.forEach {
            sb.appendLine("  - $it")
            ruleCount++
        }

        if (isRouterCombo) {
            sb.appendLine("  # В связке с MagiTrickle фильтрацию доменов делает MagiTrickle.")
            sb.appendLine("  # Весь трафик, попавший в redir-port Mihomo, идёт в основной селектор:")
            sb.appendLine("  - MATCH,$mainFallbackTarget")
            ruleCount++
        } else {
            activeSelectors.forEach { group ->
                val rules = group.rules.map { it.trim() }.filter { it.isNotEmpty() }
                if (rules.isNotEmpty()) {
                    sb.appendLine("  # ${group.name}")
                    rules.forEach { rawRule ->
                        sb.appendLine("  - ${formatRuleWithTarget(rawRule, group.name)}")
                        ruleCount++
                    }
                }
            }
            if (isPhone && settings.bsIncludeRuWhitelistDirect) {
                val ruGroupName = groupNameByKey["ru_direct"] ?: "DIRECT"
                sb.appendLine("  # Российские подсети (БС)")
                sb.appendLine("  - GEOSITE,category-gov-ru,$ruGroupName")
                sb.appendLine("  - GEOIP,RU,$ruGroupName,no-resolve")
                ruleCount += 2
            }
            sb.appendLine("  # Весь остальной трафик")
            sb.appendLine("  - MATCH,$mainFallbackTarget")
            ruleCount++
        }

        return (sb.toString().trimEnd() + "\n") to ruleCount
    }

    private fun buildJsonOutput(
        activeNodes: List<ProxyNode>,
        bsNodes: List<ProxyNode>,
        uniqueNames: Map<Long, String>,
        activeSelectors: List<SelectorGroup>,
        allSelectors: List<SelectorGroup>,
        settings: ProfileSettings,
        isPhone: Boolean,
        isRouter: Boolean,
        isRouterCombo: Boolean
    ): String {
        val mihomoJson = JSONObject().apply {
            put("mixed-port", settings.mixedPort)
            if (isRouter) {
                put("redir-port", settings.routerRedirPort)
                put("allow-lan", true)
                put("bind-address", "0.0.0.0")
            } else {
                put("allow-lan", settings.allowLan)
            }
            put("mode", "rule")
            put("log-level", settings.logLevel)
            put("ipv6", settings.ipv6)
            put("unified-delay", settings.unifiedDelay)
            put("tcp-concurrent", settings.tcpConcurrent)
            if (isPhone) {
                put("keep-alive-interval", settings.bsKeepAliveInterval)
                put("geodata-mode", settings.bsUseGeoData)
                if (settings.enableTlsFragment) put("tls-hello-fragment", true)
            }
            if (settings.enableController) {
                put("external-controller", if (isRouter) "0.0.0.0:9090" else settings.controllerAddress)
            }
            if (isRouter && settings.useLocalSubscriptionProvider) {
                put("proxy-providers", JSONObject().apply {
                    put("local-sub", JSONObject().apply {
                        put("type", "http")
                        put("url", settings.localSubscriptionUrl)
                        put("path", "./proxy_providers/local-sub.yaml")
                        put("interval", 3600)
                    })
                })
            }
            put("proxies", JSONArray().apply {
                activeNodes.forEach { n ->
                    put(JSONObject().apply {
                        put("name", uniqueNames[n.id] ?: n.name)
                        put("type", n.protocol.yamlType)
                        put("server", n.server)
                        put("port", n.port)
                        when (n.protocol) {
                            ProxyProtocol.VLESS -> {
                                put("uuid", n.secret)
                                put("network", n.network)
                                put("tls", n.tls)
                                if (n.sni.isNotBlank()) put("servername", n.sni)
                                if (n.flow.isNotBlank()) put("flow", n.flow)
                                if (isPhone && settings.enablePacketEncodingXudp) put("packet-encoding", "xudp")
                            }
                            ProxyProtocol.HY2 -> {
                                put("password", n.secret)
                                if (n.sni.isNotBlank()) put("sni", n.sni)
                                if (n.obfs.isNotBlank()) put("obfs", n.obfs)
                            }
                            ProxyProtocol.TROJAN -> {
                                put("password", n.secret)
                                if (n.sni.isNotBlank()) put("sni", n.sni)
                            }
                            ProxyProtocol.JSON_SS -> {
                                put("cipher", n.ssCipher.ifBlank { "aes-256-gcm" })
                                put("password", n.secret)
                            }
                        }
                    })
                }
            })
            val groupNameByKey = activeSelectors.associate { it.groupKey to it.name }
            put("proxy-groups", JSONArray().apply {
                activeSelectors.forEach { g ->
                    put(JSONObject().apply {
                        put("name", g.name)
                        put("type", g.type.yamlValue)
                        val resolved = resolveGroupProxies(
                            g, activeNodes, bsNodes, uniqueNames, groupNameByKey,
                            isPhone, settings.bsRouteSubSelectorsViaBs
                        )
                        put("proxies", JSONArray(resolved.ifEmpty { listOf("DIRECT") }))
                    })
                }
            })
            put("rules", JSONArray().apply {
                put("IP-CIDR,127.0.0.0/8,DIRECT,no-resolve")
                put("IP-CIDR,192.168.0.0/16,DIRECT,no-resolve")
                if (!isRouterCombo) {
                    activeSelectors.forEach { g ->
                        g.rules.forEach { r -> put(formatRuleWithTarget(r, g.name)) }
                    }
                }
                val fallback = if (isPhone) groupNameByKey["bs_bypass"] else groupNameByKey["main"]
                put("MATCH,${fallback ?: "DIRECT"}")
            })
        }

        return if (isRouterCombo) {
            val mtJson = MagiTrickleGenerator.generateJsonObject(allSelectors, settings)
            when (settings.routerBundlePart) {
                RouterBundlePart.MIHOMO -> mihomoJson.toString(2)
                RouterBundlePart.MAGITRICKLE -> mtJson.toString(2)
                RouterBundlePart.BOTH -> JSONObject().apply {
                    put("mihomo", mihomoJson)
                    put("magitrickle", mtJson)
                }.toString(2)
            }
        } else {
            mihomoJson.toString(2)
        }
    }

    private fun buildTxtOutput(
        activeNodes: List<ProxyNode>,
        mihomoYaml: String,
        magiTrickleYaml: String,
        activeSelectors: List<SelectorGroup>,
        settings: ProfileSettings,
        isRouterCombo: Boolean
    ): String {
        val sb = StringBuilder()
        sb.appendLine("CLASHFLOW EXPORT (${settings.target.titleRu})")
        sb.appendLine("====================================================")
        sb.appendLine("Активных узлов: ${activeNodes.size}")
        if (activeNodes.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("[СПИСОК УЗЛОВ]")
            activeNodes.forEachIndexed { idx, n ->
                val bsTag = if (n.isBsBypass) " [БС]" else ""
                sb.appendLine("${idx + 1}. ${n.name}$bsTag — ${n.protocol.label} ${n.server}:${n.port} (${n.network})")
            }
        }
        sb.appendLine()
        sb.appendLine("[СЕЛЕКТОРЫ]")
        activeSelectors.forEach { g ->
            sb.appendLine("- ${g.name} (${g.type.yamlValue}): ${g.rules.size} правил")
        }
        sb.appendLine()
        if (!isRouterCombo || settings.routerBundlePart != RouterBundlePart.MAGITRICKLE) {
            sb.appendLine("[MIHOMO CONFIG]")
            sb.appendLine(mihomoYaml.trimEnd())
            sb.appendLine()
        }
        if (isRouterCombo && settings.routerBundlePart != RouterBundlePart.MIHOMO) {
            sb.appendLine("[MAGITRICKLE CONFIG]")
            sb.appendLine(magiTrickleYaml.trimEnd())
        }
        return sb.toString().trimEnd() + "\n"
    }

    private fun resolveGroupProxies(
        group: SelectorGroup,
        activeNodes: List<ProxyNode>,
        bsNodes: List<ProxyNode>,
        uniqueNames: Map<Long, String>,
        groupNameByKey: Map<String, String>,
        isPhone: Boolean,
        routeSubSelectorsViaBs: Boolean
    ): List<String> {
        val out = linkedSetOf<String>()
        if (group.isDirectGroup && group.includeDirect) out.add("DIRECT")

        if (isPhone && routeSubSelectorsViaBs && !group.isDirectGroup && group.scope == SelectorScope.BOTH) {
            groupNameByKey["bs_bypass"]?.let { if (it != group.name) out.add(it) }
            groupNameByKey["bs_auto"]?.let { if (it != group.name) out.add(it) }
            groupNameByKey["bs_fallback"]?.let { if (it != group.name) out.add(it) }
        }

        group.includedGroupKeys.forEach { key ->
            val refName = groupNameByKey[key]
            if (refName != null && refName != group.name) out.add(refName)
        }

        when {
            group.selectedNodeIds.isNotEmpty() -> group.selectedNodeIds.forEach { uniqueNames[it]?.let(out::add) }
            group.onlyBsNodes -> {
                val pool = if (bsNodes.isNotEmpty()) bsNodes else activeNodes
                pool.forEach { uniqueNames[it.id]?.let(out::add) }
            }
            group.includeAllNodes -> {
                val ordered = if (isPhone) activeNodes.sortedByDescending { it.isBsBypass } else activeNodes
                ordered.forEach { uniqueNames[it.id]?.let(out::add) }
            }
        }

        if (group.includeDirect) out.add("DIRECT")
        if (group.includeReject) out.add("REJECT")
        return out.toList()
    }

    private fun appendProxyNode(
        sb: StringBuilder,
        node: ProxyNode,
        finalName: String,
        settings: ProfileSettings,
        isPhone: Boolean
    ) {
        sb.appendLine("  - name: ${yamlQuote(finalName)}")
        sb.appendLine("    type: ${node.protocol.yamlType}")
        sb.appendLine("    server: ${yamlQuote(node.server)}")
        sb.appendLine("    port: ${node.port}")

        when (node.protocol) {
            ProxyProtocol.VLESS -> {
                sb.appendLine("    uuid: ${yamlQuote(node.secret)}")
                sb.appendLine("    network: ${node.network}")
                sb.appendLine("    udp: true")
                if (isPhone && settings.enablePacketEncodingXudp) {
                    sb.appendLine("    packet-encoding: xudp")
                }
                if (node.tls) sb.appendLine("    tls: true")
                if (node.flow.isNotBlank()) sb.appendLine("    flow: ${node.flow}")
                if (node.sni.isNotBlank()) sb.appendLine("    servername: ${yamlQuote(node.sni)}")
                if (node.fingerprint.isNotBlank() && node.tls) {
                    sb.appendLine("    client-fingerprint: ${if (isPhone) settings.globalClientFingerprint.ifBlank { node.fingerprint } else node.fingerprint}")
                }
                if (node.skipCertVerify) sb.appendLine("    skip-cert-verify: true")
                if (isPhone && settings.enableEch && node.tls && node.realityPublicKey.isBlank()) {
                    sb.appendLine("    ech-opts:")
                    sb.appendLine("      enable: true")
                    if (settings.echCustomConfig.isNotBlank()) {
                        sb.appendLine("      config: ${yamlQuote(settings.echCustomConfig)}")
                    }
                }
                if (isPhone && settings.enableSmux && node.flow.isBlank()) {
                    sb.appendLine("    smux:")
                    sb.appendLine("      enabled: true")
                    sb.appendLine("      protocol: ${settings.smuxProtocol}")
                    sb.appendLine("      max-connections: ${settings.smuxMaxConnections}")
                }
                appendAlpn(sb, node.alpn)
                if (node.realityPublicKey.isNotBlank()) {
                    sb.appendLine("    reality-opts:")
                    sb.appendLine("      public-key: ${yamlQuote(node.realityPublicKey)}")
                    if (node.realityShortId.isNotBlank()) sb.appendLine("      short-id: ${yamlQuote(node.realityShortId)}")
                    if (node.realitySpiderX.isNotBlank()) sb.appendLine("      spider-x: ${yamlQuote(node.realitySpiderX)}")
                }
                appendTransportOpts(sb, node)
            }
            ProxyProtocol.HY2 -> {
                sb.appendLine("    password: ${yamlQuote(node.secret)}")
                if (node.hy2Ports.isNotBlank()) sb.appendLine("    ports: ${yamlQuote(node.hy2Ports)}")
                if (node.sni.isNotBlank()) sb.appendLine("    sni: ${yamlQuote(node.sni)}")
                if (node.skipCertVerify) sb.appendLine("    skip-cert-verify: true")
                if (node.obfs.isNotBlank()) {
                    sb.appendLine("    obfs: ${node.obfs}")
                    if (node.obfsPassword.isNotBlank()) sb.appendLine("    obfs-password: ${yamlQuote(node.obfsPassword)}")
                }
                if (node.upMbps != null) sb.appendLine("    up: \"${node.upMbps} Mbps\"")
                if (node.downMbps != null) sb.appendLine("    down: \"${node.downMbps} Mbps\"")
                if (node.pinSha256.isNotBlank()) sb.appendLine("    fingerprint: ${yamlQuote(node.pinSha256)}")
                appendAlpn(sb, node.alpn)
            }
            ProxyProtocol.TROJAN -> {
                sb.appendLine("    password: ${yamlQuote(node.secret)}")
                sb.appendLine("    udp: true")
                if (node.sni.isNotBlank()) sb.appendLine("    sni: ${yamlQuote(node.sni)}")
                if (node.fingerprint.isNotBlank()) {
                    sb.appendLine("    client-fingerprint: ${if (isPhone) settings.globalClientFingerprint.ifBlank { node.fingerprint } else node.fingerprint}")
                }
                if (node.skipCertVerify) sb.appendLine("    skip-cert-verify: true")
                if (isPhone && settings.enableEch && node.tls) {
                    sb.appendLine("    ech-opts:")
                    sb.appendLine("      enable: true")
                }
                appendAlpn(sb, node.alpn)
                if (node.network != "tcp") {
                    sb.appendLine("    network: ${node.network}")
                    appendTransportOpts(sb, node)
                }
            }
            ProxyProtocol.JSON_SS -> {
                sb.appendLine("    cipher: ${node.ssCipher.ifBlank { "aes-256-gcm" }}")
                sb.appendLine("    password: ${yamlQuote(node.secret)}")
                sb.appendLine("    udp: true")
            }
        }
    }

    private fun appendTransportOpts(sb: StringBuilder, node: ProxyNode) {
        when (node.network) {
            "ws", "httpupgrade" -> {
                sb.appendLine("    ws-opts:")
                sb.appendLine("      path: ${yamlQuote(node.wsPath.ifBlank { "/" })}")
                if (node.wsHost.isNotBlank()) {
                    sb.appendLine("      headers:")
                    sb.appendLine("        Host: ${yamlQuote(node.wsHost)}")
                }
                if (node.network == "httpupgrade") sb.appendLine("      v2ray-http-upgrade: true")
            }
            "xhttp" -> {
                sb.appendLine("    xhttp-opts:")
                sb.appendLine("      path: ${yamlQuote(node.wsPath.ifBlank { "/" })}")
                if (node.wsHost.isNotBlank()) sb.appendLine("      host: ${yamlQuote(node.wsHost)}")
                sb.appendLine("      mode: auto")
            }
            "grpc" -> {
                if (node.grpcServiceName.isNotBlank()) {
                    sb.appendLine("    grpc-opts:")
                    sb.appendLine("      grpc-service-name: ${yamlQuote(node.grpcServiceName)}")
                }
            }
        }
    }

    private fun appendAlpn(sb: StringBuilder, alpnCsv: String) {
        val list = alpnCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (list.isNotEmpty()) {
            sb.appendLine("    alpn:")
            list.forEach { sb.appendLine("      - ${yamlQuote(it)}") }
        }
    }

    private fun formatRuleWithTarget(rawRule: String, targetName: String): String {
        val parts = rawRule.split(",").map { it.trim() }
        if (parts.isEmpty()) return rawRule
        val knownPrefixes = setOf(
            "DOMAIN", "DOMAIN-SUFFIX", "DOMAIN-KEYWORD", "DOMAIN-REGEX",
            "IP-CIDR", "IP-CIDR6", "GEOIP", "GEOSITE", "DST-PORT", "PROCESS-NAME"
        )
        val first = parts[0].uppercase()
        if (first in knownPrefixes && parts.size >= 2) {
            val trailing = parts.drop(2).filter { it.equals("no-resolve", ignoreCase = true) }
            return if (trailing.isNotEmpty()) {
                "$first,${parts[1]},$targetName,${trailing.joinToString(",")}"
            } else {
                "$first,${parts[1]},$targetName"
            }
        }
        val bare = rawRule.trim().removePrefix("*.").removePrefix("https://").removePrefix("http://").substringBefore("/")
        return "DOMAIN-SUFFIX,$bare,$targetName"
    }

    internal fun yamlQuote(value: String): String {
        val escaped = value.replace("\\", "\\\\").replace("\"", "\\\"")
        return "\"$escaped\""
    }
}
