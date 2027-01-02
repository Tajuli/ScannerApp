package com.tajuli.scanner.engine

import com.tajuli.scanner.model.*

internal data class Candidate(
    val network: Network, val address: String, val asset: Currency, val chain: Chain,
    val market: Market, val ticker: Ticker, val volume: Double, val price: Double,
    val exchange: Exchange = Exchange.GATE
) {
    val key get() = exchange.key(network, address)
}

internal fun String?.number() = this?.toDoubleOrNull()?.takeIf { it.isFinite() }
internal fun String?.price() = number()?.takeIf { it > 0 }
private fun Double?.amount() = this?.takeIf { it.isFinite() && it >= 0 }

internal object CoinMapper {
    private val poolId = Regex("[A-Za-z0-9_-]{1,180}")

    private fun route(c: Candidate, globalOff: Boolean?, chainOff: Boolean?, delayed: Boolean = false) = when {
        globalOff == true || chainOff == true || delayed -> Transfer.BLOCKED
        chainOff == false && (globalOff == false || c.exchange != Exchange.GATE) -> Transfer.OPEN
        else -> Transfer.UNKNOWN
    }

    fun map(c: Candidate, pairs: List<DexPair>, observed: Long): ScannerCoin? {
        // Recheck the original CEX route at the price boundary, even for a shared DEX batch.
        if (c.exchange.network(c.chain.name) != c.network ||
            c.network.normalize(c.chain.contractAddress) != c.address) return null
        val pool = pairs.asSequence().filter {
            it.chainId == c.network.slug && c.network.normalize(it.baseToken?.address) == c.address &&
                poolId.matches(it.pairAddress.orEmpty()) && it.priceUsd.price() != null
        }.maxWithOrNull(compareBy<DexPair> { it.liquidity?.usd.amount() }
            .thenBy { it.volume?.h24.amount() }.thenBy { it.pairAddress }) ?: return null
        val dexPrice = pool.priceUsd.price() ?: return null
        // A stale last trade can sit outside the order book. Never infer a direction from it.
        val ask = c.ticker.lowestAsk.price()
        val bid = c.ticker.highestBid.price()
        val side = when {
            bid != null && ask != null && bid > ask -> null
            ask != null && dexPrice > ask -> QuoteSide.ASK
            bid != null && dexPrice < bid -> QuoteSide.BID
            else -> null
        }
        val gap = when (side) {
            QuoteSide.ASK -> (dexPrice / checkNotNull(ask) - 1) * 100
            QuoteSide.BID -> (dexPrice / checkNotNull(bid) - 1) * 100
            null -> 0.0
        }
        if (!gap.isFinite()) return null
        val deposit = route(c, c.asset.depositDisabled, c.chain.depositDisabled)
        val withdrawal = route(c, c.asset.withdrawDisabled, c.chain.withdrawDisabled,
            c.chain.delayed == true || c.asset.withdrawDelayed == true)
        val transfer = when (side) {
            QuoteSide.ASK -> withdrawal
            QuoteSide.BID -> deposit
            null -> Transfer.UNKNOWN
        }
        val liquidity = pool.liquidity?.usd.amount()
        val volume = pool.volume?.h24.amount()
        val symbol = c.market.base ?: return null
        val conflict = pool.baseToken?.symbol?.equals(symbol, true) == false
        val flags = OpportunityCalculator.risks(gap, c.volume, liquidity, volume, transfer,
            c.market.special == true, conflict)
        val risk = flags.values.sum().coerceAtMost(100)
        return ScannerCoin(symbol, (c.asset.name ?: pool.baseToken?.name ?: symbol).take(100),
            c.market.id ?: return null, c.network, c.address, pool.pairAddress ?: return null,
            pool.dexId?.take(50) ?: "UNKNOWN", c.price, c.volume, c.ticker.changePercentage.number(),
            bid, ask, dexPrice, liquidity, volume,
            pool.priceChange?.h24?.takeIf { it.isFinite() }, gap,
            if (transfer == Transfer.OPEN) OpportunityCalculator.score(gap, c.volume, liquidity, volume, risk) else 0,
            risk, flags.keys.toList(),
            transfer, c.market.listed?.takeIf { it in 1..(observed / 1000) }, observed, c.exchange, deposit, withdrawal, side,
            terms = c.chain.terms)
    }
}
