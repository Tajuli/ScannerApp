package com.tajuli.scanner.model

import com.google.gson.annotations.SerializedName

data class DexResponse(

    @SerializedName("pairs")
    val pairs: List<DexPair> = emptyList()

)