package com.tajuli.scanner.api

import com.tajuli.scanner.model.*
import retrofit2.http.GET
import java.io.IOException

interface KucoinApi {
    @GET("api/v3/currencies") suspend fun currencies(): KuResponse<List<KuAsset?>>
    @GET("api/v2/symbols") suspend fun symbols(): KuResponse<List<KuMarket?>>
    @GET("api/v1/market/allTickers") suspend fun prices(): KuResponse<KuPrices>
}

data class KuResponse<T : Any>(val code: String?, val data: T?) {
    fun checked() = data?.takeIf { code == "200000" } ?: throw IOException("Invalid KuCoin response")
}

data class KuAsset(val currency: String?, val fullName: String?, val chains: List<KuChain?>?)
data class KuChain(
    val chainId: String?, val chainName: String?, val contractAddress: String?,
    val isDepositEnabled: Boolean?, val isWithdrawEnabled: Boolean?,
    val withdrawalMinSize: String? = null, val maxWithdraw: String? = null,
    val withdrawFeeRate: String? = null, val withdrawalMinFee: String? = null, val withdrawPrecision: String? = null
)
data class KuMarket(val symbol: String?, val baseCurrency: String?, val quoteCurrency: String?, val enableTrading: Boolean?)
data class KuPrices(val ticker: List<KuTicker?>?)
data class KuTicker(val symbol: String?, val last: String?, val buy: String?, val sell: String?,
                    val changeRate: String?, val volValue: String?)

internal suspend fun KucoinApi.assets() = currencies().checked().filterNotNull().map { asset ->
    Currency(asset.currency, name = asset.fullName, chains = asset.chains.orEmpty().filterNotNull().mapNotNull { row ->
        val code = row.chainId?.takeIf { it.isNotBlank() } ?: row.chainName
        val network = Exchange.KUCOIN.network(code) ?: return@mapNotNull null
        val label = Exchange.KUCOIN.network(row.chainName)
        if (label != null && label != network) return@mapNotNull null
        Chain(code, row.contractAddress, withdrawDisabled = row.isWithdrawEnabled?.not(),
            depositDisabled = row.isDepositEnabled?.not(),
            terms = WithdrawalTerms(row.withdrawalMinFee?.let { TokenFee.parse("0", row.withdrawFeeRate, it) },
                row.withdrawalMinSize, row.maxWithdraw, row.withdrawPrecision))
    })
}

internal suspend fun KucoinApi.markets() = symbols().checked().filterNotNull().mapNotNull {
    val base = it.baseCurrency ?: return@mapNotNull null
    if (it.enableTrading != true || it.quoteCurrency != "USDT" || it.symbol != "$base-USDT") return@mapNotNull null
    Market("${base}_USDT", base, "USDT", "tradable")
}

internal suspend fun KucoinApi.tickers() = prices().checked().ticker.orEmpty().filterNotNull().mapNotNull {
    val symbol = it.symbol?.takeIf { name -> name.endsWith("-USDT") } ?: return@mapNotNull null
    Ticker(symbol.removeSuffix("-USDT") + "_USDT", it.last, it.sell, it.buy,
        it.changeRate?.toDoubleOrNull()?.times(100)?.toString(), quoteVolume = it.volValue)
}
