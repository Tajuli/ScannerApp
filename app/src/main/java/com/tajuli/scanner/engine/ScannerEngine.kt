package com.tajuli.scanner.engine

import com.tajuli.scanner.model.*
import com.tajuli.scanner.repository.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

data class Progress(val done: Int = 0, val total: Int = 0, val quoting: Boolean = false)
data class Scan(
    val coins: List<ScannerCoin>, val scanned: Int, val candidates: Int, val ambiguous: Int,
    val failed: Int, val updated: Long, val limited: Boolean,
    val unavailable: Set<Exchange> = emptySet()
)

class ScannerEngine(private val repository: ScannerRepository) {
    private val spotPair = Regex("[A-Za-z0-9.-]{1,48}_USDT")
    private val mutex = Mutex()

    private data class Listings(val scanned: Int, val rows: List<Candidate>, val ambiguous: Int)

    private suspend fun listings(venue: Exchange): Listings = coroutineScope {
        val metadata = async { repository.metadata(venue) }
        val tickers = repository.tickers(venue).associateBy { it.currencyPair }
        val (currencies, markets) = metadata.await()
        val assets = currencies.groupBy { it.currency }
        var scanned = 0
        val candidates = mutableListOf<Candidate>()
        for (market in markets) {
            if (market.status != "tradable" || market.quote != "USDT" ||
                market.id != "${market.base}_USDT" || !spotPair.matches(market.id.orEmpty())) continue
            val ticker = tickers[market.id] ?: continue
            val price = ticker.lastPrice.price() ?: continue
            val volume = ticker.quoteVolume.number()?.takeIf { it >= 0 } ?: continue
            val coin = assets[market.base]?.singleOrNull() ?: continue
            if (coin.delisted == true || coin.tradeDisabled == true) continue
            scanned++
            for (chain in coin.chains.orEmpty().filterNotNull()) {
                val network = venue.network(chain.name) ?: continue
                val address = network.normalize(chain.contractAddress) ?: continue
                candidates += Candidate(network, address, coin, chain, market, ticker, volume, price, venue)
            }
        }
        if (scanned == 0) throw IOException("No comparable ${venue.title} markets")
        val groups = candidates.groupBy { it.key }
        // Conflicting transfer flags for the same route must not depend on API row order.
        val unique = groups.values.filter { group ->
            val first = group.first()
            group.all { it.market.id == first.market.id && it.chain.copy(name = first.chain.name) == first.chain }
        }
        Listings(scanned, unique.map { it.first() }, groups.size - unique.size)
    }

    private suspend fun <T> attempt(request: suspend () -> T): Result<T> = try {
        Result.success(request())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        Result.failure(e)
    }

    suspend fun scan(maxGateVolume: Double? = null, watched: Set<String> = emptySet(),
                     minGateVolume: Double? = null, exchanges: Set<Exchange> = setOf(Exchange.GATE),
                     progress: (Progress) -> Unit = {}): Scan = mutex.withLock {
        val limits = VolumeRange(minGateVolume, maxGateVolume)
        require(limits.valid && exchanges.isNotEmpty()) { "Invalid scan settings" }
        withContext(Dispatchers.IO) {
            val responses = exchanges.map { venue ->
                async { venue to attempt { listings(venue) } }
            }.awaitAll().toMap()
            val available = responses.values.mapNotNull { it.getOrNull() }
            if (available.isEmpty()) throw responses.values.first().exceptionOrNull()!!
            val unavailable = responses.filterValues { it.isFailure }.keys
            val observed = System.currentTimeMillis()

            // One lookup per chain and contract, one result per exchange.
            val selected = available.flatMap { it.rows }.filter { limits.accepts(it.volume) || it.key in watched }
            val tokens = selected.sortedByDescending { it.key in watched }
                .groupBy { it.network to it.address }
            val batches = tokens.keys.groupBy { it.first }.values.flatMap { it.chunked(30) }
            val results = mutableListOf<ScannerCoin>()
            var done = 0
            var failed = 0
            var limited = false
            progress(Progress(done, tokens.size))
            for (wave in batches.chunked(3)) {
                if (limited) {
                    failed += wave.sumOf { it.size }
                    continue
                }
                val dexResponses = wave.map { batch ->
                    async { attempt { repository.pools(batch.first().first, batch.map { it.second }) } }
                }.awaitAll()
                wave.zip(dexResponses).forEach { (batch, response) ->
                    val pools = response.getOrNull()
                    if (pools == null) {
                        failed += batch.size
                        if (response.exceptionOrNull() is RateLimited) limited = true
                    } else {
                        // Isolate the requested network before looking up the exact base address.
                        // Identical EVM addresses on other chains are different assets.
                        val network = batch.first().first
                        val byAddress = pools.asSequence().filter { it.chainId == network.slug }
                            .groupBy { network.normalize(it.baseToken?.address) }
                        for (token in batch) {
                            val matching = byAddress[token.second] ?: continue
                            tokens.getValue(token).mapNotNullTo(results) { CoinMapper.map(it, matching, observed) }
                        }
                    }
                    done += batch.size
                }
                progress(Progress(done, tokens.size))
            }
            if (failed > 0 && failed == tokens.size) {
                if (limited) throw RateLimited()
                throw IOException("DEX batches failed")
            }
            Scan(results, available.sumOf { it.scanned }, tokens.size, available.sumOf { it.ambiguous },
                failed, observed, limited, unavailable)
        }
    }
}
