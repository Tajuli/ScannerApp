package com.tajuli.scanner.engine

import com.tajuli.scanner.model.*
import com.tajuli.scanner.repository.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

data class Progress(val done: Int = 0, val total: Int = 0)
data class Scan(
    val coins: List<ScannerCoin>, val scanned: Int, val candidates: Int, val ambiguous: Int,
    val failed: Int, val updated: Long, val limited: Boolean
)

class ScannerEngine(private val repository: ScannerRepository) {
    private val gatePair = Regex("[A-Za-z0-9.-]{1,48}_USDT")
    private val mutex = Mutex()

    suspend fun scan(maxGateVolume: Double? = null, watched: Set<String> = emptySet(),
                     minGateVolume: Double? = null,
                     progress: (Progress) -> Unit = {}): Scan = mutex.withLock {
        val limits = VolumeRange(minGateVolume, maxGateVolume)
        require(limits.valid) { "Invalid Gate volume range" }
        withContext(Dispatchers.IO) {
            val metadata = async { repository.metadata() }
            val tickers = repository.tickers().associateBy { it.currencyPair }
            val observed = System.currentTimeMillis()
            val (currencies, markets) = metadata.await()
            val assets = currencies.associateBy { it.currency }
            var scanned = 0
            val candidates = mutableListOf<Candidate>()
            for (market in markets) {
                if (market.status != "tradable" || market.quote != "USDT" ||
                    market.id != "${market.base}_USDT" || !gatePair.matches(market.id.orEmpty())) continue
                val ticker = tickers[market.id] ?: continue
                val price = ticker.lastPrice.price() ?: continue
                val volume = ticker.quoteVolume.number()?.takeIf { it >= 0 } ?: continue
                val coin = assets[market.base] ?: continue
                if (coin.delisted == true || coin.tradeDisabled == true) continue
                scanned++
                for (chain in coin.chains.orEmpty().filterNotNull()) {
                    val network = Network.fromGate(chain.name) ?: continue
                    val address = network.normalize(chain.contractAddress) ?: continue
                    candidates += Candidate(network, address, coin, chain, market, ticker, volume, price)
                }
            }
            if (scanned == 0) throw IOException("Gate returned no comparable markets")
            val groups = candidates.groupBy { it.key }
            val unique = groups.values.filter { group -> group.all { it.market.id == group.first().market.id } }
            val selected = unique.map { it.first() }.filter { limits.accepts(it.volume) || it.key in watched }
            val batches = selected.sortedByDescending { it.key in watched }.groupBy { it.network }
                .values.flatMap { it.chunked(30) }
            val results = mutableListOf<ScannerCoin>()
            var done = 0
            var failed = 0
            var limited = false
            progress(Progress(done, selected.size))
            for (wave in batches.chunked(3)) {
                if (limited) {
                    failed += wave.sumOf { it.size }
                    continue
                }
                val responses = wave.map { batch ->
                    async {
                        try {
                            Result.success(repository.pools(batch.first().network, batch.map { it.address }))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Result.failure(e)
                        }
                    }
                }.awaitAll()
                wave.zip(responses).forEach { (batch, response) ->
                    val pools = response.getOrNull()
                    if (pools == null) {
                        failed += batch.size
                        if (response.exceptionOrNull() is RateLimited) limited = true
                    } else {
                        batch.mapNotNullTo(results) { CoinMapper.map(it, pools, observed) }
                    }
                    done += batch.size
                }
                progress(Progress(done, selected.size))
            }
            if (failed > 0 && failed == selected.size) {
                if (limited) throw RateLimited()
                throw IOException("DEX batches failed")
            }
            Scan(results, scanned, selected.size, groups.size - unique.size, failed, observed, limited)
        }
    }
}
