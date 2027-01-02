package com.tajuli.scanner.engine

import com.tajuli.scanner.model.*
import java.math.BigDecimal
import java.math.RoundingMode

internal object WithdrawalCalculator {
    private fun BigDecimal.text() = stripTrailingZeros().toPlainString()
    private fun String.limit() = tokenValue() ?: throw QuoteIssue("Invalid withdrawal limits")

    fun calculate(bought: BigDecimal, decimals: Int, terms: WithdrawalTerms?, manual: String?): Withdrawal {
        val fee = terms?.fee ?: TokenFee.parse(manual)
            ?: throw QuoteIssue("Withdrawal fee UNKNOWN · enter token fee in Details")
        val precision = terms?.precision?.let {
            it.toIntOrNull()?.takeIf { n -> n in 0..36 } ?: throw QuoteIssue("Invalid withdrawal precision")
        } ?: decimals
        val purchased = bought.setScale(decimals, RoundingMode.DOWN)
        var requested = purchased.setScale(minOf(decimals, precision), RoundingMode.DOWN)
        val step = terms?.step?.limit()
        if (step != null && step.signum() > 0) {
            requested = requested.divideToIntegralValue(step) * step
            if (requested.stripTrailingZeros().scale() > minOf(precision, decimals))
                throw QuoteIssue("Inconsistent withdrawal step")
        }
        if (requested.signum() <= 0) throw QuoteIssue("Below withdrawal precision")
        if (terms?.minimum != null && requested < terms.minimum.limit()) throw QuoteIssue("Below withdrawal minimum")
        if (terms?.maximum != null && requested > terms.maximum.limit()) throw QuoteIssue("Above withdrawal maximum")
        val charge = fee.charge(requested).setScale(decimals, RoundingMode.UP)
        if (charge >= requested) throw QuoteIssue("Withdrawal fee consumes balance")
        return Withdrawal(purchased.text(), requested.text(), charge.text(), (requested - charge).text(),
            terms?.fee == null)
    }
}
