package com.tajuli.scanner

import com.tajuli.scanner.api.*
import com.tajuli.scanner.engine.ScannerEngine
import com.tajuli.scanner.model.*
import com.tajuli.scanner.repository.ScannerRepository
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

class NetworkMarketTest {
    private val address = "0x" + "ab".repeat(20)
    private val usdc = "0x3c499c542cef5e3811e1192ce70d8cc03d5c3359"
    private val session = MexcSession()
    private val requests = ConcurrentLinkedQueue<RecordedRequest>()

    private fun pool(chain: String, token: String, price: String, depth: Int) =
        """{"chainId":"$chain","pairAddress":"pool$chain","dexId":"test","baseToken":{"address":"$token","symbol":"USDC"},"priceUsd":"$price","liquidity":{"usd":$depth}}"""

    private fun scanner(server: MockWebServer): ScannerEngine {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests.add(request)
                val json = when (request.path?.substringBefore('?')) {
                    "/api/v3/exchangeInfo" -> """{"symbols":[{"baseAsset":"USDC","quoteAsset":"USDT","symbol":"USDCUSDT","status":"1","tradeSideType":1,"isSpotTradingAllowed":true,"contractAddress":"$usdc"}]}"""
                    "/api/v3/ticker/24hr" -> """[{"symbol":"USDCUSDT","lastPrice":"2","quoteVolume":"100","openPrice":"1","bidPrice":"1.99","askPrice":"2.01"}]"""
                    "/api/v3/capital/config/getall" -> """[{"coin":"USDC","networkList":[
                        {"coin":"USDC","netWork":"MATIC","withdrawFee":"5","network":"Polygon(MATIC)","contract":"$address","withdrawEnable":true,"depositEnable":false},
                        {"coin":"USDC","netWork":"BSC","withdrawFee":"1","contract":"$address","withdrawEnable":false,"depositEnable":true},
                        {"coin":"USDC","netWork":"UNKNOWN","contract":"$address","withdrawEnable":true}
                    ]}]"""
                    "/api/v3/currencies" -> """{"code":"200000","data":[{"currency":"USDC","chains":[
                        {"chainId":"bsc","chainName":"BEP20","withdrawalMinFee":"0.2","withdrawFeeRate":"0","contractAddress":"$address","isDepositEnabled":false,"isWithdrawEnabled":true},
                        {"chainId":"matic","chainName":"BEP20","contractAddress":"$address"},
                        {"chainId":"eth","contractAddress":""}
                    ]}]}"""
                    "/api/v2/symbols" -> """{"code":"200000","data":[{"symbol":"USDC-USDT","baseCurrency":"USDC","quoteCurrency":"USDT","enableTrading":true}]}"""
                    "/api/v1/market/allTickers" -> """{"code":"200000","data":{"ticker":[{"symbol":"USDC-USDT","buy":"2","sell":"4","volValue":"234","last":"3","changeRate":"0.01"}]}}"""
                    "/tokens/v1/polygon/$usdc" -> "[${pool("polygon", usdc, "3", 2000)}]"
                    "/tokens/v1/bsc/$address", "/tokens/v1/polygon/$address" ->
                        listOf(pool("bsc", address, "1", 100), pool("polygon", address, "3", 200),
                            pool("ethereum", address, "99", 9999999),
                            pool("polygon", usdc, "66", 999999)).joinToString(",", "[", "]")
                    else -> return MockResponse().setResponseCode(404)
                }
                return MockResponse().setBody(json)
            }
        }
        val api = RetrofitClient.retrofit(server.url("/").toString())
        return ScannerEngine(ScannerRepository(dex = api.create(DexApi::class.java),
            mexc = api.create(MexcApi::class.java), kucoin = api.create(KucoinApi::class.java), session = session))
    }

    @Test fun publicMexcRequiresFullContractAndNeverAssumesTransfers() = runBlocking {
        MockWebServer().use { server ->
            val row = scanner(server).scan(exchanges = setOf(Exchange.MEXC)).coins.single()
            assertEquals(Network.POL, row.chain)
            assertTrue(Filters().apply(listOf(row)).isEmpty())
            assertEquals(listOf(row), Filters(openRouteOnly = false).apply(listOf(row)))
            assertNull(row.routeGap)
            assertEquals(Transfer.UNKNOWN, row.withdrawal)
            assertEquals(Transfer.UNKNOWN, row.deposit)
            assertFalse(requests.any { it.path!!.contains("capital") })
            assertEquals(2.01, row.ask!!, 0.001)
            assertEquals(100.0, row.gateVolume, 0.0)
            assertTrue(row.marketUrl.endsWith("/USDC_USDT"))
            assertNull(publicAsset(MxMarket("USDCUSDT", "USDC", "USDT", "1", true, "1", null, address, false, null)))
        }
    }

    @Test fun identicalAddressOnBscAndPolygonGetsIndependentPricesAndRoutes() = runBlocking {
        MockWebServer().use { server ->
            session.enable("test-client", java.util.UUID.randomUUID().toString())
            val markets = scanner(server).scan(exchanges = setOf(Exchange.MEXC, Exchange.KUCOIN))
            assertEquals(2, markets.candidates)
            assertEquals(3, markets.coins.map { it.key }.distinct().size)
            val poly = markets.coins.single { it.chain == Network.POL }
            val bsc = markets.coins.single { it.chain == Network.BNB && it.exchange == Exchange.MEXC }
            assertEquals((3 / 2.01 - 1) * 100, poly.gapPercent, 0.001)
            assertEquals((1 / 1.99 - 1) * 100, bsc.gapPercent, 0.001)
            assertEquals(Transfer.OPEN, poly.withdrawal)
            assertEquals(Transfer.BLOCKED, poly.deposit)
            assertEquals(Transfer.BLOCKED, bsc.withdrawal)
            assertEquals(Transfer.OPEN, bsc.deposit)
            val ku = markets.coins.single { it.exchange == Exchange.KUCOIN }
            assertEquals("5", poly.terms!!.fee!!.description())
            assertEquals("1", bsc.terms!!.fee!!.description())
            assertEquals("0.2", ku.terms!!.fee!!.charge(100.toBigDecimal()).toPlainString())
            assertEquals(1.0, ku.dexPrice, 0.0)
            assertEquals(1.0, ku.gateChange!!, 0.0)
            assertEquals(234.0, ku.gateVolume, 0.0)
            assertEquals(Transfer.BLOCKED, ku.transfer)
            assertTrue(ku.marketUrl.endsWith("/USDC-USDT"))
            assertEquals(listOf(poly, bsc), Filters(openRouteOnly = true).apply(markets.coins))
            assertEquals(2, requests.count { it.path!!.startsWith("/tokens/") })
            val signed = requests.single { it.getHeader("X-MEXC-APIKEY") != null }
            assertTrue(signed.path!!.matches(Regex("/api/v3/capital/config/getall[?]timestamp=[0-9]+&signature=[0-9a-f]{64}")))
            session.clear()
            assertFalse(session.active)
        }
    }
}
