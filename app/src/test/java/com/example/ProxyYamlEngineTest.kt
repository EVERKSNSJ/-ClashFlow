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
import com.example.parser.SubscriptionUserAgent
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
    fun parsesHappAndIncyLinksAndUserAgents() {
        val symPart = Base64.getEncoder().encodeToString(ByteArray(104) { (it + 1).toByte() }).trimEnd('=')
        val rsaPart = Base64.getEncoder().encodeToString(ByteArray(512) { (it % 251).toByte() }).trimEnd('=')
        val rawCrypt5 = "happ://crypt5/$symPart=$rsaPart=ff"
        val crypt = HappIncyParser.parseLink(rawCrypt5)
        assertTrue(crypt is DeepLinkParseOutcome.EncryptedHapp)
        val c5 = crypt as DeepLinkParseOutcome.EncryptedHapp
        assertEquals("crypt5", c5.version)
        assertEquals("Happ", c5.source)
        assertEquals(104, c5.payloadBytes)
        assertEquals(512, c5.rsaBytes)
        assertEquals("ff", c5.markerSuffix)
        assertEquals(rawCrypt5, c5.originalLink)

        val incyCrypt = HappIncyParser.parseLink("incy://crypt1/" + Base64.getEncoder().encodeToString("incy-bytes".toByteArray()))
        assertTrue(incyCrypt is DeepLinkParseOutcome.EncryptedHapp)
        assertEquals("INCY", (incyCrypt as DeepLinkParseOutcome.EncryptedHapp).source)

        val happAdd = HappIncyParser.parseLink("happ://add/https%3A%2F%2Fsub.example.org%2Ffeed")
        assertTrue(happAdd is DeepLinkParseOutcome.SubscriptionUrl)
        assertEquals("https://sub.example.org/feed", (happAdd as DeepLinkParseOutcome.SubscriptionUrl).url)
        assertEquals(SubscriptionUserAgent.HAPP, happAdd.suggestedUserAgent)

        val incyUrl = HappIncyParser.parseLink("https://vpn.example.com/incy/token123")
        assertTrue(incyUrl is DeepLinkParseOutcome.SubscriptionUrl)
        assertEquals(SubscriptionUserAgent.INCY, (incyUrl as DeepLinkParseOutcome.SubscriptionUrl).suggestedUserAgent)
        assertTrue(HappIncyParser.candidateUserAgents("https://vpn.example.com/incy/token123").first().startsWith("INCY/"))
        assertTrue(HappIncyParser.candidateUserAgents("https://sub.example.com/happ/token123").first().startsWith("Happ/"))

        val incyImport = HappIncyParser.parseLink("incy://import/" + Base64.getEncoder().encodeToString("vless://u@h.example.org:443#N".toByteArray()))
        assertTrue(incyImport is DeepLinkParseOutcome.DirectContent)
    }

    @Test
    fun secretVaultLocksForeverAfterTwoWrongAttemptsWithAuthenticatorOnly() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

        // When no owner TOTP secret is provided, vault stays closed (NotConfigured)
        val unconfiguredVault = SecretVaultManager(ctx, totpSecretOverride = "")
        assertFalse(unconfiguredVault.readState(false).isConfigured)
        assertEquals(UnlockResult.NotConfigured, unconfiguredVault.verifyAndUnlock("123456"))

        // Google Authenticator TOTP unlock check
        val totpSecret = TotpGenerator.generateBase32Secret(20)
        val fixedEpoch = 1_700_000_010L
        val validTotp = TotpGenerator.generateCode(totpSecret, fixedEpoch)
        val vault = SecretVaultManager(ctx, totpSecretOverride = totpSecret)
        assertTrue(vault.readState(false).isTotpConfigured)
        assertEquals(UnlockResult.Success, vault.verifyAndUnlock(validTotp, fixedEpoch))

        // Wrong length does not consume attempt
        val wrongLen = vault.verifyAndUnlock("123", fixedEpoch)
        assertTrue(wrongLen is UnlockResult.WrongLength)
        assertEquals(2, vault.readState(false).remainingAttempts)

        // Wrong attempt 1 -> 1 remaining
        val badCode = if (validTotp == "000000") "999999" else "000000"
        val r1 = vault.verifyAndUnlock(badCode, fixedEpoch)
        assertTrue(r1 is UnlockResult.WrongCode)
        assertEquals(1, (r1 as UnlockResult.WrongCode).remainingAttempts)

        // Wrong attempt 2 -> Permanently locked forever
        val r2 = vault.verifyAndUnlock(badCode, fixedEpoch)
        assertEquals(UnlockResult.PermanentlyLocked, r2)
        assertEquals(UnlockResult.PermanentlyLocked, vault.verifyAndUnlock(validTotp, fixedEpoch))

        // RFC 6238 TOTP smoke check (6 digits, consistent within same 30s window)
        val codeB = TotpGenerator.generateCode(totpSecret, 1_700_000_020L)
        assertEquals(6, validTotp.length)
        assertEquals(validTotp, codeB)
        assertTrue(TotpGenerator.buildOtpAuthUri("User1", totpSecret).startsWith("otpauth://totp/ClashFlow:User1?secret="))
    }

    @Test
    fun mainActivityStartsWithoutCrash() {
        val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        val activity = controller.get()
        assertTrue(activity.window != null)
        controller.pause().stop().destroy()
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

    @Test
    fun parsesRawBase64JsonKeysAndDecryptsCrypt5Hybrid() {
        val kpg = java.security.KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048)
        val kp = kpg.generateKeyPair()

        // Raw Base64 PKCS#8 DER string WITHOUT PEM headers (matches crypt5-keys.json format)
        val rawBase64Key = Base64.getEncoder().encodeToString(kp.private.encoded)
        val keysJson = JSONObject().apply {
            put("testkey1", rawBase64Key)
            put("nonkey", "hello-world")
        }.toString()

        assertEquals(1, HappIncyParser.countPrivateKeys(keysJson))

        // Encrypt synthetic subscription URL with RSA-OAEP (SHA-256 + MGF1-SHA256) + ChaCha20-Poly1305
        val expectedUrl = "https://sub.example.org/feed/test"
        val symKey = ByteArray(32) { (it + 7).toByte() }
        val nonce = ByteArray(12) { (it + 3).toByte() }

        val aead = javax.crypto.Cipher.getInstance("ChaCha20-Poly1305")
        aead.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(symKey, "ChaCha20"),
            javax.crypto.spec.IvParameterSpec(nonce)
        )
        val ct = aead.doFinal(expectedUrl.toByteArray(Charsets.UTF_8))

        val rsa = javax.crypto.Cipher.getInstance("RSA/ECB/OAEPPadding")
        rsa.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            kp.public,
            javax.crypto.spec.OAEPParameterSpec(
                "SHA-256",
                "MGF1",
                java.security.spec.MGF1ParameterSpec.SHA256,
                javax.crypto.spec.PSource.PSpecified.DEFAULT
            )
        )
        val wrappedKey = rsa.doFinal(symKey + nonce)

        val link = "happ://crypt5/${Base64.getEncoder().encodeToString(ct).trimEnd('=')}=${Base64.getEncoder().encodeToString(wrappedKey).trimEnd('=')}=ff"
        val outcome = HappIncyParser.parseLink(link, keyMaterialInput = keysJson)
        assertTrue(outcome is DeepLinkParseOutcome.SubscriptionUrl)
        assertEquals(expectedUrl, (outcome as DeepLinkParseOutcome.SubscriptionUrl).url)
    }
}
