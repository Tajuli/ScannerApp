package com.tajuli.scanner.api

import retrofit2.http.*

// Public exact-input quotes only. No wallet address, signing, approvals or execution.
internal interface SwapApi {
    @GET("https://li.quest/v1/token")
    suspend fun metadata(@Query("chain") chain: Long, @Query("token") contract: String): TokenInfo

    @Headers("X-Client-Id: scannerapp-android")
    @GET("https://aggregator-api.kyberswap.com/{network}/api/v1/routes?gasInclude=true")
    suspend fun kyber(@Path("network") network: String, @Query("tokenIn") input: String,
                      @Query("tokenOut") output: String, @Query("amountIn") amount: String): KyberReply

    @GET("https://api.jup.ag/swap/v2/order")
    suspend fun jupiter(@Query("inputMint") input: String, @Query("outputMint") output: String,
                        @Query("amount") amount: String): JupiterReply

    @GET("https://api.gateio.ws/api/v4/spot/order_book?limit=50")
    suspend fun gate(@Query("currency_pair") symbol: String): Depth
    @GET("https://api.bitget.com/api/v2/spot/market/orderbook?type=step0&limit=50")
    suspend fun bitget(@Query("symbol") symbol: String): DepthReply
    @GET("https://api.htx.com/market/depth?type=step0")
    suspend fun htx(@Query("symbol") symbol: String): DepthReply
    @GET("https://api.mexc.com/api/v3/depth?limit=50")
    suspend fun mexc(@Query("symbol") symbol: String): Depth
    @GET("https://api.kucoin.com/api/v1/market/orderbook/level2_20")
    suspend fun kucoin(@Query("symbol") symbol: String): DepthReply
}

internal data class Depth(val asks: List<List<String>>?, val bids: List<List<String>>?)
internal data class DepthReply(val code: String?, val status: String?, val tick: Depth?, val data: Depth?)
internal data class TokenInfo(val chainId: Long?, val address: String?, val decimals: Int?)
internal data class KyberReply(val code: Int?, val data: KyberData?)
internal data class KyberData(val routeSummary: KyberRoute?)
internal data class KyberRoute(
    val tokenIn: String?, val tokenOut: String?, val amountIn: String?, val amountOut: String?,
    val gasUsd: String?, val l1FeeUsd: String?, val timestamp: Long?
)
internal data class JupiterReply(
    val inputMint: String?, val outputMint: String?, val inAmount: String?, val outAmount: String?,
    val swapMode: String?, val errorCode: Int?
)
