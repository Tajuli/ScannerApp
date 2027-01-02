package com.tajuli.scanner

import com.google.gson.Gson
import com.tajuli.scanner.api.*
import com.tajuli.scanner.data.*
import com.tajuli.scanner.engine.*
import com.tajuli.scanner.model.*
import com.tajuli.scanner.repository.*
import com.tajuli.scanner.ui.screens.csv
import kotlinx.coroutines.runBlocking
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.util.concurrent.ConcurrentLinkedQueue

class SwapQuoteTest {
    private val token = "0x" + "ab".repeat(20)
    private val options = QuoteOptions(100.0, 3, 0.2, 1.0, 2.0)
    private val calls = ConcurrentLinkedQueue<HttpUrl>()

    private fun market(network: Network = Network.ETH, address: String = token, buy: Boolean = true,
                       exchange: Exchange = Exchange.GATE) =
        ScannerCoin("TEST", "Token", "TEST_USDT", network, address, "pool", "dex",
            2.0, 500.0, null, 1.9, 2.0, if (buy) 3.0 else 1.0, 50000.0, 1000.0, null,
            if (buy) 50.0 else -47.4, 80, 5, emptyList(), Transfer.OPEN, null, 1000L, exchange,
            Transfer.OPEN, Transfer.OPEN, if (buy) QuoteSide.ASK else QuoteSide.BID,
            terms = WithdrawalTerms(TokenFee.parse("0")))

    // Exercise production Retrofit URL and JSON parsing without any external traffic.
    private fun repository(reply: (HttpUrl) -> String): SwapRepository {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val url = request.url
            calls.add(url)
            val data = reply(url)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(data.toResponseBody()).build()
        }.build()
        val api = RetrofitClient.retrofit("https://li.quest/").newBuilder().client(client).build()
        return SwapRepository(api.create(SwapApi::class.java)) { 1000000L }
    }

    private fun metadata(url: HttpUrl, decimals: Int = 6) =
        """{"chainId":${url.queryParameter("chain")},"address":"${url.queryParameter("token")}","decimals":$decimals}"""

    private fun route(url: HttpUrl, out: String = "120000000", destination: String? = url.queryParameter("tokenOut"),
                      time: Long = 1000) = """{"code":0,"data":{"routeSummary":{
        "tokenIn":"${url.queryParameter("tokenIn")}","tokenOut":"$destination",
        "amountIn":"${url.queryParameter("amountIn")}","amountOut":"$out","gasUsd":"0.5","timestamp":$time}}}"""

    @Test fun cexBuyUsesMultipleAsksAndExactTokenInputThenDeductsCostsOnce() = runBlocking {
        val repo = repository { url -> when (url.host) {
            "li.quest" -> metadata(url, 18)
            "api.gateio.ws" -> """{"asks":[["2","20"],["3","20"]]}"""
            "aggregator-api.kyberswap.com" -> route(url)
            else -> error("Unexpected host")
        } }
        val row = repo.check(market(), options)
        val url = calls.last()
        assertEquals("/ethereum/api/v1/routes", url.encodedPath)
        assertEquals("40000000000000000000", url.queryParameter("amountIn"))
        assertEquals(token, url.queryParameter("tokenIn"))
        assertEquals(settlement(Network.ETH).address, url.queryParameter("tokenOut"))
        val q = row.swap!!
        assertEquals(2.5, q.cexAverage, 0.0)
        assertEquals(3.0, q.dexAverage, 0.0)
        assertEquals(20.0, row.routeGap!!, 0.00001)
        assertEquals(16.1, q.netUsd!!, 0.00001)
        assertEquals(q, Gson().fromJson(Gson().toJson(row), ScannerCoin::class.java).swap)
        assertTrue(csv(listOf(row)).contains("KyberSwap"))
        assertTrue(row.labels.contains("HOT"))
    }

    @Test fun quotesWalletReceiptAndDoesNotChargeWithdrawalTwice() = runBlocking {
        val repo = repository { url -> when (url.host) {
            "li.quest" -> metadata(url, 6)
            "api.gateio.ws" -> """{"asks":[["0.1","1000"]]}"""
            else -> route(url, "115000000")
        } }
        val coin = market().copy(terms = WithdrawalTerms(TokenFee.parse("10")), manualFee = "999")
        val row = repo.check(coin, QuoteOptions(100.0, 1, 0.1, 0.0, 0.0, 0.2))
        assertEquals("990000000", calls.last().queryParameter("amountIn"))
        val q = row.swap!!
        assertEquals(Withdrawal("1000","1000","10","990",false), q.withdrawal)
        assertEquals("990", q.input)
        assertNull(row.manualFee)
        assertEquals(0.1, q.cexAverage, 0.00001)
        assertEquals(115.0 / 990, q.dexAverage, 0.00001)
        assertEquals(15.0, q.gapPct, 0.00001)
        assertEquals(14.70, q.netUsd!!, 0.00001)
        assertTrue(csv(listOf(row)).contains("wallet_tokens"))
        assertEquals(q, Gson().fromJson(Gson().toJson(row), ScannerCoin::class.java).swap)
    }

    @Test fun unknownFeeSkipsQuoteAndOneTimeManualFallbackUsesTokenUnits() = runBlocking {
        val repo = repository { url -> when (url.host) {
            "li.quest" -> metadata(url, 6)
            "api.gateio.ws" -> """{"asks":[["1","200"]]}"""
            else -> route(url)
        } }
        val c = market().copy(terms = null)
        assertNull(repo.check(c, options).swap)
        assertTrue(calls.isEmpty())
        val scan = Scan(listOf(c), 1, 1, 0, 0, 1, false)
        val row = QuotePlan(Filters(), false, c.key, "0.75").enrich(scan, Settings(quotes = options),
            emptySet(), {}, repo::check).coins.single()
        assertEquals("99250000", calls.last().queryParameter("amountIn"))
        assertTrue(row.swap!!.withdrawal!!.manual)
        assertNull(row.manualFee)
        assertNull(repo.check(row, options).swap)
        assertNull(Gson().fromJson("""{"transferUsd":10}""", QuoteOptions::class.java).otherUsd)
    }

    @Test fun solanaReverseUsesRealBidsAndRequiresExplicitGas() = runBlocking {
        val mint = "Ab".repeat(20)
        val repo = repository { url -> when (url.host) {
            "li.quest" -> metadata(url, 9)
            "api.jup.ag" -> """{"inputMint":"${settlement(Network.SOL).address}","outputMint":"$mint",
                "swapMode":"ExactIn","inAmount":"100000000","outAmount":"60000000000"}"""
            else -> """{"status":"ok","tick":{"bids":[[2,30],[1.5,100]]}}"""
        } }
        val result = repo.check(market(Network.SOL, mint, false, Exchange.HTX).copy(terms = null), options)
        val q = result.swap!!
        assertEquals("100000000", calls.elementAt(1).queryParameter("amount"))
        assertEquals(mint, calls.elementAt(1).queryParameter("outputMint"))
        assertNull(calls.elementAt(1).queryParameter("taker"))
        assertNull(q.withdrawal)
        assertEquals(105.0, q.proceedsUsd, 0.0)
        assertEquals(5.0, q.grossPct, 0.00001)
        assertTrue(q.gapPct < 0)
        assertNull(q.netUsd)
        assertFalse(result.labels.contains("HOT"))
    }

    @Test fun mismatchedStaleOrMalformedRoutesAndMissingDepthFailClosed() = runBlocking {
        for (reason in listOf("wrong", "old", "bad", "thin", "precision")) {
            val repo = repository { url -> when (url.host) {
                "li.quest" -> if (reason == "precision") """{"chainId":56,"address":"$token","decimals":6}""" else metadata(url)
                "api.gateio.ws" -> if (reason == "thin") """{"asks":[["2","1"]]}""" else """{"asks":[["2","100"]]}"""
                else -> when (reason) {
                    "wrong" -> route(url, destination = token)
                    "old" -> route(url, time = 1)
                    else -> route(url, out = "-1")
                }
            } }
            val row = repo.check(market(), options)
            assertNotNull(row.swapIssue)
            assertNull(row.swap)
            assertNull(decide(Settings(), row, null, null).message)
        }
    }

    @Test fun missingCostsAndRealLossAreNeverProfitSignals() {
        val c = market()
        val quote = SwapCalculator.estimate(options.copy(otherUsd = null), true,
            BigDecimal("50"), BigDecimal("90"), null, 0.0, "test", "USDC", 1L,
            Withdrawal("50", "50", "0", "50", false))
        assertNull(quote.netUsd)
        val loss = c.copy(swap = quote)
        assertEquals(-10.0, loss.displayedGap, 0.0001)
        assertTrue("NO EDGE" in loss.labels)
        assertNull(decide(Settings(score = 1, gap = 1.0), loss, null, null).message)
        assertEquals("123", SwapCalculator.units(BigDecimal("1.239"), 2))
        assertTrue(runCatching { SwapCalculator.fill(listOf(listOf("5","1")), BigDecimal.TEN, false) }.isFailure)
    }

    @Test fun selectionIsBoundedRespectsSearchAndSupportsExplicitQuote() = runBlocking {
        val rows = (1..6).map { market().copy(contractAddress = "0x" + it.toString().padStart(40, '0'),
            symbol = "T$it", pair = "T${it}_USDT", gapPercent = it.toDouble()) }
        val scan = Scan(rows, 6, 6, 0, 0, 1, false)
        val keys = ConcurrentLinkedQueue<String>()
        suspend fun checked(c: ScannerCoin, opts: QuoteOptions): ScannerCoin {
            assertTrue(opts.valid)
            keys.add(c.key)
            return c
        }
        QuotePlan(Filters(), false).enrich(scan, Settings(), emptySet(), {}, ::checked)
        assertEquals(rows.takeLast(3).map { it.key }.toSet(), keys.toSet())
        keys.clear()
        QuotePlan(Filters(search = "T2/USDT"), false).enrich(scan, Settings(), emptySet(), {}, ::checked)
        assertEquals(listOf(rows[1].key), keys.toList())
        keys.clear()
        QuotePlan(Filters(), false, rows.first().key).enrich(scan, Settings(quotes = QuoteOptions(count = 0)),
            emptySet(), {}, ::checked)
        assertEquals(listOf(rows.first().key), keys.toList())
        assertEquals(QuoteOptions(), Gson().fromJson("""{"theme":"Dark"}""", Settings::class.java).quotes)
    }
}
