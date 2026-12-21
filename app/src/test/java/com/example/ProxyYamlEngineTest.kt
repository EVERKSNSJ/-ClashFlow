package com.example

import com.example.model.ProfileSettings
import com.example.model.ProxyProtocol
import com.example.model.YamlOutputMode
import com.example.parser.DefaultPresets
import com.example.parser.ProxyParser
import com.example.parser.YamlGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class ProxyYamlEngineTest {

    @Test
    fun parsesVlessHy2TrojanAndDetectsBsTag() {
        val input = """
            vless://11111111-2222-3333-4444-555555555555@de.example.org:443?security=reality&flow=xtls-rprx-vision&sni=www.microsoft.com&pbk=ABC123&sid=01ab&fp=chrome#DE-Main
            hy2://pass123@fi.example.org:443?sni=fi.example.org&obfs=salamander&obfs-password=obfspass&mport=20000-40000#FI-HY2
            trojan://secret@bs.example.org:443?security=tls&sni=cdn.yandex.ru&type=ws&path=%2Fws#RU-БС-Relay
        """.trimIndent()

        val result = ProxyParser.parseInput(input)
        assertEquals(3, result.nodes.size)
        assertEquals(ProxyProtocol.VLESS, result.nodes[0].protocol)
        assertEquals("ABC123", result.nodes[0].realityPublicKey)
        assertFalse(result.nodes[0].isBsBypass)

        assertEquals(ProxyProtocol.HY2, result.nodes[1].protocol)
        assertEquals("salamander", result.nodes[1].obfs)
        assertEquals("20000-40000", result.nodes[1].hy2Ports)

        assertEquals(ProxyProtocol.TROJAN, result.nodes[2].protocol)
        assertTrue(result.nodes[2].isBsBypass)
    }

    @Test
    fun parsesBase64Subscription() {
        val raw = "vless://aaaa-bbbb@s1.example.org:443?security=tls&sni=s1.example.org#SubNode1\n" +
            "hy2://pw@s2.example.org:443?sni=s2.example.org#SubNode2"
        val encoded = Base64.getEncoder().encodeToString(raw.toByteArray())
        val result = ProxyParser.parseInput(encoded)
        assertEquals(2, result.nodes.size)
        assertEquals("SubNode1", result.nodes[0].name)
        assertEquals("SubNode2", result.nodes[1].name)
    }

    @Test
    fun parsesSingBoxAndXrayJsonOutbounds() {
        val singBoxJson = """
            {
              "outbounds": [
                {
                  "type": "vless",
                  "tag": "SB-NL",
                  "server": "nl.example.org",
                  "server_port": 443,
                  "uuid": "uuid-1234",
                  "tls": { "enabled": true, "server_name": "cdn.example.org", "reality": { "public_key": "pk1", "short_id": "aa" } }
                },
                {
                  "type": "hysteria2",
                  "tag": "SB-HY2",
                  "server": "se.example.org",
                  "server_port": 443,
                  "password": "hy2pw",
                  "up_mbps": 50,
                  "down_mbps": 200
                }
              ]
            }
        """.trimIndent()

        val sbResult = ProxyParser.parseInput(singBoxJson)
        assertEquals(2, sbResult.nodes.size)
        assertEquals("sing-box JSON", sbResult.nodes[0].sourceFormat)
        assertEquals(50, sbResult.nodes[1].upMbps)

        val xrayJson = """
            {
              "tag": "Xray-Trojan",
              "protocol": "trojan",
              "settings": { "servers": [ { "address": "fr.example.org", "port": 443, "password": "tpw" } ] },
              "streamSettings": { "network": "ws", "security": "tls", "tlsSettings": { "serverName": "fr.example.org" }, "wsSettings": { "path": "/api" } }
            }
        """.trimIndent()

        val xrResult = ProxyParser.parseInput(xrayJson)
        assertEquals(1, xrResult.nodes.size)
        assertEquals("Xray JSON", xrResult.nodes[0].sourceFormat)
        assertEquals("/api", xrResult.nodes[0].wsPath)
    }

    @Test
    fun generatesStandardAndMobileBsYaml() {
        val nodes = ProxyParser.parseInput(DefaultPresets.DEMO_IMPORT_SNIPPET).nodes.mapIndexed { idx, n ->
            n.copy(id = (idx + 1).toLong())
        }
        val selectors = DefaultPresets.builtInSelectors.mapIndexed { idx, s ->
            s.copy(id = (idx + 1).toLong())
        }

        val standard = YamlGenerator.generate(
            nodes = nodes,
            selectors = selectors,
            settings = ProfileSettings(outputMode = YamlOutputMode.STANDARD)
        )
        assertEquals(4, standard.activeNodeCount)
        assertTrue(standard.yaml.contains("name: \"ИИ\""))
        assertTrue(standard.yaml.contains("name: \"YouTube\""))
        assertTrue(standard.yaml.contains("DOMAIN-SUFFIX,openai.com,ИИ"))
        assertTrue(standard.yaml.contains("DOMAIN-SUFFIX,youtube.com,YouTube"))
        assertFalse(standard.yaml.contains("name: \"БС-Обход\""))

        val mobile = YamlGenerator.generate(
            nodes = nodes,
            selectors = selectors,
            settings = ProfileSettings(outputMode = YamlOutputMode.MOBILE_BS)
        )
        assertTrue(mobile.yaml.contains("name: \"БС-Обход\""))
        assertTrue(mobile.yaml.contains("name: \"БС-Авто\""))
        assertTrue(mobile.yaml.contains("name: \"БС-Резерв\""))
        assertTrue(mobile.yaml.contains("tun:"))
        assertTrue(mobile.yaml.contains("external-controller:"))
        assertTrue(mobile.yaml.contains("GEOSITE,category-gov-ru"))
        assertTrue(mobile.yaml.contains("MATCH,БС-Обход"))
    }
}
