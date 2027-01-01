package com.tajuli.scanner.engine

import com.tajuli.scanner.model.Currency
import com.tajuli.scanner.model.ScannerCoin
import com.tajuli.scanner.model.Ticker
import com.tajuli.scanner.repository.ScannerRepository
import com.tajuli.scanner.utils.PriceUtils
import com.tajuli.scanner.utils.VolumeUtils

class ScannerEngine(
    private val repository: ScannerRepository
) {

    suspend fun scan(
        maxGateVolume: Double = 1000.0
    ): List<ScannerCoin> {

        val currencies = repository.getCurrencies()

        val tickers = repository
            .getLowVolumeTickers(maxGateVolume)

        val result = mutableListOf<ScannerCoin>()

        for (ticker in tickers) {

            val currency = repository.findCurrency(
                ticker.currencyPair.substringBefore("_"),
                currencies
            ) ?: continue

            val contract = repository
                .getFirstContractAddress(currency)
                ?: continue

            try {

                val dex = repository.getDexInfo(contract)

                val pair = dex.pairs.maxByOrNull {
                    it.liquidity?.usd ?: 0.0
                } ?: continue

                val gatePrice =
    ticker.lastPrice.toDoubleOrNull() ?: continue

                val dexPrice =
                    pair.priceUsd?.toDoubleOrNull() ?: continue

                val liquidity =
                    pair.liquidity?.usd ?: 0.0

                val dexVolume =
                    pair.volume?.h24 ?: 0.0

                if (!VolumeUtils.shouldShowCoin(
                        ticker.quoteVolume?.toDoubleOrNull() ?: 0.0,
                        liquidity,
                        dexVolume
                    )
                ) continue

                val gap = PriceUtils.calculateGapPercent(
                    gatePrice,
                    dexPrice
                )

                val score = PriceUtils.calculateScore(
                    gap,
                    ticker.quoteVolume?.toDoubleOrNull() ?: 0.0,
                    liquidity,
                    dexVolume
                )

                result.add(
                    ScannerCoin(
                        symbol = currency.currency,
                        pair = ticker.currencyPair,
                        gatePrice = gatePrice,
                        gateVolume = ticker.quoteVolume?.toDoubleOrNull() ?: 0.0,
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
                )

            } catch (_: Exception) {
                // Skip failed token
            }

        }

        return result.sortedByDescending {
            it.score
        }

    }
}
