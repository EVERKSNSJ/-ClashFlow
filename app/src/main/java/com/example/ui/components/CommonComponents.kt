package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ProxyProtocol
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.AlertAmberContainer
import com.example.ui.theme.ClashThemeTokens
import com.example.ui.theme.ProtocolViolet
import com.example.ui.theme.ProtocolVioletContainer
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.SignalCyanContainer
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldContainer

@Composable
fun protocolBadgeColors(protocol: ProxyProtocol): Pair<Color, Color> {
    val isDark = ClashThemeTokens.isDark
    return when (protocol) {
        ProxyProtocol.VLESS -> if (isDark) SignalCyanContainer to SignalCyan else Color(0xFFE0F2FE) to Color(0xFF0369A1)
        ProxyProtocol.HY2 -> if (isDark) ProtocolVioletContainer to ProtocolViolet else Color(0xFFEDE9FE) to Color(0xFF6D28D9)
        ProxyProtocol.TROJAN -> if (isDark) AlertAmberContainer to AlertAmber else Color(0xFFFEF3C7) to Color(0xFFB45309)
        ProxyProtocol.JSON_SS -> if (isDark) VerifiedEmeraldContainer to VerifiedEmerald else Color(0xFFD1FAE5) to Color(0xFF047857)
    }
}

@Composable
fun ProtocolBadge(protocol: ProxyProtocol, modifier: Modifier = Modifier) {
    val (bg, fg) = protocolBadgeColors(protocol)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = protocol.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

@Composable
fun BsBadge(modifier: Modifier = Modifier) {
    val isDark = ClashThemeTokens.isDark
    val bg = if (isDark) VerifiedEmeraldContainer else Color(0xFFD1FAE5)
    val fg = if (isDark) VerifiedEmerald else Color(0xFF047857)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Shield,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = "БС",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}

@Composable
fun InfoPill(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

fun selectorIcon(iconKey: String): ImageVector {
    return when (iconKey) {
        "main" -> Icons.Rounded.RocketLaunch
        "ai" -> Icons.Rounded.AutoAwesome
        "youtube" -> Icons.Rounded.PlayArrow
        "messenger" -> Icons.Rounded.Forum
        "social" -> Icons.Rounded.Public
        "games" -> Icons.Rounded.SportsEsports
        "ru" -> Icons.Rounded.Home
        "shield" -> Icons.Rounded.Shield
        "auto" -> Icons.Rounded.Speed
        "fallback" -> Icons.Rounded.SwapHoriz
        else -> Icons.Rounded.Route
    }
}

@Composable
fun selectorAccentColor(iconKey: String): Color {
    return when (iconKey) {
        "ai" -> MaterialTheme.colorScheme.tertiary
        "youtube" -> MaterialTheme.colorScheme.error
        "shield", "ru", "auto" -> MaterialTheme.colorScheme.secondary
        "fallback" -> if (ClashThemeTokens.isDark) AlertAmber else Color(0xFFD97706)
        else -> MaterialTheme.colorScheme.primary
    }
}
