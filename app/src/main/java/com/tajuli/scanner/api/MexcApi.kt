package com.tajuli.scanner.api

import com.tajuli.scanner.model.*
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query

interface MexcApi {
    @GET("api/v3/exchangeInfo") suspend fun exchangeInfo(): MxInfo
    @GET("api/v3/ticker/24hr") suspend fun prices(): List<MxTicker?>
    @GET("api/v3/capital/config/getall")
    suspend fun networks(@Header("X-MEXC-APIKEY") key: String, @Query("timestamp") time: Long,
                         @Query("signature") signature: String): List<MxAsset?>
}

data class MxInfo(val symbols: List<MxMarket?>?)
data class MxMarket(
    val symbol: String?, val baseAsset: String?, val quoteAsset: String?, val status: String?,
    val isSpotTradingAllowed: Boolean?, val tradeSideType: String?, val fullName: String?,
    val contractAddress: String?, val st: Boolean?, val firstOpenTime: Long?
) {
    fun tradable() = !baseAsset.isNullOrBlank() && quoteAsset == "USDT" && symbol == baseAsset + quoteAsset &&
        status == "1" && isSpotTradingAllowed == true && (tradeSideType == null || tradeSideType == "1")
}

data class MxAsset(val coin: String?, val name: String?, val networkList: List<MxChain?>?) {
    fun currency() = Currency(coin, name = name, chains = networkList.orEmpty().filterNotNull().mapNotNull {
        if (it.coin != null && it.coin != coin) return@mapNotNull null
        // MEXC exposes two case-sensitive JSON keys. Prefer the machine-readable identifier.
        val code = it.netWork?.takeIf(String::isNotBlank) ?: it.network
        val network = Exchange.MEXC.network(code) ?: return@mapNotNull null
        val legacy = Exchange.MEXC.network(it.network)
        if (legacy != null && legacy != network) return@mapNotNull null
        Chain(code, it.contract, withdrawDisabled = it.withdrawEnable?.not(),
            depositDisabled = it.depositEnable?.not(),
            terms = WithdrawalTerms(TokenFee.parse(it.withdrawFee), it.withdrawMin, it.withdrawMax))
    })
}
data class MxChain(val coin: String?, val netWork: String?, val network: String?, val contract: String?,
                   val depositEnable: Boolean?, val withdrawEnable: Boolean?,
                   val withdrawFee: String? = null, val withdrawMin: String? = null, val withdrawMax: String? = null)
data class MxTicker(val symbol: String?, val lastPrice: String?, val askPrice: String?, val bidPrice: String?,
                    val openPrice: String?, val quoteVolume: String?)

internal suspend fun MexcApi.tickers() = prices().filterNotNull().mapNotNull { row ->
    val symbol = row.symbol?.takeIf { it.endsWith("USDT") } ?: return@mapNotNull null
    val open = row.openPrice?.toDoubleOrNull()
    val last = row.lastPrice?.toDoubleOrNull()
    val change = if (open != null && open > 0 && last != null) (last / open - 1) * 100 else null
    Ticker(symbol.dropLast(4) + "_USDT", row.lastPrice, row.askPrice, row.bidPrice,
        change?.toString(), quoteVolume = row.quoteVolume)
}

class MexcSession : ReadSession() {
    internal suspend fun currencies(api: MexcApi): List<Currency> {
        val time = System.currentTimeMillis()
        val (access, signature) = signed("HmacSHA256", "timestamp=$time")
        return api.networks(access, time, signature).filterNotNull().map { it.currency() }
    }
}
