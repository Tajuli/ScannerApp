package com.tajuli.scanner.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tajuli.scanner.model.ScannerCoin

@Composable
fun CoinCard(
    coin: ScannerCoin
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(),
        elevation = CardDefaults.cardElevation(4.dp)
    ) {

        Column(
            modifier = Modifier.padding(16.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    text = coin.symbol,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )

                if (coin.isOpportunity) {

                    Box(
                        modifier = Modifier
                            .background(
                                Color(0xFF00C853),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(
                                horizontal = 10.dp,
                                vertical = 4.dp
                            )
                    ) {

                        Text(
                            text = "HOT",
                            color = Color.White
                        )

                    }

                }

            }

            Spacer(modifier = Modifier.height(12.dp))

            Text("Gate Price : ${coin.gatePriceText}")

            Text("DEX Price : ${coin.dexPriceText}")

            Text("Gap : ${coin.gapText}")

            Text("Liquidity : ${coin.liquidityText}")

            Text("DEX Volume : ${coin.volumeText}")

            coin.chain?.let {

                Text("Chain : $it")

            }

        }

    }

}