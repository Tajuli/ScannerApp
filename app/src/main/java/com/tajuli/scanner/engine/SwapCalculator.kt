package com.tajuli.scanner.engine

import com.tajuli.scanner.model.*
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

internal class QuoteIssue(message: String) : Exception(message)

internal object SwapCalculator {
    private val precision = MathContext(34, RoundingMode.DOWN)

    // Buy with quote currency across asks, or sell base tokens into bids. No extrapolation.
    fun fill(levels: List<List<String>>?, amount: BigDecimal, buy: Boolean): BigDecimal {
        if (levels.isNullOrEmpty()) throw QuoteIssue("No CEX depth")
        require(amount.signum() > 0)
        var remaining = amount
        var received = BigDecimal.ZERO
        var prior: BigDecimal? = null
        for (level in levels) {
            val price = BigDecimal(level[0])
            val quantity = BigDecimal(level[1])
            require(price.signum() > 0 && quantity.signum() > 0 &&
                price.scale() in -50..60 && quantity.scale() in -50..60)
            if (prior != null) require(if (buy) price > prior else price < prior)
            prior = price
            val capacity = if (buy) price * quantity else quantity
            val used = remaining.min(capacity)
            received += if (buy) used.divide(price, precision) else used * price
            remaining -= used
            if (remaining.signum() == 0) return received
        }
        throw QuoteIssue("Insufficient CEX depth for this amount")
    }

    fun units(amount: BigDecimal, decimals: Int): String {
        require(decimals in 0..36)
        val raw = amount.movePointRight(decimals).setScale(0, RoundingMode.DOWN)
        if (raw.signum() <= 0) throw QuoteIssue("Amount below token precision")
        return raw.toPlainString()
    }

    fun estimate(
        options: QuoteOptions, buyOnCex: Boolean, input: BigDecimal, output: BigDecimal,
        sellBook: List<List<String>>?, swapGas: Double?, provider: String, stable: String, now: Long,
        withdrawal: Withdrawal? = null
    ): SwapEstimate {
        require(options.valid && input.signum() > 0 && output.signum() > 0)
        val budget = options.budget
        val proceeds = if (buyOnCex) output.toDouble() else fill(sellBook, output, false).toDouble()
        require(!buyOnCex || (withdrawal != null && input.compareTo(BigDecimal(withdrawal.received)) == 0))
        val cexAverage = if (buyOnCex) budget / checkNotNull(withdrawal).purchased.toDouble() else proceeds / output.toDouble()
        val dexAverage = if (buyOnCex) proceeds / input.toDouble() else input.toDouble() / output.toDouble()
        require(listOf(proceeds, cexAverage, dexAverage).all { it.isFinite() && it > 0 })
        val gas = options.gasOverride ?: swapGas?.takeIf { it.isFinite() && it >= 0 }
        val taker = options.takerPct?.let { (if (buyOnCex) budget else proceeds) * it / 100 }
        val buffer = options.bufferPct?.let { proceeds * it / 100 }
        // Swap route fees and pool impact are already reflected in the quoted output.
        val net = if (gas != null && taker != null && buffer != null && options.otherUsd != null)
            proceeds - budget - taker - gas - buffer - options.otherUsd else null
        return SwapEstimate(now, provider, stable, options, input.stripTrailingZeros().toPlainString(),
            output.stripTrailingZeros().toPlainString(), cexAverage, dexAverage, proceeds, gas, taker, buffer, net, withdrawal)
            .also { require(it.gapPct.isFinite() && it.grossPct.isFinite() && it.netPct?.isFinite() != false) }
    }
}
