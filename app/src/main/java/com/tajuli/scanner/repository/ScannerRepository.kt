package com.tajuli.scanner.repository

import com.tajuli.scanner.api.*
import com.tajuli.scanner.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale

class RateLimited : IOException("Rate limited. Please wait before refreshing.")

// One limiter per origin, shared across retries and scans. Never hold a thread while waiting.
internal class Pacer(private val interval: Long) {
    private val lock = Mutex()
    private var next = 0L
    private var blocked = 0L
    private fun now() = System.nanoTime() / 1_000_000

    suspend fun <T> call(request: suspend () -> T): T {
        for (attempt in 0..2) {
            lock.withLock {
                if (blocked > now()) throw RateLimited()
                delay((next - now()).coerceAtLeast(0))
                next = now() + interval
            }
            try {
                return request()
            } catch (e: HttpException) {
                if (e.code() == 429) {
                    val header = e.response()?.headers()?.get("Retry-After")
                    val wait = header?.toLongOrNull()?.coerceIn(1, 86400)?.times(1000)
                        ?: header?.let { runCatching {
                            SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US)
                                .parse(it)!!.time - System.currentTimeMillis()
                        }.getOrNull() } ?: 60_000L
                    lock.withLock { blocked = maxOf(blocked, now() + wait.coerceAtLeast(1000)) }
                    throw RateLimited()
                }
                if (e.code() !in 500..599 || attempt == 2) throw e
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                if (attempt == 2) throw e
            }
            delay(400L shl attempt)
        }
        error("Unexpected attempt")
    }
}

class ScannerRepository(
    private val gate: GateApi = RetrofitClient.gateApi,
    private val dex: DexApi = RetrofitClient.dexApi,
    bitget: BitgetApi = RetrofitClient.bitgetApi,
    htx: HtxApi = RetrofitClient.htxApi,
    private val mexc: MexcApi = RetrofitClient.mexcApi,
    private val kucoin: KucoinApi = RetrofitClient.kucoinApi,
    private val session: MexcSession = MexcSession(),
    private val gateSession: GateSession = GateSession(),
    private val wallet: GateWalletApi = RetrofitClient.wallet
) {
    private class Cache {
        val pacer = Pacer(150)
        var markets: List<Market>? = null
        var expires = 0L
    }

    private val feeds = mapOf(
        Exchange.BITGET to SpotFeed(Exchange.BITGET, bitget::coins, bitget::symbols, bitget::tickers),
        Exchange.HTX to SpotFeed(Exchange.HTX, htx::coins, htx::symbols, htx::tickers)
    )
    private val caches = Exchange.entries.associateWith { Cache() }
    private val dexPacer = Pacer(260)

    private val feePacer = Pacer(1000)

    private suspend fun gateAssets(): List<Currency> {
        val assets = gate.getCurrencies().filterNotNull()
        if (!gateSession.active) return assets
        // Fee lookup is optional. Never drop public market data on a private API error.
        val rates = try {
            withTimeoutOrNull(8000) { feePacer.call { gateSession.fees(wallet) } }
                ?.groupBy { it.currency } ?: return assets
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            return assets
        }
        return assets.map { asset ->
            val row = rates[asset.currency]?.singleOrNull() ?: return@map asset
            asset.copy(chains = asset.chains?.map { it?.copy(terms = row.terms(it.name)) })
        }
    }

    suspend fun metadata(venue: Exchange): Pair<List<Currency>, List<Market>> = coroutineScope {
        val cache = caches.getValue(venue)
        if (venue == Exchange.MEXC) {
            val info = cache.pacer.call { mexc.exchangeInfo() }
                .symbols.orEmpty().filterNotNull().filter { it.tradable() }
            val markets = info.map { row ->
                Market("${row.baseAsset}_USDT", row.baseAsset, "USDT", "tradable",
                    row.firstOpenTime?.div(1000), row.st)
            }
            val assets = if (session.active) cache.pacer.call { session.currencies(mexc) }
                else info.mapNotNull(::publicAsset)
            if (markets.isEmpty() || assets.isEmpty()) throw IOException("No confirmed MEXC networks")
            return@coroutineScope assets to markets
        }
        // Cache pair definitions only. Deposit/withdraw switches can change between manual scans.
        val tokens = async {
            cache.pacer.call {
                when (venue) {
                    Exchange.GATE -> gateAssets()
                    Exchange.KUCOIN -> kucoin.assets()
                    else -> feeds.getValue(venue).currencies()
                }
            }
        }
        val pairs = cache.markets?.takeIf { System.nanoTime() < cache.expires } ?: cache.pacer.call {
            when (venue) {
                Exchange.GATE -> gate.getMarkets().filterNotNull()
                Exchange.KUCOIN -> kucoin.markets()
                else -> feeds.getValue(venue).markets()
            }
        }.also {
            if (it.none { row -> row.id != null }) throw IOException("No ${venue.title} markets")
            cache.expires = System.nanoTime() + 300_000_000_000L
            cache.markets = it
        }
        val assets = tokens.await()
        if (assets.none { it.currency != null }) throw IOException("No ${venue.title} assets")
        assets to pairs
    }

    suspend fun tickers(venue: Exchange = Exchange.GATE) = caches.getValue(venue).pacer.call {
        when (venue) {
            Exchange.GATE -> gate.getTickers().filterNotNull()
            Exchange.KUCOIN -> kucoin.tickers()
            Exchange.MEXC -> mexc.tickers()
            else -> feeds.getValue(venue).tickers()
        }
    }.also {
        if (it.none { t -> t.currencyPair != null }) throw IOException("No ${venue.title} tickers")
    }

    suspend fun pools(network: Network, addresses: List<String>) =
        dexPacer.call { dex.pools(network.slug, addresses.joinToString(",")) }.filterNotNull()
}
