package com.tajuli.scanner.api

import com.google.gson.GsonBuilder
import com.tajuli.scanner.utils.Constants
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    private val gson = GsonBuilder()
        .setLenient()
        .create()

    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
    }

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(
                Constants.CONNECT_TIMEOUT,
                TimeUnit.SECONDS
            )
            .readTimeout(
                Constants.READ_TIMEOUT,
                TimeUnit.SECONDS
            )
            .writeTimeout(
                Constants.WRITE_TIMEOUT,
                TimeUnit.SECONDS
            )
            .addInterceptor(logging)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun retrofit(
        baseUrl: String
    ): Retrofit {

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(
                GsonConverterFactory.create(gson)
            )
            .build()

    }

    val gateApi: GateApi by lazy {
        retrofit(Constants.GATE_BASE_URL)
            .create(GateApi::class.java)
    }

    val dexApi: DexApi by lazy {
        retrofit(Constants.DEX_BASE_URL)
            .create(DexApi::class.java)
    }

}