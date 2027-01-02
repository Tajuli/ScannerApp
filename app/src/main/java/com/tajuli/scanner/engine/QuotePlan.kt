package com.tajuli.scanner.engine

import com.tajuli.scanner.data.Settings
import com.tajuli.scanner.model.*
import kotlinx.coroutines.*

data class QuotePlan(val filters: Filters, val watching: Boolean, val preferred: String? = null,
                     val manualFee: String? = null) {
    suspend fun enrich(scan: Scan, settings: Settings, saved: Set<String>,
                       progress: (Progress) -> Unit, check: suspend (ScannerCoin, QuoteOptions) -> ScannerCoin): Scan {
        val options = settings.quotes
        if (!options.valid) return scan
        val eligible = scan.coins.filter { it.hasOpenRoute && it.exchange in settings.exchanges }
        val candidates = if (preferred != null) eligible.filter { it.key == preferred }
        else {
            val rows = eligible.filter { if (watching) it.key in saved else settings.matches(it) }
            val order = if (filters.order in setOf(Order.NET, Order.SWAP)) Order.GAP else filters.order
            filters.copy(order = order).apply(rows, watching).take(options.count)
        }
        if (candidates.isEmpty()) return scan
        val updates = mutableMapOf<String, ScannerCoin>()
        progress(Progress(0, candidates.size, true))
        for (batch in candidates.chunked(2)) {
            coroutineScope { batch.map { c -> async {
                val fallback = manualFee.takeIf { c.key == preferred && c.quoteSide == QuoteSide.ASK }
                check(c.copy(manualFee = fallback), options)
            } }.awaitAll() }
                .forEach { updates[it.key] = it }
            progress(Progress(updates.size, candidates.size, true))
        }
        return scan.copy(coins = scan.coins.map { updates[it.key] ?: it })
    }
}
