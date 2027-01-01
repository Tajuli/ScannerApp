package com.tajuli.scanner.model

import com.google.gson.annotations.SerializedName

data class Liquidity(

    @SerializedName("usd")
    val usd: Double? = null,

    @SerializedName("base")
    val base: Double? = null,

    @SerializedName("quote")
    val quote: Double? = null

)