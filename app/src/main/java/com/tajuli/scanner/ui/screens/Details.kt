package com.tajuli.scanner.ui.screens

import android.content.Intent
import androidx.core.net.toUri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tajuli.scanner.engine.OpportunityCalculator
import com.tajuli.scanner.model.*
import com.tajuli.scanner.ui.components.*
import com.tajuli.scanner.viewmodel.HomeViewModel
import java.util.Locale

fun csv(rows: List<ScannerCoin>) = buildString {
    appendLine("epoch_ms,cex,pair,chain,contract,pool,dex,cex_last_usdt,dex_usd,gap_pct,cex_24h,dex_24h,liquidity,score,risk,deposit,withdrawal,cex_side,cex_quote_usdt")
    for (c in rows) appendLine(listOf(c.observed, c.exchange.title, c.pair, c.chain.slug, c.contractAddress, c.pairAddress,
        c.dexName, c.gatePrice, c.dexPrice, c.routeGap, c.gateVolume, c.dexVolume24h, c.dexLiquidity,
        c.score.takeIf { c.hasOpenRoute }, c.risk, c.deposit, c.withdrawal, c.quoteSide, c.referencePrice).joinToString(",") {
            if (it !is String) it?.toString().orEmpty() else {
                val text = it.replace('"'.toString(), "\"\"").replace(Regex("[\\p{Cntrl}]"), " ").trim()
                val prefix = if (text.firstOrNull() in listOf('=', '+', '-', '@')) "'" else ""
                "\"$prefix$text\""
            }
        })
}

@Composable
fun Details(c: ScannerCoin, saved: Boolean, vm: HomeViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val history by remember(c.key) { vm.store.history(c.key) }.collectAsStateWithLifecycle(emptyList())
    val config by vm.store.settings.collectAsStateWithLifecycle()
    val current by vm.store.scan.collectAsStateWithLifecycle()
    val issue by vm.error.collectAsStateWithLifecycle()
    val estimate = config.costs?.let { OpportunityCalculator.estimate(c, it) }
    fun launch(intent: Intent) {
        runCatching { context.startActivity(intent) }.onFailure {
            Toast.makeText(context, "No compatible app found", Toast.LENGTH_SHORT).show()
        }
    }
    Scaffold { padding ->
        Column(Modifier.padding(padding)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton({
                    val text = "${c.pair} · ${c.chain.title} · ${time(c.observed)}\n${c.exchange.title} ${c.quoteSide?.name ?: "LAST"} ${price(c.referencePrice ?: c.gatePrice)} · " +
                        "${c.dexName} ${price(c.dexPrice)} · Gap ${percent(c.routeGap)}\n" +
                        "Deposit ${c.deposit} · Withdraw ${c.withdrawal}\n" +
                        "Risk ${c.risk}/100 · Indicative prices only\n${c.contractAddress}\n${c.dexUrl}"
                    launch(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, text), "Share market"))
                }) { Icon(Icons.Default.Share, "Share market") }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    CoinCard(c, saved, c.observed != current?.updated || issue != null || c.exchange !in config.exchanges, { vm.toggle(c) }, fullContract = true) {
                        launch(Intent(Intent.ACTION_VIEW, c.dexUrl.toUri()))
                    }
                }
                item {
                    Text("Observed ${time(c.observed)}", style = MaterialTheme.typography.bodySmall)
                    Metric("Pool · ${c.dexName}", c.pairAddress)
                    Row {
                        listOf(c.exchange.title to c.marketUrl, "DexScreener" to c.dexUrl, "Explorer" to c.explorerUrl)
                            .forEach { (name, url) ->
                                TextButton({ launch(Intent(Intent.ACTION_VIEW, url.toUri())) }) { Text(name) }
                            }
                    }
                }
                item {
                    Heading("Transfer route · ${c.chain.title}")
                    Text("${c.exchange.title} spot price compared with the ${c.chain.title} pool for this contract.")
                    Text("Status at scan time. BLOCKED includes delayed withdrawals. UNKNOWN means the exchange did not confirm availability. Check the exchange before transferring.",
                        style = MaterialTheme.typography.bodySmall)
                }
                item {
                    Heading("Spread analysis")
                    Text(c.routeDescription)
                    Text("${c.exchange.title} last trade ${price(c.gatePrice)}")
                    Text("${c.exchange.title} bid ${price(c.bid)}  /  ask ${price(c.ask)}")
                    Text("${c.exchange.title} 24h change ${percent(c.gateChange)}")
                    Text("Liquidity / DEX volume  ${c.ratio?.let { "%.3g×".format(Locale.US, it) } ?: "UNKNOWN"}")
                    c.listed?.let { Text("${c.exchange.title} buying opened ${time(it * 1000)}") }
                    Text(if (estimate != null) "Estimated after costs  ${percent(estimate)}"
                        else "After costs UNKNOWN · needs cost settings, open transfer, quote and liquidity.",
                        fontWeight = FontWeight.SemiBold)
                    Text("Gap compares the DEX pool price with the CEX ask when buying there or bid when selling there. USDT ≈ USD is assumed. Pool prices are indicative. Check the swap quote, fees, limits and transfer status.",
                        style = MaterialTheme.typography.bodySmall)
                }
                item {
                    Heading("Market risk · ${c.riskLevel}")
                    c.warnings.forEach { Text("• $it", color = trend(false)) }
                    Text("${c.exchange.title} chain and base contract matched. Contract security, honeypot, buy/sell tax, liquidity lock and holder concentration are UNKNOWN.")
                    Text("Score rewards absolute gap (40), low CEX volume (15), liquidity (25) and DEX volume (20), minus 40% of risk. A low risk score is no safety guarantee.",
                        style = MaterialTheme.typography.bodySmall)
                }
                item {
                    Heading("Observed history")
                    val pool = history.filter { it.pairAddress == c.pairAddress }
                    if (pool.size < 2) Text("Charts appear after two observations of this pool.")
                    else {
                        Text("${time(pool.first().observed)} – ${time(pool.last().observed)}",
                            style = MaterialTheme.typography.bodySmall)
                        Chart("${c.exchange.title} price", pool) { it.gatePrice }
                        Chart("DEX price", pool) { it.dexPrice }
                        Chart("Liquidity", pool) { it.dexLiquidity }
                        Chart("${c.exchange.title} 24h volume", pool) { it.gateVolume }
                        Chart("DEX 24h volume", pool) { it.dexVolume24h }
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(label: String) {
    Text(label, Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold)
}

@Composable
private fun Chart(label: String, history: List<ScannerCoin>, get: (ScannerCoin) -> Double?) {
    val values = history.mapNotNull(get)
    if (values.size < 2) {
        Text("$label · insufficient observations")
        return
    }
    val low = values.min()
    val high = values.max()
    val first = history.first().observed
    val span = (history.last().observed - first).coerceAtLeast(1)
    val color = MaterialTheme.colorScheme.primary
    Text("$label · ${price(low)} – ${price(high)}", Modifier.padding(top = 12.dp),
        style = MaterialTheme.typography.labelMedium)
    Canvas(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(64.dp)) {
        var last: Offset? = null
        for (coin in history) {
            val point = get(coin)?.let {
                val y = if (high == low) 0.5 else (high - it) / (high - low)
                Offset(size.width * ((coin.observed - first).toFloat() / span), size.height * y.toFloat())
            }
            if (point != null) {
                last?.let { drawLine(color, it, point, 2.dp.toPx()) }
                drawCircle(color, 2.dp.toPx(), point)
            }
            last = point
        }
    }
}

@Composable
fun ActivityPanel(vm: HomeViewModel, open: (ScannerCoin) -> Unit) {
    val recent by vm.store.recent.collectAsStateWithLifecycle(emptyList())
    val scan by vm.store.scan.collectAsStateWithLifecycle()
    val config by vm.store.settings.collectAsStateWithLifecycle()
    val top = remember(scan, config) {
        scan?.coins.orEmpty().filter { config.matches(it) && it.hasOpenRoute }.sortedByDescending { it.gapPercent }.take(5)
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Heading("Latest scan")
            Text("${scan?.scanned ?: 0} CEX markets · ${scan?.coins?.size ?: 0} matched quotes")
            Text("${scan?.ambiguous ?: 0} ambiguous contracts · ${scan?.failed ?: 0} failed checks")
            Heading("Highest gaps")
        }
        items(top, key = { it.key }) { c ->
            OutlinedCard(onClick = { open(c) }) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row {
                        Text("${c.symbol} · ${c.chain.title}", Modifier.weight(1f))
                        Text("${percent(c.routeGap)} · Score ${c.score}")
                    }
                    MarketPrices(c)
                }
            }
        }
        item { Heading("Recent scans") }
        items(recent, key = { it.time }) {
            Metric(time(it.time), "${it.scanned} scanned · ${it.matched} matched · ${it.failed} failed")
        }
        if (recent.isEmpty()) item { Text("No completed scans yet.") }
    }
}
