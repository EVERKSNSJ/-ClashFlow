package com.example.parser

import com.example.model.ParseImportResult
import com.example.model.ProxyNode
import com.example.model.ProxyProtocol
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

object ProxyParser {

    fun parseInput(rawText: String): ParseImportResult {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return ParseImportResult(emptyList(), 0, listOf("Пустой ввод"))
        }

        // Try JSON first (Xray / V2Ray / sing-box outbound object or array or full config)
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            val jsonResult = parseJsonConfig(trimmed)
            if (jsonResult.nodes.isNotEmpty() || jsonResult.errors.isNotEmpty()) {
                return jsonResult
            }
        }

        // Try Base64 subscription decode if no scheme markers appear directly
        val expandedText = if (
            !trimmed.contains("vless://", ignoreCase = true) &&
            !trimmed.contains("hy2://", ignoreCase = true) &&
            !trimmed.contains("hysteria2://", ignoreCase = true) &&
            !trimmed.contains("trojan://", ignoreCase = true)
        ) {
            tryDecodeBase64(trimmed) ?: trimmed
        } else {
            trimmed
        }

        val lines = expandedText
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }

        val nodes = mutableListOf<ProxyNode>()
        val errors = mutableListOf<String>()
        var skipped = 0

        for (line in lines) {
            when {
                line.startsWith("vless://", ignoreCase = true) -> {
                    parseVless(line)?.let { nodes.add(it) } ?: run {
                        skipped++
                        errors.add("Не удалось разобрать VLESS: ${line.take(42)}...")
                    }
                }
                line.startsWith("hy2://", ignoreCase = true) ||
                    line.startsWith("hysteria2://", ignoreCase = true) -> {
                    parseHysteria2(line)?.let { nodes.add(it) } ?: run {
                        skipped++
                        errors.add("Не удалось разобрать HY2: ${line.take(42)}...")
                    }
                }
                line.startsWith("trojan://", ignoreCase = true) -> {
                    parseTrojan(line)?.let { nodes.add(it) } ?: run {
                        skipped++
                        errors.add("Не удалось разобрать Trojan: ${line.take(42)}...")
                    }
                }
                line.startsWith("{") || line.startsWith("[") -> {
                    val res = parseJsonConfig(line)
                    nodes.addAll(res.nodes)
                    skipped += res.skippedCount
                    errors.addAll(res.errors)
                }
                else -> {
                    skipped++
                }
            }
        }

        if (nodes.isEmpty() && errors.isEmpty()) {
            errors.add("Поддерживаемые ссылки (vless://, hy2://, trojan://) или JSON не найдены")
        }

        return ParseImportResult(
            nodes = deduplicateParsedNames(nodes),
            skippedCount = skipped,
            errors = errors
        )
    }

    private fun tryDecodeBase64(input: String): String? {
        return try {
            val clean = input.replace("\\s+".toRegex(), "")
            if (clean.length < 16 || !clean.matches(Regex("^[A-Za-z0-9+/=_-]+$"))) return null
            val padded = when (clean.length % 4) {
                2 -> "$clean=="
                3 -> "$clean="
                else -> clean
            }
            val normalized = padded.replace('-', '+').replace('_', '/')
            val decoded = String(Base64.getDecoder().decode(normalized), StandardCharsets.UTF_8)
            if (
                decoded.contains("vless://", ignoreCase = true) ||
                decoded.contains("hy2://", ignoreCase = true) ||
                decoded.contains("hysteria2://", ignoreCase = true) ||
                decoded.contains("trojan://", ignoreCase = true)
            ) {
                decoded
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseVless(raw: String): ProxyNode? {
        val parsed = splitUriParts(raw) ?: return null
        val uuid = parsed.userInfo.ifBlank { return null }
        val host = parsed.host.ifBlank { return null }
        val port = parsed.port ?: 443
        val q = parsed.query
        val security = q["security"]?.lowercase() ?: "none"
        val isTls = security == "tls" || security == "reality"
        val network = normalizeNetwork(q["type"] ?: q["net"] ?: "tcp")
        val sni = q["sni"] ?: q["peer"] ?: ""
        val alpn = q["alpn"] ?: ""
        val fp = q["fp"] ?: "chrome"
        val pbk = q["pbk"] ?: ""
        val sid = q["sid"] ?: ""
        val spx = q["spx"] ?: ""
        val flow = q["flow"] ?: ""
        val wsPath = q["path"] ?: ""
        val wsHost = q["host"] ?: ""
        val grpcService = q["serviceName"] ?: q["servicename"] ?: q["service"] ?: ""
        val skipCert = parseBool(q["allowInsecure"] ?: q["insecure"] ?: "0")
        val name = parsed.fragment.ifBlank { "VLESS $host:$port" }

        return ProxyNode(
            name = name.trim(),
            protocol = ProxyProtocol.VLESS,
            server = host,
            port = port,
            secret = uuid,
            sni = sni,
            network = network,
            tls = isTls,
            realityPublicKey = pbk,
            realityShortId = sid,
            realitySpiderX = spx,
            flow = flow,
            fingerprint = fp,
            alpn = alpn,
            wsPath = wsPath,
            wsHost = wsHost,
            grpcServiceName = grpcService,
            skipCertVerify = skipCert,
            sourceFormat = "URI",
            rawInput = raw,
            isBsBypass = autoDetectBsHint(name, sni, wsHost, network)
        )
    }

    internal fun parseHysteria2(raw: String): ProxyNode? {
        val parsed = splitUriParts(raw) ?: return null
        val password = parsed.userInfo.ifBlank { return null }
        val host = parsed.host.ifBlank { return null }
        val port = parsed.port ?: 443
        val q = parsed.query
        val sni = q["sni"] ?: q["peer"] ?: ""
        val insecure = parseBool(q["insecure"] ?: q["allowInsecure"] ?: "0")
        val obfs = q["obfs"] ?: ""
        val obfsPassword = q["obfs-password"] ?: q["obfs_password"] ?: ""
        val pinSha256 = q["pinSHA256"] ?: q["pinsha256"] ?: ""
        val alpn = q["alpn"] ?: ""
        val ports = q["mport"] ?: q["ports"] ?: ""
        val up = q["upmbps"]?.filter { it.isDigit() }?.toIntOrNull()
        val down = q["downmbps"]?.filter { it.isDigit() }?.toIntOrNull()
        val name = parsed.fragment.ifBlank { "HY2 $host:$port" }

        return ProxyNode(
            name = name.trim(),
            protocol = ProxyProtocol.HY2,
            server = host,
            port = port,
            secret = password,
            sni = sni,
            network = "udp",
            tls = true,
            alpn = alpn,
            obfs = obfs,
            obfsPassword = obfsPassword,
            upMbps = up,
            downMbps = down,
            hy2Ports = ports,
            pinSha256 = pinSha256,
            skipCertVerify = insecure,
            sourceFormat = "URI",
            rawInput = raw,
            isBsBypass = autoDetectBsHint(name, sni, "", "udp")
        )
    }

    internal fun parseTrojan(raw: String): ProxyNode? {
        val parsed = splitUriParts(raw) ?: return null
        val password = parsed.userInfo.ifBlank { return null }
        val host = parsed.host.ifBlank { return null }
        val port = parsed.port ?: 443
        val q = parsed.query
        val network = normalizeNetwork(q["type"] ?: q["net"] ?: "tcp")
        val sni = q["sni"] ?: q["peer"] ?: q["host"] ?: ""
        val alpn = q["alpn"] ?: ""
        val fp = q["fp"] ?: "chrome"
        val wsPath = q["path"] ?: ""
        val wsHost = q["host"] ?: ""
        val grpcService = q["serviceName"] ?: q["servicename"] ?: ""
        val skipCert = parseBool(q["allowInsecure"] ?: q["insecure"] ?: "0")
        val name = parsed.fragment.ifBlank { "Trojan $host:$port" }

        return ProxyNode(
            name = name.trim(),
            protocol = ProxyProtocol.TROJAN,
            server = host,
            port = port,
            secret = password,
            sni = sni,
            network = network,
            tls = (q["security"]?.lowercase() ?: "tls") != "none",
            fingerprint = fp,
            alpn = alpn,
            wsPath = wsPath,
            wsHost = wsHost,
            grpcServiceName = grpcService,
            skipCertVerify = skipCert,
            sourceFormat = "URI",
            rawInput = raw,
            isBsBypass = autoDetectBsHint(name, sni, wsHost, network)
        )
    }

    private fun parseJsonConfig(jsonText: String): ParseImportResult {
        val nodes = mutableListOf<ProxyNode>()
        val errors = mutableListOf<String>()
        var skipped = 0

        try {
            if (jsonText.startsWith("[")) {
                val arr = JSONArray(jsonText)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val node = parseSingleJsonOutbound(obj)
                    if (node != null) nodes.add(node) else skipped++
                }
            } else {
                val root = JSONObject(jsonText)
                if (root.has("outbounds")) {
                    val outbounds = root.optJSONArray("outbounds")
                    if (outbounds != null) {
                        for (i in 0 until outbounds.length()) {
                            val obj = outbounds.optJSONObject(i) ?: continue
                            val node = parseSingleJsonOutbound(obj)
                            if (node != null) nodes.add(node) else skipped++
                        }
                    }
                } else {
                    val node = parseSingleJsonOutbound(root)
                    if (node != null) nodes.add(node) else skipped++
                }
            }
        } catch (e: Exception) {
            errors.add("Ошибка разбора JSON: ${e.message ?: "неверный формат"}")
        }

        return ParseImportResult(deduplicateParsedNames(nodes), skipped, errors)
    }

    private fun parseSingleJsonOutbound(obj: JSONObject): ProxyNode? {
        // Detect sing-box style ("type") vs Xray/V2Ray style ("protocol")
        val sbType = obj.optString("type", "").lowercase()
        val xrayProtocol = obj.optString("protocol", "").lowercase()
        val rawTag = obj.optString("tag", "")

        if (xrayProtocol.isNotEmpty() && obj.has("settings")) {
            return parseXrayOutbound(obj, xrayProtocol, rawTag)
        }
        if (sbType.isNotEmpty() && obj.has("server")) {
            return parseSingBoxOutbound(obj, sbType, rawTag)
        }
        return null
    }

    private fun parseXrayOutbound(obj: JSONObject, protocol: String, tag: String): ProxyNode? {
        val settings = obj.optJSONObject("settings") ?: return null
        val stream = obj.optJSONObject("streamSettings")
        val network = normalizeNetwork(stream?.optString("network", "tcp") ?: "tcp")
        val security = stream?.optString("security", "none")?.lowercase() ?: "none"
        val tlsObj = stream?.optJSONObject("tlsSettings")
        val realityObj = stream?.optJSONObject("realitySettings")
        val wsObj = stream?.optJSONObject("wsSettings")
        val grpcObj = stream?.optJSONObject("grpcSettings")
        val httpUpgradeObj = stream?.optJSONObject("httpupgradeSettings")
        val xhttpObj = stream?.optJSONObject("xhttpSettings")

        val sni = realityObj?.optString("serverName", "")?.ifBlank { null }
            ?: tlsObj?.optString("serverName", "") ?: ""
        val fp = realityObj?.optString("fingerprint", "")?.ifBlank { null }
            ?: tlsObj?.optString("fingerprint", "")?.ifBlank { null } ?: "chrome"
        val pbk = realityObj?.optString("publicKey", "") ?: ""
        val sid = realityObj?.optString("shortId", "") ?: ""
        val spx = realityObj?.optString("spiderX", "") ?: ""
        val alpn = jsonArrayToCsv(tlsObj?.optJSONArray("alpn"))
        val allowInsecure = tlsObj?.optBoolean("allowInsecure", false) ?: false

        val wsPath = wsObj?.optString("path", "")?.ifBlank { null }
            ?: httpUpgradeObj?.optString("path", "")?.ifBlank { null }
            ?: xhttpObj?.optString("path", "") ?: ""
        val wsHost = wsObj?.optJSONObject("headers")?.optString("Host", "")?.ifBlank { null }
            ?: wsObj?.optString("host", "")?.ifBlank { null }
            ?: httpUpgradeObj?.optString("host", "")?.ifBlank { null }
            ?: xhttpObj?.optString("host", "") ?: ""
        val grpcService = grpcObj?.optString("serviceName", "") ?: ""

        return when (protocol) {
            "vless" -> {
                val vnext = settings.optJSONArray("vnext")?.optJSONObject(0) ?: return null
                val server = vnext.optString("address", "").ifBlank { return null }
                val port = vnext.optInt("port", 443)
                val user = vnext.optJSONArray("users")?.optJSONObject(0) ?: return null
                val uuid = user.optString("id", "").ifBlank { return null }
                val flow = user.optString("flow", "")
                val name = tag.ifBlank { "VLESS $server:$port" }
                ProxyNode(
                    name = name,
                    protocol = ProxyProtocol.VLESS,
                    server = server,
                    port = port,
                    secret = uuid,
                    sni = sni,
                    network = network,
                    tls = security == "tls" || security == "reality",
                    realityPublicKey = pbk,
                    realityShortId = sid,
                    realitySpiderX = spx,
                    flow = flow,
                    fingerprint = fp,
                    alpn = alpn,
                    wsPath = wsPath,
                    wsHost = wsHost,
                    grpcServiceName = grpcService,
                    skipCertVerify = allowInsecure,
                    sourceFormat = "Xray JSON",
                    rawInput = obj.toString(),
                    isBsBypass = autoDetectBsHint(name, sni, wsHost, network)
                )
            }
            "trojan" -> {
                val srv = settings.optJSONArray("servers")?.optJSONObject(0) ?: return null
                val server = srv.optString("address", "").ifBlank { return null }
                val port = srv.optInt("port", 443)
                val password = srv.optString("password", "").ifBlank { return null }
                val name = tag.ifBlank { "Trojan $server:$port" }
                ProxyNode(
                    name = name,
                    protocol = ProxyProtocol.TROJAN,
                    server = server,
                    port = port,
                    secret = password,
                    sni = sni.ifBlank { wsHost },
                    network = network,
                    tls = security != "none",
                    fingerprint = fp,
                    alpn = alpn,
                    wsPath = wsPath,
                    wsHost = wsHost,
                    grpcServiceName = grpcService,
                    skipCertVerify = allowInsecure,
                    sourceFormat = "Xray JSON",
                    rawInput = obj.toString(),
                    isBsBypass = autoDetectBsHint(name, sni, wsHost, network)
                )
            }
            "shadowsocks" -> {
                val srv = settings.optJSONArray("servers")?.optJSONObject(0) ?: return null
                val server = srv.optString("address", "").ifBlank { return null }
                val port = srv.optInt("port", 443)
                val password = srv.optString("password", "").ifBlank { return null }
                val method = srv.optString("method", "aes-256-gcm")
                val name = tag.ifBlank { "SS $server:$port" }
                ProxyNode(
                    name = name,
                    protocol = ProxyProtocol.JSON_SS,
                    server = server,
                    port = port,
                    secret = password,
                    ssCipher = method,
                    tls = false,
                    sourceFormat = "Xray JSON",
                    rawInput = obj.toString()
                )
            }
            else -> null
        }
    }

    private fun parseSingBoxOutbound(obj: JSONObject, type: String, tag: String): ProxyNode? {
        val server = obj.optString("server", "").ifBlank { return null }
        val port = obj.optInt("server_port", 443)
        val tlsObj = obj.optJSONObject("tls")
        val tlsEnabled = tlsObj?.optBoolean("enabled", type != "shadowsocks") ?: (type != "shadowsocks")
        val sni = tlsObj?.optString("server_name", "") ?: ""
        val insecure = tlsObj?.optBoolean("insecure", false) ?: false
        val alpn = jsonArrayToCsv(tlsObj?.optJSONArray("alpn"))
        val fp = tlsObj?.optJSONObject("utls")?.optString("fingerprint", "chrome") ?: "chrome"
        val realityObj = tlsObj?.optJSONObject("reality")
        val pbk = realityObj?.optString("public_key", "") ?: ""
        val sid = realityObj?.optString("short_id", "") ?: ""

        val transport = obj.optJSONObject("transport")
        val network = normalizeNetwork(transport?.optString("type", "tcp") ?: "tcp")
        val wsPath = transport?.optString("path", "") ?: ""
        val wsHost = transport?.optJSONObject("headers")?.optString("Host", "") ?: ""
        val grpcService = transport?.optString("service_name", "") ?: ""

        return when (type) {
            "vless" -> {
                val uuid = obj.optString("uuid", "").ifBlank { return null }
                val flow = obj.optString("flow", "")
                val name = tag.ifBlank { "VLESS $server:$port" }
                ProxyNode(
                    name = name,
                    protocol = ProxyProtocol.VLESS,
                    server = server,
                    port = port,
                    secret = uuid,
                    sni = sni,
                    network = network,
                    tls = tlsEnabled,
                    realityPublicKey = pbk,
                    realityShortId = sid,
                    flow = flow,
                    fingerprint = fp,
                    alpn = alpn,
                    wsPath = wsPath,
                    wsHost = wsHost,
                    grpcServiceName = grpcService,
                    skipCertVerify = insecure,
                    sourceFormat = "sing-box JSON",
                    rawInput = obj.toString(),
                    isBsBypass = autoDetectBsHint(name, sni, wsHost, network)
                )
            }
            "hysteria2", "hy2" -> {
                val password = obj.optString("password", "").ifBlank { return null }
                val obfsObj = obj.optJSONObject("obfs")
                val obfs = obfsObj?.optString("type", "") ?: ""
                val obfsPassword = obfsObj?.optString("password", "") ?: ""
                val up = if (obj.has("up_mbps")) obj.optInt("up_mbps") else null
                val down = if (obj.has("down_mbps")) obj.optInt("down_mbps") else null
                val name = tag.ifBlank { "HY2 $server:$port" }
                ProxyNode(
                    name = name,
                    protocol = ProxyProtocol.HY2,
                    server = server,
                    port = port,
                    secret = password,
                    sni = sni,
                    network = "udp",
                    tls = true,
                    alpn = alpn,
                    obfs = obfs,
                    obfsPassword = obfsPassword,
                    upMbps = up,
                    downMbps = down,
                    skipCertVerify = insecure,
                    sourceFormat = "sing-box JSON",
                    rawInput = obj.toString(),
                    isBsBypass = autoDetectBsHint(name, sni, "", "udp")
                )
            }
            "trojan" -> {
                val password = obj.optString("password", "").ifBlank { return null }
                val name = tag.ifBlank { "Trojan $server:$port" }
                ProxyNode(
                    name = name,
                    protocol = ProxyProtocol.TROJAN,
                    server = server,
                    port = port,
                    secret = password,
                    sni = sni,
                    network = network,
                    tls = tlsEnabled,
                    fingerprint = fp,
                    alpn = alpn,
                    wsPath = wsPath,
                    wsHost = wsHost,
                    grpcServiceName = grpcService,
                    skipCertVerify = insecure,
                    sourceFormat = "sing-box JSON",
                    rawInput = obj.toString(),
                    isBsBypass = autoDetectBsHint(name, sni, wsHost, network)
                )
            }
            "shadowsocks" -> {
                val password = obj.optString("password", "").ifBlank { return null }
                val method = obj.optString("method", "aes-256-gcm")
                val name = tag.ifBlank { "SS $server:$port" }
                ProxyNode(
                    name = name,
                    protocol = ProxyProtocol.JSON_SS,
                    server = server,
                    port = port,
                    secret = password,
                    ssCipher = method,
                    tls = false,
                    sourceFormat = "sing-box JSON",
                    rawInput = obj.toString()
                )
            }
            else -> null
        }
    }

    private fun normalizeNetwork(raw: String): String {
        return when (raw.lowercase()) {
            "websocket", "ws" -> "ws"
            "grpc", "gun" -> "grpc"
            "h2", "http" -> "h2"
            "httpupgrade" -> "httpupgrade"
            "xhttp", "splithttp" -> "xhttp"
            else -> "tcp"
        }
    }

    private fun autoDetectBsHint(name: String, sni: String, host: String, network: String): Boolean {
        val hay = "$name $sni $host".lowercase()
        val keywords = listOf("бс", "bs", "wl", "whitelist", "бел", "lte", "mob", "cdn", "relay", "мост", "обход")
        return keywords.any { hay.contains(it) } && network.isNotEmpty()
    }

    private fun parseBool(value: String): Boolean {
        return value == "1" || value.equals("true", ignoreCase = true) || value.equals("yes", ignoreCase = true)
    }

    private fun jsonArrayToCsv(arr: JSONArray?): String {
        if (arr == null || arr.length() == 0) return ""
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i, "").trim()
                if (s.isNotEmpty()) add(s)
            }
        }.joinToString(",")
    }

    private fun deduplicateParsedNames(nodes: List<ProxyNode>): List<ProxyNode> {
        val seen = mutableMapOf<String, Int>()
        return nodes.map { node ->
            val count = seen.getOrDefault(node.name, 0)
            seen[node.name] = count + 1
            if (count == 0) node else node.copy(name = "${node.name} (${count + 1})")
        }
    }

    private data class UriParts(
        val scheme: String,
        val userInfo: String,
        val host: String,
        val port: Int?,
        val query: Map<String, String>,
        val fragment: String
    )

    private fun splitUriParts(raw: String): UriParts? {
        val schemeSep = raw.indexOf("://")
        if (schemeSep <= 0) return null
        val scheme = raw.substring(0, schemeSep).lowercase()
        var rest = raw.substring(schemeSep + 3)

        val fragment = rest.substringAfter("#", "").let { urlDecodeSafe(it) }
        rest = rest.substringBefore("#")

        val queryString = rest.substringAfter("?", "")
        rest = rest.substringBefore("?")

        val query = mutableMapOf<String, String>()
        if (queryString.isNotBlank()) {
            queryString.split("&").forEach { pair ->
                if (pair.isNotBlank()) {
                    val key = urlDecodeSafe(pair.substringBefore("="))
                    val value = urlDecodeSafe(pair.substringAfter("=", ""))
                    if (key.isNotBlank()) query[key] = value
                }
            }
        }

        // Remove trailing path if present (e.g. hy2://pass@host:port/?sni=...)
        rest = rest.substringBefore("/")

        val atIndex = rest.lastIndexOf('@')
        if (atIndex <= 0) return null
        val userInfo = urlDecodeSafe(rest.substring(0, atIndex))
        val authority = rest.substring(atIndex + 1)

        val host: String
        val port: Int?
        if (authority.startsWith("[")) {
            val closeBracket = authority.indexOf(']')
            if (closeBracket < 0) return null
            host = authority.substring(1, closeBracket)
            val portPart = authority.substring(closeBracket + 1).removePrefix(":")
            port = portPart.toIntOrNull()
        } else {
            val colonIndex = authority.lastIndexOf(':')
            if (colonIndex > 0) {
                host = authority.substring(0, colonIndex)
                val portStr = authority.substring(colonIndex + 1)
                // Support port hopping like host:20000-40000 by picking first port
                port = portStr.substringBefore("-").substringBefore(",").toIntOrNull()
            } else {
                host = authority
                port = null
            }
        }

        return UriParts(scheme, userInfo, host.trim(), port, query, fragment)
    }

    private fun urlDecodeSafe(value: String): String {
        return try {
            // Preserve literal '+' signs in base64/tokens when not form-encoded
            URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            value
        }
    }
}
