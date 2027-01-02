package com.tajuli.scanner.api

import com.google.gson.GsonBuilder
import com.google.gson.Strictness
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .build()

    fun retrofit(url: String): Retrofit = Retrofit.Builder()
        .baseUrl(url).client(client)
        .addConverterFactory(GsonConverterFactory.create(
            GsonBuilder().setStrictness(Strictness.STRICT).create()
        )).build()

    val mexcApi by lazy { retrofit("https://api.mexc.com/").create(MexcApi::class.java) }
    val kucoinApi by lazy { retrofit("https://api.kucoin.com/").create(KucoinApi::class.java) }
    val bitgetApi by lazy { retrofit("https://api.bitget.com/").create(BitgetApi::class.java) }
    val htxApi by lazy { retrofit("https://api.htx.com/").create(HtxApi::class.java) }
    val wallet by lazy { retrofit("https://api.gateio.ws/").create(GateWalletApi::class.java) }
    val gateApi by lazy { retrofit("https://api.gateio.ws/api/v4/").create(GateApi::class.java) }
    val dexApi by lazy { retrofit("https://api.dexscreener.com/").create(DexApi::class.java) }
}
