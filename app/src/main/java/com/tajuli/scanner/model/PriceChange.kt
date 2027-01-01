package com.tajuli.scanner.model

import com.google.gson.annotations.SerializedName

data class PriceChange(

    @SerializedName("m5")
    val m5: Double? = null,

    @SerializedName("h1")
    val h1: Double? = null,

    @SerializedName("h6")
    val h6: Double? = null,

    @SerializedName("h24")
    val h24: Double? = null

)