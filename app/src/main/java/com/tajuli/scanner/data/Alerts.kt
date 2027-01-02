package com.tajuli.scanner.data

import com.tajuli.scanner.engine.Costs
import com.tajuli.scanner.model.QuoteOptions
import com.tajuli.scanner.model.Exchange
import com.tajuli.scanner.model.ScannerCoin
import com.tajuli.scanner.model.VolumeRange
import kotlin.math.abs

data class Settings(
    val minVolume: Double? = null, val maxVolume: Double? = null,
    val minDexVolume: Double? = null, val maxDexVolume: Double? = null,
    val exchanges: Set<Exchange> = setOf(Exchange.GATE),
    val theme: String = "System",
    val alerts: Boolean = false, val watchedOnly: Boolean = true,
    val gap: Double? = 20.0, val score: Int? = 70, val liquidityChange: Double? = null,
    val spike: Double? = null, val costs: Costs? = null,
    val quotes: QuoteOptions = QuoteOptions()
) {
    val gateRange get() = VolumeRange(minVolume, maxVolume)
    val dexRange get() = VolumeRange(minDexVolume, maxDexVolume)

    fun matches(coin: ScannerCoin) = coin.exchange in exchanges &&
        gateRange.accepts(coin.gateVolume) && dexRange.accepts(coin.dexVolume24h)
}

data class Decision(val state: AlertState, val message: String?)

fun decide(s: Settings, coin: ScannerCoin, previous: ScannerCoin?, last: AlertState?): Decision {
    if (!coin.hasOpenRoute) return Decision(AlertState(coin.key, "", last?.sent ?: 0L), null)
    val same = previous?.takeIf { it.key == coin.key && it.pairAddress == coin.pairAddress }
    val liquidity = same?.dexLiquidity
    val volume = same?.dexVolume24h
    val active = buildList {
        if (!coin.quoteLoss && coin.swapIssue == null && s.gap != null && abs(coin.displayedGap) >= s.gap) add("gap")
        if (!coin.quoteLoss && coin.swapIssue == null && s.score != null && coin.score >= s.score) add("score")
        if (s.liquidityChange != null && liquidity != null && liquidity > 0 &&
            coin.dexLiquidity != null && abs(coin.dexLiquidity / liquidity - 1) * 100 >= s.liquidityChange)
            add("liquidity")
        if (s.spike != null && volume != null && volume > 0 && coin.dexVolume24h != null &&
            coin.dexVolume24h / volume >= s.spike) add("volume")
    }
    val fresh = active - last?.active.orEmpty().split(",").toSet()
    val sent = last?.sent ?: 0L
    val notify = fresh.isNotEmpty() && (sent == 0L || coin.observed - sent >= 900_000)
    return Decision(AlertState(coin.key, active.joinToString(","), if (notify) coin.observed else sent),
        if (notify) "${coin.exchange.title} · ${coin.symbol} · ${coin.chain.title} · ${if (coin.swap == null) "pool" else "swap"} · ${fresh.joinToString()}" else null)
}
