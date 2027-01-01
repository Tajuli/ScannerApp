package com.tajuli.scanner.model

import com.google.gson.annotations.SerializedName

data class Currency(

    @SerializedName("currency")
    val currency: String,

    @SerializedName("name")
    val name: String? = null,

    @SerializedName("delisted")
    val delisted: Boolean? = null,

    @SerializedName("withdraw_disabled")
    val withdrawDisabled: Boolean? = null,

    @SerializedName("deposit_disabled")
    val depositDisabled: Boolean? = null,

    @SerializedName("chains")
    val chains: List<Chain> = emptyList()

)

data class Chain(

    @SerializedName("name")
    val name: String,

    @SerializedName("addr")
    val contractAddress: String? = null,

    @SerializedName("withdraw_disabled")
    val withdrawDisabled: Boolean? = null,

    @SerializedName("deposit_disabled")
    val depositDisabled: Boolean? = null

)