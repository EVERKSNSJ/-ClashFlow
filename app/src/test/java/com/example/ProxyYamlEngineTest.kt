package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.model.ConfigTarget
import com.example.model.ExportFormat
import com.example.model.ProfileSettings
import com.example.model.ProxyProtocol
import com.example.model.RouterBundlePart
import com.example.parser.DeepLinkParseOutcome
import com.example.parser.DefaultPresets
import com.example.parser.HappIncyParser
import com.example.parser.ProxyParser
import com.example.parser.YamlGenerator
import com.example.security.SecretVaultManager
import com.example.security.TotpGenerator
import com.example.security.UnlockResult
import com.example.update.AppUpdateChecker
import com.example.update.UpdateCheckState
import org.json.JSONObject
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
        assertEquals(ProxyProtocol.TROJAN, result.nodes[2].protocol)
        assertTrue(result.nodes[2].isBsBypass)
    }

    @Test
    fun generatesRouterComboWithLocal127SubAndMagiTrickle() {
        val nodes = ProxyParser.parseInput(DefaultPresets.DEMO_IMPORT_SNIPPET).nodes.mapIndexed { i, n -> n.copy(id = (i + 1).toLong()) }
        val selectors = DefaultPresets.builtInSelectors.mapIndexed { i, s -> s.copy(id = (i + 1).toLong()) }

        val report = YamlGenerator.generate(
            nodes = nodes,
            selectors = selectors,
            settings = ProfileSettings(
                target = ConfigTarget.ROUTER_MIHOMO_MAGITRICKLE,
                routerBundlePart = RouterBundlePart.BOTH,
                useLocalSubscriptionProvider = true,
                localSubscriptionUrl = "http://127.0.0.1:8080/sub.yaml"
            )
        )
        assertTrue(report.mihomoYaml.contains("http://127.0.0.1:8080/sub.yaml"))
        assertTrue(report.mihomoYaml.contains("redir-port: 5001"))
        assertTrue(report.magiTrickleYaml.contains("interface: \"mihomo\""))
        assertTrue(report.magiTrickleYaml.contains("type: namespace"))
        assertTrue(report.content.contains("FILE 1: mihomo/config.yaml"))
        assertTrue(report.content.contains("FILE 2: magitrickle/config.yaml"))
    }

    @Test
    fun generatesPhoneBsAndAntiTspuAndAllExportFormats() {
        val nodes = ProxyParser.parseInput(DefaultPresets.DEMO_IMPORT_SNIPPET).nodes.mapIndexed { i, n -> n.copy(id = (i + 1).toLong()) }
        val selectors = DefaultPresets.builtInSelectors.mapIndexed { i, s -> s.copy(id = (i + 1).toLong()) }

        val phoneYaml = YamlGenerator.generate(
            nodes = nodes,
            selectors = selectors,
            settings = ProfileSettings(
                target = ConfigTarget.PHONE_MIHOMO,
                exportFormat = ExportFormat.YAML,
                enableTlsFragment = true,
                enablePacketEncodingXudp = true,
                enableEch = true
            )
        )
        assertTrue(phoneYaml.content.contains("name: \"БС-Обход\""))
        assertTrue(phoneYaml.content.contains("tls-hello-fragment: true"))
        assertTrue(phoneYaml.content.contains("packet-encoding: xudp"))
        assertTrue(phoneYaml.content.contains("ech-opts:"))

        val phoneJson = YamlGenerator.generate(
            nodes = nodes,
            selectors = selectors,
            settings = ProfileSettings(
                target = ConfigTarget.PHONE_MIHOMO,
                exportFormat = ExportFormat.JSON
            )
        )
        val parsedJson = JSONObject(phoneJson.content)
        assertTrue(parsedJson.has("proxies"))
        assertTrue(parsedJson.has("proxy-groups"))

        val txt = YamlGenerator.generate(
            nodes = nodes,
            selectors = selectors,
            settings = ProfileSettings(
                target = ConfigTarget.PC_MIHOMO,
                exportFormat = ExportFormat.TXT
            )
        )
        assertTrue(txt.content.contains("[СПИСОК УЗЛОВ]"))
        assertTrue(txt.content.contains("[MIHOMO CONFIG]"))
    }

    @Test
    fun parsesHappAndIncyLinks() {
        val crypt = HappIncyParser.parseLink("happ://crypt5/" + Base64.getEncoder().encodeToString("encrypted-demo-bytes".toByteArray()))
        assertTrue(crypt is DeepLinkParseOutcome.EncryptedHapp)
        assertEquals("crypt5", (crypt as DeepLinkParseOutcome.EncryptedHapp).version)

        val happAdd = HappIncyParser.parseLink("happ://add/https%3A%2F%2Fsub.example.org%2Ffeed")
        assertTrue(happAdd is DeepLinkParseOutcome.SubscriptionUrl)
        assertEquals("https://sub.example.org/feed", (happAdd as DeepLinkParseOutcome.SubscriptionUrl).url)

        val incyImport = HappIncyParser.parseLink("incy://import/" + Base64.getEncoder().encodeToString("vless://u@h.example.org:443#N".toByteArray()))
        assertTrue(incyImport is DeepLinkParseOutcome.DirectContent)
    }

    @Test
    fun secretVaultLocksForeverAfterTwoWrongAttemptsAndTotpWorks() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val probe = SecretVaultManager(ctx)
        val ownerCode = probe.generateSecretCode64()
        val ownerHash = probe.sha256Hex(ownerCode)
        assertEquals(64, ownerCode.length)
        assertEquals(64, ownerHash.length)

        // When no owner secret is provided, vault stays closed (NotConfigured)
        val unconfiguredVault = SecretVaultManager(ctx, expectedHashHexOverride = "", totpSecretOverride = "")
        assertFalse(unconfiguredVault.readState(false).isConfigured)
        assertEquals(UnlockResult.NotConfigured, unconfiguredVault.verifyAndUnlock(ownerCode))

        // Google Authenticator TOTP unlock check
        val totpSecret = TotpGenerator.generateBase32Secret(20)
        val fixedEpoch = 1_700_000_010L
        val validTotp = TotpGenerator.generateCode(totpSecret, fixedEpoch)
        val totpVault = SecretVaultManager(ctx, expectedHashHexOverride = "", totpSecretOverride = totpSecret)
        assertTrue(totpVault.readState(false).isTotpConfigured)
        assertEquals(UnlockResult.Success, totpVault.verifyAndUnlock(validTotp, fixedEpoch))

        // Owner-configured hash build verifies matching 64-char code
        val vault = SecretVaultManager(ctx, expectedHashHexOverride = ownerHash, totpSecretOverride = "")
        assertTrue(vault.readState(false).isHashConfigured)
        assertEquals(UnlockResult.Success, vault.verifyAndUnlock(ownerCode))

        // Wrong attempt 1 -> 1 remaining
        val r1 = vault.verifyAndUnlock("a".repeat(64))
        assertTrue(r1 is UnlockResult.WrongCode)
        assertEquals(1, (r1 as UnlockResult.WrongCode).remainingAttempts)

        // Wrong attempt 2 -> Permanently locked forever
        val r2 = vault.verifyAndUnlock("b".repeat(64))
        assertEquals(UnlockResult.PermanentlyLocked, r2)
        assertEquals(UnlockResult.PermanentlyLocked, vault.verifyAndUnlock(ownerCode))

        // RFC 6238 TOTP smoke check (6 digits, consistent within same 30s window)
        val codeB = TotpGenerator.generateCode(totpSecret, 1_700_000_020L)
        assertEquals(6, validTotp.length)
        assertEquals(validTotp, codeB)
        assertTrue(TotpGenerator.buildOtpAuthUri("User1", totpSecret).startsWith("otpauth://totp/ClashFlow:User1?secret="))
    }

    @Test
    fun updateCheckerParsesGitHubReleaseAndComparesVersionsAndBuilds() {
        val rollingJson = """
            {
              "tag_name": "latest",
              "name": "ClashFlow (последняя сборка)",
              "body": "Автоматическая сборка APK из ветки main (commit abc1234, run #8).",
              "html_url": "https://github.com/EVERKSNSJ/-ClashFlow/releases/tag/latest",
              "published_at": "2026-12-22T10:15:00Z",
              "assets": [
                {
                  "name": "ClashFlow-latest.apk",
                  "size": 20237516,
                  "browser_download_url": "https://github.com/EVERKSNSJ/-ClashFlow/releases/download/latest/ClashFlow-latest.apk"
                }
              ]
            }
        """.trimIndent()

        val rollingInfo = AppUpdateChecker.parseReleaseJson(rollingJson)!!
        assertEquals("latest", rollingInfo.tagName)
        assertEquals(8, rollingInfo.remoteRunNumber)
        assertEquals("abc1234", rollingInfo.remoteCommit)
        assertEquals("ClashFlow-latest.apk", rollingInfo.apkName)

        // Older CI run -> UpdateAvailable
        val newerRun = AppUpdateChecker.evaluateRelease(rollingInfo, "1.0", currentRunNumber = 6, currentCommit = "1112222")
        assertTrue(newerRun is UpdateCheckState.UpdateAvailable)
        assertFalse((newerRun as UpdateCheckState.UpdateAvailable).isLocalBuildInfo)

        // Same CI run and commit -> UpToDate
        val sameRun = AppUpdateChecker.evaluateRelease(rollingInfo, "1.0", currentRunNumber = 8, currentCommit = "abc1234")
        assertTrue(sameRun is UpdateCheckState.UpToDate)

        // Local/AI Studio build -> UpdateAvailable marked as local build info
        val localBuild = AppUpdateChecker.evaluateRelease(rollingInfo, "1.0", currentRunNumber = 0, currentCommit = "")
        assertTrue(localBuild is UpdateCheckState.UpdateAvailable)
        assertTrue((localBuild as UpdateCheckState.UpdateAvailable).isLocalBuildInfo)

        // Semver tag comparison
        val semverInfo = rollingInfo.copy(tagName = "v1.2.0")
        assertTrue(AppUpdateChecker.evaluateRelease(semverInfo, "1.0", 0, "") is UpdateCheckState.UpdateAvailable)
        assertTrue(AppUpdateChecker.evaluateRelease(semverInfo, "1.2.0", 0, "") is UpdateCheckState.UpToDate)

        // Reject untrusted URLs
        assertTrue(AppUpdateChecker.isSafeGitHubHttpsUrl("https://github.com/EVERKSNSJ/-ClashFlow/releases/download/latest/ClashFlow-latest.apk"))
        assertFalse(AppUpdateChecker.isSafeGitHubHttpsUrl("http://github.com/EVERKSNSJ/-ClashFlow"))
        assertFalse(AppUpdateChecker.isSafeGitHubHttpsUrl("https://evil.example.com/fake.apk"))
    }
}
