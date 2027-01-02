package com.tajuli.scanner.model

// Keep quote assumptions separate from legacy pool-price fee estimates to avoid double charging.
data class QuoteOptions(
    val budget: Double = 100.0,
    val count: Int = 3,
    val takerPct: Double? = null,
    val bufferPct: Double? = null,
    val otherUsd: Double? = null,
    val gasOverride: Double? = null
) {
    val valid get() = budget in 0.01..1_000_000.0 && count in 0..10 &&
        listOfNotNull(takerPct, bufferPct).all { it in 0.0..99.99 } &&
        listOfNotNull(otherUsd, gasOverride).all { it in 0.0..1_000_000.0 }
}

data class SwapEstimate(
    val at: Long, val provider: String, val stable: String, val options: QuoteOptions,
    val input: String, val output: String, val cexAverage: Double, val dexAverage: Double,
    val proceedsUsd: Double, val gasUsd: Double?, val takerUsd: Double?, val bufferUsd: Double?,
    val netUsd: Double?, val withdrawal: Withdrawal? = null
) {
    val priceGapPct get() = (dexAverage / cexAverage - 1) * 100
    // A CEX purchase only earns proceeds on the amount that reaches the wallet.
    val gapPct get() = if (withdrawal != null) grossPct else priceGapPct
    val grossPct get() = (proceedsUsd / options.budget - 1) * 100
    val netPct get() = netUsd?.let { it / options.budget * 100 }
}
