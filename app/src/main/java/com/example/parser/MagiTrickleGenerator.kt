package com.example.parser

import com.example.model.ProfileSettings
import com.example.model.SelectorGroup
import com.example.model.SelectorScope
import org.json.JSONArray
import org.json.JSONObject

data class MagiTrickleRule(
    val type: String, // namespace, domain, wildcard, subnet
    val pattern: String,
    val group: String // vpn or direct
)

object MagiTrickleGenerator {

    fun generateRules(
        selectors: List<SelectorGroup>,
        includeRuDirect: Boolean = true
    ): List<MagiTrickleRule> {
        val out = linkedSetOf<MagiTrickleRule>()
        val activeSelectors = selectors
            .filter { it.isEnabled }
            .filter { it.scope == SelectorScope.STANDARD || it.scope == SelectorScope.BOTH }
            .sortedBy { it.sortOrder }

        activeSelectors.forEach { group ->
            val targetGroup = if (group.isDirectGroup) "direct" else "vpn"
            group.rules.map { it.trim() }.filter { it.isNotEmpty() }.forEach { raw ->
                convertRuleToMagiTrickle(raw, targetGroup)?.let(out::add)
            }
        }

        if (includeRuDirect) {
            out.add(MagiTrickleRule("namespace", "gosuslugi.ru", "direct"))
            out.add(MagiTrickleRule("namespace", "yandex.ru", "direct"))
            out.add(MagiTrickleRule("subnet", "192.168.0.0/16", "direct"))
            out.add(MagiTrickleRule("subnet", "10.0.0.0/8", "direct"))
        }

        return out.toList()
    }

    fun generateYaml(
        selectors: List<SelectorGroup>,
        settings: ProfileSettings
    ): String {
        val rules = generateRules(selectors, settings.bsIncludeRuWhitelistDirect)
        val sb = StringBuilder()
        sb.appendLine("# ╔══════════════════════════════════════════════════════╗")
        sb.appendLine("# ║  ClashFlow • MagiTrickle (OpenWrt / Keenetic Entware)║")
        sb.appendLine("# ╚══════════════════════════════════════════════════════╝")
        sb.appendLine()
        sb.appendLine("app:")
        sb.appendLine("  dnsProxy:")
        sb.appendLine("    enabled: true")
        sb.appendLine("    listenPort: ${settings.magiTrickleDnsPort}")
        sb.appendLine("    upstream:")
        sb.appendLine("      address: \"${settings.magiTrickleUpstreamDns}\"")
        sb.appendLine("      port: 53")
        sb.appendLine("    fakeIP:")
        sb.appendLine("      enabled: ${settings.magiTrickleFakeIp}")
        sb.appendLine()
        sb.appendLine("groups:")
        sb.appendLine("  - name: \"vpn\"")
        sb.appendLine("    interface: \"${settings.routerInterfaceName}\"")
        sb.appendLine("    enabled: true")
        sb.appendLine("    description: \"Трафик через Mihomo\"")
        sb.appendLine("  - name: \"direct\"")
        sb.appendLine("    interface: \"direct\"")
        sb.appendLine("    enabled: true")
        sb.appendLine("    description: \"Прямой выход мимо прокси\"")
        sb.appendLine()
        sb.appendLine("rules:")
        rules.forEach { rule ->
            sb.appendLine("  - type: ${rule.type}")
            sb.appendLine("    pattern: \"${rule.pattern}\"")
            sb.appendLine("    group: \"${rule.group}\"")
        }
        return sb.toString().trimEnd() + "\n"
    }

    fun generateJsonObject(
        selectors: List<SelectorGroup>,
        settings: ProfileSettings
    ): JSONObject {
        val rules = generateRules(selectors, settings.bsIncludeRuWhitelistDirect)
        return JSONObject().apply {
            put("app", JSONObject().apply {
                put("dnsProxy", JSONObject().apply {
                    put("enabled", true)
                    put("listenPort", settings.magiTrickleDnsPort)
                    put("upstream", JSONObject().apply {
                        put("address", settings.magiTrickleUpstreamDns)
                        put("port", 53)
                    })
                    put("fakeIP", JSONObject().apply {
                        put("enabled", settings.magiTrickleFakeIp)
                    })
                })
            })
            put("groups", JSONArray().apply {
                put(JSONObject().apply {
                    put("name", "vpn")
                    put("interface", settings.routerInterfaceName)
                    put("enabled", true)
                    put("description", "Трафик через Mihomo")
                })
                put(JSONObject().apply {
                    put("name", "direct")
                    put("interface", "direct")
                    put("enabled", true)
                    put("description", "Прямой выход мимо прокси")
                })
            })
            put("rules", JSONArray().apply {
                rules.forEach { r ->
                    put(JSONObject().apply {
                        put("type", r.type)
                        put("pattern", r.pattern)
                        put("group", r.group)
                    })
                }
            })
        }
    }

    private fun convertRuleToMagiTrickle(raw: String, group: String): MagiTrickleRule? {
        val parts = raw.split(",").map { it.trim() }
        if (parts.isEmpty()) return null
        val prefix = parts[0].uppercase()
        return when {
            prefix == "DOMAIN-SUFFIX" && parts.size >= 2 ->
                MagiTrickleRule("namespace", parts[1].removePrefix("*."), group)
            prefix == "DOMAIN" && parts.size >= 2 ->
                MagiTrickleRule("domain", parts[1], group)
            prefix == "DOMAIN-KEYWORD" && parts.size >= 2 ->
                MagiTrickleRule("wildcard", "*${parts[1]}*", group)
            (prefix == "IP-CIDR" || prefix == "IP-CIDR6") && parts.size >= 2 ->
                MagiTrickleRule("subnet", parts[1], group)
            prefix == "GEOSITE" || prefix == "GEOIP" -> null
            raw.contains(".") && !raw.contains(",") ->
                MagiTrickleRule("namespace", raw.removePrefix("*.").substringBefore("/"), group)
            else -> null
        }
    }
}
