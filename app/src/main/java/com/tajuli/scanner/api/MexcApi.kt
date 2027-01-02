package com.tajuli.scanner.api

import com.tajuli.scanner.model.*
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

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
            depositDisabled = it.depositEnable?.not())
    })
}
data class MxChain(val coin: String?, val netWork: String?, val network: String?, val contract: String?,
                   val depositEnable: Boolean?, val withdrawEnable: Boolean?)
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

// Optional foreground-only authorization. No credentials in Settings, logs or persistent storage.
class MexcSession {
    private var key: String? = null
    private var secret: ByteArray? = null
    val active: Boolean get() = synchronized(this) { key != null }

    @Synchronized fun enable(apiKey: String, apiSecret: String) {
        require(apiKey.isNotBlank() && apiSecret.isNotBlank())
        clear()
        key = apiKey
        secret = apiSecret.toByteArray()
    }

    @Synchronized fun clear() {
        secret?.fill(0)
        secret = null
        key = null
    }

    internal suspend fun currencies(api: MexcApi): List<Currency> {
        val time = System.currentTimeMillis()
        val (access, signature) = synchronized(this) {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(checkNotNull(secret), "HmacSHA256"))
            val hex = "0123456789abcdef"
            val digest = mac.doFinal("timestamp=$time".toByteArray())
            checkNotNull(key) to buildString {
                for (b in digest) {
                    append(hex[(b.toInt() and 255) shr 4])
                    append(hex[b.toInt() and 15])
                }
            }
        }
        return api.networks(access, time, signature).filterNotNull().map { it.currency() }
    }
}
