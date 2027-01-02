package com.tajuli.scanner.api

import com.tajuli.scanner.model.DexPair
import retrofit2.http.GET
import retrofit2.http.Path

interface DexApi {
    @GET("tokens/v1/{chain}/{addresses}")
    suspend fun pools(@Path("chain") chain: String, @Path("addresses") addresses: String): List<DexPair?>
}
