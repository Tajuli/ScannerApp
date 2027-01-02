package com.tajuli.scanner.model

import com.google.gson.annotations.SerializedName

data class Currency(

    @SerializedName("currency")
    val currency: String? = null,

    @SerializedName("trade_disabled") val tradeDisabled: Boolean? = null,

    @SerializedName("name")
    val name: String? = null,

    @SerializedName("delisted")
    val delisted: Boolean? = null,

    @SerializedName("withdraw_disabled")
    val withdrawDisabled: Boolean? = null,

    @SerializedName("deposit_disabled")
    val depositDisabled: Boolean? = null,

    @SerializedName("chains")
    val chains: List<Chain?>? = null,
    @SerializedName("withdraw_delayed") val withdrawDelayed: Boolean? = null

)

data class Chain(

    @SerializedName("name")
    val name: String? = null,

    @SerializedName("addr")
    val contractAddress: String? = null,
    @SerializedName("withdraw_delayed") val delayed: Boolean? = null,

    @SerializedName("withdraw_disabled")
    val withdrawDisabled: Boolean? = null,

    @SerializedName("deposit_disabled")
    val depositDisabled: Boolean? = null,
    @Transient val terms: WithdrawalTerms? = null

)
