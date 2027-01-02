package com.tajuli.scanner

import com.google.gson.Gson
import com.tajuli.scanner.api.*
import com.tajuli.scanner.engine.*
import com.tajuli.scanner.model.*
import com.tajuli.scanner.repository.ScannerRepository
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.*
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class WithdrawalTest {
    @Test fun honorsPrecisionStepsMinMaxAndNonPositiveReceipts() {
        val terms = WithdrawalTerms(TokenFee.parse("1.25"), "10", "20", "2", "0.05")
        fun receipt(value: String) = WithdrawalCalculator.calculate(BigDecimal(value), 6, terms, null)
        assertEquals(Withdrawal("10.099","10.05","1.25","8.8",false), receipt("10.099"))
        assertEquals("18.75", receipt("20").received)
        for (bad in listOf("9.99", "21")) assertThrows(QuoteIssue::class.java) { receipt(bad) }
        for (fee in listOf("-1","NaN","Infinity","1E10","10","11",""))
            assertThrows(QuoteIssue::class.java) { WithdrawalCalculator.calculate(BigDecimal.TEN, 8, null, fee) }
        assertEquals("10", WithdrawalCalculator.calculate(BigDecimal.TEN, 8, null, "0").received)
    }

    @Test fun handlesHtxFeeBoundsAndNeverAssumesUnknownFeeTypesAreFree() {
        fun terms(kind: String) = Gson().fromJson("""{"withdrawFeeType":"$kind","minTransactFeeWithdraw":"1",
            "maxTransactFeeWithdraw":"3","transactFeeRateWithdraw":"0.01"}""", ChainRow::class.java).htxTerms()
        val fee = terms("ratio").fee!!
        assertEquals(1.0, fee.charge(10.toBigDecimal()).toDouble(), 0.0)
        assertEquals(2.0, fee.charge(200.toBigDecimal()).toDouble(), 0.0)
        assertEquals(3.0, fee.charge(500.toBigDecimal()).toDouble(), 0.0)
        assertNull(terms("circulated").fee)
        assertNull(terms("fixed").fee)
        assertNull(TokenFee.parse(null))
        assertNull(TokenFee.parse("1", "bad"))
    }

    @Test fun gateSignedStatusIsOptionalChainSpecificAndIndependentOfPublicScan() = runBlocking {
        MockWebServer().use { server ->
            val session = GateSession()
            val api = RetrofitClient.retrofit(server.url("/").toString())
            val repo = ScannerRepository(gate = api.create(GateApi::class.java), gateSession = session,
                wallet = api.create(GateWalletApi::class.java))
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest) = when (request.path) {
                    "/spot/currencies" -> MockResponse().setBody("""[{"currency":"ABC","chains":[
                        {"name":"ETH"},{"name":"BSC"},{"name":"MATIC"}]}]""")
                    "/spot/currency_pairs" -> MockResponse().setBody("""[{"id":"ABC_USDT"}]""")
                    STATUS_PATH -> MockResponse().setBody("""[{"currency":"ABC","withdraw_fix":"99",
                        "withdraw_fix_on_chains":{"ETH":"2","BSC":"1"},
                        "withdraw_percent_on_chains":{"ETH":"0.5%","BSC":"0%"}}]""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
            session.enable("fixture", java.util.UUID.randomUUID().toString())
            val chains = repo.metadata(Exchange.GATE).first.single().chains!!
            assertEquals(2.5, chains[0]!!.terms!!.fee!!.charge(100.toBigDecimal()).toDouble(), 0.0)
            assertEquals(1.0, chains[1]!!.terms!!.fee!!.charge(100.toBigDecimal()).toDouble(), 0.0)
            assertNull(chains[2]!!.terms!!.fee)
            val all = List(3) { server.takeRequest() }
            val signed = all.single { it.getHeader("KEY") != null }
            assertEquals(STATUS_PATH, signed.path)
            assertTrue(signed.getHeader("SIGN")!!.matches(Regex("[0-9a-f]{128}")))
            session.clear()
            assertNull(repo.metadata(Exchange.GATE).first.single().chains!![0]!!.terms)
            assertEquals(4, server.requestCount)
        }
    }
}
