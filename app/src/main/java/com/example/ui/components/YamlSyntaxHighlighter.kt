package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.theme.YamlSyntaxColors

object YamlSyntaxHighlighter {

    fun highlightLine(
        line: String,
        colors: YamlSyntaxColors,
        searchQuery: String = ""
    ): AnnotatedString {
        return buildAnnotatedString {
            append(line)
            val trimmed = line.trimStart()

            when {
                trimmed.startsWith("#") -> {
                    addStyle(SpanStyle(color = colors.comment), 0, line.length)
                }
                else -> {
                    val indent = line.length - trimmed.length
                    // List dash marker
                    var keyStart = indent
                    if (trimmed.startsWith("- ")) {
                        addStyle(
                            SpanStyle(color = colors.punctuation, fontWeight = FontWeight.Bold),
                            indent,
                            indent + 1
                        )
                        keyStart = indent + 2
                    }

                    val rest = if (keyStart < line.length) line.substring(keyStart) else ""
                    val colonIdx = findKeyColonIndex(rest)

                    if (colonIdx > 0) {
                        val absColon = keyStart + colonIdx
                        // Key name
                        addStyle(
                            SpanStyle(color = colors.key, fontWeight = FontWeight.Medium),
                            keyStart,
                            absColon
                        )
                        // Colon
                        addStyle(
                            SpanStyle(color = colors.punctuation),
                            absColon,
                            absColon + 1
                        )
                        // Value after colon
                        if (absColon + 1 < line.length) {
                            val valRaw = line.substring(absColon + 1)
                            val valTrim = valRaw.trim()
                            val valOffset = absColon + 1 + (valRaw.length - valRaw.trimStart().length)
                            styleValue(valTrim, valOffset, valOffset + valTrim.length, colors)
                        }
                    } else if (rest.isNotBlank()) {
                        // List item scalar value
                        styleValue(rest.trim(), keyStart, line.trimEnd().length, colors)
                    }
                }
            }

            // Highlight search query matches
            if (searchQuery.isNotBlank()) {
                var idx = line.indexOf(searchQuery, ignoreCase = true)
                while (idx >= 0) {
                    addStyle(
                        SpanStyle(
                            background = colors.highlightBg,
                            fontWeight = FontWeight.Bold
                        ),
                        idx,
                        (idx + searchQuery.length).coerceAtMost(line.length)
                    )
                    idx = line.indexOf(searchQuery, idx + searchQuery.length, ignoreCase = true)
                }
            }
        }
    }

    private fun AnnotatedString.Builder.styleValue(
        value: String,
        start: Int,
        end: Int,
        colors: YamlSyntaxColors
    ) {
        if (start >= end || value.isEmpty()) return
        val color: Color = when {
            value == "true" || value == "false" || value == "null" -> colors.numberBool
            value.matches(Regex("^-?\\d+(\\.\\d+)?$")) -> colors.numberBool
            value.startsWith("\"") || value.startsWith("'") -> colors.stringValue
            value.startsWith("[") && value.endsWith("]") -> colors.plain
            value.startsWith("DOMAIN") || value.startsWith("IP-CIDR") ||
                value.startsWith("GEOSITE") || value.startsWith("GEOIP") ||
                value.startsWith("MATCH") -> colors.stringValue
            else -> colors.plain
        }
        addStyle(SpanStyle(color = color), start, end)
    }

    private fun findKeyColonIndex(segment: String): Int {
        var inSingle = false
        var inDouble = false
        for (i in segment.indices) {
            val ch = segment[i]
            when (ch) {
                '\'' -> if (!inDouble) inSingle = !inSingle
                '"' -> if (!inSingle && (i == 0 || segment[i - 1] != '\\')) inDouble = !inDouble
                ':' -> if (!inSingle && !inDouble) {
                    // Only treat as mapping key if followed by space or end of line
                    if (i == segment.lastIndex || segment[i + 1] == ' ') {
                        return i
                    }
                }
            }
        }
        return -1
    }
}
