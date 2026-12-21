package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Dark Obsidian Console Palette
val ObsidianBg = Color(0xFF0B0F17)
val ObsidianSurface = Color(0xFF101724)
val ObsidianCard = Color(0xFF141D2E)
val ObsidianCardHigh = Color(0xFF1B263B)
val ObsidianBorder = Color(0xFF26344B)
val ObsidianTextPrimary = Color(0xFFF1F5F9)
val ObsidianTextSecondary = Color(0xFF94A3B8)

// Light Crisp Slate Palette
val SlateBg = Color(0xFFF3F6FB)
val SlateSurface = Color(0xFFFFFFFF)
val SlateCardHigh = Color(0xFFE9EFF8)
val SlateBorder = Color(0xFFD0DCEB)
val SlateTextPrimary = Color(0xFF0F172A)
val SlateTextSecondary = Color(0xFF475569)

// Brand & Semantic Accents (Dark)
val SignalCyan = Color(0xFF38BDF8)
val SignalCyanContainer = Color(0xFF0C344D)
val VerifiedEmerald = Color(0xFF34D399)
val VerifiedEmeraldContainer = Color(0xFF0B3A2C)
val ProtocolViolet = Color(0xFFA78BFA)
val ProtocolVioletContainer = Color(0xFF2C1F52)
val AlertAmber = Color(0xFFFBBF24)
val AlertAmberContainer = Color(0xFF452E06)
val RejectRose = Color(0xFFFB7185)
val RejectRoseContainer = Color(0xFF4C1120)

// Brand & Semantic Accents (Light)
val SignalCyanLight = Color(0xFF0284C7)
val SignalCyanLightContainer = Color(0xFFE0F2FE)
val VerifiedEmeraldLight = Color(0xFF059669)
val VerifiedEmeraldLightContainer = Color(0xFFD1FAE5)
val ProtocolVioletLight = Color(0xFF7C3AED)
val ProtocolVioletLightContainer = Color(0xFFEDE9FE)
val AlertAmberLight = Color(0xFFD97706)
val RejectRoseLight = Color(0xFFE11D48)

// YAML Syntax Highlighting Palettes
data class YamlSyntaxColors(
    val key: Color,
    val stringValue: Color,
    val numberBool: Color,
    val comment: Color,
    val punctuation: Color,
    val plain: Color,
    val lineNumber: Color,
    val highlightBg: Color
)

val DarkYamlColors = YamlSyntaxColors(
    key = Color(0xFF38BDF8),
    stringValue = Color(0xFF6EE7B7),
    numberBool = Color(0xFFC4B5FD),
    comment = Color(0xFF64748B),
    punctuation = Color(0xFF94A3B8),
    plain = Color(0xFFE2E8F0),
    lineNumber = Color(0xFF475569),
    highlightBg = Color(0xFF1E3A5F)
)

val LightYamlColors = YamlSyntaxColors(
    key = Color(0xFF0369A1),
    stringValue = Color(0xFF047857),
    numberBool = Color(0xFF6D28D9),
    comment = Color(0xFF94A3B8),
    punctuation = Color(0xFF64748B),
    plain = Color(0xFF0F172A),
    lineNumber = Color(0xFF94A3B8),
    highlightBg = Color(0xFFBAE6FD)
)
