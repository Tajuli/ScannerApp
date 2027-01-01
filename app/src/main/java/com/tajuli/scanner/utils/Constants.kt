package com.tajuli.scanner.utils

object Constants {

    // -----------------------------
    // API
    // -----------------------------

    const val GATE_BASE_URL =
        "https://api.gateio.ws/api/v4/"

    const val DEX_BASE_URL =
        "https://api.dexscreener.com/latest/dex/"

    // -----------------------------
    // Scanner
    // -----------------------------

    const val MAX_GATE_VOLUME = 1000.0

    const val MIN_DEX_LIQUIDITY = 10000.0

    const val MIN_DEX_VOLUME_24H = 5000.0

    const val MIN_PRICE_GAP = 5.0

    const val MAX_RESULTS = 100

    // -----------------------------
    // Network
    // -----------------------------

    const val CONNECT_TIMEOUT = 30L

    const val READ_TIMEOUT = 30L

    const val WRITE_TIMEOUT = 30L

    // -----------------------------
    // Refresh
    // -----------------------------

    const val REFRESH_INTERVAL = 60_000L

}