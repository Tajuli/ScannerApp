package com.tajuli.scanner.model

import java.math.BigDecimal

// All amounts are in base tokens. Rates are fractions, e.g. 0.01 means 1%.
private val decimal = Regex("""[0-9]+(?:\.[0-9]+)?""")
internal fun String?.tokenValue(): BigDecimal? =
    this?.takeIf { it.length in 1..78 && decimal.matches(it) }?.toBigDecimalOrNull()

data class TokenFee(val fixed: BigDecimal, val rate: BigDecimal,
                    val floor: BigDecimal?, val cap: BigDecimal?) {
    companion object {
        fun parse(fixed: String?, rate: String? = "0", floor: String? = null, cap: String? = null): TokenFee? {
            val flat = fixed.tokenValue() ?: return null
            val fraction = rate.tokenValue()?.takeIf { it < BigDecimal.ONE } ?: return null
            val low = floor?.let { it.tokenValue() ?: return null }
            val high = cap?.let { it.tokenValue() ?: return null }
            if (low != null && high != null && low > high) return null
            return TokenFee(flat, fraction, low, high)
        }
    }

    fun charge(amount: BigDecimal): BigDecimal {
        var fee = fixed + amount * rate
        if (floor != null) fee = fee.max(floor)
        if (cap != null) fee = fee.min(cap)
        return fee
    }

    fun description() = buildString {
        append(fixed.toPlainString())
        if (rate.signum() != 0) append(" + ${rate.movePointRight(2).toPlainString()}%")
        if (floor != null) append(" · min fee ${floor.toPlainString()}")
        if (cap != null) append(" · max fee ${cap.toPlainString()}")
    }
}

data class WithdrawalTerms(
    val fee: TokenFee?, val minimum: String? = null, val maximum: String? = null,
    val precision: String? = null, val step: String? = null
)

data class Withdrawal(
    val purchased: String, val requested: String, val fee: String, val received: String,
    val manual: Boolean
)
