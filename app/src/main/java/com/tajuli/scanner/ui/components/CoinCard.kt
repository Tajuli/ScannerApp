package com.tajuli.scanner.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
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

private fun quote(value: Double): String {
    val decimal = value.toBigDecimal().stripTrailingZeros()
    return if (decimal.scale() > 15 || decimal.scale() < -15) decimal.toString() else decimal.toPlainString()
}

@Composable
fun MarketPrices(coin: ScannerCoin) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val q = coin.swap
        val side = if (q != null) "avg" else coin.quoteSide?.name ?: "LAST"
        Metric("${coin.exchange.title} $side · USDT", quote(q?.cexAverage ?: coin.referencePrice ?: coin.gatePrice),
            Modifier.weight(1f))
        Metric(if (q == null) "DEX pool · USD" else "Swap avg · ${q.stable}", quote(q?.dexAverage ?: coin.dexPrice),
            Modifier.weight(1f))
    }
}

@Composable
private fun ContractRow(address: String, expanded: Boolean) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (expanded) address else "${address.take(8)}…${address.takeLast(6)}",
            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
        TextButton(onClick = {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            val copied = runCatching {
                checkNotNull(clipboard).setPrimaryClip(ClipData.newPlainText("Token contract", address))
            }.isSuccess
            if (!copied || Build.VERSION.SDK_INT < 33) {
                Toast.makeText(context, if (copied) "Contract copied" else "Could not copy contract",
                    Toast.LENGTH_SHORT).show()
            }
        }) { Text("Copy contract") }
    }
}

@Composable
fun CoinCard(coin: ScannerCoin, saved: Boolean, stale: Boolean, onToggle: () -> Unit,
             fullContract: Boolean = false, open: () -> Unit) {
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
                    Text("${coin.exchange.title} ↔ ${coin.swap?.provider ?: coin.dexName}", style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (coin.swap != null) "Swap gap" else "Pool gap", style = MaterialTheme.typography.labelSmall)
                    Text(percent(coin.routeGap), color = if (coin.hasOpenRoute) trend(coin.displayedGap >= 0)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        modifier = Modifier.widthIn(max = 122.dp))
                }
                StarButton(saved, onToggle)
            }
            MarketPrices(coin)
            coin.swap?.let { q ->
                q.withdrawal?.let { w ->
                    Text("Fee (${if (w.manual) "manual" else "API"})  −${w.fee} · Receive ${w.received} ${coin.symbol}",
                        style = MaterialTheme.typography.bodySmall)
                }
                QuoteSummary(q)
            }
            coin.swapIssue?.let { Text("$it · Profit UNKNOWN", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error) }
            Row {
                Metric("CEX vol · 24h", usd(coin.gateVolume), Modifier.weight(1f))
                Metric("DEX vol · 24h", usd(coin.dexVolume24h), Modifier.weight(1f))
                Metric("Liquidity", usd(coin.dexLiquidity), Modifier.weight(0.85f))
            }
            HorizontalDivider()
            Text("Matched network · ${coin.chain.title}", style = MaterialTheme.typography.labelMedium)
            Text(coin.routeDescription, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RouteStatus("Deposit", coin.deposit, Modifier.weight(1f))
                RouteStatus("Withdraw", coin.withdrawal, Modifier.weight(1f))
            }
            ContractRow(coin.contractAddress, fullContract)
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (coin.hasOpenRoute) "Pool score ${coin.score}  ·  Risk ${coin.risk}" else "Risk ${coin.risk}", style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f))
                Text(if (stale) "SAVED" else coin.labels.joinToString(" · "), style = MaterialTheme.typography.labelSmall,
                    color = if (coin.riskLevel == Risk.HIGH) trend(false) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.widthIn(max = 152.dp))
            }
            Text("DEX Δ 24h  ${percent(coin.dexChange)}", style = MaterialTheme.typography.labelSmall)
            if (stale) Text("Saved quote · ${time(coin.observed)}", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun RouteStatus(label: String, state: Transfer, modifier: Modifier) {
    val color = when (state) {
        Transfer.OPEN -> trend(true)
        Transfer.BLOCKED -> trend(false)
        Transfer.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text("$label · $state", modifier, color = color, style = MaterialTheme.typography.labelMedium)
}
