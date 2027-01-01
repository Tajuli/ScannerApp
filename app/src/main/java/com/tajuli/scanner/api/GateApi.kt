package com.tajuli.scanner.api

import com.tajuli.scanner.model.Currency
import com.tajuli.scanner.model.Ticker
import retrofit2.http.GET

interface GateApi {

    /**
     * All Gate.io currencies
     * Includes chain information and contract addresses
     */
    @GET("spot/currencies")
    suspend fun getCurrencies(): List<Currency>

    /**
     * All spot tickers
     */
    @GET("spot/tickers")
    suspend fun getTickers(): List<Ticker>

}