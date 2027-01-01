package com.tajuli.scanner.utils

import android.util.Log

object Logger {

    private const val DEFAULT_TAG = "ScannerApp"

    var enabled = true

    fun d(
        tag: String = DEFAULT_TAG,
        message: String
    ) {
        if (enabled) {
            Log.d(tag, message)
        }
    }

    fun i(
        tag: String = DEFAULT_TAG,
        message: String
    ) {
        if (enabled) {
            Log.i(tag, message)
        }
    }

    fun w(
        tag: String = DEFAULT_TAG,
        message: String
    ) {
        if (enabled) {
            Log.w(tag, message)
        }
    }

    fun e(
        tag: String = DEFAULT_TAG,
        message: String,
        throwable: Throwable? = null
    ) {
        if (enabled) {
            Log.e(tag, message, throwable)
        }
    }
}