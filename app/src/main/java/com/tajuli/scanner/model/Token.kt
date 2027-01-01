package com.tajuli.scanner.model

import com.google.gson.annotations.SerializedName

data class Token(

    @SerializedName("address")
    val address: String? = null,

    @SerializedName("name")
    val name: String? = null,

    @SerializedName("symbol")
    val symbol: String? = null

)