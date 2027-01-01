package com.tajuli.scanner.model

import com.google.gson.annotations.SerializedName

data class DexPair(

    @SerializedName("chainId")
    val chainId: String? = null,

    @SerializedName("dexId")
    val dexId: String? = null,

    @SerializedName("url")
    val url: String? = null,

    @SerializedName("pairAddress")
    val pairAddress: String? = null,

    @SerializedName("baseToken")
    val baseToken: Token? = null,

    @SerializedName("quoteToken")
    val quoteToken: Token? = null,

    @SerializedName("priceNative")
    val priceNative: String? = null,

    @SerializedName("priceUsd")
    val priceUsd: String? = null,
    val priceChange: PriceChange? = null,

    @SerializedName("liquidity")
    val liquidity: Liquidity? = null,

    @SerializedName("volume")
    val volume: Volume? = null
)