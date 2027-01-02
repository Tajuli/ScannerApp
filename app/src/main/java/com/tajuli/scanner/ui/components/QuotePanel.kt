package com.tajuli.scanner.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tajuli.scanner.model.*
import java.util.Locale

fun dollars(amount: Double?): String = when {
    amount == null -> "UNKNOWN"
    amount == 0.0 -> "$0.00"
    kotlin.math.abs(amount) < 0.01 -> price(amount)
    else -> "$%.2f".format(Locale.US, amount)
}

@Composable
fun QuoteSummary(q: SwapEstimate) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("${q.provider} · ${dollars(q.options.budget)} · ${time(q.at)}",
                style = MaterialTheme.typography.labelSmall)
            Text("Gross  ${dollars(q.proceedsUsd - q.options.budget)}  ·  ${percent(q.grossPct)}", style = MaterialTheme.typography.bodySmall)
            Text("Est. net  ${dollars(q.netUsd)}" + (q.netPct?.let { "  (${percent(it)})" } ?: ""),
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = q.netUsd?.let { trend(it > 0) } ?: MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun QuoteBreakdown(c: ScannerCoin, options: QuoteOptions, stale: Boolean, busy: Boolean,
                   enabled: Boolean, refresh: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Swap quote", style = MaterialTheme.typography.titleMedium)
        val q = c.swap
        if (stale) Text("Saved snapshot only. Refresh to recheck this route.",
            color = MaterialTheme.colorScheme.error)
        if (q == null) {
            Text(c.swapIssue ?: if (c.hasOpenRoute) "No swap quote for this scan." else "No open route to quote.")
            Text("Swap gap and profit UNKNOWN", fontWeight = FontWeight.SemiBold)
        } else {
            val buy = c.quoteSide == QuoteSide.ASK
            Text("${q.provider} · ${c.chain.title} · ${time(q.at)}")
            Text("${q.input} ${if (buy) c.symbol else q.stable} → ${q.output} ${if (buy) q.stable else c.symbol}")
            Text("CEX average  ${price(q.cexAverage)} · Swap average  ${price(q.dexAverage)}")
            Text("Swap gap  ${percent(q.gapPct)} · Pool gap  ${percent(c.gapPercent)}")
            Text("Budget  ${dollars(q.options.budget)} · Proceeds  ${dollars(q.proceedsUsd)}")
            Text("CEX taker  ${dollars(q.takerUsd)} · Slippage buffer  ${dollars(q.bufferUsd)}")
            Text("Withdrawal + other  ${dollars(q.options.transferUsd)}")
            Text("Swap gas (${if (q.options.gasOverride == null) "provider" else "manual"})  ${dollars(q.gasUsd)}")
            Text("Estimated net  ${dollars(q.netUsd)} · ${percent(q.netPct)}", fontWeight = FontWeight.Bold)
            if (q.netUsd == null) Text("Fill missing costs under Settings → Swap quotes, then refresh.")
            if (q.options != options) Text("Settings changed. Refresh to use the new amounts.")
        }
        Text("The swap may use other pools on this chain. Stablecoins are valued at USD parity. Fees in the swap output are already included. CEX fees and transfer costs are USD estimates. Token taxes, price changes and actual fills are unverified.",
            style = MaterialTheme.typography.bodySmall)
        Button(onClick = refresh, enabled = enabled && !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Refreshing…" else "Refresh · quote ${dollars(options.budget)}")
        }
        if (!enabled) Text("Enable ${c.exchange.title} in Settings to refresh.")
    }
}
