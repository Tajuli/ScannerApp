package com.tajuli.scanner.viewmodel

import android.app.Application
import com.tajuli.scanner.ScannerApplication
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tajuli.scanner.data.*
import com.tajuli.scanner.engine.QuotePlan
import com.tajuli.scanner.model.*
import com.tajuli.scanner.repository.RateLimited
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import retrofit2.HttpException
import java.io.IOException

data class Results(val rows: List<ScannerCoin> = emptyList(), val total: Int = 0, val priceOnly: Int = 0)

class HomeViewModel(
    application: Application,
    private val requestScan: suspend (QuotePlan) -> Unit
) : AndroidViewModel(application) {
    constructor(application: Application) : this(application, (application as ScannerApplication).markets::refresh)

    val store = (application as ScannerApplication).markets
    val filters = MutableStateFlow(Filters())
    val watch = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val favorites = store.favorites.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val results = combine(store.scan, favorites, watch, filters, store.settings) { scan, saved, watching, f, settings ->
        val rows = if (watching) saved else scan?.coins.orEmpty().filter(settings::matches)
        val matches = f.apply(rows, watching)
        Results(matches, rows.size, rows.count { !it.hasOpenRoute })
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Results())

    fun toggle(c: ScannerCoin) {
        viewModelScope.launch {
            try {
                store.favorite(c, favorites.value.none { it.key == c.key })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error.value = "Couldn't update the watchlist."
            }
        }
    }

    init {
        // Opening the app only reads the last local snapshot.
        if (store.scan.value == null) viewModelScope.launch {
            try {
                store.restore()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (store.scan.value == null) error.value = "Could not load the saved scan."
            }
        }
    }

    private var activeScan: Job? = null

    fun refresh() = start(null)
    fun refreshQuote(key: String, manualFee: String?) = start(key, manualFee)

    private fun start(key: String?, manualFee: String? = null) {
        if (activeScan?.isActive == true) return
        activeScan = viewModelScope.launch {
            error.value = null
            try {
                requestScan(QuotePlan(filters.value, watch.value, key, manualFee))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error.value = when (e) {
                    is RateLimited -> "API rate limit reached. Wait before refreshing."
                    is HttpException -> "Market service returned HTTP ${e.code()}."
                    is IOException -> "Market data unavailable. Check your connection."
                    else -> "Could not read market data or local storage."
                }
            }
        }
    }
}
