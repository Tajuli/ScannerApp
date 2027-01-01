package com.tajuli.scanner.viewmodel

import android.app.Application
import com.tajuli.scanner.ScannerApplication
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tajuli.scanner.data.*
import com.tajuli.scanner.model.*
import com.tajuli.scanner.repository.RateLimited
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import retrofit2.HttpException
import java.io.IOException

data class Results(val rows: List<ScannerCoin> = emptyList(), val total: Int = 0)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    val store = (application as ScannerApplication).markets
    val filters = MutableStateFlow(Filters())
    val watch = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val favorites = store.favorites.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val results = combine(store.scan, favorites, watch, filters, store.settings) { scan, saved, watching, f, settings ->
        val limits = settings.gateRange
        val rows = if (watching) saved else scan?.coins.orEmpty().filter { limits.accepts(it.gateVolume) }
        Results(f.apply(rows), rows.size)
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

    private val requests = MutableStateFlow(0L)
    fun refresh() { requests.update { it + 1 } }

    suspend fun foreground() {
        if (store.scan.value == null) store.restore()
        combine(store.settings, requests) { s, id -> Triple(s.gateRange, s.seconds, id) }
            .distinctUntilChanged().collectLatest { (_, seconds, _) ->
                do {
                    error.value = null
                    try {
                        store.refresh()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error.value = when (e) {
                            is RateLimited -> "API rate limit reached. Wait before retrying."
                            is HttpException -> "Market service returned HTTP ${e.code()}."
                            is IOException -> "Market data unavailable. Check your connection and retry."
                            else -> "Could not read market data or local storage."
                        }
                    }
                    if (seconds == 0) break
                    delay(seconds * 1000L)
                } while (currentCoroutineContext().isActive)
            }
    }
}
