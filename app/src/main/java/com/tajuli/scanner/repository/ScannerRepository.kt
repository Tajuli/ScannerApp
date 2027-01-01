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
    private val dex: DexApi = RetrofitClient.dexApi
) {
    private val gatePacer = Pacer(75)
    private val dexPacer = Pacer(260)
    private var currencies: List<Currency> = emptyList()
    private var markets: List<Market> = emptyList()
    private var expires = 0L

    suspend fun metadata(): Pair<List<Currency>, List<Market>> = coroutineScope {
        if (currencies.isEmpty() || System.nanoTime() >= expires) {
            val tokens = async { gatePacer.call { gate.getCurrencies() }.filterNotNull() }
            val pairs = gatePacer.call { gate.getMarkets() }.filterNotNull()
            val assets = tokens.await()
            if (assets.none { it.currency != null } || pairs.none { it.id != null })
                throw IOException("No Gate markets")
            currencies = assets
            markets = pairs
            expires = System.nanoTime() + 300_000_000_000L
        }
        currencies to markets
    }

    suspend fun tickers() = gatePacer.call { gate.getTickers() }.filterNotNull().also {
        if (it.none { t -> t.currencyPair != null }) throw IOException("No Gate tickers")
    }

    suspend fun pools(network: Network, addresses: List<String>) =
        dexPacer.call { dex.pools(network.slug, addresses.joinToString(",")) }.filterNotNull()
}
