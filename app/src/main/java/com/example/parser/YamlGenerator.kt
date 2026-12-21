package com.example.parser

import com.example.model.ProfileSettings
import com.example.model.ProxyNode
import com.example.model.ProxyProtocol
import com.example.model.SelectorGroup
import com.example.model.SelectorScope
import com.example.model.SelectorType
import com.example.model.YamlOutputMode
import com.example.model.YamlValidationReport

object YamlGenerator {

    fun generate(
        nodes: List<ProxyNode>,
        selectors: List<SelectorGroup>,
        settings: ProfileSettings
    ): YamlValidationReport {
        val activeNodes = nodes.filter { it.isSelected }
        val bsNodes = activeNodes.filter { it.isBsBypass }
        val isMobile = settings.outputMode == YamlOutputMode.MOBILE_BS

        val warnings = mutableListOf<String>()
        if (activeNodes.isEmpty()) {
            warnings.add("Не выбран ни один прокси-узел. Добавьте или отметьте узлы на вкладке «Узлы».")
        }
        if (isMobile && bsNodes.isEmpty() && activeNodes.isNotEmpty()) {
            warnings.add("Нет узлов с меткой «БС». В БС-селекторы временно добавлены все активные узлы.")
        }

        // Deduplicate proxy names for YAML safety
        val nameCounter = mutableMapOf<String, Int>()
        val nodeById = mutableMapOf<Long, ProxyNode>()
        val uniqueNames = mutableMapOf<Long, String>()
        activeNodes.forEach { node ->
            val idx = nameCounter.getOrDefault(node.name, 0)
            nameCounter[node.name] = idx + 1
            val finalName = if (idx == 0) node.name else "${node.name} #${idx + 1}"
            uniqueNames[node.id] = finalName
            nodeById[node.id] = node
        }

        val activeSelectors = selectors
            .filter { it.isEnabled }
            .filter {
                when {
                    isMobile -> it.scope == SelectorScope.MOBILE_BS || it.scope == SelectorScope.BOTH
                    else -> it.scope == SelectorScope.STANDARD || it.scope == SelectorScope.BOTH
                }
            }
            .sortedBy { it.sortOrder }

        val sb = StringBuilder()

        // Header comment
        sb.appendLine("# ╔══════════════════════════════════════════════════════╗")
        if (isMobile) {
            sb.appendLine("# ║  ClashFlow • Мобильная сборка (БС-Monitor / Mihomo)  ║")
        } else {
            sb.appendLine("# ║  ClashFlow • Стандартная сборка (Clash / Mihomo)     ║")
        }
        sb.appendLine("# ╚══════════════════════════════════════════════════════╝")
        sb.appendLine()

        // Base core settings
        sb.appendLine("mixed-port: ${settings.mixedPort}")
        sb.appendLine("allow-lan: ${settings.allowLan}")
        sb.appendLine("mode: rule")
        sb.appendLine("log-level: ${settings.logLevel}")
        sb.appendLine("ipv6: ${settings.ipv6}")
        sb.appendLine("unified-delay: ${settings.unifiedDelay}")
        sb.appendLine("tcp-concurrent: ${settings.tcpConcurrent}")
        if (settings.globalClientFingerprint.isNotBlank()) {
            sb.appendLine("global-client-fingerprint: ${settings.globalClientFingerprint}")
        }
        if (isMobile) {
            sb.appendLine("keep-alive-interval: ${settings.bsKeepAliveInterval}")
            sb.appendLine("disable-keep-alive: false")
            sb.appendLine("geodata-mode: ${settings.bsUseGeoData}")
            sb.appendLine("find-process-mode: strict")
        }

        if (settings.enableController) {
            sb.appendLine()
            sb.appendLine("# API для мониторинга (MetaCubeXD / Yacd / Zashboard)")
            sb.appendLine("external-controller: ${yamlQuote(settings.controllerAddress)}")
            if (settings.controllerSecret.isNotBlank()) {
                sb.appendLine("secret: ${yamlQuote(settings.controllerSecret)}")
            }
        }

        // Sniffer block (important for TLS/QUIC domain matching on mobile)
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

        // TUN block for mobile Android clients
        if (isMobile && settings.enableTun) {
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
            sb.appendLine("  ipv6: ${settings.ipv6}")
            sb.appendLine("  enhanced-mode: ${settings.dnsEnhancedMode}")
            if (settings.dnsEnhancedMode == "fake-ip") {
                sb.appendLine("  fake-ip-range: 198.18.0.1/16")
                sb.appendLine("  fake-ip-filter:")
                sb.appendLine("    - '*.lan'")
                sb.appendLine("    - '*.local'")
                if (isMobile && settings.bsIncludeRuWhitelistDirect) {
                    sb.appendLine("    - '+.ru'")
                    sb.appendLine("    - '+.gosuslugi.ru'")
                }
            }
            sb.appendLine("  default-nameserver:")
            sb.appendLine("    - 77.88.8.8")
            sb.appendLine("    - 1.1.1.1")
            sb.appendLine("  nameserver:")
            if (isMobile && settings.bsIncludeRuWhitelistDirect) {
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

        // Proxies
        sb.appendLine()
        sb.appendLine("proxies:")
        if (activeNodes.isEmpty()) {
            sb.appendLine("  # Добавьте узлы (VLESS / HY2 / Trojan / JSON)")
        } else {
            activeNodes.forEach { node ->
                val nodeName = uniqueNames[node.id] ?: node.name
                appendProxyNode(sb, node, nodeName)
            }
        }

        // Proxy Groups (Selectors)
        val groupNameByKey = activeSelectors.associate { it.groupKey to it.name }
        val mainFallbackTarget = when {
            isMobile && groupNameByKey.containsKey("bs_bypass") -> groupNameByKey["bs_bypass"]!!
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
                isMobile = isMobile,
                routeSubSelectorsViaBs = settings.bsRouteSubSelectorsViaBs
            )

            sb.appendLine("  - name: ${yamlQuote(group.name)}")
            sb.appendLine("    type: ${group.type.yamlValue}")

            if (group.type == SelectorType.URL_TEST || group.type == SelectorType.FALLBACK) {
                val url = if (isMobile) settings.bsTestUrl else group.testUrl
                val interval = when {
                    isMobile && group.groupKey == "bs_auto" -> settings.bsAutoInterval
                    isMobile && group.groupKey == "bs_fallback" -> settings.bsFallbackInterval
                    else -> group.testInterval
                }
                sb.appendLine("    url: ${yamlQuote(url)}")
                sb.appendLine("    interval: $interval")
                if (group.type == SelectorType.URL_TEST) {
                    sb.appendLine("    tolerance: ${group.tolerance}")
                }
                if (isMobile) {
                    sb.appendLine("    lazy: false")
                }
            } else if (group.type == SelectorType.LOAD_BALANCE) {
                val url = if (isMobile) settings.bsTestUrl else group.testUrl
                sb.appendLine("    url: ${yamlQuote(url)}")
                sb.appendLine("    interval: ${group.testInterval}")
                sb.appendLine("    strategy: consistent-hashing")
            }

            sb.appendLine("    proxies:")
            if (proxiesList.isEmpty()) {
                sb.appendLine("      - DIRECT")
            } else {
                proxiesList.forEach { target ->
                    sb.appendLine("      - ${yamlQuote(target)}")
                }
            }
        }

        // Rules
        var ruleCount = 0
        sb.appendLine()
        sb.appendLine("rules:")

        // Local networks always direct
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

        // Mobile BS-Monitor whitelist direct rules first if enabled
        if (isMobile && settings.bsIncludeRuWhitelistDirect && !groupNameByKey.containsKey("ru_direct")) {
            sb.appendLine("  # Белые списки БС (прямой доступ)")
            listOf(
                "GEOSITE,category-gov-ru,DIRECT",
                "GEOIP,RU,DIRECT,no-resolve"
            ).forEach {
                sb.appendLine("  - $it")
                ruleCount++
            }
        }

        // Group rules
        activeSelectors.forEach { group ->
            val rules = group.rules.map { it.trim() }.filter { it.isNotEmpty() }
            if (rules.isNotEmpty()) {
                sb.appendLine("  # ${group.name}")
                rules.forEach { rawRule ->
                    val formatted = formatRuleWithTarget(rawRule, group.name)
                    sb.appendLine("  - $formatted")
                    ruleCount++
                }
            }
        }

        // Optional mobile GeoIP fallback for RU direct
        if (isMobile && settings.bsIncludeRuWhitelistDirect) {
            val ruGroupName = groupNameByKey["ru_direct"] ?: "DIRECT"
            sb.appendLine("  # Российские подсети (БС)")
            sb.appendLine("  - GEOSITE,category-gov-ru,$ruGroupName")
            sb.appendLine("  - GEOIP,RU,$ruGroupName,no-resolve")
            ruleCount += 2
        }

        // Final catch-all MATCH
        sb.appendLine("  # Весь остальной трафик")
        sb.appendLine("  - MATCH,$mainFallbackTarget")
        ruleCount++

        val yaml = sb.toString().trimEnd() + "\n"
        return YamlValidationReport(
            yaml = yaml,
            activeNodeCount = activeNodes.size,
            bsNodeCount = bsNodes.size,
            activeSelectorCount = activeSelectors.size,
            ruleCount = ruleCount,
            lineCount = yaml.lines().size,
            warnings = warnings
        )
    }

    private fun resolveGroupProxies(
        group: SelectorGroup,
        activeNodes: List<ProxyNode>,
        bsNodes: List<ProxyNode>,
        uniqueNames: Map<Long, String>,
        groupNameByKey: Map<String, String>,
        isMobile: Boolean,
        routeSubSelectorsViaBs: Boolean
    ): List<String> {
        val out = linkedSetOf<String>()

        if (group.isDirectGroup) {
            if (group.includeDirect) out.add("DIRECT")
        }

        // In Mobile BS mode, non-BS routing selectors (AI, YouTube, Messengers, etc.)
        // prioritize БС-Обход / БС-Авто / БС-Резерв first when enabled
        if (isMobile && routeSubSelectorsViaBs && !group.isDirectGroup && group.scope == SelectorScope.BOTH) {
            groupNameByKey["bs_bypass"]?.let { if (it != group.name) out.add(it) }
            groupNameByKey["bs_auto"]?.let { if (it != group.name) out.add(it) }
            groupNameByKey["bs_fallback"]?.let { if (it != group.name) out.add(it) }
        }

        // Explicitly nested selector groups
        group.includedGroupKeys.forEach { key ->
            val refName = groupNameByKey[key]
            if (refName != null && refName != group.name) {
                out.add(refName)
            }
        }

        // Direct explicit node selection vs includeAll / onlyBs
        when {
            group.selectedNodeIds.isNotEmpty() -> {
                group.selectedNodeIds.forEach { id ->
                    uniqueNames[id]?.let { out.add(it) }
                }
            }
            group.onlyBsNodes -> {
                val pool = if (bsNodes.isNotEmpty()) bsNodes else activeNodes
                pool.forEach { uniqueNames[it.id]?.let(out::add) }
            }
            group.includeAllNodes -> {
                // Prioritize BS-tagged nodes on top in mobile mode
                val ordered = if (isMobile) {
                    activeNodes.sortedByDescending { it.isBsBypass }
                } else {
                    activeNodes
                }
                ordered.forEach { uniqueNames[it.id]?.let(out::add) }
            }
        }

        if (group.includeDirect) out.add("DIRECT")
        if (group.includeReject) out.add("REJECT")

        return out.toList()
    }

    private fun appendProxyNode(sb: StringBuilder, node: ProxyNode, finalName: String) {
        sb.appendLine("  - name: ${yamlQuote(finalName)}")
        sb.appendLine("    type: ${node.protocol.yamlType}")
        sb.appendLine("    server: ${yamlQuote(node.server)}")
        sb.appendLine("    port: ${node.port}")

        when (node.protocol) {
            ProxyProtocol.VLESS -> {
                sb.appendLine("    uuid: ${yamlQuote(node.secret)}")
                sb.appendLine("    network: ${node.network}")
                sb.appendLine("    udp: true")
                if (node.tls) {
                    sb.appendLine("    tls: true")
                }
                if (node.flow.isNotBlank()) {
                    sb.appendLine("    flow: ${node.flow}")
                }
                if (node.sni.isNotBlank()) {
                    sb.appendLine("    servername: ${yamlQuote(node.sni)}")
                }
                if (node.fingerprint.isNotBlank() && node.tls) {
                    sb.appendLine("    client-fingerprint: ${node.fingerprint}")
                }
                if (node.skipCertVerify) {
                    sb.appendLine("    skip-cert-verify: true")
                }
                appendAlpn(sb, node.alpn)
                if (node.realityPublicKey.isNotBlank()) {
                    sb.appendLine("    reality-opts:")
                    sb.appendLine("      public-key: ${yamlQuote(node.realityPublicKey)}")
                    if (node.realityShortId.isNotBlank()) {
                        sb.appendLine("      short-id: ${yamlQuote(node.realityShortId)}")
                    }
                    if (node.realitySpiderX.isNotBlank()) {
                        sb.appendLine("      spider-x: ${yamlQuote(node.realitySpiderX)}")
                    }
                }
                appendTransportOpts(sb, node)
            }
            ProxyProtocol.HY2 -> {
                sb.appendLine("    password: ${yamlQuote(node.secret)}")
                if (node.hy2Ports.isNotBlank()) {
                    sb.appendLine("    ports: ${yamlQuote(node.hy2Ports)}")
                }
                if (node.sni.isNotBlank()) {
                    sb.appendLine("    sni: ${yamlQuote(node.sni)}")
                }
                if (node.skipCertVerify) {
                    sb.appendLine("    skip-cert-verify: true")
                }
                if (node.obfs.isNotBlank()) {
                    sb.appendLine("    obfs: ${node.obfs}")
                    if (node.obfsPassword.isNotBlank()) {
                        sb.appendLine("    obfs-password: ${yamlQuote(node.obfsPassword)}")
                    }
                }
                if (node.upMbps != null) {
                    sb.appendLine("    up: \"${node.upMbps} Mbps\"")
                }
                if (node.downMbps != null) {
                    sb.appendLine("    down: \"${node.downMbps} Mbps\"")
                }
                if (node.pinSha256.isNotBlank()) {
                    sb.appendLine("    fingerprint: ${yamlQuote(node.pinSha256)}")
                }
                appendAlpn(sb, node.alpn)
            }
            ProxyProtocol.TROJAN -> {
                sb.appendLine("    password: ${yamlQuote(node.secret)}")
                sb.appendLine("    udp: true")
                if (node.sni.isNotBlank()) {
                    sb.appendLine("    sni: ${yamlQuote(node.sni)}")
                }
                if (node.fingerprint.isNotBlank()) {
                    sb.appendLine("    client-fingerprint: ${node.fingerprint}")
                }
                if (node.skipCertVerify) {
                    sb.appendLine("    skip-cert-verify: true")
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
                if (node.network == "httpupgrade") {
                    sb.appendLine("      v2ray-http-upgrade: true")
                }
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
            val type = first
            val value = parts[1]
            val trailing = parts.drop(2).filter {
                it.equals("no-resolve", ignoreCase = true)
            }
            return if (trailing.isNotEmpty()) {
                "$type,$value,$targetName,${trailing.joinToString(",")}"
            } else {
                "$type,$value,$targetName"
            }
        }
        // User typed a bare domain like "openai.com" -> treat as DOMAIN-SUFFIX
        val bare = rawRule.trim().removePrefix("*.").removePrefix("https://").removePrefix("http://").substringBefore("/")
        return "DOMAIN-SUFFIX,$bare,$targetName"
    }

    internal fun yamlQuote(value: String): String {
        val escaped = value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        return "\"$escaped\""
    }
}
