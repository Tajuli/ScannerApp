package com.tajuli.scanner.engine

import kotlin.math.max
import kotlin.math.min

object OpportunityCalculator {

    /**
     * Returns a score between 0 and 100.
     */
    fun calculateScore(
        gapPercent: Double,
        gateVolume: Double,
        dexLiquidity: Double,
        dexVolume24h: Double
    ): Int {

        var score = 0.0

        // Price gap (0 - 50)
        score += min(gapPercent, 100.0) * 0.5

        // Lower Gate volume = higher score (0 - 20)
        score += when {
            gateVolume < 100 -> 20
            gateVolume < 500 -> 15
            gateVolume < 1000 -> 10
            gateVolume < 5000 -> 5
            else -> 0
        }

        // DEX Liquidity (0 - 15)
        score += when {
            dexLiquidity > 1_000_000 -> 15
            dexLiquidity > 250_000 -> 12
            dexLiquidity > 100_000 -> 10
            dexLiquidity > 50_000 -> 7
            dexLiquidity > 10_000 -> 4
            else -> 0
        }

        // DEX Volume (0 - 15)
        score += when {
            dexVolume24h > 2_000_000 -> 15
            dexVolume24h > 500_000 -> 12
            dexVolume24h > 100_000 -> 10
            dexVolume24h > 25_000 -> 7
            dexVolume24h > 5_000 -> 4
            else -> 0
        }

        return max(0, min(score.toInt(), 100))
    }
}