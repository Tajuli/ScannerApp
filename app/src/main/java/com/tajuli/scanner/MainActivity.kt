package com.tajuli.scanner

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tajuli.scanner.ui.screens.HomeScreen
import com.tajuli.scanner.viewmodel.HomeViewModel

class MainActivity : ComponentActivity() {

    override fun onStop() {
        (application as ScannerApplication).markets.run {
            mexcSession.clear()
            gateSession.clear()
        }
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {

            val homeViewModel: HomeViewModel = viewModel()

            HomeScreen(
                viewModel = homeViewModel
            )

        }
    }
}