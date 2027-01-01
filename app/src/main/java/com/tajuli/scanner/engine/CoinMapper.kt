package com.tajuli.scanner.engine

import com.tajuli.scanner.model.DexPair
import com.tajuli.scanner.model.ScannerCoin
import com.tajuli.scanner.model.Ticker
import com.tajuli.scanner.utils.PriceUtils

object CoinMapper {

    /**
     * Select the best DEX pair.
     * Priority:
     * 1. Highest Liquidity
     * 2. Highest 24h Volume
     */
    fun selectBestPair(
        pairs: List<DexPair>
    ): DexPair? {

        return pairs.maxWithOrNull(
            compareBy<DexPair> {
                it.liquidity?.usd ?: 0.0
            }.thenBy {
                it.volume?.h24 ?: 0.0
            }
        )

    }

    /**
     * Convert Gate + DEX data
     * into ScannerCoin
     */
    fun map(

        ticker: Ticker,

        symbol: String,

        contract: String,

        pair: DexPair

    ): ScannerCoin? {

        val gatePrice =
    ticker.lastPrice.toDoubleOrNull()
        ?: return null

        val dexPrice =
            pair.priceUsd?.toDoubleOrNull()
                ?: return null

        val gateVolume =
            ticker.quoteVolume
                ?.toDoubleOrNull()
                ?: 0.0

        val liquidity =
            pair.liquidity?.usd
                ?: 0.0

        val dexVolume =
            pair.volume?.h24
                ?: 0.0

        val gap =
            PriceUtils.calculateGapPercent(
                gatePrice,
                dexPrice
            )

        val score =
            PriceUtils.calculateScore(
                gap,
                gateVolume,
                liquidity,
                dexVolume
            )

        return ScannerCoin(

            symbol = symbol,

            pair = ticker.currencyPair,

            gatePrice = gatePrice,

            gateVolume = gateVolume,

            contractAddress = contract,

            chain = pair.chainId,

            dexPrice = dexPrice,

            dexLiquidity = liquidity,

            dexVolume24h = dexVolume,

            gapPercent = gap,

            dexName = pair.dexId,

            pairAddress = pair.pairAddress,

            url = pair.url,

            score = score

        )

    }

}
