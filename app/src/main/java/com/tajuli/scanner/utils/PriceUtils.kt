package com.tajuli.scanner.utils

import kotlin.math.abs

object PriceUtils {

    /**
     * Calculate price gap percentage.
     *
     * Example:
     * Gate = 0.10
     * Dex  = 0.15
     *
     * Result = +50%
     */
    fun calculateGapPercent(
        gatePrice: Double,
        dexPrice: Double
    ): Double {

        if (gatePrice <= 0.0) return 0.0

        return ((dexPrice - gatePrice) / gatePrice) * 100.0
    }

    /**
     * Calculate opportunity score.
     *
     * Score: 0 - 100
     */
    fun calculateScore(
        gapPercent: Double,
        gateVolume: Double,
        dexLiquidity: Double,
        dexVolume24h: Double
    ): Int {

        var score = 0

        // Price gap
        score += when {
            gapPercent >= 200 -> 40
            gapPercent >= 100 -> 30
            gapPercent >= 50 -> 20
            gapPercent >= 20 -> 10
            else -> 0
        }

        // Low Gate volume
        score += when {
            gateVolume <= 100 -> 25
            gateVolume <= 500 -> 20
            gateVolume <= 1000 -> 15
            gateVolume <= 5000 -> 10
            else -> 0
        }

        // Good liquidity
        score += when {
            dexLiquidity >= 1_000_000 -> 20
            dexLiquidity >= 500_000 -> 18
            dexLiquidity >= 100_000 -> 15
            dexLiquidity >= 50_000 -> 10
            else -> 0
        }

        // DEX trading activity
        score += when {
            dexVolume24h >= 5_000_000 -> 15
            dexVolume24h >= 1_000_000 -> 12
            dexVolume24h >= 250_000 -> 10
            dexVolume24h >= 50_000 -> 5
            else -> 0
        }

        return score.coerceIn(0, 100)
    }

    fun isHotCoin(score: Int): Boolean = score >= 70

    fun formatUsd(value: Double): String {
        return "$" + "%,.2f".format(value)
    }

    fun formatPrice(price: Double): String {
        return if (price >= 1) {
            "%.4f".format(price)
        } else {
            "%.8f".format(price)
        }
    }

    fun formatPercent(percent: Double): String {
        val sign = if (percent >= 0) "+" else "-"
        return sign + "%.2f".format(abs(percent)) + "%"
    }
}