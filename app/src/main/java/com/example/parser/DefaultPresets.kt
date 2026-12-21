package com.example.parser

import com.example.model.SelectorGroup
import com.example.model.SelectorScope
import com.example.model.SelectorType

object DefaultPresets {

    val builtInSelectors: List<SelectorGroup> = listOf(
        // === STANDARD & SHARED ROUTING SELECTORS ===
        SelectorGroup(
            groupKey = "main",
            name = "Основной",
            iconKey = "main",
            type = SelectorType.SELECT,
            scope = SelectorScope.STANDARD,
            isEnabled = true,
            isBuiltIn = true,
            includeAllNodes = true,
            includeDirect = true,
            includedGroupKeys = listOf("auto"),
            rules = emptyList(),
            sortOrder = 0
        ),
        SelectorGroup(
            groupKey = "auto",
            name = "Авто",
            iconKey = "auto",
            type = SelectorType.URL_TEST,
            scope = SelectorScope.STANDARD,
            isEnabled = true,
            isBuiltIn = true,
            includeAllNodes = true,
            testInterval = 300,
            tolerance = 50,
            sortOrder = 1
        ),
        SelectorGroup(
            groupKey = "ai",
            name = "ИИ",
            iconKey = "ai",
            type = SelectorType.SELECT,
            scope = SelectorScope.BOTH,
            isEnabled = true,
            isBuiltIn = true,
            includeAllNodes = true,
            includeDirect = false,
            includedGroupKeys = listOf("main", "auto"),
            rules = listOf(
                "DOMAIN-SUFFIX,openai.com",
                "DOMAIN-SUFFIX,chatgpt.com",
                "DOMAIN-SUFFIX,oaistatic.com",
                "DOMAIN-SUFFIX,oaiusercontent.com",
                "DOMAIN-SUFFIX,anthropic.com",
                "DOMAIN-SUFFIX,claude.ai",
                "DOMAIN-SUFFIX,gemini.google.com",
                "DOMAIN-SUFFIX,aistudio.google.com",
                "DOMAIN-SUFFIX,generativelanguage.googleapis.com",
                "DOMAIN-SUFFIX,perplexity.ai",
                "DOMAIN-SUFFIX,grok.com",
                "DOMAIN-SUFFIX,x.ai",
                "DOMAIN-SUFFIX,huggingface.co",
                "DOMAIN-SUFFIX,openrouter.ai",
                "DOMAIN-SUFFIX,midjourney.com",
                "DOMAIN-SUFFIX,copilot.microsoft.com",
                "DOMAIN-SUFFIX,deepseek.com"
            ),
            sortOrder = 2
        ),
        SelectorGroup(
            groupKey = "youtube",
            name = "YouTube",
            iconKey = "youtube",
            type = SelectorType.SELECT,
            scope = SelectorScope.BOTH,
            isEnabled = true,
            isBuiltIn = true,
            includeAllNodes = true,
            includeDirect = false,
            includedGroupKeys = listOf("main", "auto"),
            rules = listOf(
                "DOMAIN-SUFFIX,youtube.com",
                "DOMAIN-SUFFIX,youtu.be",
                "DOMAIN-SUFFIX,googlevideo.com",
                "DOMAIN-SUFFIX,ytimg.com",
                "DOMAIN-SUFFIX,ggpht.com",
                "DOMAIN-SUFFIX,youtubei.googleapis.com",
                "DOMAIN-SUFFIX,yt3.ggpht.com",
                "DOMAIN-KEYWORD,youtube"
            ),
            sortOrder = 3
        ),
        SelectorGroup(
            groupKey = "messengers",
            name = "Мессенджеры",
            iconKey = "messenger",
            type = SelectorType.SELECT,
            scope = SelectorScope.BOTH,
            isEnabled = true,
            isBuiltIn = true,
            includeAllNodes = true,
            includeDirect = false,
            includedGroupKeys = listOf("main", "auto"),
            rules = listOf(
                "DOMAIN-SUFFIX,t.me",
                "DOMAIN-SUFFIX,telegram.org",
                "DOMAIN-SUFFIX,web.telegram.org",
                "DOMAIN-SUFFIX,tdesktop.com",
                "DOMAIN-SUFFIX,discord.com",
                "DOMAIN-SUFFIX,discordapp.com",
                "DOMAIN-SUFFIX,discord.gg",
                "DOMAIN-SUFFIX,discord.media",
                "DOMAIN-SUFFIX,whatsapp.com",
                "DOMAIN-SUFFIX,whatsapp.net",
                "IP-CIDR,91.108.4.0/22,no-resolve",
                "IP-CIDR,91.108.56.0/22,no-resolve",
                "IP-CIDR,149.154.160.0/20,no-resolve"
            ),
            sortOrder = 4
        ),
        SelectorGroup(
            groupKey = "social",
            name = "Соцсети",
            iconKey = "social",
            type = SelectorType.SELECT,
            scope = SelectorScope.BOTH,
            isEnabled = true,
            isBuiltIn = true,
            includeAllNodes = true,
            includeDirect = false,
            includedGroupKeys = listOf("main", "auto"),
            rules = listOf(
                "DOMAIN-SUFFIX,instagram.com",
                "DOMAIN-SUFFIX,cdninstagram.com",
                "DOMAIN-SUFFIX,fbcdn.net",
                "DOMAIN-SUFFIX,facebook.com",
                "DOMAIN-SUFFIX,x.com",
                "DOMAIN-SUFFIX,twitter.com",
                "DOMAIN-SUFFIX,twimg.com",
                "DOMAIN-SUFFIX,tiktok.com",
                "DOMAIN-SUFFIX,notion.so"
            ),
            sortOrder = 5
        ),
        SelectorGroup(
            groupKey = "games",
            name = "Игры и Стриминг",
            iconKey = "games",
            type = SelectorType.SELECT,
            scope = SelectorScope.STANDARD,
            isEnabled = false,
            isBuiltIn = true,
            includeAllNodes = true,
            includeDirect = true,
            includedGroupKeys = listOf("main", "auto"),
            rules = listOf(
                "DOMAIN-SUFFIX,steampowered.com",
                "DOMAIN-SUFFIX,steamcommunity.com",
                "DOMAIN-SUFFIX,twitch.tv",
                "DOMAIN-SUFFIX,spotify.com",
                "DOMAIN-SUFFIX,netflix.com",
                "DOMAIN-SUFFIX,epicgames.com"
            ),
            sortOrder = 6
        ),
        SelectorGroup(
            groupKey = "ru_direct",
            name = "RU / Прямой",
            iconKey = "ru",
            type = SelectorType.SELECT,
            scope = SelectorScope.BOTH,
            isEnabled = true,
            isBuiltIn = true,
            isDirectGroup = true,
            includeAllNodes = false,
            includeDirect = true,
            includedGroupKeys = listOf("main"),
            rules = listOf(
                "DOMAIN-SUFFIX,ru",
                "DOMAIN-SUFFIX,su",
                "DOMAIN-SUFFIX,рф",
                "DOMAIN-SUFFIX,gosuslugi.ru",
                "DOMAIN-SUFFIX,yandex.ru",
                "DOMAIN-SUFFIX,ya.ru",
                "DOMAIN-SUFFIX,vk.com",
                "DOMAIN-SUFFIX,sberbank.ru",
                "DOMAIN-SUFFIX,tbank.ru",
                "DOMAIN-SUFFIX,ozon.ru",
                "DOMAIN-SUFFIX,wildberries.ru",
                "DOMAIN-SUFFIX,avito.ru",
                "DOMAIN-SUFFIX,kinopoisk.ru"
            ),
            sortOrder = 7
        ),

        // === MOBILE / BS-MONITOR SELECTORS ===
        SelectorGroup(
            groupKey = "bs_bypass",
            name = "БС-Обход",
            iconKey = "shield",
            type = SelectorType.SELECT,
            scope = SelectorScope.MOBILE_BS,
            isEnabled = true,
            isBuiltIn = true,
            includeAllNodes = true,
            onlyBsNodes = true,
            includeDirect = true,
            includedGroupKeys = listOf("bs_auto", "bs_fallback"),
            rules = emptyList(),
            testInterval = 120,
            tolerance = 40,
            sortOrder = 10
        ),
        SelectorGroup(
            groupKey = "bs_auto",
            name = "БС-Авто",
            iconKey = "auto",
            type = SelectorType.URL_TEST,
            scope = SelectorScope.MOBILE_BS,
            isEnabled = true,
            isBuiltIn = true,
            includeAllNodes = true,
            onlyBsNodes = true,
            rules = emptyList(),
            testInterval = 120,
            tolerance = 40,
            sortOrder = 11
        ),
        SelectorGroup(
            groupKey = "bs_fallback",
            name = "БС-Резерв",
            iconKey = "fallback",
            type = SelectorType.FALLBACK,
            scope = SelectorScope.MOBILE_BS,
            isEnabled = true,
            isBuiltIn = true,
            includeAllNodes = true,
            onlyBsNodes = false,
            rules = emptyList(),
            testInterval = 60,
            tolerance = 50,
            sortOrder = 12
        )
    )

    // Clearly labeled example snippet offered ONLY when user explicitly taps "Загрузить пример"
    val DEMO_IMPORT_SNIPPET = """
vless://11111111-2222-3333-4444-555555555555@de-fast.example.org:443?encryption=none&flow=xtls-rprx-vision&security=reality&sni=www.microsoft.com&fp=chrome&pbk=DemoPublicKeyForTesting1234567890abcde&sid=a1b2c3d4&type=tcp#DE-Reality-Fast
hy2://DemoPassword2026@fi-hy2.example.org:443?sni=fi-hy2.example.org&obfs=salamander&obfs-password=DemoObfsKey&mport=20000-40000#FI-HY2-YouTube
trojan://DemoTrojanSecret@nl-bs.example.org:443?security=tls&sni=cdn.yandex.ru&type=ws&host=nl-bs.example.org&path=%2Fws-stream#NL-БС-Whitelist
vless://aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee@ru-relay.example.org:8443?encryption=none&security=tls&sni=api.vk.com&fp=firefox&type=grpc&serviceName=bs-grpc#RU-БС-Relay-CDN
""".trimIndent()
}
