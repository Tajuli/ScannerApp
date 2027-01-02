package com.tajuli.scanner

import com.google.gson.Gson
import com.tajuli.scanner.api.*
import com.tajuli.scanner.data.Settings
import com.tajuli.scanner.engine.ScannerEngine
import com.tajuli.scanner.model.*
import com.tajuli.scanner.repository.ScannerRepository
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

class ExchangeTest {
    private val contract = "0x" + "ab".repeat(20)
    private val paths = ConcurrentLinkedQueue<String>()

    private fun engine(server: MockWebServer, broken: Boolean = false): ScannerEngine {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                paths.add(path)
                val json = when (path) {
                    "/api/v2/spot/public/coins" -> """{"code":"00000","data":[{"coin":"ABC","chains":[{"chain":"ArbitrumOne","contractAddress":"$contract","withdrawable":"true","rechargeable":"true","withdrawFee":"1.25","extraWithdrawFee":"0.01"}]}]}"""
                    "/api/v2/spot/public/symbols" -> """{"code":"00000","data":[{"symbol":"ABCUSDT","baseCoin":"ABC","quoteCoin":"USDT","status":"online"}]}"""
                    "/api/v2/spot/market/tickers" -> """{"code":"00000","data":[{"symbol":"ABCUSDT","lastPr":"1","askPr":"1.1","bidPr":"0.9","quoteVolume":"0","change24h":"0.12"}]}"""
                    "/v2/reference/currencies" -> """{"code":200,"data":[{"currency":"abc","chains":[{"baseChain":"ARB","contractAddress":"$contract","withdrawStatus":"allowed","depositStatus":"prohibited","withdrawFeeType":"fixed","transactFeeWithdraw":"3.5"}]}]}"""
                    "/v1/common/symbols" -> """{"status":"ok","data":[{"symbol":"abcusdt","base-currency":"abc","quote-currency":"usdt","state":"online"}]}"""
                    "/market/tickers" -> if (broken) """{"status":"error","data":[]}""" else
                        """{"status":"ok","data":[{"symbol":"abcusdt","open":2,"close":4,"vol":550,"amount":1,"bid":3.9,"ask":4.1}]}"""
                    "/tokens/v1/arbitrum/$contract" -> """[{"chainId":"arbitrum","dexId":"DEX","pairAddress":"pool01","baseToken":{"address":"$contract","symbol":"ABC"},"priceUsd":"2","volume":{"h24":500}}]"""
                    else -> return MockResponse().setResponseCode(404)
                }
                return MockResponse().setBody(json)
            }
        }
        val api = RetrofitClient.retrofit(server.url("/").toString())
        return ScannerEngine(ScannerRepository(api.create(GateApi::class.java), api.create(DexApi::class.java),
            api.create(BitgetApi::class.java), api.create(HtxApi::class.java)))
    }

    private val both = setOf(Exchange.BITGET, Exchange.HTX)

    @Test fun sameContractSharesPoolLookupButKeepsSeparatePricesAndKeys() = runBlocking {
        MockWebServer().use { server ->
            val scan = engine(server).scan(exchanges = both)
            assertEquals(2, scan.scanned)
            assertEquals(1, scan.candidates)
            assertEquals(1, paths.count { it.startsWith("/tokens") })
            assertTrue(paths.none { it.startsWith("/spot/") })
            val bitget = scan.coins.single { it.exchange == Exchange.BITGET }
            val htx = scan.coins.single { it.exchange == Exchange.HTX }
            assertNotEquals(bitget.key, htx.key)
            assertEquals("2.25", bitget.terms!!.fee!!.charge(100.toBigDecimal()).toPlainString())
            assertEquals("3.5", htx.terms!!.fee!!.charge(100.toBigDecimal()).toPlainString())
            assertEquals((2 / 1.1 - 1) * 100, bitget.gapPercent, 0.001)
            assertEquals((2 / 3.9 - 1) * 100, htx.gapPercent, 0.001)
            assertEquals(12.0, bitget.gateChange!!, 0.001)
            assertEquals(100.0, htx.gateChange!!, 0.001)
            assertEquals(0.0, bitget.gateVolume, 0.0)
            assertEquals(550.0, htx.gateVolume, 0.0)
            assertEquals(Transfer.BLOCKED, htx.transfer)
            assertEquals(Transfer.OPEN, bitget.transfer)
            assertEquals(listOf(bitget), Filters().apply(scan.coins))
            assertEquals(listOf(htx), Filters(search = "htx", openRouteOnly = false).apply(scan.coins))
            assertNull(htx.routeGap)
            assertTrue(bitget.marketUrl.endsWith("/ABCUSDT"))
            assertTrue(htx.marketUrl.endsWith("/abc_usdt/"))
        }
    }

    @Test fun failedExchangeDoesNotEraseOtherQuotes() = runBlocking {
        MockWebServer().use { server ->
            val scan = engine(server, broken = true).scan(exchanges = both)
            assertEquals(setOf(Exchange.HTX), scan.unavailable)
            assertEquals(Exchange.BITGET, scan.coins.single().exchange)
        }
    }

    @Test fun dexLimitsAreInclusiveAndPersistWithoutChangingLegacyGateIds() = runBlocking {
        MockWebServer().use { server ->
            val coin = engine(server).scan(exchanges = setOf(Exchange.BITGET)).coins.single()
            assertEquals(4, paths.size)
            val gson = Gson()
            val s = Settings(minDexVolume = 500.0, maxDexVolume = 500.0, exchanges = both)
            assertEquals(s, gson.fromJson(gson.toJson(s), Settings::class.java))
            assertTrue(s.matches(coin))
            assertFalse(s.matches(coin.copy(dexVolume24h = null)))
            assertFalse(s.matches(coin.copy(dexVolume24h = 501.0)))
            assertFalse(s.matches(coin.copy(dexVolume24h = 499.0)))
            assertTrue(Settings(exchanges = both, maxDexVolume = 0.0).matches(coin.copy(dexVolume24h = 0.0)))
            val legacy = gson.fromJson("""{"maxVolume":1000}""", Settings::class.java)
            assertFalse(legacy.matches(coin))
            val oldCoin = gson.fromJson(gson.toJson(coin.copy(source = null)), ScannerCoin::class.java)
            assertEquals("arbitrum:$contract", oldCoin.key)
            assertTrue(legacy.matches(oldCoin))
        }
    }
}
