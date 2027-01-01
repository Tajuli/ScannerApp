package com.tajuli.scanner.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tajuli.scanner.model.*
import java.text.DateFormat
import java.util.Date
import java.util.Locale

fun time(ms: Long) = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date(ms))
fun price(value: Double?) = value?.let { "$" + "%.7g".format(Locale.US, it) } ?: "—"
fun percent(value: Double?) = value?.let { "%+.2f%%".format(Locale.US, it) } ?: "—"
fun usd(value: Double?) = when {
    value == null -> "—"
    value >= 1e9 -> "$%.2fB".format(Locale.US, value / 1e9)
    value >= 1e6 -> "$%.2fM".format(Locale.US, value / 1e6)
    value >= 1e3 -> "$%.1fK".format(Locale.US, value / 1e3)
    else -> "$%.2f".format(Locale.US, value)
}

@Composable
fun trend(up: Boolean): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.45
    return when {
        up && dark -> Color(0xFF72E4BE)
        up -> Color(0xFF006947)
        dark -> Color(0xFFFFA89E)
        else -> Color(0xFFAC2F33)
    }
}

@Composable
fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun StarButton(saved: Boolean, onToggle: () -> Unit) {
    IconToggleButton(checked = saved, onCheckedChange = { onToggle() }) {
        Icon(Icons.Default.Star, if (saved) "Remove from watchlist" else "Add to watchlist",
            tint = if (saved) Color(0xFFE99B13) else MaterialTheme.colorScheme.outline)
    }
}

@Composable
fun CoinCard(coin: ScannerCoin, saved: Boolean, stale: Boolean, onToggle: () -> Unit, open: () -> Unit) {
    Card(onClick = open, modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Text(coin.chain.icon, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(coin.pair.replace("_", "/"), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold)
                    Text("${coin.chain.title} · ${coin.dexName}", style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(percent(coin.gapPercent), color = trend(coin.gapPercent >= 0),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier.widthIn(max = 122.dp))
                StarButton(saved, onToggle)
            }
            Row {
                Metric("Gate · USDT", price(coin.gatePrice), Modifier.weight(1f))
                Metric("DEX · USD", price(coin.dexPrice), Modifier.weight(1f))
                Metric("Liquidity", usd(coin.dexLiquidity), Modifier.weight(0.85f))
            }
            Row {
                Metric("Gate 24h", usd(coin.gateVolume), Modifier.weight(1f))
                Metric("DEX 24h", usd(coin.dexVolume24h), Modifier.weight(1f))
                Metric("DEX Δ 24h", percent(coin.dexChange), Modifier.weight(0.85f))
            }
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Score ${coin.score}  ·  Risk ${coin.risk}", style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f))
                Text(coin.labels.joinToString(" · "), style = MaterialTheme.typography.labelSmall,
                    color = if (coin.riskLevel == Risk.HIGH) trend(false) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.widthIn(max = 152.dp))
            }
            if (stale) Text("Saved quote · ${time(coin.observed)}", style = MaterialTheme.typography.labelSmall)
        }
    }
}
