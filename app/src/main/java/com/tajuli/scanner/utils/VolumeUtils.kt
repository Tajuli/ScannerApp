package com.tajuli.scanner.utils

object VolumeUtils {

    /**
     * Default Gate.io maximum quote volume
     * Used to detect "ignored" coins.
     */
    const val DEFAULT_MAX_GATE_VOLUME = 1000.0

    /**
     * Minimum DEX liquidity.
     */
    const val MIN_DEX_LIQUIDITY = 50000.0

    /**
     * Minimum DEX volume.
     */
    const val MIN_DEX_VOLUME = 50000.0

    fun isLowGateVolume(
        volume: Double,
        maxVolume: Double = DEFAULT_MAX_GATE_VOLUME
    ): Boolean {

        return volume <= maxVolume

    }

    fun hasEnoughLiquidity(
        liquidity: Double
    ): Boolean {

        return liquidity >= MIN_DEX_LIQUIDITY

    }

    fun hasEnoughDexVolume(
        volume24h: Double
    ): Boolean {

        return volume24h >= MIN_DEX_VOLUME

    }

    /**
     * Final filter before showing coin.
     */
    fun shouldShowCoin(
        gateVolume: Double,
        dexLiquidity: Double,
        dexVolume24h: Double
    ): Boolean {

        return isLowGateVolume(gateVolume)
                && hasEnoughLiquidity(dexLiquidity)
                && hasEnoughDexVolume(dexVolume24h)

    }

    /**
     * User friendly volume
     */
    fun formatVolume(value: Double): String {

        return when {

            value >= 1_000_000_000 ->
                "%.2fB".format(value / 1_000_000_000)

            value >= 1_000_000 ->
                "%.2fM".format(value / 1_000_000)

            value >= 1_000 ->
                "%.2fK".format(value / 1_000)

            else ->
                "%.2f".format(value)

        }

    }

}