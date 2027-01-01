package com.tajuli.scanner.model

data class ScannerCoin(

    // Basic
    val symbol: String,
    val pair: String,

    // Gate.io
    val gatePrice: Double,
    val gateVolume: Double,

    // Contract
    val contractAddress: String?,
    val chain: String?,

    // DEX
    val dexPrice: Double,
    val dexLiquidity: Double,
    val dexVolume24h: Double,

    // Difference
    val gapPercent: Double,

    // Optional info
    val dexName: String?,
    val pairAddress: String?,
    val url: String?,

    // Ranking
    val score: Int = 0

) {

    /**
     * Opportunity
     */
    val isOpportunity: Boolean
        get() =
            gapPercent >= 20 &&
            dexLiquidity >= 50_000 &&
            gateVolume <= 1_000

    /**
     * Pretty Text
     */
    val gapText: String
        get() = String.format("%.2f%%", gapPercent)

    val gatePriceText: String
        get() = "$%.8f".format(gatePrice)

    val dexPriceText: String
        get() = "$%.8f".format(dexPrice)

    val liquidityText: String
        get() = "$%,.0f".format(dexLiquidity)

    val volumeText: String
        get() = "$%,.0f".format(dexVolume24h)

}