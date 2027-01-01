package com.tajuli.scanner.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tajuli.scanner.ui.components.CoinCard
import com.tajuli.scanner.ui.components.LoadingView
import com.tajuli.scanner.viewmodel.HomeViewModel

@Composable
fun HomeScreen(
    viewModel: HomeViewModel
) {
    val coins by viewModel.coins.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val status by viewModel.status.collectAsState()

    Scaffold(
        topBar = {
            Text(
                text = "🔥 Hot Coin Scanner",
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.headlineSmall
            )
        }
    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {

            Button(
                modifier = Modifier.padding(16.dp),
                onClick = {
                    viewModel.refresh()
                }
            ) {
                Text("Refresh")
            }

            Text(
                text = status,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            if (loading) {
                LoadingView()
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                items(
                    items = coins,
                    key = { it.contractAddress ?: it.symbol }
                ) { coin ->

                    CoinCard(
                        coin = coin
                    )

                }
            }
        }
    }
}