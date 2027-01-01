package com.tajuli.scanner.network

sealed class NetworkResult<out T> {

    data object Loading : NetworkResult<Nothing>()

    data class Success<T>(
        val data: T
    ) : NetworkResult<T>()

    data class Error(
        val message: String,
        val throwable: Throwable? = null
    ) : NetworkResult<Nothing>()
}