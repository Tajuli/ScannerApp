package com.tajuli.scanner.model

import com.google.gson.annotations.SerializedName
import kotlin.math.abs

data class Market(
    val id: String? = null,
    val base: String? = null,
    val quote: String? = null,
    @SerializedName("trade_status") val status: String? = null,
    @SerializedName("buy_start") val listed: Long? = null,
    @SerializedName("st_tag") val special: Boolean? = null
)

enum class Network(
    val slug: String, val title: String, val icon: String, val explorer: String, vararg val codes: String
) {
    ETH("ethereum", "Ethereum", "Ξ", "etherscan.io", "ETH", "ERC20"),
    BNB("bsc", "BNB Smart Chain", "B", "bscscan.com", "BSC", "BEP20"),
    BASE("base", "Base", "Ba", "basescan.org", "BASEEVM", "BASE"),
    SOL("solana", "Solana", "≋", "solscan.io", "SOL", "SOLANA"),
    ARB("arbitrum", "Arbitrum", "Ar", "arbiscan.io", "ARBEVM", "ARBITRUM"),
    POL("polygon", "Polygon", "P", "polygonscan.com", "MATIC", "POLYGON"),
    OP("optimism", "Optimism", "OP", "optimistic.etherscan.io", "OPETH", "OPTIMISM"),
    AVAX("avalanche", "Avalanche", "A", "snowtrace.io", "AVAX_C", "AVAXC");

    fun normalize(value: String?): String? {
        val address = value?.trim() ?: return null
        return if (this == SOL) address.takeIf { solana.matches(it) }
        else address.lowercase().takeIf { evm.matches(it) && it.drop(2).any { c -> c != '0' } }
    }

    companion object {
        private val evm = Regex("0x[0-9a-f]{40}")
        private val solana = Regex("[1-9A-HJ-NP-Za-km-z]{32,44}")
        fun fromGate(code: String?) = entries.find { code?.uppercase() in it.codes }
    }
}

enum class Risk { LOWER, ELEVATED, HIGH }
enum class Transfer { OPEN, BLOCKED, UNKNOWN }
enum class QuoteSide { ASK, BID }

data class ScannerCoin(
    val symbol: String, val name: String, val pair: String, val chain: Network,
    val contractAddress: String, val pairAddress: String, val dexName: String,
    val gatePrice: Double, val gateVolume: Double, val gateChange: Double?,
    val bid: Double?, val ask: Double?, val dexPrice: Double, val dexLiquidity: Double?,
    val dexVolume24h: Double?, val dexChange: Double?, val gapPercent: Double,
    val score: Int, val risk: Int, val warnings: List<String>, val transfer: Transfer,
    val listed: Long?, val observed: Long, val source: Exchange? = null,
    private val depositState: Transfer? = null, private val withdrawalState: Transfer? = null,
    val quoteSide: QuoteSide? = null,
    val swap: SwapEstimate? = null, val swapIssue: String? = null,
    val terms: WithdrawalTerms? = null, @Transient val manualFee: String? = null
) {
    // Old Room snapshots only have the directional transfer field.
    val deposit get() = depositState ?: Transfer.UNKNOWN
    val withdrawal get() = withdrawalState ?: Transfer.UNKNOWN
    // Snapshots made before bid/ask validation cannot establish an open comparison.
    val hasOpenRoute get() = when (quoteSide) {
        QuoteSide.ASK -> withdrawal == Transfer.OPEN && ask != null && dexPrice > ask
        QuoteSide.BID -> deposit == Transfer.OPEN && bid != null && dexPrice < bid
        null -> false
    }
    val displayedGap get() = swap?.gapPct ?: gapPercent
    val routeGap get() = displayedGap.takeIf { hasOpenRoute }
    val quoteLoss get() = swap?.let { (it.netUsd ?: (it.proceedsUsd - it.options.budget)) <= 0 } == true
    val referencePrice get() = when (quoteSide) {
        QuoteSide.ASK -> ask
        QuoteSide.BID -> bid
        null -> null
    }
    val routeDescription get() = when (quoteSide) {
        QuoteSide.ASK -> "${exchange.title} → ${swap?.provider ?: dexName} · Withdraw $withdrawal"
        QuoteSide.BID -> "${swap?.provider ?: dexName} → ${exchange.title} · Deposit $deposit"
        null -> "No confirmed bid/ask gap"
    }
    val exchange get() = source ?: Exchange.GATE
    val key get() = exchange.key(chain, contractAddress)
    val riskLevel get() = when {
        risk >= 60 -> Risk.HIGH
        risk >= 30 -> Risk.ELEVATED
        else -> Risk.LOWER
    }
    val labels get() = buildList {
        if (riskLevel == Risk.HIGH) add("HIGH RISK")
        if (!hasOpenRoute) {
            add("PRICE ONLY")
            return@buildList
        }
        if (quoteLoss || swapIssue != null) {
            add(if (quoteLoss) "NO EDGE" else "UNQUOTED")
            return@buildList
        }
        if (abs(displayedGap) >= 20) add("HIGH GAP")
        add(if ((swap?.netUsd ?: 0.0) > 0 && score >= 70 && riskLevel != Risk.HIGH && gateVolume > 0) "HOT" else "WATCH")
    }
    val ratio get() = dexVolume24h?.takeIf { it > 0 }?.let { dexLiquidity?.div(it) }?.takeIf { it.isFinite() }
    val dexUrl get() = "https://dexscreener.com/${chain.slug}/$pairAddress"
    val explorerUrl get() = "https://${chain.explorer}/token/$contractAddress"
    val marketUrl get() = exchange.tradeUrl(pair)
}

enum class Order(val title: String) {
    SWAP("Swap gap"), NET("Net profit"), SCORE("Top score"), GAP("Highest gap"), LOW("Lowest gap"), LIQUIDITY("Liquidity"),
    GATE("CEX volume"), DEX("DEX volume"), NAME("A to Z"), LISTED("Newest listing")
}

data class VolumeRange(val min: Double? = null, val max: Double? = null) {
    val valid get() = (min == null || min.isFinite() && min >= 0) &&
        (max == null || max.isFinite() && max >= 0) &&
        (min == null || max == null || min <= max)

    fun accepts(value: Double?): Boolean {
        if (value == null) return min == null && max == null
        return value.isFinite() && value >= 0 &&
            (min == null || value >= min) && (max == null || value <= max)
    }
}

data class Filters(
    val search: String = "", val order: Order = Order.GAP, val chain: Network? = null,
    val dex: String = "", val minimum: Double? = null, val maximum: Double? = null,
    val liquidity: Double? = null, val volume: Double? = null, val score: Int = 0,
    val risk: Risk? = null, val gateMin: Double? = null, val gateMax: Double? = null,
    val dexMax: Double? = null, val openRouteOnly: Boolean? = null
) {
    val gateRange get() = VolumeRange(gateMin, gateMax)
    val dexRange get() = VolumeRange(volume, dexMax)

    fun requiresRoute(watching: Boolean) = openRouteOnly ?: !watching

    fun apply(coins: List<ScannerCoin>, watching: Boolean = false): List<ScannerCoin> {
        val requireRoute = requiresRoute(watching) || minimum != null || maximum != null
        val query = search.trim().replace('/', '_')
        val gateLimits = gateRange
        val dexLimits = dexRange
        val comparator = when (order) {
            Order.NET -> compareByDescending<ScannerCoin> { it.swap?.netUsd }
            Order.SWAP -> compareByDescending { it.swap?.gapPct }
            Order.SCORE -> compareByDescending<ScannerCoin> { it.score }
            Order.GAP -> compareByDescending { it.displayedGap }
            Order.LOW -> compareBy { it.displayedGap }
            Order.LIQUIDITY -> compareByDescending { it.dexLiquidity }
            Order.GATE -> compareByDescending { it.gateVolume }
            Order.DEX -> compareByDescending { it.dexVolume24h }
            Order.NAME -> compareBy { it.symbol }
            Order.LISTED -> compareByDescending { it.listed }
        }
        return coins.filter { c ->
            (!requireRoute || c.hasOpenRoute) &&
                (chain == null || c.chain == chain) && (risk == null || risk == c.riskLevel) &&
                c.dexName.contains(dex.trim(), true) && c.score >= score &&
                (minimum == null || c.displayedGap >= minimum) && (maximum == null || c.displayedGap <= maximum) &&
                (liquidity == null || (c.dexLiquidity ?: -1.0) >= liquidity) &&
                gateLimits.accepts(c.gateVolume) && dexLimits.accepts(c.dexVolume24h) &&
                (query.isEmpty() || listOf(c.pair, c.exchange.title, c.name, c.chain.slug, c.chain.title, c.dexName,
                    c.contractAddress, c.pairAddress).any { it.contains(query, true) })
        }.sortedWith(when (order) {
            Order.GAP, Order.LOW, Order.SCORE -> compareByDescending<ScannerCoin> { it.hasOpenRoute }.then(comparator)
            else -> comparator
        }.thenBy { it.key })
    }
}
