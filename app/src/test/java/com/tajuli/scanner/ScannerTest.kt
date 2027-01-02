package com.tajuli.scanner

import com.google.gson.Gson
import com.tajuli.scanner.api.*
import com.tajuli.scanner.data.*
import com.tajuli.scanner.engine.*
import com.tajuli.scanner.model.*
import com.tajuli.scanner.repository.*
import com.tajuli.scanner.ui.screens.csv
import kotlinx.coroutines.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ScannerTest {
    private val address = "0x" + "ab".repeat(20)
    private val chain = Chain("ETH", address, false, false, false)
    private val asset = Currency("TEST", false, "Example", false, false, false, listOf(chain))
    private val market = Market("TEST_USDT", "TEST", "USDT", "tradable")
    private val ticker = Ticker("TEST_USDT", "2", "2.1", "1.9", quoteVolume = "0")
    private val candidate = Candidate(Network.ETH, address, asset, chain, market, ticker, 0.0, 2.0)
    private val pool = DexPair("ethereum", "dex", pairAddress = "pool123",
        baseToken = Token(address, symbol = "TEST"), priceUsd = "3",
        liquidity = Liquidity(100000.0), volume = Volume(50000.0))
    private val coin = CoinMapper.map(candidate, listOf(pool), 1000L)!!

    private class Gate(val coins: List<Currency>, val markets: List<Market>, val quotes: List<Ticker>) : GateApi {
        var calls = 0
        var pairs = 0
        override suspend fun getCurrencies() = coins.also { calls++ }
        override suspend fun getMarkets() = markets.also { pairs++ }
        override suspend fun getTickers() = quotes
    }
    private val gate = Gate(listOf(asset), listOf(market), listOf(ticker))
    private fun scanner(g: Gate = gate, block: suspend (String, String) -> List<DexPair> = { _, _ -> listOf(pool) }) =
        ScannerEngine(ScannerRepository(g, object : DexApi {
            override suspend fun pools(chain: String, addresses: String) = block(chain, addresses)
        }))

    @Test fun requiresCorrectBaseAndNetwork() {
        val wrong = pool.copy(baseToken = Token("0x" + "cd".repeat(20)), quoteToken = Token(address))
        assertNull(CoinMapper.map(candidate, listOf(wrong, pool.copy(chainId = "base")), 1))
        assertNull(CoinMapper.map(candidate, listOf(pool.copy(pairAddress = "../malicious")), 1))
        assertEquals("pool123", CoinMapper.map(candidate,
            listOf(pool, wrong, pool.copy(pairAddress = "other", liquidity = Liquidity(5.0))), 1)?.pairAddress)
    }

    @Test fun checksNetworksAndSolanaCase() {
        assertEquals(Network.entries, listOf("ETH","BSC","BASEEVM","SOL","ARBEVM","MATIC","OPETH","AVAX_C")
            .map { Network.fromGate(it) })
        assertNotEquals(Network.SOL.normalize("A".repeat(44)), Network.SOL.normalize("a".repeat(44)))
        assertNull(Network.ETH.normalize("0x" + "0".repeat(40)))
        assertEquals(address, Network.ETH.normalize(address.uppercase()))
    }

    @Test fun signedGapAndRoute() {
        assertEquals((3 / 2.1 - 1) * 100, coin.gapPercent, 0.001)
        val low = CoinMapper.map(candidate.copy(chain = chain.copy(depositDisabled = true)),
            listOf(pool.copy(priceUsd = "1")), 0)!!
        assertEquals((1 / 1.9 - 1) * 100, low.gapPercent, 0.001)
        assertEquals(Transfer.BLOCKED, low.transfer)
        assertEquals(Risk.HIGH, low.riskLevel)
        val costs = Costs(100.0, 0.5, 1.0, 1.0)
        assertNull(OpportunityCalculator.estimate(low, costs))
        assertEquals((3 / 2.1 - 1) * 100 - 2.5, OpportunityCalculator.estimate(coin, costs)!!, 0.001)
    }

    @Test fun rejectsBadPricesAndDoesNotInventLiquidity() {
        for (bad in listOf(null, "-1", "0", "NaN", "Infinity", "bad"))
            assertNull(CoinMapper.map(candidate, listOf(pool.copy(priceUsd = bad)), 0))
        val missing = CoinMapper.map(candidate, listOf(pool.copy(liquidity = null, volume = null)), 0)!!
        assertNull(missing.ratio)
        assertTrue(missing.risk in 60..100)
        assertTrue(missing.score in 0..100)
        assertTrue(Filters(liquidity = 0.0).apply(listOf(missing)).isEmpty())
    }

    @Test fun defaultOrderUsesDescendingSignedGapsEvenWhenScoresDisagree() {
        val rows = listOf(-70.0, 0.0, 12.0, -5.0, 45.0).mapIndexed { i, gap ->
            coin.copy(contractAddress = "c$i", gapPercent = gap, score = 100 - i)
        }
        val expected = listOf(45.0, 12.0, 0.0, -5.0, -70.0)
        assertEquals(expected, Filters().apply(rows).map { it.gapPercent })
        assertEquals(expected.take(4), Filters(minimum = -5.0).apply(rows).map { it.gapPercent })
        assertEquals(rows, Filters(order = Order.SCORE).apply(rows))
    }

    @Test fun retiredSchedulePreferencesCannotReenableAutomaticRefresh() {
        val gson = Gson()
        val legacy = """{"seconds":15,"background":true,"maxVolume":42.0,"alerts":true}"""
        val settings = gson.fromJson(legacy, Settings::class.java)
        assertEquals(VolumeRange(max = 42.0), settings.gateRange)
        assertTrue(settings.alerts)
        assertFalse(gson.toJson(settings).contains("seconds"))
        assertFalse(gson.toJson(settings).contains("background"))
    }

    @Test fun filtersComposeWithSorting() {
        val low = coin.copy(symbol = "AAA", contractAddress = "b", gapPercent = -10.0,
            score = 5, dexVolume24h = null, gateVolume = 17.0)
        val rows = listOf(low, coin)
        for (term in listOf("test/usdt", "ETH", "dex", address, "example"))
            assertEquals(listOf(coin), Filters(search = term, chain = Network.ETH, dex = "DEX",
                minimum = 1.0, maximum = 50.0, liquidity = 1.0, volume = 50.0, score = 6,
                risk = coin.riskLevel).apply(rows))
        assertEquals(low, Filters(order = Order.LOW).apply(rows).first())
        assertEquals(coin, Filters(order = Order.GAP).apply(rows).first())
        assertEquals(coin, Filters(order = Order.DEX).apply(rows).first())
        assertEquals(low, Filters(order = Order.GATE).apply(rows).first())
        assertEquals(low, Filters(order = Order.NAME).apply(rows).first())
        assertEquals(listOf(low), Filters(maximum = 0.0).apply(rows))
    }

    @Test fun watchlistOverridesCapAndOnlyPairsAreCached() = runBlocking {
        val g = Gate(listOf(asset), listOf(market), listOf(ticker.copy(quoteVolume = "2000")))
        val engine = scanner(g)
        assertTrue(engine.scan(0.0).coins.isEmpty())
        val saved = engine.scan(0.0, setOf(coin.key)).coins.single()
        assertEquals(coin.key, saved.key)
        assertEquals(2, g.calls)
        assertEquals(1, g.pairs)
        assertEquals(saved, Gson().fromJson(Gson().toJson(saved), ScannerCoin::class.java))
    }

    @Test fun missingVolumeExcludedAndZeroIncluded() = runBlocking {
        val g = Gate(listOf(asset), listOf(market), listOf(ticker.copy(quoteVolume = null)))
        assertTrue(runCatching { scanner(g).scan(0.0) }.exceptionOrNull() is IOException)
        assertEquals(0.0, scanner().scan(0.0).coins.single().gateVolume, 0.0)
    }

    @Test fun deduplicatesAndRejectsAmbiguousListings() = runBlocking {
        val g = Gate(listOf(asset.copy(chains = listOf(chain, chain))), listOf(market), listOf(ticker))
        assertEquals(1, scanner(g).scan(1.0).coins.size)
        val other = Gate(listOf(asset, asset.copy(currency = "OTHER")),
            listOf(market, market.copy(id = "OTHER_USDT", base = "OTHER")),
            listOf(ticker, ticker.copy(currencyPair = "OTHER_USDT", quoteVolume = "5000")))
        val result = scanner(other).scan(1.0)
        assertEquals(1, result.ambiguous)
        assertTrue(result.coins.isEmpty())
    }

    @Test fun partialFailureIsVisible() = runBlocking {
        val g = Gate(listOf(asset.copy(chains = listOf(chain, chain.copy(name = "BASEEVM")))),
            listOf(market), listOf(ticker))
        val scan = scanner(g) { network, _ -> if (network == "base") error("bad data") else listOf(pool) }.scan(0.0)
        assertEquals(1, scan.failed)
        assertEquals(1, scan.coins.size)
    }

    @Test fun cancellationReleasesScanLock() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var calls = 0
        val engine = scanner { _, _ ->
            if (calls++ == 0) { started.complete(Unit); awaitCancellation() }
            listOf(pool)
        }
        val job = launch { engine.scan(0.0) }
        withTimeout(5000) { started.await(); job.cancelAndJoin() }
        assertEquals(1, engine.scan(0.0).coins.size)
    }

    @Test fun actualHttpPathRetryAndRateLimit() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val api = RetrofitClient.retrofit(server.url("/").toString()).create(DexApi::class.java)
            val repo = ScannerRepository(gate, api)
            server.enqueue(MockResponse().setResponseCode(503))
            server.enqueue(MockResponse().setBody(Gson().toJson(listOf(pool))))
            assertEquals(pool, repo.pools(Network.ETH, listOf(address)).single())
            assertEquals("/tokens/v1/ethereum/$address", server.takeRequest().path)
            server.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "30"))
            repeat(2) { assertTrue(runCatching { repo.pools(Network.ETH, listOf(address)) }.exceptionOrNull() is RateLimited) }
            assertEquals(3, server.requestCount)
        }
    }

    @Test fun malformedAndEmptyBodiesFail() = runBlocking {
        MockWebServer().use { server ->
            server.start()
            val api = RetrofitClient.retrofit(server.url("/").toString()).create(GateApi::class.java)
            for (body in listOf("", "{", "null", "[]")) {
                server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
                    override fun dispatch(request: okhttp3.mockwebserver.RecordedRequest) =
                        MockResponse().setBody(body)
                }
                assertTrue(runCatching { ScannerRepository(api).tickers() }.isFailure)
            }
        }
    }

    @Test fun alertsUseCrossingsCooldownAndSamePool() {
        val settings = Settings(gap = 20.0, score = null, liquidityChange = 20.0, spike = 2.0)
        val old = coin.copy(dexLiquidity = 5.0, dexVolume24h = 50.0)
        val first = decide(settings, coin, old, null)
        assertTrue(first.message!!.contains("volume"))
        assertTrue(first.message.contains("liquidity"))
        assertNull(decide(settings, coin, old, first.state).message)
        val reset = decide(settings, coin.copy(gapPercent = 0.0), null, first.state)
        assertNull(decide(settings, coin, old, reset.state).message)
        val later = decide(settings, coin.copy(observed = 905000L), old.copy(pairAddress = "new"), reset.state)
        assertFalse(later.message!!.contains("volume"))
    }

    @Test fun chunkingAndProgressAreBounded() = runBlocking {
        val ids = 1..61
        val g = Gate(ids.map { asset.copy(currency = "T$it", chains = listOf(
            chain.copy(contractAddress = "0x" + it.toString(16).padStart(40, '0')))) },
            ids.map { market.copy(id = "T${it}_USDT", base = "T$it") },
            ids.map { ticker.copy(currencyPair = "T${it}_USDT") })
        val batches = java.util.concurrent.ConcurrentLinkedQueue<Int>()
        val progress = mutableListOf<Progress>()
        val scan = scanner(g) { _, addresses ->
            batches.add(addresses.split(',').size)
            emptyList()
        }.scan(0.0) { progress.add(it) }
        assertEquals(listOf(1, 30, 30), batches.sorted())
        assertEquals(Progress(61, 61), progress.last())
        assertTrue(scan.coins.isEmpty())
        assertEquals(0, scan.failed)
    }

    @Test fun optionalScanLimitsAndWatchlistOverride() = runBlocking {
        val g = Gate(listOf(asset), listOf(market), listOf(ticker.copy(quoteVolume = "2000")))
        val engine = scanner(g)
        assertEquals(1, engine.scan().coins.size)
        assertEquals(1, engine.scan(minGateVolume = 2000.0).coins.size)
        assertEquals(1, engine.scan(2000.0, minGateVolume = 2000.0).coins.size)
        assertTrue(engine.scan(minGateVolume = 2001.0).coins.isEmpty())
        assertEquals(1, engine.scan(watched = setOf(coin.key), minGateVolume = 2001.0).coins.size)
        assertTrue(runCatching { engine.scan(20.0, minGateVolume = 30.0) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun clearingBothLimitsSurvivesSettingsReload() {
        val gson = Gson()
        val old = gson.fromJson("""{"maxVolume":1000.0}""", Settings::class.java)
        assertEquals(VolumeRange(null, 1000.0), old.gateRange)
        val reset = gson.fromJson(gson.toJson(old.copy(maxVolume = null)), Settings::class.java)
        assertEquals(VolumeRange(), reset.gateRange)
        assertTrue(reset.gateRange.accepts(1_000_000.0))
        assertFalse(VolumeRange(min = -1.0).valid)
        assertFalse(VolumeRange(max = Double.NaN).valid)
    }

    @Test fun listVolumeBoundsTreatUnknownAndZeroDifferently() {
        val unknown = coin.copy(dexVolume24h = null)
        val zero = coin.copy(dexVolume24h = 0.0)
        val rows = listOf(unknown, zero, coin)
        assertEquals(3, Filters().apply(rows).size)
        assertEquals(listOf(zero), Filters(gateMax = 0.0, dexMax = 0.0).apply(rows))
        assertEquals(listOf(coin), Filters(volume = 50_000.0, dexMax = 50_000.0).apply(rows))
        assertTrue(Filters(gateMin = 1.0).apply(rows).isEmpty())
        assertFalse(Filters(volume = 10.0, dexMax = 5.0).dexRange.valid)
    }

    @Test fun csvEscapesFormulas() {
        assertTrue(csv(listOf(coin.copy(dexName = "=SUM(1,2)"))).contains("\"'=SUM(1,2)\""))
    }

    @Test fun gateOverridesAndUnknownFlagsDoNotBecomeOpen() {
        val unknown = CoinMapper.map(candidate.copy(chain = chain.copy(depositDisabled = null, delayed = true)),
            listOf(pool), 1)!!
        assertEquals(Transfer.UNKNOWN, unknown.deposit)
        assertEquals(Transfer.BLOCKED, unknown.withdrawal)
        val blocked = CoinMapper.map(candidate.copy(asset = asset.copy(depositDisabled = true, withdrawDelayed = true)),
            listOf(pool), 1)!!
        assertEquals(Transfer.BLOCKED, blocked.deposit)
        assertEquals(Transfer.BLOCKED, blocked.withdrawal)
        assertTrue(Filters(openRouteOnly = true).apply(listOf(unknown, blocked)).isEmpty())
        assertFalse(coin.labels.contains("HOT"))
        assertNull(CoinMapper.map(candidate.copy(chain = chain.copy(name = "BSC")), listOf(pool), 1))
        assertNull(CoinMapper.map(candidate.copy(chain = chain.copy(contractAddress = "0x" + "cd".repeat(20))),
            listOf(pool), 1))
    }

    @Test fun allSupportedExchangeNetworkMappingsRejectOtherChainsAndContracts() {
        val common = listOf("ETH", "BSC", "BASE", "SOL", "ARB", "MATIC", "OP", "AVAXC")
        val codes = mapOf(
            Exchange.GATE to listOf("ETH","BSC","BASEEVM","SOL","ARBEVM","MATIC","OPETH","AVAX_C"),
            Exchange.BITGET to listOf("ERC20","BEP20","BASE","SOL","ArbitrumOne","POLYGON","Optimism","AVAXC-Chain"),
            Exchange.HTX to listOf("ETH","BSC","BASE","SOLANA","ARB","MATIC","OPTIMISM","AVAXCCHAIN"),
            Exchange.KUCOIN to common, Exchange.MEXC to common
        )
        for (venue in Exchange.entries) for (network in Network.entries) {
            val code = codes.getValue(venue)[network.ordinal]
            val token = if (network == Network.SOL) "Ab".repeat(20) else address
            val other = if (network == Network.SOL) token.lowercase() else "0x" + "cd".repeat(20)
            val route = chain.copy(name = code, contractAddress = token)
            val c = candidate.copy(exchange = venue, network = network, address = token,
                chain = route, asset = asset.copy(chains = listOf(route)))
            val correct = pool.copy(chainId = network.slug, baseToken = Token(token, symbol = "TEST"))
            val foreign = Network.entries.filter { it != network }.map {
                correct.copy(chainId = it.slug, priceUsd = "999", liquidity = Liquidity(1e8))
            } + correct.copy(baseToken = Token(other, symbol = "TEST"), priceUsd = "777", liquidity = Liquidity(1e9))
            assertNull(CoinMapper.map(c, foreign, 1))
            val result = CoinMapper.map(c, foreign + correct, 1)!!
            assertEquals(3.0, result.dexPrice, 0.0)
            assertTrue(result.hasOpenRoute)
            assertEquals(network, result.chain)
        }
    }

    @Test fun gateOpenNetworkNeverLendsWithdrawalToTheHigherPricedNetwork() = runBlocking {
        val routes = listOf(chain, chain.copy(name = "BASEEVM", withdrawDisabled = true),
            chain.copy(name = "ARBEVM", withdrawDisabled = null))
        val g = Gate(listOf(asset.copy(chains = routes)), listOf(market), listOf(ticker))
        val mixed = listOf(pool, pool.copy(chainId = "base", priceUsd = "50"),
            pool.copy(chainId = "arbitrum", priceUsd = "60"), pool.copy(chainId = "optimism", priceUsd = "70"))
        val rows = scanner(g) { _, _ -> mixed }.scan().coins
        assertEquals(3, rows.size)
        assertEquals(Network.ETH, Filters().apply(rows).single().chain)
        assertEquals(3, Filters().apply(rows, watching = true).size)
        for (row in rows.filter { it.chain != Network.ETH }) {
            assertNull(row.routeGap)
            assertTrue("PRICE ONLY" in row.labels)
            assertEquals(0, row.score)
            assertNull(decide(Settings(gap = 1.0, score = 1), row, null, null).message)
        }
    }

    @Test fun orderBookDeterminesDirectionAndMissingQuotesFailClosed() {
        fun map(bid: String?, ask: String?) = CoinMapper.map(candidate.copy(
            ticker = ticker.copy(highestBid = bid, lowestAsk = ask)), listOf(pool), 1)!!
        for (market in listOf(map("2.5","3.5"), map(null, null), map("4","2"),
                map("2",null), map(null,"3.5"), coin.copy(quoteSide = null))) {
            assertNull(market.routeGap)
            assertTrue(Filters().apply(listOf(market)).isEmpty())
        }
        val reverse = map("4", "5")
        assertEquals(QuoteSide.BID, reverse.quoteSide)
        assertEquals(-25.0, reverse.routeGap!!, 0.0)
        assertEquals(QuoteSide.ASK, map(null, "2").quoteSide)
        assertEquals(50.0, map(null, "2").routeGap!!, 0.0)
    }
}
