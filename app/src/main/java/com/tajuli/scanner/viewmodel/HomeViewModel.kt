package com.tajuli.scanner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tajuli.scanner.model.ScannerCoin
import com.tajuli.scanner.repository.ScannerRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class HomeViewModel : ViewModel() {

    private val repository = ScannerRepository()

    private val _coins =
        MutableStateFlow<List<ScannerCoin>>(emptyList())
    val coins: StateFlow<List<ScannerCoin>>
        = _coins.asStateFlow()

    private val _loading =
        MutableStateFlow(false)
    val loading: StateFlow<Boolean>
        = _loading.asStateFlow()

    private val _status =
        MutableStateFlow("Press Refresh")
    val status: StateFlow<String>
        = _status.asStateFlow()

    fun refresh() {

        viewModelScope.launch {

            try {

                _loading.value = true
                _status.value = "Downloading Gate.io data..."

                val currencies =
                    repository.getCurrencies()

                val tickers =
                    repository.getLowVolumeTickers()

                _status.value =
                    "Found ${tickers.size} low volume coins"

                /*
                 * Part-4 এ এখানে
                 * DEX scan হবে
                 */

                _coins.value = emptyList()

                _status.value =
                    "Ready (${tickers.size} coins)"

            }

            catch (e: Exception) {

                _status.value =
                    e.message ?: "Unknown Error"

            }

            finally {

                _loading.value = false

            }

        }

    }

}
