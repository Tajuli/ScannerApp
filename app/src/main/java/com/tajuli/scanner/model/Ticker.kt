package com.tajuli.scanner.model

import com.google.gson.annotations.SerializedName

data class Ticker(

    @SerializedName("currency_pair")
    val currencyPair: String,

    @SerializedName("last")
    val lastPrice: String,

    @SerializedName("lowest_ask")
    val lowestAsk: String? = null,

    @SerializedName("highest_bid")
    val highestBid: String? = null,

    @SerializedName("change_percentage")
    val changePercentage: String? = null,

    @SerializedName("base_volume")
    val baseVolume: String? = null,

    @SerializedName("quote_volume")
    val quoteVolume: String? = null,

    @SerializedName("high_24h")
    val high24h: String? = null,

    @SerializedName("low_24h")
    val low24h: String? = null

)