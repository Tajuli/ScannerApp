package com.tajuli.scanner.engine

import com.tajuli.scanner.model.*
import kotlin.math.abs
import kotlin.math.roundToInt

data class Costs(val size: Double, val feesPercent: Double, val slippagePercent: Double, val networkUsd: Double)

object OpportunityCalculator {
    fun score(gap: Double, gate: Double, liquidity: Double?, volume: Double?, risk: Int): Int {
        val raw = abs(gap).coerceAtMost(40.0) + 15.0 / (1 + gate / 1000) +
            ((liquidity ?: 0.0) / 4000).coerceAtMost(25.0) +
            ((volume ?: 0.0) / 5000).coerceAtMost(20.0)
        return (raw - risk * 0.4).roundToInt().coerceIn(0, 100)
    }

    fun risks(gap: Double, gate: Double, liquidity: Double?, volume: Double?,
              transfer: Transfer, special: Boolean, symbolConflict: Boolean) = buildMap {
        if (liquidity == null) put("Unknown liquidity", 35)
        else if (liquidity < 10_000) put("Low liquidity", 35)
        if (volume == null || volume == 0.0) put("No confirmed DEX activity", 15)
        if (volume != null && liquidity != null && volume > liquidity * 20) put("Unusual turnover", 30)
        if (gate == 0.0) put("No Gate volume, last trade may be stale", 30)
        if (abs(gap) >= 80) put("Extreme gap", 35)
        if (transfer == Transfer.BLOCKED) put("Transfer restricted or delayed", 60)
        if (transfer == Transfer.UNKNOWN) put("Transfer unverified", 15)
        if (special) put("Gate special treatment", 30)
        if (symbolConflict) put("Different pool symbol, check denomination", 60)
    }

    // Indicative only. Gate top of book has no depth guarantee. DEX USD is a reference price.
    fun estimate(c: ScannerCoin, costs: Costs): Double? {
        if (c.transfer != Transfer.OPEN || costs.size <= 0 || (c.dexLiquidity ?: 0.0) <= 0 ||
            costs.feesPercent < 0 || costs.slippagePercent < 0 || costs.networkUsd < 0) return null
        val multiple = if (c.gapPercent >= 0) c.dexPrice / (c.ask ?: return null)
            else (c.bid ?: return null) / c.dexPrice
        return ((multiple - 1) * 100 - costs.feesPercent - costs.slippagePercent -
            costs.networkUsd / costs.size * 100).takeIf { it.isFinite() }
    }
}
