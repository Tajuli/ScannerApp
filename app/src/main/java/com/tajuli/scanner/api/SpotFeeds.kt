package com.tajuli.scanner.api

import com.google.gson.annotations.SerializedName
import com.tajuli.scanner.model.*
import retrofit2.http.GET
import java.io.IOException

// Only public, read-only spot endpoints. Never infer a chain from a ticker symbol.
interface BitgetApi {
    @GET("api/v2/spot/public/coins") suspend fun coins(): Envelope<AssetRow>
    @GET("api/v2/spot/public/symbols") suspend fun symbols(): Envelope<SymbolRow>
    @GET("api/v2/spot/market/tickers") suspend fun tickers(): Envelope<QuoteRow>
}

interface HtxApi {
    @GET("v2/reference/currencies") suspend fun coins(): Envelope<AssetRow>
    @GET("v1/common/symbols") suspend fun symbols(): Envelope<SymbolRow>
    @GET("market/tickers") suspend fun tickers(): Envelope<QuoteRow>
}

data class Envelope<T>(val code: String?, val status: String?, val data: List<T?>?) {
    fun rows(exchange: Exchange, currencyRequest: Boolean = false): List<T> {
        val ok = when (exchange) {
            Exchange.BITGET -> code == "00000"
            Exchange.HTX -> if (currencyRequest) code == "200" else status == "ok"
            Exchange.GATE, Exchange.MEXC, Exchange.KUCOIN -> false
        }
        if (!ok || data.isNullOrEmpty()) throw IOException("Invalid ${exchange.title} response")
        return data.filterNotNull()
    }
}

data class AssetRow(val coin: String?, val currency: String?, val chains: List<ChainRow?>?)
data class ChainRow(
    val chain: String?, val baseChain: String?, val contractAddress: String?,
    val withdrawable: String?, val rechargeable: String?,
    val withdrawStatus: String?, val depositStatus: String?,
    val withdrawFee: String? = null, val extraWithdrawFee: String? = null,
    val minWithdrawAmount: String? = null, val withdrawMinScale: String? = null, val withdrawStep: String? = null,
    val withdrawFeeType: String? = null, val withdrawFeeExpandType: String? = null,
    val transactFeeWithdraw: String? = null, val transactFeeRateWithdraw: String? = null,
    val minTransactFeeWithdraw: String? = null, val maxTransactFeeWithdraw: String? = null,
    val minWithdrawAmt: String? = null, val maxWithdrawAmt: String? = null, val withdrawPrecision: String? = null
) {
    fun htxTerms(): WithdrawalTerms {
        val fee = when {
            withdrawFeeExpandType != null && withdrawFeeExpandType != withdrawFeeType -> null
            withdrawFeeType == "fixed" -> TokenFee.parse(transactFeeWithdraw)
            withdrawFeeType == "ratio" -> TokenFee.parse("0", transactFeeRateWithdraw,
                minTransactFeeWithdraw, maxTransactFeeWithdraw)
            else -> null
        }
        return WithdrawalTerms(fee, minWithdrawAmt, maxWithdrawAmt, withdrawPrecision)
    }
}
data class SymbolRow(
    val symbol: String?, val status: String?, val state: String?,
    @SerializedName(value = "baseCoin", alternate = ["base-currency"]) val base: String?,
    @SerializedName(value = "quoteCoin", alternate = ["quote-currency"]) val quote: String?
)
data class QuoteRow(
    val symbol: String?, val lastPr: String?, val bidPr: String?, val askPr: String?,
    val quoteVolume: String?, val change24h: String?,
    val open: String?, val close: String?, val vol: String?, val bid: String?, val ask: String?
)

// Normalize venue-specific identifiers and units before joining a venue's own three feeds.
internal class SpotFeed(
    private val venue: Exchange,
    private val assets: suspend () -> Envelope<AssetRow>,
    private val pairs: suspend () -> Envelope<SymbolRow>,
    private val quotes: suspend () -> Envelope<QuoteRow>
) {
    private fun disabled(status: String?) = when (status) {
        "allowed" -> false
        "prohibited" -> true
        else -> null
    }

    private val bitget = venue == Exchange.BITGET

    suspend fun currencies() = assets().rows(venue, currencyRequest = true).mapNotNull { asset ->
        val symbol = (if (bitget) asset.coin else asset.currency)?.uppercase() ?: return@mapNotNull null
        val chains = asset.chains.orEmpty().filterNotNull().map { row ->
            if (bitget) Chain(row.chain, row.contractAddress,
                withdrawDisabled = row.withdrawable?.toBooleanStrictOrNull()?.not(),
                depositDisabled = row.rechargeable?.toBooleanStrictOrNull()?.not(),
                terms = WithdrawalTerms(TokenFee.parse(row.withdrawFee, row.extraWithdrawFee),
                    row.minWithdrawAmount, precision = row.withdrawMinScale, step = row.withdrawStep))
            else Chain(row.baseChain, row.contractAddress,
                withdrawDisabled = disabled(row.withdrawStatus),
                depositDisabled = disabled(row.depositStatus), terms = row.htxTerms())
        }
        Currency(symbol, chains = chains)
    }

    suspend fun markets() = pairs().rows(venue).mapNotNull { row ->
        val base = row.base?.uppercase() ?: return@mapNotNull null
        if ((if (bitget) row.status else row.state) != "online" ||
            row.quote?.uppercase() != "USDT" || row.symbol?.uppercase() != base + "USDT") return@mapNotNull null
        Market("${base}_USDT", base, "USDT", "tradable")
    }

    suspend fun tickers() = quotes().rows(venue).mapNotNull { row ->
        val symbol = row.symbol?.uppercase()?.takeIf { it.endsWith("USDT") } ?: return@mapNotNull null
        val pair = symbol.dropLast(4) + "_USDT"
        if (bitget) {
            val change = row.change24h?.toDoubleOrNull()?.times(100)
            Ticker(pair, row.lastPr, row.askPr, row.bidPr, change?.toString(), quoteVolume = row.quoteVolume)
        } else {
            val open = row.open?.toDoubleOrNull()
            val close = row.close?.toDoubleOrNull()
            val change = if (open != null && close != null && open > 0) (close / open - 1) * 100 else null
            // HTX vol is quote turnover. amount is the base token quantity.
            Ticker(pair, row.close, row.ask, row.bid, change?.toString(), quoteVolume = row.vol)
        }
    }
}
