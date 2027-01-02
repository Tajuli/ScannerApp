package com.tajuli.scanner

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewModelScope
import com.tajuli.scanner.ui.screens.HomeScreen
import com.tajuli.scanner.viewmodel.HomeViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ManualRefreshTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun onlyRefreshStartsAScanAndRepeatedTapsDoNotOverlap() {
        var calls = 0
        val finish = CompletableDeferred<Unit>()
        val vm = compose.runOnIdle {
            HomeViewModel(compose.activity.application) {
                calls++
                finish.await()
            }
        }
        val settings = vm.store.settings.value
        try {
            compose.setContent { HomeScreen(vm) }
            compose.onNodeWithText("Highest gap").assertIsDisplayed()
            compose.onNodeWithText("No completed scan").performTouchInput { swipeDown() }
            compose.onNodeWithText("Settings").performClick()
            compose.onNodeWithText("Check in background").assertDoesNotExist()
            compose.runOnIdle { vm.store.configure(settings.copy(maxVolume = 123.0)) }
            compose.onNodeWithText("Watchlist").performClick()
            compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            compose.runOnIdle { assertEquals(0, calls) }
            compose.onNodeWithText("Refresh").performClick()
            compose.onNodeWithText("Refresh").performClick()
            compose.runOnIdle {
                assertEquals(1, calls)
                finish.complete(Unit)
            }
            compose.onNodeWithText("Scan").performClick()
            compose.runOnIdle { assertEquals(1, calls) }
            compose.onNodeWithText("Refresh").performClick()
            compose.runOnIdle { assertEquals(2, calls) }
        } finally {
            compose.runOnIdle {
                vm.viewModelScope.cancel()
                vm.store.configure(settings)
            }
        }
    }
}
