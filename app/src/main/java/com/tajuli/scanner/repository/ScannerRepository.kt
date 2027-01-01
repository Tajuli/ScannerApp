package com.tajuli.scanner.repository

import com.tajuli.scanner.api.RetrofitClient
import com.tajuli.scanner.model.Currency
import com.tajuli.scanner.model.Ticker

class ScannerRepository {

    private val gateApi = RetrofitClient.gateApi
    private val dexApi = RetrofitClient.dexApi

    suspend fun getCurrencies(): List<Currency> {
        return try {
            gateApi.getCurrencies()
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getTickers(): List<Ticker> {
        return try {
            gateApi.getTickers()
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getLowVolumeTickers(
        maxQuoteVolume: Double = 1000.0
    ): List<Ticker> {

        val tickers = getTickers()

        return tickers.filter {

            val volume =
                it.quoteVolume?.toDoubleOrNull() ?: 0.0

            volume <= maxQuoteVolume

        }
    }

    fun findCurrency(
        symbol: String,
        currencies: List<Currency>
    ): Currency? {

        return currencies.firstOrNull {

            it.currency.equals(
                symbol,
                ignoreCase = true
            )

        }

    }

    fun getFirstContractAddress(
        currency: Currency
    ): String? {

        return currency.chains
            .firstOrNull {
                !it.contractAddress.isNullOrBlank()
            }
            ?.contractAddress

    }

    suspend fun getDexInfo(
        contract: String
    ) =
        dexApi.getTokenInfo(contract)

}