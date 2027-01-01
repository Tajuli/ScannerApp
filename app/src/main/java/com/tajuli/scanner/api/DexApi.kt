package com.tajuli.scanner.api

import com.tajuli.scanner.model.DexResponse
import retrofit2.http.GET
import retrofit2.http.Path

interface DexApi {

    /**
     * Search all DEX pairs by contract address
     *
     * Example:
     * https://api.dexscreener.com/latest/dex/tokens/0x....
     */
    @GET("dex/tokens/{contract}")
    suspend fun getTokenInfo(
        @Path("contract") contract: String
    ): DexResponse

}