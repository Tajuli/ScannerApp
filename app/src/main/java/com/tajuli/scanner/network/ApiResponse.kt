package com.tajuli.scanner.network

data class ApiResponse<T>(
    val data: T? = null,
    val success: Boolean = true,
    val message: String? = null,
    val code: Int? = null
)