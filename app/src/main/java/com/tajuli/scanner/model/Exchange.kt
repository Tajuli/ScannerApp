package com.tajuli.scanner.model

enum class Exchange(val title: String) {
    GATE("Gate.io"), BITGET("Bitget"), HTX("HTX");

    // Keep pre-multi-exchange Gate favorites, observations and alert cooldowns addressable.
    fun key(chain: Network, contract: String): String {
        val token = "${chain.slug}:$contract"
        return if (this == GATE) token else "$name:$token"
    }

    fun tradeUrl(pair: String) = when (this) {
        GATE -> "https://www.gate.com/trade/$pair"
        BITGET -> "https://www.bitget.com/spot/${pair.removeSuffix("_USDT")}USDT"
        HTX -> "https://www.htx.com/trade/${pair.lowercase()}/"
    }

    fun network(code: String?): Network? {
        val normalized = code?.uppercase() ?: return null
        return when (this) {
            GATE -> Network.fromGate(normalized)
            BITGET -> when (normalized) {
                "ERC20" -> Network.ETH
                "BEP20" -> Network.BNB
                "BASE" -> Network.BASE
                "SOL" -> Network.SOL
                "ARBITRUMONE" -> Network.ARB
                "POLYGON" -> Network.POL
                "OPTIMISM" -> Network.OP
                "AVAXC-CHAIN" -> Network.AVAX
                else -> null
            }
            HTX -> when (normalized) {
                "ETH" -> Network.ETH
                "BSC" -> Network.BNB
                "BASE" -> Network.BASE
                "SOLANA" -> Network.SOL
                "ARB" -> Network.ARB
                "MATIC" -> Network.POL
                "OPTIMISM" -> Network.OP
                "AVAXCCHAIN" -> Network.AVAX
                else -> null
            }
        }
    }
}
