package com.tajuli.scanner.api

import com.tajuli.scanner.model.*
import retrofit2.http.GET

interface GateApi {
    @GET("spot/currencies") suspend fun getCurrencies(): List<Currency?>
    @GET("spot/currency_pairs") suspend fun getMarkets(): List<Market?>
    @GET("spot/tickers") suspend fun getTickers(): List<Ticker?>
}
