package com.tajuli.scanner.repository

import com.tajuli.scanner.api.*
import com.tajuli.scanner.engine.WithdrawalCalculator
import com.tajuli.scanner.engine.QuoteIssue
import com.tajuli.scanner.engine.SwapCalculator
import com.tajuli.scanner.model.*
import kotlinx.coroutines.*
import retrofit2.HttpException
import java.math.BigDecimal

// Native USDC except on BSC, where we use Binance-Peg USDT. No cross-chain fallback.
internal data class Settlement(val id: Long, val address: String, val decimals: Int = 6, val symbol: String = "USDC")
internal fun settlement(chain: Network) = when (chain) {
    Network.ETH -> Settlement(1, "0xa0b86991c6218b36c1d19d4a2e9eb0ce3606eb48")
    Network.BNB -> Settlement(56, "0x55d398326f99059ff775485246999027b3197955", 18, "USDT")
    Network.BASE -> Settlement(8453, "0x833589fcd6edb6e08f4c7c32d4f71b54bda02913")
    Network.SOL -> Settlement(1151111081099710, "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v")
    Network.ARB -> Settlement(42161, "0xaf88d065e77c8cc2239327c5edb3a432268e5831")
    Network.POL -> Settlement(137, "0x3c499c542cef5e3811e1192ce70d8cc03d5c3359")
    Network.OP -> Settlement(10, "0x0b2c639c533813f4aa9d7837caf62653d097ff85")
    Network.AVAX -> Settlement(43114, "0xb97ef9ef8734c71904d8002f8b6bc66dd9c48a6e")
}

internal class SwapRepository(
    private val api: SwapApi = RetrofitClient.retrofit("https://li.quest/").create(SwapApi::class.java),
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val books = Exchange.entries.associateWith { Pacer(300) }
    private val metadata = Pacer(600)
    private val kyber = Pacer(650)
    private val jupiter = Pacer(1200)
    private val cache = java.util.concurrent.ConcurrentHashMap<Pair<Network, String>, Int>()

    private suspend fun decimals(c: ScannerCoin, stable: Settlement): Int {
        val key = c.chain to c.contractAddress
        cache[key]?.let { return it }
        val token = metadata.call { api.metadata(stable.id, c.contractAddress) }
        val digits = token.decimals
        if (token.chainId != stable.id || c.chain.normalize(token.address) != c.contractAddress ||
            digits == null || digits !in 0..36) throw QuoteIssue("Token precision unverified")
        if (cache.size >= 512) cache.clear()
        cache[key] = digits
        return digits
    }

    private suspend fun depth(c: ScannerCoin): Depth = books.getValue(c.exchange).call {
        val symbol = c.pair.replace("_", "")
        when (c.exchange) {
            Exchange.GATE -> api.gate(c.pair)
            Exchange.BITGET -> api.bitget(symbol).takeIf { it.code == "00000" }?.data
            Exchange.HTX -> api.htx(symbol.lowercase()).takeIf { it.status == "ok" }?.tick
            Exchange.MEXC -> api.mexc(symbol)
            Exchange.KUCOIN -> api.kucoin(c.pair.replace('_','-')).takeIf { it.code == "200000" }?.data
        } ?: throw QuoteIssue("No CEX order book")
    }

    private suspend fun quote(c: ScannerCoin, options: QuoteOptions): SwapEstimate {
        require(c.hasOpenRoute && options.valid && c.pair == c.symbol + "_USDT")
        val chain = c.chain
        val stable = settlement(chain)
        val token = chain.normalize(c.contractAddress) ?: throw QuoteIssue("Invalid contract")
        if (token == stable.address) throw QuoteIssue("Token equals settlement asset")
        val buy = c.quoteSide == QuoteSide.ASK
        if (buy && c.terms?.fee == null && c.manualFee == null)
            throw QuoteIssue("Withdrawal fee UNKNOWN · enter token fee in Details")
        val digits = decimals(c, stable)
        val from = if (buy) token else stable.address
        val to = if (buy) stable.address else token
        val inDigits = if (buy) digits else stable.decimals
        val outDigits = if (buy) stable.decimals else digits
        val budget = BigDecimal.valueOf(options.budget)
        val withdrawal = if (buy) WithdrawalCalculator.calculate(
            SwapCalculator.fill(depth(c).asks, budget, true), digits, c.terms, c.manualFee
        ) else null
        val amount = SwapCalculator.units(withdrawal?.let { BigDecimal(it.received) } ?: budget, inDigits)
        val input = BigDecimal(amount).movePointLeft(inDigits)
        if (!buy && input.compareTo(budget) != 0) throw QuoteIssue("Too many decimals for settlement token")
        val raw: String?
        val gas: Double?
        val provider: String
        if (chain == Network.SOL) {
            provider = "Jupiter"
            val route = jupiter.call { api.jupiter(from, to, amount) }
            require((route.errorCode == null || route.errorCode == 0) && route.swapMode == "ExactIn" &&
                route.inputMint == from && route.outputMint == to && route.inAmount == amount)
            raw = route.outAmount
            gas = null // No wallet-specific Solana fee estimate without a taker.
        } else {
            provider = "KyberSwap"
            val result = kyber.call { api.kyber(chain.slug, from, to, amount) }
            val route = result.data?.routeSummary ?: throw QuoteIssue("No swap route")
            require(result.code == 0 && chain.normalize(route.tokenIn) == from &&
                chain.normalize(route.tokenOut) == to && route.amountIn == amount)
            route.timestamp?.let {
                if (it !in (clock() / 1000 - 90)..(clock() / 1000 + 30)) throw QuoteIssue("Stale quote")
            }
            raw = route.amountOut
            gas = route.gasUsd?.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
        }
        require(raw != null && raw.length in 1..78 && raw.all { it in '0'..'9' })
        val output = BigDecimal(raw).movePointLeft(outDigits)
        if (output.signum() == 0) throw QuoteIssue("No swap output")
        val bids = if (buy) null else depth(c).bids
        return SwapCalculator.estimate(options, buy, input, output, bids, gas, provider, stable.symbol, clock(), withdrawal)
    }

    suspend fun check(c: ScannerCoin, options: QuoteOptions): ScannerCoin {
        val clean = c.copy(swap = null, swapIssue = null, manualFee = null)
        if (!c.hasOpenRoute) return clean
        return try {
            val result = withTimeoutOrNull(12_000) { quote(c, options) }
            if (result != null) clean.copy(swap = result) else clean.copy(swapIssue = "Quote timed out")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            clean.copy(swapIssue = when (e) {
                is QuoteIssue -> e.message
                is RateLimited -> "Quote rate limited"
                is HttpException -> "Quote unavailable (HTTP ${e.code()})"
                else -> "Quote unavailable or invalid"
            })
        }
    }
}
