package com.tajuli.scanner

import android.content.ClipboardManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.tajuli.scanner.data.Settings
import com.tajuli.scanner.model.*
import com.tajuli.scanner.ui.components.CoinCard
import com.tajuli.scanner.ui.screens.SettingsPanel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MarketCardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun cardShowsBothQuotesAndCopiesFullTokenWithoutOpeningDetails() {
        val address = "AbCdEfGh".repeat(5)
        val token = ScannerCoin("T", "Token", "T_USDT", Network.SOL, address, "pool123", "dex",
            0.00001234, 0.0, null, null, null, 0.00002345, 300.0, 50.0, null,
            90.0, 45, 70, emptyList(), Transfer.UNKNOWN, null, 1000L)
        var opened = false
        compose.setContent {
            MaterialTheme { CoinCard(token, false, false, {}, open = { opened = true }) }
        }
        compose.onNodeWithText("0.00001234", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("0.00002345", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Matched network · Solana").assertExists()
        compose.onNodeWithText("No confirmed bid/ask gap").assertExists()
        compose.onNodeWithText("+90.00%").assertDoesNotExist()
        compose.onNodeWithText("Deposit · UNKNOWN").assertExists()
        compose.onNodeWithText("Withdraw · UNKNOWN").assertExists()
        compose.onNodeWithText("Copy contract").performClick()
        compose.runOnIdle {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val manager = context.getSystemService(ClipboardManager::class.java)
            assertEquals(address, manager?.primaryClip?.getItemAt(0)?.text?.toString())
            assertFalse(opened)
        }
    }

    @Test fun blankLimitsCanBeSavedAfterClearingExistingCap() {
        var saved: Settings? = null
        compose.setContent {
            MaterialTheme { SettingsPanel(Settings(maxVolume = 1000.0)) { saved = it } }
        }
        compose.onNodeWithText("1000.0").performScrollTo().performTextClearance()
        compose.onNodeWithText("Save settings").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(VolumeRange(), saved?.gateRange) }
    }

    @Test fun exchangeSelectionAndOptionalDexBoundsCanBeSaved() {
        var saved: Settings? = null
        compose.setContent {
            MaterialTheme { SettingsPanel(Settings()) { saved = it } }
        }
        compose.onNodeWithText("Gate.io").performClick()
        compose.onNodeWithText("Save settings").assertIsNotEnabled()
        compose.onNodeWithText("Bitget").performScrollTo().performClick()
        compose.onNodeWithText("HTX").performScrollTo().performClick()
        compose.onNodeWithText("MEXC").performScrollTo().performClick()
        compose.onNodeWithText("KuCoin").performScrollTo().performClick()
        val min = compose.onNodeWithText("Minimum DEX volume (optional)")
        val max = compose.onNodeWithText("Maximum DEX volume (optional)")
        min.performScrollTo().performTextReplacement("200")
        max.performScrollTo().performTextReplacement("100")
        compose.onNodeWithText("Save settings").assertIsNotEnabled()
        max.performScrollTo().performTextReplacement("500")
        compose.onNodeWithText("Save settings").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(VolumeRange(200.0, 500.0), saved?.dexRange)
            assertEquals(setOf(Exchange.BITGET, Exchange.HTX, Exchange.MEXC, Exchange.KUCOIN), saved?.exchanges)
        }
    }

    @Test fun savesQuoteSizeAndCostsWithoutFillingUnknownFees() {
        var saved: Settings? = null
        compose.setContent { MaterialTheme { SettingsPanel(Settings()) { saved = it } } }
        compose.onNodeWithText("Trade size USD").performScrollTo().performTextReplacement("125")
        compose.onNodeWithText("Quotes per refresh (0–10)").performScrollTo().performTextReplacement("11")
        compose.onNodeWithText("Save settings").assertIsNotEnabled()
        compose.onNodeWithText("Quotes per refresh (0–10)").performScrollTo().performTextReplacement("5")
        compose.onNodeWithText("CEX taker fee %").performScrollTo().performTextReplacement("0.2")
        compose.onNodeWithText("Save settings").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(QuoteOptions(125.0, 5, 0.2), saved?.quotes) }
    }
    @Test fun manualFeeOnlyAppliesWhenRefreshIsTapped() {
        val token = ScannerCoin("T", "Token", "T_USDT", Network.ETH, "0x" + "ab".repeat(20),
            "pool", "dex", 1.0, 500.0, null, 0.9, 1.0, 2.0, 300.0, 50.0, null, 100.0, 60, 35,
            emptyList(), Transfer.OPEN, null, 1000L, Exchange.GATE, Transfer.OPEN, Transfer.OPEN, QuoteSide.ASK)
        var fee: String? = null
        compose.setContent {
            MaterialTheme {
                com.tajuli.scanner.ui.components.QuoteBreakdown(token, QuoteOptions(), false, false, true) { fee = it }
            }
        }
        compose.onNodeWithText("Manual fee in T").performTextReplacement("-2")
        compose.onNodeWithText("Refresh · quote", substring = true).assertIsNotEnabled()
        compose.onNodeWithText("Manual fee in T").performTextReplacement("0.75")
        compose.runOnIdle { assertNull(fee) }
        compose.onNodeWithText("Refresh · quote", substring = true).assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("0.75", fee) }
    }
}
